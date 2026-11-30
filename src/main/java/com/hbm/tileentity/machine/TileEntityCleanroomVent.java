package com.hbm.tileentity.machine;

import java.util.List;

import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityCleanroomVent extends TileEntityMachineBase implements IFluidStandardReceiverMK2 {

	private static final int CLEANROOM_TRANSFER = 20;
	private static final double TARGET_OXYGEN = 1.0D;

	private TileEntityCleanroomController cleanroom;
	private int onTicks = 0;
	private double leakRemainder = 0;

	public FluidTank tank;

	public TileEntityCleanroomVent() {
		super(0);
		tank = new FluidTank(Fluids.OXYGEN, 16000);
	}

	public void spawnParticles() {

		if(worldObj.getTotalWorldTime() % 2 == 0) {
			ForgeDirection front = ForgeDirection.getOrientation(getBlockMetadata());

			NBTTagCompound data = new NBTTagCompound();
			data.setString("type", "tower");
			data.setFloat("lift", 0.1F);
			data.setFloat("base", 0.3F);
			data.setFloat("max", 1F);
			data.setInteger("life", 20 + worldObj.rand.nextInt(20));
			data.setInteger("color", 0xFFFFFF);

			double x = xCoord + 0.5 + front.offsetX * 0.5;
			double y = yCoord + 0.5 + front.offsetY * 0.5;
			double z = zCoord + 0.5 + front.offsetZ * 0.5;

			if(front.offsetX == 0) x += worldObj.rand.nextDouble() - 0.5;
			if(front.offsetY == 0) y += worldObj.rand.nextDouble() - 0.5;
			if(front.offsetZ == 0) z += worldObj.rand.nextDouble() - 0.5;

			data.setDouble("posX", x);
			data.setDouble("posY", y);
			data.setDouble("posZ", z);

			data.setDouble("mX", front.offsetX * 0.2D);
			data.setDouble("mY", front.offsetY * 0.2D);
			data.setDouble("mZ", front.offsetZ * 0.2D);

			MainRegistry.proxy.effectNT(data);
		}
	}

	private PortDef[] cachedPorts;
	public PortDef[] getPorts() { if(cachedPorts == null) cachedPorts = new PortDef[] { PortDef.make(xCoord, yCoord, zCoord, ForgeDirection.getOrientation(getBlockMetadata()).getOpposite()) }; return cachedPorts; }

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			if(onTicks > 0) this.spawnParticles();
			return;
		}

		if(onTicks > 0) onTicks--;

		this.setupAllPorts(getPorts());
		this.updatePortFIFO();

		if(cleanroom != null && (cleanroom.isInvalid() || !cleanroom.isLoaded())) cleanroom = null;
		if(worldObj.getTotalWorldTime() % 20 == 0) cleanroom = findCleanroomController();

		if(cleanroom != null) updateCleanroom();

		this.networkPackNT(100);
	}

	private TileEntityCleanroomController findCleanroomController() {
		ForgeDirection front = ForgeDirection.getOrientation(getBlockMetadata());
		int x = xCoord + front.offsetX;
		int y = yCoord + front.offsetY;
		int z = zCoord + front.offsetZ;

		for(AtmosphereBlob blob : ChunkAtmosphereManager.proxy.getBlobs(worldObj, x, y, z)) {
			if(blob.getHandler() instanceof TileEntityCleanroomController) {
				return (TileEntityCleanroomController) blob.getHandler();
			}
		}

		return null;
	}

	private void updateCleanroom() {
		int size = cleanroom.getRoomSize();
		if(size <= 0) return;

		boolean moved = false;

		// Vent all gases except oxygen out of the room, largest first
		double remaining = CLEANROOM_TRANSFER;
		List<FluidType> types = cleanroom.getGasTypes();
		types.sort((a, b) -> Double.compare(cleanroom.getGasAmount(b), cleanroom.getGasAmount(a)));
		for(FluidType type : types) {
			if(remaining <= 0) break;
			if(type == Fluids.OXYGEN) continue;
			double vented = cleanroom.removeGas(type, remaining);
			remaining -= vented;
			if(vented > 0) moved = true;
		}

		// Hold oxygen at exactly 1 atm: take excess back into the tank, or fill from it if below
		double target = size * TARGET_OXYGEN * TileEntityCleanroomController.BLOCKS_PER_ATM;
		double oxygen = cleanroom.getGasAmount(Fluids.OXYGEN);

		if(oxygen > target) {
			double excess = oxygen - target;
			double removed = cleanroom.removeGas(Fluids.OXYGEN, Math.min(excess, CLEANROOM_TRANSFER));
			if(removed > 0) {
				moved = true;
				if(tank.getFill() < tank.getMaxFill()) {
					int toStore = (int) Math.min(Math.floor(removed), tank.getMaxFill() - tank.getFill());
					if(toStore > 0) tank.setFill(tank.getFill() + toStore);
				}
			}
		} else {
			double missing = target - oxygen;
			if(missing > 0 && tank.getFill() > 0) {
				int toMove = (int) Math.min(CLEANROOM_TRANSFER, Math.min(tank.getFill(), missing));
				if(toMove > 0) {
					cleanroom.addGas(Fluids.OXYGEN, toMove);
					tank.setFill(tank.getFill() - toMove);
					moved = true;
				}
			}
		}

		// Liquid oxygen consumed while the cleanroom is working
		leakRemainder += cleanroom.takeLeakDebt(tank.getFill());
		int whole = (int) leakRemainder;
		leakRemainder -= whole;
		tank.setFill(tank.getFill() - whole);

		if(moved) onTicks = 20;

		this.markDirty();
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeInt(onTicks);
		tank.serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		onTicks = buf.readInt();
		tank.deserialize(buf);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		tank.readFromNBT(nbt, "at");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		tank.writeToNBT(nbt, "at");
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
		return "container.cleanroomVent";
	}
}
