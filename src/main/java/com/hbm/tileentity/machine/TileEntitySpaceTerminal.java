package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.dim.route.RoutePlanner;
import com.hbm.dim.route.RouteResult;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerSpaceTerminal;
import com.hbm.inventory.gui.GUIScreenSpaceTerminal;
import com.hbm.items.ISatChip;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.saveddata.LagrangeLaserSavedData;
import com.hbm.saveddata.RouteTransitSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.StarRingsSavedData;
import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.tileentity.IGUIProvider;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public class TileEntitySpaceTerminal extends TileEntity implements IControlReceiver, IGUIProvider, IInventory {

	public static final double REACH = 8D;

	private AxisAlignedBB bb = null;
	public ItemStack disk;
	public ItemStack plate;
	public NBTTagList flights = new NBTTagList();
	public NBTTagList targets = new NBTTagList();

	@Override
	public boolean canUpdate() {
		return true;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) return;
		if(worldObj.getTotalWorldTime() % 20 != 0) return;

		NBTTagList list = new NBTTagList();

		List<Integer> satIds = PlanetaryData.getDiskSatIds(disk);

		for(RouteTransitSavedData.Flight flight : RouteTransitSavedData.get().flights()) {
			if(!ItemRoutePlate.isFromTerminal(flight.plate, worldObj.provider.dimensionId, xCoord, yCoord, zCoord)) continue;

			if(!flight.satellites.isEmpty()) {
				boolean match = false;
				for(ItemStack satellite : flight.satellites) if(satIds.contains(ISatChip.getFreqS(satellite))) match = true;
				if(!match) continue;
			}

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

		NBTTagList targetList = buildTargets();
		if(!targetList.equals(targets)) {
			targets = targetList;
			worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
		}
	}

	private NBTTagList buildTargets() {
		NBTTagList list = new NBTTagList();

		List<Integer> satIds = PlanetaryData.getDiskSatIds(disk);
		if(satIds.isEmpty()) return list;

		OrbitalStationSavedData stationData = OrbitalStationSavedData.get();
		if(stationData != null) {
			for(OrbitalStation station : stationData.getStations()) {
				if(!station.hasStation || !satIds.contains(station.freq)) continue;

				NBTTagCompound tag = new NBTTagCompound();
				tag.setBoolean("station", true);
				tag.setInteger("x", station.dX);
				tag.setInteger("z", station.dZ);
				tag.setString("name", station.name);
				tag.setString("body", station.orbiting != null ? station.orbiting.id : "");
				tag.setBoolean("occupied", station.dockOccupied);
				list.appendTag(tag);
			}
		}

		MinecraftServer server = MinecraftServer.getServer();
		if(server != null) {
			for(WorldServer worldServer : server.worldServers) {
				SatelliteSavedData satelliteData = SatelliteSavedData.getData(worldServer);
				if(satelliteData == null) continue;

				for(Map.Entry<Integer, SatelliteBase> entry : satelliteData.sats.entrySet()) {
					if(!satIds.contains(entry.getKey())) continue;

					SatelliteBase satellite = entry.getValue();
					NBTTagCompound tag = new NBTTagCompound();
					tag.setBoolean("station", false);
					tag.setString("type", satellite.getType());
					tag.setString("body", satellite.body);

					ItemStack item = XSatelliteRegistry.getItemForId(satellite.getID());
					if(item != null) tag.setTag("item", item.writeToNBT(new NBTTagCompound()));

					list.appendTag(tag);
				}
			}
		}

		LagrangeLaserSavedData laserData = LagrangeLaserSavedData.get();
		for(LagrangeLaserSavedData.Laser laser : laserData.lasers()) {
			if(!satIds.contains(laser.frequency)) continue;

			NBTTagCompound tag = new NBTTagCompound();
			tag.setBoolean("station", false);
			tag.setBoolean("lagrange", true);
			tag.setString("body", laser.point);
			tag.setInteger("percent", (int)Math.floor(laserData.getProgress(laser.frequency, laser.point) * 100D));
			list.appendTag(tag);
		}

		return list;
	}

	private void playSound(String name) {
		if(worldObj != null && !worldObj.isRemote) {
			worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, name, 1F, 1F);
		}
	}

	private void markChanged() {
		this.markDirty();
		if(worldObj != null && !worldObj.isRemote) worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
	}

	@Override
	public int getSizeInventory() {
		return 2;
	}

	@Override
	public ItemStack getStackInSlot(int i) {
		if(i == 0) return disk;
		if(i == 1) return plate;
		return null;
	}

	@Override
	public ItemStack getStackInSlotOnClosing(int i) {
		ItemStack stack = getStackInSlot(i);
		if(stack == null) return null;

		if(i == 0) disk = null;
		else plate = null;

		playSound("hbm:block.driveEject");
		markChanged();
		return stack;
	}

	@Override
	public void setInventorySlotContents(int i, ItemStack stack) {
		if(i == 0) {
			boolean wasFilled = disk != null;
			disk = stack;
			if(disk != null && disk.stackSize > getInventoryStackLimit()) disk.stackSize = getInventoryStackLimit();
			if(disk == null) playSound("hbm:block.driveEject");
			else if(!wasFilled) playSound("hbm:block.driveInsert");
		} else if(i == 1) {
			boolean wasFilled = plate != null;
			plate = stack;
			if(plate != null && plate.stackSize > getInventoryStackLimit()) plate.stackSize = getInventoryStackLimit();
			if(plate == null) playSound("hbm:block.driveEject");
			else if(!wasFilled) playSound("hbm:block.driveInsert");
		} else {
			return;
		}

		markChanged();
	}

	@Override
	public ItemStack decrStackSize(int i, int amount) {
		ItemStack stack = getStackInSlot(i);
		if(stack == null) return null;

		if(stack.stackSize <= amount) {
			if(i == 0) disk = null;
			else plate = null;
			playSound("hbm:block.driveEject");
			markChanged();
			return stack;
		}

		ItemStack taken = stack.splitStack(amount);
		if(stack.stackSize <= 0) {
			if(i == 0) disk = null;
			else plate = null;
		}

		markChanged();
		return taken;
	}

	@Override
	public int getInventoryStackLimit() {
		return 1;
	}

	@Override
	public boolean isUseableByPlayer(EntityPlayer player) {
		return hasPermission(player);
	}

	@Override
	public boolean isItemValidForSlot(int i, ItemStack stack) {
		if(i == 0) return PlanetaryData.isDisk(stack);
		if(i == 1) return stack != null && stack.getItem() instanceof ItemRoutePlate;
		return false;
	}

	@Override
	public String getInventoryName() {
		return "container.spaceTerminal";
	}

	@Override
	public boolean hasCustomInventoryName() {
		return false;
	}

	@Override
	public void openInventory() {}

	@Override
	public void closeInventory() {}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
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

		String starKey = data.getString("star");
		if(!starKey.isEmpty()) {
			if(!StarRingsSavedData.NEW_ARTIFICIAL.equals(starKey)) {
				if(!StarRingsSavedData.isArtificial(starKey)) return;

				int frequency;
				try {
					frequency = Integer.parseInt(starKey.substring(1));
				} catch(NumberFormatException ex) {
					return;
				}

				if(!PlanetaryData.hasDiskSatId(disk, frequency)) return;
				if(StarRingsSavedData.get().get(starKey) == null) return;
			}

			RouteResult result = RoutePlanner.planArtificial(start);
			if(!result.valid) return;

			ItemRoutePlate.write(plate, start, start.getStar(), new ArrayList<CelestialBody>(), result, worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
			ItemRoutePlate.setStar(plate, starKey);

			this.markChanged();
			return;
		}

		boolean sameBody = start == target;

		boolean stationTarget = data.hasKey("stationX") && data.hasKey("stationZ");
		OrbitalStation station = null;

		if(stationTarget) {
			if(disk == null) return;

			List<Integer> satIds = PlanetaryData.getDiskSatIds(disk);
			if(satIds.isEmpty()) return;

			OrbitalStationSavedData stationData = OrbitalStationSavedData.get();
			if(stationData == null) return;

			station = stationData.getStationAt(data.getInteger("stationX"), data.getInteger("stationZ"));
			if(station == null || !satIds.contains(station.freq) || !station.orbits(target)) return;
		}

		if(!sameBody && !RoutePlanner.isStarTarget(start, target)) {
			if(disk == null) return;
			List<String> diskBodies = PlanetaryData.getDiskBodies(disk);
			if(!stationTarget && !diskBodies.contains(targetId)) return;
			for(int i = 0; i < flybys.size(); i++) {
				if(!diskBodies.contains(flybys.get(i).id)) return;
			}
		}

		RouteResult result = RoutePlanner.plan(start, target, flybys);
		if(!result.valid) return;

		ItemRoutePlate.write(plate, start, target, flybys, result, worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
		if(stationTarget) ItemRoutePlate.setStation(plate, station.dX, station.dZ);

		this.markChanged();
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) < REACH * REACH;
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerSpaceTerminal(player.inventory, this);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIScreenSpaceTerminal(player.inventory, this);
	}

	@Override
	public Packet getDescriptionPacket() {
		NBTTagCompound nbt = new NBTTagCompound();
		this.writeToNBT(nbt);
		nbt.setTag("flights", flights);
		nbt.setTag("targets", targets);
		return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 0, nbt);
	}

	@Override
	public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity pkt) {
		NBTTagCompound nbt = pkt.func_148857_g();
		this.readFromNBT(nbt);
		this.flights = nbt.getTagList("flights", 10);
		this.targets = nbt.getTagList("targets", 10);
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
