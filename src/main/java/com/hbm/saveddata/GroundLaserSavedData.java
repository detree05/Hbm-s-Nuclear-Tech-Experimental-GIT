package com.hbm.saveddata;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class GroundLaserSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_ground_lasers";

	private final Map<String, Station> stations = new LinkedHashMap<String, Station>();
	private static volatile Map<CelestialBody, List<int[]>> clientDots = new HashMap<CelestialBody, List<int[]>>();

	public GroundLaserSavedData(String name) {
		super(name);
	}

	/** Server side only. */
	public static GroundLaserSavedData get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		return SavedDataUtil.getOrCreate(overworld, GroundLaserSavedData.class, DATA_NAME, () -> new GroundLaserSavedData(DATA_NAME));
	}

	private static long now() {
		return MinecraftServer.getServer().worldServerForDimension(0).getTotalWorldTime();
	}

	private static String key(int frequency, String body) {
		return frequency + ":" + body;
	}

	public void beat(int frequency, String body) {
		String key = key(frequency, body);
		long now = now();

		synchronized(this) {
			Station station = stations.get(key);

			if(station == null) {
				station = new Station();
				station.frequency = frequency;
				station.body = body;
				stations.put(key, station);
			}

			station.last = now;
			markDirty();
		}
	}

	public boolean isRunning(int frequency, String body) {
		Station station;

		synchronized(this) {
			station = stations.get(key(frequency, body));
		}

		return running(station);
	}

	private static boolean running(Station station) {
		return station != null && now() - station.last <= 20;
	}

	public static List<int[]> getClientDots(CelestialBody body) {
		if(body == null) {
			return Collections.emptyList();
		}

		List<int[]> dots = clientDots.get(body);
		return dots != null ? dots : Collections.<int[]>emptyList();
	}

	public static void writeSync(ByteBuf buf) {
		GroundLaserSavedData data = get();
		Map<CelestialBody, List<int[]>> dots = new LinkedHashMap<CelestialBody, List<int[]>>();

		for(Station station : data.stations()) {
			if(!running(station)) {
				continue;
			}

			CelestialBody body = CelestialRegistry.byId(station.body);
			if(body == null) {
				continue;
			}

			List<int[]> bodyDots = dots.get(body);
			if(bodyDots == null) {
				bodyDots = new ArrayList<int[]>();
				dots.put(body, bodyDots);
			}
			if(bodyDots.size() < 8) {
				bodyDots.add(texelFor(station.frequency, station.body));
			}
		}

		buf.writeShort(dots.size());
		for(Map.Entry<CelestialBody, List<int[]>> entry : dots.entrySet()) {
			buf.writeInt(CelestialRegistry.netIdOf(entry.getKey()));
			buf.writeByte(entry.getValue().size());
			for(int[] texel : entry.getValue()) {
				buf.writeByte(texel[0]);
				buf.writeByte(texel[1]);
			}
		}
	}

	public static void readSync(ByteBuf buf) {
		Map<CelestialBody, List<int[]>> dots = new HashMap<CelestialBody, List<int[]>>();

		int count = buf.readShort();
		for(int i = 0; i < count; i++) {
			int netId = buf.readInt();
			int texelCount = buf.readUnsignedByte();
			List<int[]> bodyDots = new ArrayList<int[]>(texelCount);
			for(int j = 0; j < texelCount; j++) {
				bodyDots.add(new int[] { buf.readUnsignedByte(), buf.readUnsignedByte() });
			}

			CelestialBody body = CelestialRegistry.byNetId(netId);
			if(body != null) {
				dots.put(body, bodyDots);
			}
		}

		clientDots = dots;
	}

	private static int[] texelFor(int frequency, String body) {
		int hash = frequency * 0x9E3779B1 + body.hashCode();
		hash ^= hash >>> 16;
		int tx = hash & 15;
		int ty = (hash >>> 4) & 15;

		for(int i = 0; i < 256 && !insideDisk(tx, ty); i++) {
			tx = (tx + 1) & 15;
			if(tx == 0) {
				ty = (ty + 1) & 15;
			}
		}

		return new int[] { tx, ty };
	}

	private static boolean insideDisk(int tx, int ty) {
		double dx = tx + 0.5D - 7.5D;
		double dy = ty + 0.5D - 7.5D;
		return dx * dx + dy * dy <= 5.5D * 5.5D;
	}

	public synchronized Collection<Station> stations() {
		return new ArrayList<Station>(stations.values());
	}

	@Override
	public synchronized void readFromNBT(NBTTagCompound nbt) {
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
	public synchronized void writeToNBT(NBTTagCompound nbt) {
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
