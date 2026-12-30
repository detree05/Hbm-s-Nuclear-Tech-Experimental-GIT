package com.hbm.tileentity.machine.oil;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockDepth;
import com.hbm.inventory.container.ContainerMachineThermalWell;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.fluid.trait.FT_Coolable;
import com.hbm.inventory.fluid.trait.FT_Coolable.CoolingType;
import com.hbm.inventory.gui.GUIMachineThermalWell;
import com.hbm.lib.Library;
import com.hbm.tileentity.IFluidCopiable;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.TilePortShapes;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityMachineThermalWell extends TileEntityMachineBase implements IEnergyReceiverMK2, IFluidStandardTransceiverMK2, IGUIProvider, IFluidCopiable {

	public static final long MAX_POWER = 10_000_000L;
	public static final long CONSUMPTION = 20_000L;
	public static final int DELAY = 20;
	public static final long HEAT_PER_OP = 200_000L;
	public static final int DISTILLATE_PER_OP = 2_000;
	public static final int METHANE_PER_OP = 800;

	public long power;
	public long heat;
	public int indicator;

	public FluidTank[] tanks;

	public TileEntityMachineThermalWell() {
		super(6);

		this.tanks = new FluidTank[4];
		this.tanks[0] = new FluidTank(Fluids.REGOLITH_DISTILLATE, 64_000);
		this.tanks[1] = new FluidTank(Fluids.METHANE, 64_000);
		this.tanks[2] = new FluidTank(Fluids.COOLANT_HOT, 24_000);
		this.tanks[3] = new FluidTank(Fluids.COOLANT, 24_000);
	}

	protected PortDef[] cachedPorts;
	public PortDef[] getPorts() {
		if(cachedPorts == null) cachedPorts = TilePortShapes.refinery(xCoord, yCoord, zCoord);
		return cachedPorts;
	}

	@Override
	public String getName() {
		return "container.thermalWell";
	}

	@Override
	public void updateEntity() {

		if(!worldObj.isRemote) {

			this.setupAllPorts(getPorts());
			this.updatePortPIFIFO();

			power = Library.chargeTEFromItems(slots, 0, power, MAX_POWER);
			tanks[0].unloadTank(1, 2, slots);
			tanks[1].unloadTank(3, 4, slots);
			tanks[2].setType(5, slots);

			setupTanks();
			heat = (long) (heat * 0.999D);
			tryConvert();

			if(power < CONSUMPTION) {
				indicator = 2;
			} else {
				if(indicator == 0) power -= CONSUMPTION;

				if(worldObj.getTotalWorldTime() % DELAY == 0) {
					boolean found = false;

					for(int y = yCoord - 1; y >= 0; y--) {
						Block b = worldObj.getBlock(xCoord, y, zCoord);
						if(b == ModBlocks.oil_pipe) continue;
						found = true;

						if(b == ModBlocks.ore_bedrock_regolith_distillate) {
							if(heat >= HEAT_PER_OP && tanks[0].getFill() + DISTILLATE_PER_OP <= tanks[0].getMaxFill() && tanks[1].getFill() + METHANE_PER_OP <= tanks[1].getMaxFill()) {
								tanks[0].setFill(tanks[0].getFill() + DISTILLATE_PER_OP);
								tanks[1].setFill(tanks[1].getFill() + METHANE_PER_OP);
								heat -= HEAT_PER_OP;
								indicator = 0;
							} else {
								indicator = 3;
							}
						} else if(b instanceof BlockDepth || b.getExplosionResistance(null) >= 1000) {
							indicator = 2;
						} else {
							worldObj.setBlock(xCoord, y, zCoord, ModBlocks.oil_pipe);
							indicator = 0;
						}
						break;
					}

					if(!found) indicator = 1;
				}
			}

			this.networkPackNT(25);
		}
	}

	protected void setupTanks() {

		if(tanks[2].getTankType().hasTrait(FT_Coolable.class)) {
			FT_Coolable trait = tanks[2].getTankType().getTrait(FT_Coolable.class);
			if(trait.getEfficiency(CoolingType.HEATEXCHANGER) > 0) {
				tanks[3].setTankType(trait.coolsTo);
				return;
			}
		}

		tanks[2].setTankType(Fluids.NONE);
		tanks[3].setTankType(Fluids.NONE);
	}

	protected void tryConvert() {

		if(!tanks[2].getTankType().hasTrait(FT_Coolable.class)) return;

		FT_Coolable trait = tanks[2].getTankType().getTrait(FT_Coolable.class);
		double eff = trait.getEfficiency(CoolingType.HEATEXCHANGER);
		if(eff <= 0) return;

		int inputOps = tanks[2].getFill() / trait.amountReq;
		int outputOps = (tanks[3].getMaxFill() - tanks[3].getFill()) / trait.amountProduced;
		int ops = Math.min(inputOps, outputOps);
		if(ops <= 0) return;

		tanks[2].setFill(tanks[2].getFill() - trait.amountReq * ops);
		tanks[3].setFill(tanks[3].getFill() + trait.amountProduced * ops);
		this.heat = Math.min(this.heat + (long) (trait.heatEnergy * ops * eff), 2 * HEAT_PER_OP);
		this.markChanged();
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(this.power);
		buf.writeInt(this.indicator);
		for(int i = 0; i < 4; i++) tanks[i].serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.power = buf.readLong();
		this.indicator = buf.readInt();
		for(int i = 0; i < 4; i++) tanks[i].deserialize(buf);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		power = nbt.getLong("power");
		heat = nbt.getLong("heat");
		tanks[0].readFromNBT(nbt, "t0");
		tanks[1].readFromNBT(nbt, "t1");
		tanks[2].readFromNBT(nbt, "t2");
		tanks[3].readFromNBT(nbt, "t3");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);

		nbt.setLong("power", power);
		nbt.setLong("heat", heat);
		tanks[0].writeToNBT(nbt, "t0");
		tanks[1].writeToNBT(nbt, "t1");
		tanks[2].writeToNBT(nbt, "t2");
		tanks[3].writeToNBT(nbt, "t3");
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {

		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
					xCoord - 3,
					yCoord,
					zCoord - 3,
					xCoord + 4,
					yCoord + 20,
					zCoord + 4
					);
		}

		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

	@Override
	public long getPower() {
		return power;
	}

	@Override
	public void setPower(long power) {
		this.power = power;
	}

	@Override
	public long getMaxPower() {
		return MAX_POWER;
	}

	@Override
	public FluidTank[] getAllTanks() {
		return tanks;
	}

	@Override
	public FluidTank[] getSendingTanks() {
		return new FluidTank[] {tanks[0], tanks[1], tanks[3]};
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return new FluidTank[] {tanks[2]};
	}

	@Override
	public boolean canConnect(ForgeDirection dir) {
		return dir != ForgeDirection.UNKNOWN && dir != ForgeDirection.DOWN;
	}

	@Override
	public boolean canConnect(FluidType type, ForgeDirection dir) {
		return dir != ForgeDirection.UNKNOWN && dir != ForgeDirection.DOWN;
	}

	@Override
	public int[] getFluidIDToCopy() {
		FluidType type = tanks[2].getTankType();
		return type.hasNoID() ? new int[0] : new int[] {type.getID()};
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerMachineThermalWell(player.inventory, this);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIMachineThermalWell(player.inventory, this);
	}
}
