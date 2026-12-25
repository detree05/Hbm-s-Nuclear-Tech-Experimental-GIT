package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.handler.CompatHandler;
import com.hbm.handler.ThreeInts;
import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.handler.atmosphere.IAtmosphereProvider;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePortShapes;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import cpw.mods.fml.common.Optional;
import io.netty.buffer.ByteBuf;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.SimpleComponent;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

@Optional.InterfaceList({@Optional.Interface(iface = "li.cil.oc.api.network.SimpleComponent", modid = "OpenComputers")})
public class TileEntityAirPump extends TileEntityMachineBase implements IFluidStandardReceiverMK2, IAtmosphereProvider, SimpleComponent, CompatHandler.OCComponent {

	private int onTicks = 0;
	private boolean registered = false;

	// Bubble registration wait, so it has time to fill out the bubble before running (for recovering fill in a chunk that just loaded)
	private int recovering = 0;

	// Tile initialisation wait, for systems that run too fast and finish bubbling before chunks have time to load
	private int registerWait = 10;

	private AtmosphereBlob currentBlob;
	private int airFill = 0; // How many blocks are filled with air in the blob
	private int bonusFill = 0; // How much waste gas has been returned, is consumed before the tank
	private double co2Fill = 0; // CO2 in the blob, in the same units as airFill
	private double co2OxygenRemainder = 0; // Fractional oxygen debt, consumed as whole units

	public FluidTank tank;

	private Random rand = new Random();

	// Used for synchronizing printable info
	public CBT_Atmosphere currentAtmosphere;

	public TileEntityAirPump() {
		super(1);
		tank = new FluidTank(Fluids.OXYGEN, 16000);
	}

	protected PortDef[] cachedPorts;
	public PortDef[] getPorts() { if(cachedPorts == null) cachedPorts = TilePortShapes.around(xCoord, yCoord, zCoord); return cachedPorts; }

	@Override
	public World getWorld() {
		return worldObj;
	}

	public void spawnParticles() {

		if(worldObj.getTotalWorldTime() % 2 == 0) {
			NBTTagCompound data = new NBTTagCompound();
			data.setString("type", "tower");
			data.setFloat("lift", 0.1F);
			data.setFloat("base", 0.3F);
			data.setFloat("max", 1F);
			data.setInteger("life", 20 + worldObj.rand.nextInt(20));
			data.setInteger("color",tank.getTankType().getColor());

			data.setDouble("posX", xCoord + 0.5 + worldObj.rand.nextDouble() - 0.5);
			data.setDouble("posZ", zCoord + 0.5 + worldObj.rand.nextDouble() -0.5);
			data.setDouble("posY", yCoord + 1);

			MainRegistry.proxy.effectNT(data);

		}
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			this.setupAllPorts(getPorts());
			this.updatePortFIFO();

			if(onTicks > 0) onTicks--;
			if(registerWait > 0) registerWait--;

			if(tank.getFill() + bonusFill >= 20) {
				onTicks = 20;

				if(registerWait > 0) {
					// do nothing
				} else if(!registered) {
					ChunkAtmosphereManager.proxy.registerAtmosphere(this);
					registered = true;

					if(airFill > 1) {
						recovering = 100;
					}
				} else if(recovering > 0) {
					recovering--;
					if(currentBlob != null) {
						recovering = 0;
					}
				} else {
					if(currentBlob != null) {
						int size = currentBlob.getBlobSize();
						if(size != 0) {
							if(airFill > size) airFill = size;
							if(co2Fill > size) co2Fill = size;

							// Fill the blob from the tank, 1mB per block
							int toFill = Math.min(size - airFill, 20);
							airFill += toFill;

							// Fill to the brim, and then trickle randomly afterwards
							if(toFill > 0) {
								consumeFromTank(toFill);
							} else if(rand.nextBoolean()) {
								consumeFromTank(1);
							}
						} else {
							currentBlob = null;
						}
					}

					if(currentBlob == null) {
						// Venting to vacuum
						consumeFromTank(20);
						airFill = 0;
						co2Fill = 0;
						co2OxygenRemainder = 0;
					}
				}
			} else {
				if(registered) {
					unregister();
					airFill = 0;
					co2Fill = 0;
					co2OxygenRemainder = 0;
				}
			}

			if(worldObj.getTotalWorldTime() % 5 == 0) {
				currentAtmosphere = ChunkAtmosphereManager.proxy.getAtmosphere(worldObj, xCoord, yCoord, zCoord);
			}

			this.networkPackNT(100);

		} else {
			if(onTicks > 0) {
				this.spawnParticles();
			}
		}
	}

	private void consumeFromTank(int amount) {
		int bonusConsumption = MathHelper.clamp_int(amount, 0, bonusFill);
		bonusFill -= bonusConsumption;
		amount -= bonusConsumption;

		tank.setFill(tank.getFill() - amount);
	}

	private void unregister() {
		if(registered) {
			ChunkAtmosphereManager.proxy.unregisterAtmosphere(this);
			registered = false;
		}
		currentBlob = null;
	}

	@Override
	public void invalidate() {
		super.invalidate();
		unregister();
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		unregister();
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeInt(onTicks);
		buf.writeInt(airFill);
		buf.writeInt(bonusFill);
		tank.serialize(buf);

		if(currentAtmosphere != null) {
			buf.writeBoolean(true);
			currentAtmosphere.writeToBytes(buf);
		} else {
			buf.writeBoolean(false);
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		onTicks = buf.readInt();
		airFill = buf.readInt();
		bonusFill = buf.readInt();
		tank.deserialize(buf);

		if(buf.readBoolean()) {
			currentAtmosphere = new CBT_Atmosphere();
			currentAtmosphere.readFromBytes(buf);
		} else {
			currentAtmosphere = null;
		}
	}

	// I WILL GET THAT ART :contempt:
	@Override
	@Optional.Method(modid = "OpenComputers")
	public String getComponentName() {
		return "ntm_atmospheric_vent";
	}

	@Callback(direct = true)
	@Optional.Method(modid = "OpenComputers")
	public Object[] getAtmosphereDetails(Context context, Arguments args) {
		List<Object[]> fluids = new ArrayList<>();
		if(currentAtmosphere != null && currentAtmosphere.fluids != null && currentAtmosphere.fluids.size() != 0) {
			for (CBT_Atmosphere.FluidEntry fluid : currentAtmosphere.fluids) {
				fluids.add(new Object[]{fluid.fluid.getName(), fluid.pressure});
			}
		} else {
			// If there is no atmosphere, return that it's a vacuum.
			return new Object[] {"VACUUM"};
		}
		/* the return format should look something like the following:
			{{fluid_1_name, fluid_1_pressure},
			{fluid_2_name, fluid_2_pressure}}
		 */
		return fluids.toArray();
	}

	@Callback(direct = true)
	@Optional.Method(modid = "OpenComputers")
	public Object[] getFluid(Context context, Arguments args) {
		return new Object[] {tank.getFill(), tank.getMaxFill()};
	}

	@Callback(direct = true)
	@Optional.Method(modid = "OpenComputers")
	public Object[] isSealed(Context context, Arguments args) {
		return new Object[] {hasSeal()};
	}

	// alright so I'm NOT going to define the `methods()` and `invoke()` functions
	// (they are reserved for blocks with proxies)

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		tank.readFromNBT(nbt, "at");
		airFill = nbt.getInteger("fill");
		bonusFill = nbt.getInteger("bonus");
		co2Fill = nbt.getDouble("co2");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		tank.writeToNBT(nbt, "at");
		nbt.setInteger("fill", airFill);
		nbt.setInteger("bonus", bonusFill);
		nbt.setDouble("co2", co2Fill);
	}

	@Override
	public FluidTank[] getAllTanks() {
		return new FluidTank[] {tank};
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return new FluidTank[] {tank};
	}
	@Override
	public String getName() {
		return "container.atmosphereVent";
	}


	@Override
	public int getMaxBlobRadius() {
		return 256;
	}

	@Override
	public ThreeInts getRootPosition() {
		return new ThreeInts(xCoord, yCoord, zCoord);
	}

	@Override
	public FluidType getFluidType() {
		return tank.getTankType();
	}

	@Override
	public double getFluidPressure() {
		if(currentBlob == null || currentBlob.getBlobSize() == 0) return 0;

		return ((double)airFill / (double)currentBlob.getBlobSize()) * 0.2;
	}

	@Override
	public double getCO2Pressure() {
		if(currentBlob == null || currentBlob.getBlobSize() == 0) return 0;

		return (co2Fill / (double)currentBlob.getBlobSize()) * 0.2;
	}

	@Override
	public void addCO2(double units) {
		if(currentBlob == null) return;

		// The room can't hold more CO2 than its volume allows (0.2 atm)
		double accepted = Math.min(units, currentBlob.getBlobSize() - co2Fill);
		if(accepted <= 0) return;

		co2Fill += accepted;

		// Burning consumes room air 1:1; only whole air units can be consumed
		co2OxygenRemainder += accepted;
		int whole = (int) co2OxygenRemainder;
		if(whole > 0) {
			co2OxygenRemainder -= whole;
			consume(whole);
		}
	}

	@Override
	public double absorbCO2(double units) {
		double absorbed = Math.min(units, co2Fill);
		co2Fill -= absorbed;
		return absorbed;
	}

	public boolean hasSeal() {
		return airFill > 1;
	}

	@Override
	public void onBlobCreated(AtmosphereBlob blob) {
		currentBlob = blob;
	}

	@Override
	public void consume(int amount) {
		airFill -= amount;
		if(airFill < 1) airFill = 1;
	}

	@Override
	public void produce(int amount) {
		bonusFill += amount;
	}

}
