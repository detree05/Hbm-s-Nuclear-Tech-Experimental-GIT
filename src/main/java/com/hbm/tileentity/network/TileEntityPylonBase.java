package com.hbm.tileentity.network;

import java.util.ArrayList;
import java.util.List;

import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.util.ColorUtil;
import com.hbm.util.Compat;
import com.hbm.util.fauxpointtwelve.BlockPos;
import com.hbm.util.fauxpointtwelve.DirPos;

import api.hbm.energymk2.Nodespace;
import api.hbm.energymk2.Nodespace.PowerNode;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.ForgeDirection;

public abstract class TileEntityPylonBase extends TileEntityCableBaseNT {

	protected List<int[]> connected = new ArrayList<>();
	public int color;

	public static final double MAX_WIRE_SAG = 2.5D;
	private static final double MAX_MOUNT_HEIGHT = 12.3125D; // tallest mount Y among TileEntityPylonBase subclasses (TileEntityPylonLarge)
	private AxisAlignedBB renderBox;
	private TileEntity[] linkedTiles;

	public static int canConnect(TileEntityPylonBase first, TileEntityPylonBase second) {

		if(first.getConnectionType() != second.getConnectionType())
			return 1;

		if(first == second)
			return 2;

		double len = Math.min(first.getMaxWireLength(), second.getMaxWireLength());

		Vec3 firstPos = first.getConnectionPoint();
		Vec3 secondPos = second.getConnectionPoint();

		Vec3 delta = Vec3.createVectorHelper(
				(secondPos.xCoord) - (firstPos.xCoord),
				(secondPos.yCoord) - (firstPos.yCoord),
				(secondPos.zCoord) - (firstPos.zCoord)
				);

		return len >= delta.lengthVector() ? 0 : 3;
	}

	public boolean setColor(ItemStack stack) {
		if(stack == null) return false;
		int color = ColorUtil.getColorFromDye(stack);
		if(color == 0 || color == this.color) return false;
		stack.stackSize--;
		this.color = color;

		this.markDirty();
		if(worldObj instanceof WorldServer) {
			WorldServer world = (WorldServer) worldObj;
			world.getPlayerManager().markBlockForUpdate(xCoord, yCoord, zCoord);
		}

		return true;
	}

	@Override
	public PowerNode createNode() {
		TileEntity tile = (TileEntity) this;
		PowerNode node = new PowerNode(new BlockPos(tile.xCoord, tile.yCoord, tile.zCoord)).setConnections(new DirPos(xCoord, yCoord, zCoord, ForgeDirection.UNKNOWN));
		for(int[] pos : this.connected) node.addConnection(new DirPos(pos[0], pos[1], pos[2], ForgeDirection.UNKNOWN));
		return node;
	}

	public void addConnection(int x, int y, int z) {

		connected.add(new int[] {x, y, z});
		this.renderBox = null;
		this.linkedTiles = null;

		PowerNode node = Nodespace.getNode(worldObj, xCoord, yCoord, zCoord);
		node.recentlyChanged = true;
		node.addConnection(new DirPos(x, y, z, ForgeDirection.UNKNOWN));

		this.markDirty();

		if(worldObj instanceof WorldServer) {
			WorldServer world = (WorldServer) worldObj;
			world.getPlayerManager().markBlockForUpdate(xCoord, yCoord, zCoord);
		}
	}

	public void disconnectAll() {

		for(int[] pos : connected) {

			TileEntity te = worldObj.getTileEntity(pos[0], pos[1], pos[2]);

			if(te == this)
				continue;

			if(te instanceof TileEntityPylonBase) {
				TileEntityPylonBase pylon = (TileEntityPylonBase) te;
				Nodespace.destroyNode(worldObj, pos[0], pos[1], pos[2]);

				for(int i = 0; i < pylon.connected.size(); i++) {
					int[] conPos = pylon.connected.get(i);

					if(conPos[0] == xCoord && conPos[1] == yCoord && conPos[2] == zCoord) {
						pylon.connected.remove(i);
						pylon.renderBox = null;
						pylon.linkedTiles = null;
						i--;
					}
				}

				pylon.markDirty();

				if(worldObj instanceof WorldServer) {
					WorldServer world = (WorldServer) worldObj;
					world.getPlayerManager().markBlockForUpdate(pylon.xCoord, pylon.yCoord, pylon.zCoord);
				}
			}
		}

		Nodespace.destroyNode(worldObj, xCoord, yCoord, zCoord);
	}

	public abstract ConnectionType getConnectionType();
	public abstract Vec3[] getMountPos();
	public abstract double getMaxWireLength();

	public Vec3 getConnectionPoint() {
		Vec3[] mounts = this.getMountPos();

		if(mounts == null || mounts.length == 0)
			return Vec3.createVectorHelper(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5);

		return mounts[0].addVector(xCoord, yCoord, zCoord);
	}

	public List<int[]> getConnected() {
		return connected;
	}

	public TileEntity getLinkedTile(int index) {

		if(this.linkedTiles == null) {
			this.linkedTiles = new TileEntity[this.connected.size()];
		}

		TileEntity tile = this.linkedTiles[index];

		if(tile == null || tile.isInvalid() || (tile instanceof TileEntityLoadedBase && !((TileEntityLoadedBase) tile).isLoaded())) {
			int[] pos = this.connected.get(index);
			tile = Compat.getTileStandard(worldObj, pos[0], pos[1], pos[2]);
			this.linkedTiles[index] = tile;
		}

		return tile;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);

		nbt.setInteger("conCount", connected.size());
		nbt.setInteger("color", color);

		for(int i = 0; i < connected.size(); i++) {
			nbt.setIntArray("con" + i, connected.get(i));
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		int count = nbt.getInteger("conCount");
		this.color = nbt.getInteger("color");

		this.connected.clear();
		this.renderBox = null;
		this.linkedTiles = null;

		for(int i = 0; i < count; i++) {
			connected.add(nbt.getIntArray("con" + i));
		}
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

	public enum ConnectionType {
		SINGLE,
		TRIPLE,
		QUAD
		//more to follow
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(this.renderBox != null) return this.renderBox;

		double minX = xCoord, minY = yCoord, minZ = zCoord;
		double maxX = xCoord + 1, maxY = yCoord + 1, maxZ = zCoord + 1;

		for(Vec3 mount : this.getMountPos()) {
			minX = Math.min(minX, xCoord + mount.xCoord);
			minZ = Math.min(minZ, zCoord + mount.zCoord);
			maxX = Math.max(maxX, xCoord + mount.xCoord);
			maxZ = Math.max(maxZ, zCoord + mount.zCoord);
		}

		for(int[] pos : connected) {
			minX = Math.min(minX, pos[0]);
			minY = Math.min(minY, pos[1]);
			minZ = Math.min(minZ, pos[2]);
			maxX = Math.max(maxX, pos[0] + 1);
			maxY = Math.max(maxY, pos[1] + 1);
			maxZ = Math.max(maxZ, pos[2] + 1);
		}

		this.renderBox = AxisAlignedBB.getBoundingBox(minX - 1, minY - 1 - MAX_WIRE_SAG, minZ - 1, maxX + 1, maxY + 1 + MAX_MOUNT_HEIGHT, maxZ + 1);
		return this.renderBox;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
