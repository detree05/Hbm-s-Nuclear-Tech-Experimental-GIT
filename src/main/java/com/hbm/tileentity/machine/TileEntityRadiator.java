package com.hbm.tileentity.machine;

import java.io.IOException;

import com.google.gson.JsonObject;
import com.google.gson.stream.JsonWriter;
import com.hbm.blocks.BlockDummyable;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.tileentity.IConfigurableMachine;
import com.hbm.tileentity.TilePort.PortDef;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityRadiator extends TileEntityCondenser {

	public static int inputTankSize = 500;
	public static int outputTankSize = 500;

	/** UP/DOWN = vertical panel direction, UNKNOWN = horizontal panel along the core facing. */
	public ForgeDirection vertical = ForgeDirection.UNKNOWN;

	public TileEntityRadiator() {
		tanks = new FluidTank[2];
		tanks[0] = new FluidTank(Fluids.SPENTSTEAM, inputTankSize);
		tanks[1] = new FluidTank(Fluids.WATER, outputTankSize);
		vacuumOptimised = true;
	}

	@Override
	public String getConfigName() {
		return "radiator";
	}

	@Override
	public void readIfPresent(JsonObject obj) {
		inputTankSize = IConfigurableMachine.grab(obj, "I:inputTankSize", inputTankSize);
		outputTankSize = IConfigurableMachine.grab(obj, "I:outputTankSize", outputTankSize);
	}

	@Override
	public void writeConfig(JsonWriter writer) throws IOException {
		writer.name("I:inputTankSize").value(inputTankSize);
		writer.name("I:outputTankSize").value(outputTankSize);
	}

	@Override
	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			if(vertical != ForgeDirection.UNKNOWN) {
				ForgeDirection face = vertical.getOpposite();
				cachedPorts = new PortDef[] {
					PortDef.make(xCoord + 1, yCoord, zCoord + 1, face),
					PortDef.make(xCoord + 1, yCoord, zCoord - 1, face),
					PortDef.make(xCoord - 1, yCoord, zCoord + 1, face),
					PortDef.make(xCoord - 1, yCoord, zCoord - 1, face)
				};
			} else {
				ForgeDirection dir = ForgeDirection.getOrientation(getBlockMetadata() - BlockDummyable.offset);
				ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
				cachedPorts = new PortDef[] {
					PortDef.make(xCoord + rot.offsetX, yCoord + 1, zCoord + rot.offsetZ, dir.getOpposite()),
					PortDef.make(xCoord + rot.offsetX, yCoord - 1, zCoord + rot.offsetZ, dir.getOpposite()),
					PortDef.make(xCoord - rot.offsetX, yCoord + 1, zCoord - rot.offsetZ, dir.getOpposite()),
					PortDef.make(xCoord - rot.offsetX, yCoord - 1, zCoord - rot.offsetZ, dir.getOpposite())
				};
			}
		}
		return cachedPorts;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		vertical = ForgeDirection.getOrientation(nbt.getByte("vertical"));
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setByte("vertical", (byte) vertical.ordinal());
	}

	@Override
	public Packet getDescriptionPacket() {

		NBTTagCompound nbt = new NBTTagCompound();
		this.writeToNBT(nbt);
		return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, nbt);
	}

	@Override
	public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
		this.readFromNBT(pkt.func_148857_g());
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {

		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
					xCoord - 20,
					yCoord - 20,
					zCoord - 20,
					xCoord + 21,
					yCoord + 21,
					zCoord + 21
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
