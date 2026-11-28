package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.dim.route.RoutePlanner;
import com.hbm.dim.route.RouteResult;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.gui.GUIScreenSpaceTerminal;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.saveddata.RouteTransitSavedData;
import com.hbm.tileentity.IGUIProvider;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

public class TileEntitySpaceTerminal extends TileEntity implements IControlReceiver, IGUIProvider {

	public static final double REACH = 8D;

	private AxisAlignedBB bb = null;
	public ItemStack disk;
	public ItemStack plate;
	public NBTTagList flights = new NBTTagList();

	@Override
	public boolean canUpdate() {
		return true;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) return;
		if(worldObj.getTotalWorldTime() % 20 != 0) return;

		NBTTagList list = new NBTTagList();

		for(RouteTransitSavedData.Flight flight : RouteTransitSavedData.get().flights()) {
			if(!ItemRoutePlate.isFromTerminal(flight.plate, worldObj.provider.dimensionId, xCoord, yCoord, zCoord)) continue;

			NBTTagCompound tag = new NBTTagCompound();
			tag.setTag("rocket", flight.rocket.writeToNBT(new NBTTagCompound()));
			tag.setTag("plate", flight.plate.writeToNBT(new NBTTagCompound()));
			tag.setLong("launch", flight.launchTick);
			list.appendTag(tag);
		}

		if(!list.equals(flights)) {
			flights = list;
			worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
		}
	}

	private ItemStack takeHeldItem(EntityPlayer player) {
		ItemStack held = player.getHeldItem();
		ItemStack inserted = held.splitStack(1);
		if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.driveInsert", 1F, 1F);

		this.markDirty();
		worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
		return inserted;
	}

	public void insert(EntityPlayer player) {
		if(disk != null) return;
		disk = takeHeldItem(player);
	}

	public void insertPlate(EntityPlayer player) {
		if(plate != null) return;
		plate = takeHeldItem(player);
	}

	public void extract(EntityPlayer player) {
		ItemStack stack = plate != null ? plate : disk;
		if(stack == null) return;

		if(plate != null) {
			plate = null;
		} else {
			disk = null;
		}

		player.inventory.setInventorySlotContents(player.inventory.currentItem, stack);

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.driveEject", 1F, 1F);

		this.markDirty();
		worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data.getBoolean("erase")) {
			if(plate != null) {
				ItemRoutePlate.erase(plate);
				this.markDirty();
				worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
			}
			return;
		}

		if(plate == null) return;

		String targetId = data.getString("target");
		if(targetId.isEmpty()) return;

		List<CelestialBody> flybys = new ArrayList<CelestialBody>();

		NBTTagList list = data.getTagList("flybys", 8);
		for(int i = 0; i < list.tagCount(); i++) {
			String id = list.getStringTagAt(i);
			if(id.isEmpty()) continue;

			CelestialBody body = CelestialRegistry.byId(id);
			if(body == null) return;

			flybys.add(body);
		}

		CelestialBody target = CelestialRegistry.byId(targetId);
		CelestialBody start = CBT_Temperature.getBodyAt(worldObj, xCoord, zCoord);
		if(target == null || start == null) return;

		boolean sameBody = start == target;

		if(!sameBody) {
			if(disk == null) return;
			List<String> diskBodies = PlanetaryData.getDiskBodies(disk);
			if(!diskBodies.contains(targetId)) return;
			for(int i = 0; i < flybys.size(); i++) {
				if(!diskBodies.contains(flybys.get(i).id)) return;
			}
		}

		long depart = data.getLong("depart");
		long now = RouteLaunch.nowTick(worldObj);
		if(!sameBody && depart < now) return;

		RouteResult result = RoutePlanner.plan(start, target, flybys, depart);
		if(!result.valid) return;

		ItemRoutePlate.write(plate, start, target, flybys, depart, result, worldObj.provider.dimensionId, xCoord, yCoord, zCoord);

		this.markDirty();
		worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) < REACH * REACH;
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return null;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIScreenSpaceTerminal(this);
	}

	@Override
	public Packet getDescriptionPacket() {
		NBTTagCompound nbt = new NBTTagCompound();
		this.writeToNBT(nbt);
		nbt.setTag("flights", flights);
		return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, nbt);
	}

	@Override
	public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
		NBTTagCompound nbt = pkt.func_148857_g();
		this.readFromNBT(nbt);
		this.flights = nbt.getTagList("flights", 10);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.disk = nbt.hasKey("disk") ? ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("disk")) : null;
		this.plate = nbt.hasKey("plate") ? ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("plate")) : null;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		if(this.disk != null) nbt.setTag("disk", this.disk.writeToNBT(new NBTTagCompound()));
		if(this.plate != null) nbt.setTag("plate", this.plate.writeToNBT(new NBTTagCompound()));
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
					xCoord - 3,
					yCoord,
					zCoord - 3,
					xCoord + 4,
					yCoord + 3,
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
}
