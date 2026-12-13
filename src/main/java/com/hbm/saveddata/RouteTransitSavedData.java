package com.hbm.saveddata;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.hbm.items.machine.ItemRoutePlate;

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

		return SavedDataUtil.getOrCreate(overworld, RouteTransitSavedData.class, DATA_NAME, () -> new RouteTransitSavedData(DATA_NAME));
	}

	public synchronized List<Flight> flights() {
		return new ArrayList<Flight>(flights);
	}

	/** Satellites on flights to the given star key, ordered by arrival. */
	public synchronized List<ItemStack> starPayloads(String starKey) {
		List<Flight> matching = new ArrayList<Flight>();
		for(Flight flight : flights) {
			if(!starKey.equals(ItemRoutePlate.getStarKey(flight.plate))) continue;
			matching.add(flight);
		}

		Collections.sort(matching, new Comparator<Flight>() {
			@Override
			public int compare(Flight a, Flight b) {
				return Long.compare(a.arrivalTick, b.arrivalTick);
			}
		});

		List<ItemStack> payloads = new ArrayList<ItemStack>();
		for(Flight flight : matching) {
			for(ItemStack satellite : flight.satellites) {
				payloads.add(satellite);
			}
		}

		return payloads;
	}

	public synchronized void addFlight(List<ItemStack> satellites, ItemStack rocket, ItemStack plate, long launchTick, int launchDimension, String targetBody, long arrivalTick, double x, double y, double z) {
		Flight flight = new Flight();
		for(ItemStack satellite : satellites) {
			flight.satellites.add(satellite.copy());
		}
		flight.rocket = rocket.copy();
		flight.plate = plate.copy();
		flight.launchTick = launchTick;
		flight.launchDimension = launchDimension;
		flight.targetBody = targetBody;
		flight.arrivalTick = arrivalTick;
		flight.x = x;
		flight.y = y;
		flight.z = z;

		flights.add(flight);
		markDirty();
	}

	public synchronized void removeFlight(Flight flight) {
		if(flights.remove(flight)) markDirty();
	}

	@Override
	public synchronized void readFromNBT(NBTTagCompound nbt) {
		flights.clear();
		NBTTagList list = nbt.getTagList("flights", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);

			Flight flight = new Flight();

			NBTTagList satellites = tag.getTagList("satellites", 10);
			for(int j = 0; j < satellites.tagCount(); j++) {
				ItemStack satellite = ItemStack.loadItemStackFromNBT(satellites.getCompoundTagAt(j));
				if(satellite != null) flight.satellites.add(satellite);
			}

			flight.rocket = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("rocket"));
			flight.plate = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("plate"));
			flight.launchTick = tag.getLong("launchTick");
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
	public synchronized void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Flight flight : flights) {
			NBTTagCompound tag = new NBTTagCompound();

			NBTTagList satellites = new NBTTagList();
			for(ItemStack satellite : flight.satellites) {
				satellites.appendTag(satellite.writeToNBT(new NBTTagCompound()));
			}
			tag.setTag("satellites", satellites);

			tag.setTag("rocket", flight.rocket.writeToNBT(new NBTTagCompound()));
			tag.setTag("plate", flight.plate.writeToNBT(new NBTTagCompound()));
			tag.setLong("launchTick", flight.launchTick);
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

		public List<ItemStack> satellites = new ArrayList<ItemStack>();
		public ItemStack rocket;
		public ItemStack plate;
		public long launchTick;
		public int launchDimension;
		public String targetBody;
		public long arrivalTick;
		public double x;
		public double y;
		public double z;
	}
}
