package com.hbm.saveddata;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

/**
 * Server-side list of satellites that are currently travelling along a route.
 * Flights live in the overworld's map storage because a flight can cross dimensions.
 */
public class RouteTransitSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_route_transits";

	private final List<Flight> flights = new ArrayList<Flight>();

	public RouteTransitSavedData(String name) {
		super(name);
	}

	/** Server side only. */
	public static RouteTransitSavedData get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		RouteTransitSavedData data = (RouteTransitSavedData) overworld.mapStorage.loadData(RouteTransitSavedData.class, DATA_NAME);
		if(data == null) {
			data = new RouteTransitSavedData(DATA_NAME);
			overworld.mapStorage.setData(DATA_NAME, data);
		}

		return data;
	}

	public List<Flight> flights() {
		return flights;
	}

	public void addFlight(ItemStack satellite, int launchDimension, String targetBody, long arrivalTick, double x, double y, double z) {
		Flight flight = new Flight();
		flight.satellite = satellite.copy();
		flight.launchDimension = launchDimension;
		flight.targetBody = targetBody;
		flight.arrivalTick = arrivalTick;
		flight.x = x;
		flight.y = y;
		flight.z = z;

		flights.add(flight);
		markDirty();
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		flights.clear();
		NBTTagList list = nbt.getTagList("flights", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			ItemStack satellite = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("satellite"));
			if(satellite == null) continue;

			Flight flight = new Flight();
			flight.satellite = satellite;
			flight.launchDimension = tag.getInteger("launchDimension");
			flight.targetBody = tag.getString("targetBody");
			flight.arrivalTick = tag.getLong("arrivalTick");
			flight.x = tag.getDouble("x");
			flight.y = tag.getDouble("y");
			flight.z = tag.getDouble("z");

			flights.add(flight);
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Flight flight : flights) {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setTag("satellite", flight.satellite.writeToNBT(new NBTTagCompound()));
			tag.setInteger("launchDimension", flight.launchDimension);
			tag.setString("targetBody", flight.targetBody);
			tag.setLong("arrivalTick", flight.arrivalTick);
			tag.setDouble("x", flight.x);
			tag.setDouble("y", flight.y);
			tag.setDouble("z", flight.z);

			list.appendTag(tag);
		}

		nbt.setTag("flights", list);
	}

	public static class Flight {

		public ItemStack satellite;
		public int launchDimension;
		public String targetBody;
		public long arrivalTick;
		public double x;
		public double y;
		public double z;
	}
}
