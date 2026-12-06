package com.hbm.tileentity.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Terraform;
import com.hbm.inventory.container.ContainerMachineTerraformer;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.gui.GUIMachineTerraformer;
import com.hbm.items.ModItems;
import com.hbm.lib.Library;
import com.hbm.main.MainRegistry;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.energymk2.IBatteryItem;
import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityMachineTerraformer extends TileEntityMachineBase implements IEnergyReceiverMK2, IFluidStandardReceiverMK2, IGUIProvider {

	public static final double TARGET_N2 = 0.6D;
	public static final double TARGET_O2 = 0.2D;
	public static final double TARGET_CO2 = 0.02D;
	private static final int ATMOSPHERE_TICKS = 216_000 * 20;
	private static final int WATER_TICKS = 86_400 * 20;
	private static final int GREENING_TICKS = 216_000 * 20;
	private static final int GAS_PER_ATM = 250;
	private static final int WATER_PER_TICK = 500;
	private static final int ITEM_TICKS = 60;

	private static final int STAGE_ATMOSPHERE = 0;
	private static final int STAGE_WATER = 1;
	private static final int STAGE_GREENING = 2;
	private static final int STAGE_DONE = 3;

	public static final int STATUS_RUNNING = 0;
	private static final int STATUS_NOT_MUN = 1;
	private static final int STATUS_NO_POWER = 2;
	private static final int STATUS_NO_GAS = 3;
	private static final int STATUS_NO_WATER = 4;
	private static final int STATUS_NO_ITEMS = 5;
	private static final int STATUS_BAD_AIR = 6;
	private static final int STATUS_DONE = 7;

	private static final long MAX_POWER = 500_000_000L;
	private static final long CONSUMPTION = 2_500_000L;
	private static final int FLUSH_INTERVAL = 1200;

	public long power = 0;
	public FluidTank[] tanks;
	public int stage = STAGE_ATMOSPHERE;
	public int status = STATUS_RUNNING;
	public boolean working = false;

	public float fan;
	public float prevFan;
	private float fanSpeed;

	public float n2;
	public float o2;
	public float co2;
	public float water;
	public float progress;

	private double pendingN2 = 0;
	private double pendingO2 = 0;
	private double pendingCO2 = 0;
	private double pendingWater = 0;
	private double pendingProgress = 0;
	private int itemCounter = 0;
	private int flushTimer = 0;

	protected ModulePortManFluidAdaptive moduleFluidPorts;
	protected ModulePortManPower modulePowerPorts;

	public TileEntityMachineTerraformer() {
		super(11);
		tanks = new FluidTank[4];
		tanks[0] = new FluidTank(Fluids.NITROGEN, 1_000_000);
		tanks[1] = new FluidTank(Fluids.OXYGEN, 1_000_000);
		tanks[2] = new FluidTank(Fluids.CARBONDIOXIDE, 1_000_000);
		tanks[3] = new FluidTank(Fluids.WATER, 1_000_000);

		moduleFluidPorts = new ModulePortManFluidAdaptive(this).setInputTanks(getReceivingTanks());
		modulePowerPorts = new ModulePortManPower(this).onlyInput();
	}

	@Override
	public String getName() {
		return "container.terraformer";
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(slot == 0) return stack.getItem() == ModItems.biomass;
		if(slot == 1) return stack.getItem() == ModItems.powder_fertilizer;
		if(slot == 2) return stack.getItem() instanceof IBatteryItem || stack.getItem() == ModItems.battery_creative;
		if(slot >= 3) return slot % 2 == 1;
		return false;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10 };
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		return slot >= 3 && slot % 2 == 0;
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			moduleFluidPorts.update(getPorts());
			modulePowerPorts.update(getPorts());

			power = Library.chargeTEFromItems(slots, 2, power, MAX_POWER);

			for(int k = 0; k < 4; k++) tanks[k].loadTank(3 + 2 * k, 4 + 2 * k, slots);

			work();

			if(hasPending() && ++flushTimer >= FLUSH_INTERVAL) flush();

			this.networkPackNT(50);
		} else {
			prevFan = fan;

			if(working) {
				if(fanSpeed < 30F) fanSpeed += 1.0F;
			} else {
				if(fanSpeed > 0F) fanSpeed -= 1.0F;
			}

			fan += fanSpeed;

			if(fan >= 360F) {
				fan -= 360F;
				prevFan -= 360F;
			}

			if(working) spawnParticle();
		}
	}

	private void work() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		String bodyId = CelestialRegistry.getBodyId(worldObj);
		CBT_Atmosphere atmosphere = CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class);
		CBT_Terraform terraform = CelestialState.getTrait(worldObj, body, CBT_Terraform.class);

		double bodyN2 = atmosphere != null ? atmosphere.getPressure(Fluids.NITROGEN) : 0;
		double bodyO2 = atmosphere != null ? atmosphere.getPressure(Fluids.OXYGEN) : 0;
		double bodyCO2 = atmosphere != null ? atmosphere.getPressure(Fluids.CARBONDIOXIDE) : 0;
		double bodyWater = terraform != null ? terraform.water : 0;
		double bodyProgress = terraform != null ? terraform.progress : 0;

		this.n2 = (float) bodyN2;
		this.o2 = (float) bodyO2;
		this.co2 = (float) bodyCO2;
		this.water = (float) bodyWater;
		this.progress = (float) bodyProgress;

		if(!"mun".equals(bodyId)) {
			this.status = STATUS_NOT_MUN;
			this.working = false;
			return;
		}

		double totalN2 = bodyN2 + pendingN2;
		double totalO2 = bodyO2 + pendingO2;
		double totalCO2 = bodyCO2 + pendingCO2;

		if(totalN2 < TARGET_N2 || totalO2 < TARGET_O2 || totalCO2 < TARGET_CO2) {
			this.stage = STAGE_ATMOSPHERE;
		} else if(bodyWater + pendingWater < 1.0D) {
			this.stage = STAGE_WATER;
		} else if(bodyProgress + pendingProgress < 1.0D) {
			this.stage = STAGE_GREENING;
		} else {
			this.stage = STAGE_DONE;
		}

		if(this.stage == STAGE_DONE) {
			this.status = STATUS_DONE;
			this.working = false;
			return;
		}

		if(this.power < CONSUMPTION) {
			this.status = STATUS_NO_POWER;
			this.working = false;
			return;
		}

		int speed = Math.max(1, SpaceConfig.terraformerSpeed);

		if(this.stage == STAGE_ATMOSPHERE) {
			boolean fed = false;

			if(totalN2 < TARGET_N2) {
				int amount = (int) Math.round(GAS_PER_ATM * TARGET_N2 * speed);
				if(tanks[0].getFill() >= amount) {
					tanks[0].setFill(tanks[0].getFill() - amount);
					pendingN2 += TARGET_N2 * speed / ATMOSPHERE_TICKS;
					fed = true;
				}
			}

			if(totalO2 < TARGET_O2) {
				int amount = (int) Math.round(GAS_PER_ATM * TARGET_O2 * speed);
				if(tanks[1].getFill() >= amount) {
					tanks[1].setFill(tanks[1].getFill() - amount);
					pendingO2 += TARGET_O2 * speed / ATMOSPHERE_TICKS;
					fed = true;
				}
			}

			if(totalCO2 < TARGET_CO2) {
				int amount = (int) Math.round(GAS_PER_ATM * TARGET_CO2 * speed);
				if(tanks[2].getFill() >= amount) {
					tanks[2].setFill(tanks[2].getFill() - amount);
					pendingCO2 += TARGET_CO2 * speed / ATMOSPHERE_TICKS;
					fed = true;
				}
			}

			if(!fed) {
				this.status = STATUS_NO_GAS;
				this.working = false;
				return;
			}

		} else if(this.stage == STAGE_WATER) {
			int amount = WATER_PER_TICK * speed;
			if(tanks[3].getFill() < amount) {
				this.status = STATUS_NO_WATER;
				this.working = false;
				return;
			}
			tanks[3].setFill(tanks[3].getFill() - amount);
			pendingWater += (double) speed / WATER_TICKS;

		} else if(this.stage == STAGE_GREENING) {
			if(!CBT_Terraform.isGrowthAllowed(worldObj, body)) {
				this.status = STATUS_BAD_AIR;
				this.working = false;
				return;
			}

			if(!hasItem(0, ModItems.biomass) || !hasItem(1, ModItems.powder_fertilizer)) {
				this.status = STATUS_NO_ITEMS;
				this.working = false;
				return;
			}

			pendingProgress += (double) speed / GREENING_TICKS;
			itemCounter += speed;

			while(itemCounter >= ITEM_TICKS) {
				if(!hasItem(0, ModItems.biomass) || !hasItem(1, ModItems.powder_fertilizer)) break;
				decrStackSize(0, 1);
				decrStackSize(1, 1);
				itemCounter -= ITEM_TICKS;
			}
		}

		this.power -= CONSUMPTION;
		this.working = true;
		this.status = STATUS_RUNNING;
	}

	private boolean hasItem(int slot, Item item) {
		return slots[slot] != null && slots[slot].getItem() == item;
	}

	private boolean hasPending() {
		return pendingN2 > 0 || pendingO2 > 0 || pendingCO2 > 0 || pendingWater > 0 || pendingProgress > 0;
	}

	private void flush() {
		flushTimer = 0;

		CelestialBody body = CelestialRegistry.getBody(worldObj);

		final double emitN2 = pendingN2;
		final double emitO2 = pendingO2;
		final double emitCO2 = pendingCO2;

		if(emitN2 > 0 || emitO2 > 0 || emitCO2 > 0) {
			CelestialState.edit(worldObj, body, CBT_Atmosphere.class, atmosphere -> {
				double addN2 = Math.min(emitN2, Math.max(0, TARGET_N2 - atmosphere.getPressure(Fluids.NITROGEN)));
				if(addN2 > 0) atmosphere.emit(Fluids.NITROGEN, addN2);

				double addO2 = Math.min(emitO2, Math.max(0, TARGET_O2 - atmosphere.getPressure(Fluids.OXYGEN)));
				if(addO2 > 0) atmosphere.emit(Fluids.OXYGEN, addO2);

				double addCO2 = Math.min(emitCO2, Math.max(0, TARGET_CO2 - atmosphere.getPressure(Fluids.CARBONDIOXIDE)));
				if(addCO2 > 0) atmosphere.emit(Fluids.CARBONDIOXIDE, addCO2);
			});
		}

		if(pendingWater > 0 || pendingProgress > 0) {
			CBT_Terraform.set(worldObj, body,
					CBT_Terraform.progressOf(worldObj) + (float) pendingProgress,
					CBT_Terraform.waterOf(worldObj) + (float) pendingWater);
		}

		pendingN2 = 0;
		pendingO2 = 0;
		pendingCO2 = 0;
		pendingWater = 0;
		pendingProgress = 0;
	}

	private void spawnParticle() {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("type", "tower");
		data.setFloat("lift", 0.5F);
		data.setFloat("base", 0.8F);
		data.setFloat("max", 4F);
		data.setInteger("life", 100 + worldObj.rand.nextInt(50));
		data.setInteger("color", getParticleColor());
		data.setDouble("posX", xCoord + 0.5);
		data.setDouble("posZ", zCoord + 0.5);
		data.setDouble("posY", yCoord + 3.25);
		data.setDouble("mX", worldObj.rand.nextDouble() - 0.5);
		data.setDouble("mY", worldObj.rand.nextDouble() * 2);
		data.setDouble("mZ", worldObj.rand.nextDouble() - 0.5);
		MainRegistry.proxy.effectNT(data);
	}

	private int getParticleColor() {
		if(stage == STAGE_WATER) return Fluids.WATER.getColor();
		if(stage == STAGE_GREENING) return 0x5DA130;
		return Fluids.NITROGEN.getColor();
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(power);
		for(int i = 0; i < 4; i++) tanks[i].serialize(buf);
		buf.writeInt(stage);
		buf.writeInt(status);
		buf.writeBoolean(working);
		buf.writeFloat(n2);
		buf.writeFloat(o2);
		buf.writeFloat(co2);
		buf.writeFloat(water);
		buf.writeFloat(progress);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		power = buf.readLong();
		for(int i = 0; i < 4; i++) tanks[i].deserialize(buf);
		stage = buf.readInt();
		status = buf.readInt();
		working = buf.readBoolean();
		n2 = buf.readFloat();
		o2 = buf.readFloat();
		co2 = buf.readFloat();
		water = buf.readFloat();
		progress = buf.readFloat();
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		power = nbt.getLong("power");
		for(int i = 0; i < 4; i++) tanks[i].readFromNBT(nbt, "t" + i);
		pendingN2 = nbt.getDouble("pendingN2");
		pendingO2 = nbt.getDouble("pendingO2");
		pendingCO2 = nbt.getDouble("pendingCO2");
		pendingWater = nbt.getDouble("pendingWater");
		pendingProgress = nbt.getDouble("pendingProgress");
		itemCounter = nbt.getInteger("itemCounter");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		for(int i = 0; i < 4; i++) tanks[i].writeToNBT(nbt, "t" + i);
		nbt.setDouble("pendingN2", pendingN2);
		nbt.setDouble("pendingO2", pendingO2);
		nbt.setDouble("pendingCO2", pendingCO2);
		nbt.setDouble("pendingWater", pendingWater);
		nbt.setDouble("pendingProgress", pendingProgress);
		nbt.setInteger("itemCounter", itemCounter);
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
		return MAX_POWER;
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return tanks;
	}

	@Override
	public FluidTank[] getAllTanks() {
		return tanks;
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerMachineTerraformer(player.inventory, this);
	}

	@Override
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIMachineTerraformer(player.inventory, this);
	}

	protected PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			ForgeDirection right = dir.getRotation(ForgeDirection.DOWN);
			ForgeDirection rot = right.getOpposite();

			cachedPorts = new PortDef[] {
				PortDef.make(xCoord - rot.offsetX + dir.offsetX * 5, yCoord, zCoord - rot.offsetZ + dir.offsetZ * 5, dir),
				PortDef.make(xCoord + dir.offsetX * 5, yCoord, zCoord + dir.offsetZ * 5, dir),
				PortDef.make(xCoord + rot.offsetX + dir.offsetX * 5, yCoord, zCoord + rot.offsetZ + dir.offsetZ * 5, dir),

				PortDef.make(xCoord - rot.offsetX - dir.offsetX * 5, yCoord, zCoord - rot.offsetZ - dir.offsetZ * 5, dir.getOpposite()),
				PortDef.make(xCoord - dir.offsetX * 5, yCoord, zCoord - dir.offsetZ * 5, dir.getOpposite()),
				PortDef.make(xCoord + rot.offsetX - dir.offsetX * 5, yCoord, zCoord + rot.offsetZ - dir.offsetZ * 5, dir.getOpposite())
			};
		}
		return cachedPorts;
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
				xCoord - 6,
				yCoord,
				zCoord - 6,
				xCoord + 7,
				yCoord + 7,
				zCoord + 7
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
