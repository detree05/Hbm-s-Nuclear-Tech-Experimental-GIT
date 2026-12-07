package com.hbm.tileentity.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.AstronomyUtil;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardSenderMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityAtmosphericCompressor extends TileEntityMachineBase implements IEnergyReceiverMK2, IFluidStandardSenderMK2 {

	private static final int PRODUCTION = 600;
	private static final long CONSUMPTION = 60_000;
	// Editing the atmosphere marks the save data as changed, so captured gas is booked in batches
	private static final int FLUSH_INTERVAL = 1200;

	public float rot;
	public float prevRot;
	private float rotSpeed;
	public long power = 0;
	public FluidTank tank;

	// Captured gas (mB) not yet removed from the body's atmosphere
	private double pendingCapture = 0;
	private int flushTimer = 0;

	protected ModulePortManFluidAdaptive moduleFluidPorts;
	protected ModulePortManPower modulePowerPorts;

	public TileEntityAtmosphericCompressor() {
		super(0);
		tank = new FluidTank(Fluids.NONE, 50000);

		moduleFluidPorts = new ModulePortManFluidAdaptive(this).setOutputTanks(getSendingTanks());
		modulePowerPorts = new ModulePortManPower(this);
	}

	@Override
	public String getName() {
		return "container.air";
	}

	@Override
	public void updateEntity() {

		if(!worldObj.isRemote) {
			moduleFluidPorts.update(getPorts());
			modulePowerPorts.update(getPorts());

			CBT_Atmosphere atmosphere = getAtmosphere();

			if(atmosphere != null && atmosphere.getPressure() > 0.0D) {
				// If the atmosphere doesn't contain the fluid we're sucking up, pick a new one
				if(!atmosphere.hasFluid(tank.getTankType())) {
					setGasType(atmosphere.getMainFluid());
				}

				if(hasPower() && tank.getTankType() != Fluids.NONE && tank.getFill() + PRODUCTION <= tank.getMaxFill()) {
					tank.setFill(tank.getFill() + PRODUCTION);
					power -= CONSUMPTION;
					pendingCapture += PRODUCTION;
					markDirty();
				}
			}

			if(pendingCapture > 0 && ++flushTimer >= FLUSH_INTERVAL) flushCapture();

			this.networkPackNT(50);
		} else {
			float maxSpeed = 30F;

			if(hasPower()) {
				rotSpeed += 0.2;
				if(rotSpeed > maxSpeed) rotSpeed = maxSpeed;
			} else {
				rotSpeed -= 0.1;
				if(rotSpeed < 0) rotSpeed = 0;
			}

			prevRot = rot;

			rot += rotSpeed;

			if(rot >= 360) {
				rot -= 360;
				prevRot -= 360;
			}
		}
	}

	// Compressors will not work indoors (or in orbit), null if there is nothing to take gas from
	private CBT_Atmosphere getAtmosphere() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);

		if(body == null || worldObj.provider instanceof WorldProviderOrbit || ChunkAtmosphereManager.proxy.hasAtmosphere(worldObj, xCoord, yCoord, zCoord)) return null;

		return CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class);
	}

	// Removes the gas captured so far from the atmosphere, this has to happen before the gas type changes
	private void flushCapture() {
		FluidType type = tank.getTankType();
		double captured = pendingCapture;
		CelestialBody body = CelestialRegistry.getBody(worldObj);

		pendingCapture = 0;
		flushTimer = 0;

		if(captured <= 0 || type == Fluids.NONE || body == null) return;
		// Never create an atmosphere where there is none
		if(CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class) == null) return;

		CelestialState.edit(worldObj, body, CBT_Atmosphere.class, a -> a.consume(type, captured / AstronomyUtil.MB_PER_ATM));
	}

	private void setGasType(FluidType type) {
		if(type == tank.getTankType()) return;
		flushCapture();
		tank.setTankType(type);
	}

	public void cycleGas() {
		CBT_Atmosphere atmosphere = getAtmosphere();

		if(atmosphere == null || atmosphere.fluids.isEmpty()) return;

		// Sort a copy, the published atmosphere is shared with other threads
		CBT_Atmosphere sorted = atmosphere.copy();
		sorted.sortDescending();

		FluidType currentFluid = tank.getTankType();
		int targetIndex = 0;

		for(int i = 0; i < sorted.fluids.size(); i++) {
			if(sorted.fluids.get(i).fluid == currentFluid) {
				targetIndex = i + 1;
				break;
			}
		}

		if(targetIndex >= sorted.fluids.size() || sorted.fluids.get(targetIndex).pressure <= 0.0001) targetIndex = 0;

		setGasType(sorted.fluids.get(targetIndex).fluid);
	}

	public boolean switchGas(FluidType targetFluid) {
		if(targetFluid == tank.getTankType()) return false;

		CBT_Atmosphere atmosphere = getAtmosphere();

		if(atmosphere == null || !atmosphere.hasFluid(targetFluid)) return false;

		setGasType(targetFluid);
		return true;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(power);
		tank.serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		power = buf.readLong();
		tank.deserialize(buf);
	}

	public boolean hasPower() {
		return power >= CONSUMPTION;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		tank.readFromNBT(nbt, "tank");
		this.pendingCapture = nbt.getDouble("pendingCapture");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		tank.writeToNBT(nbt, "tank");
		nbt.setDouble("pendingCapture", pendingCapture);
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.modulePowerPorts.destroy();
		this.moduleFluidPorts.destroy();
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.modulePowerPorts.destroy();
		this.moduleFluidPorts.destroy();
	}

	@Override
	public void setPower(long i) {
		power = i;
	}

	@Override
	public long getPower() {
		return power;
	}

	@Override
	public long getMaxPower() {
		return 1000000;
	}

	@Override
	public FluidTank[] getSendingTanks() {
		return new FluidTank[] { tank };
	}

	@Override
	public FluidTank[] getAllTanks() {
		return new FluidTank[] { tank };
	}

	protected PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			ForgeDirection rot = dir.getRotation(ForgeDirection.DOWN);

			cachedPorts = new PortDef[] {
				PortDef.make(xCoord - dir.offsetX, yCoord, zCoord - dir.offsetZ, dir.getOpposite(), rot.getOpposite()),
				PortDef.make(xCoord - dir.offsetX + rot.offsetX, yCoord, zCoord - dir.offsetZ + rot.offsetZ, dir.getOpposite(), rot),

				PortDef.make(xCoord, yCoord, zCoord, dir, rot.getOpposite()),
				PortDef.make(xCoord + rot.offsetX, yCoord, zCoord + rot.offsetZ, dir, rot),

			};
		}

		return cachedPorts;
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
				xCoord - 1,
				yCoord,
				zCoord - 1,
				xCoord + 2,
				yCoord + 10,
				zCoord + 2
			);
		}

		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

}
