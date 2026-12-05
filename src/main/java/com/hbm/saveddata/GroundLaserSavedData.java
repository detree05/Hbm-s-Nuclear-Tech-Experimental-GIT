package com.hbm.saveddata;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class GroundLaserSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_ground_lasers";

	private final Map<String, Station> stations = new LinkedHashMap<String, Station>();

	public GroundLaserSavedData(String name) {
		super(name);
	}

	/** Server side only. */
	public static GroundLaserSavedData get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		GroundLaserSavedData data = (GroundLaserSavedData) overworld.mapStorage.loadData(GroundLaserSavedData.class, DATA_NAME);
		if(data == null) {
			data = new GroundLaserSavedData(DATA_NAME);
			overworld.mapStorage.setData(DATA_NAME, data);
		}

		return data;
	}

	private static long now() {
		return MinecraftServer.getServer().worldServerForDimension(0).getTotalWorldTime();
	}

	private static String key(int frequency, String body) {
		return frequency + ":" + body;
	}

	public void beat(int frequency, String body) {
		String key = key(frequency, body);
		Station station = stations.get(key);

		if(station == null) {
			station = new Station();
			station.frequency = frequency;
			station.body = body;
			stations.put(key, station);
		}

		station.last = now();
		markDirty();
	}

	public boolean isRunning(int frequency, String body) {
		Station station = stations.get(key(frequency, body));
		return station != null && now() - station.last <= 20;
	}

	public Collection<Station> stations() {
		return stations.values();
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		stations.clear();
		NBTTagList list = nbt.getTagList("stations", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			Station station = new Station();
			station.frequency = tag.getInteger("frequency");
			station.body = tag.getString("body");
			station.last = tag.getLong("last");
			stations.put(key(station.frequency, station.body), station);
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Station station : stations.values()) {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setInteger("frequency", station.frequency);
			tag.setString("body", station.body);
			tag.setLong("last", station.last);
			list.appendTag(tag);
		}

		nbt.setTag("stations", list);
	}

	public static class Station {
		public int frequency;
		public String body;
		public long last;
	}
}
