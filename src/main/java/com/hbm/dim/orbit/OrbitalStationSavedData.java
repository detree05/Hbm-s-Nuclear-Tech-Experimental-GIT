package com.hbm.dim.orbit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.SavedDataUtil;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.Constants.NBT;

public class OrbitalStationSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_orbital_stations";

	private final Random rand = new Random();
	// Stations map. Written by world threads (add/remove) and the server thread (save), read by world and command threads.
	private final HashMap<ChunkCoordIntPair, OrbitalStation> stations = new HashMap<ChunkCoordIntPair, OrbitalStation>();
	// Held for every read or write of stations so those cross-thread map operations stay atomic.
	private final Object stationsLock = new Object();
	public static volatile List<Long> clientStations = new ArrayList<Long>();

	public OrbitalStationSavedData() {
		super(DATA_NAME);
	}

	public OrbitalStationSavedData(String name) {
		super(name);
	}

	public static OrbitalStationSavedData get() {
		MinecraftServer server = MinecraftServer.getServer();
		if(server == null) return null;

		WorldServer overworld = server.worldServerForDimension(0);
		if(overworld == null) {
			MainRegistry.logger.warn("Could not access the overworld while loading orbital station data");
			return null;
		}

		return SavedDataUtil.getOrCreate(overworld, OrbitalStationSavedData.class, DATA_NAME, () -> new OrbitalStationSavedData(DATA_NAME));
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		synchronized(stationsLock) {
			stations.clear();

			NBTTagList stationList = nbt.getTagList("stations", NBT.TAG_COMPOUND);
			for(int i = 0; i < stationList.tagCount(); i++) {
				NBTTagCompound stationTag = stationList.getCompoundTagAt(i);
				int x = stationTag.getInteger("x");
				int z = stationTag.getInteger("z");
				CelestialBody orbiting = readBody(stationTag, "orbiting");
				CelestialBody target = readBody(stationTag, "target");
				StationState state = StationState.values()[stationTag.getInteger("state")];
				int stateTimer = stationTag.getInteger("stateTimer");
				int maxStateTimer = stationTag.getInteger("maxStateTimer");
				boolean hasStation = stationTag.getBoolean("hasStation");
				String name = stationTag.getString("name");
				float gravityMultiplier = stationTag.hasKey("gravity") ? stationTag.getFloat("gravity") : 1;
				int freq = stationTag.getInteger("freq");
				boolean dockOccupied = stationTag.getBoolean("dockOccupied");
				boolean moduleDocked = stationTag.getBoolean("moduleDocked");

				ChunkCoordIntPair pos = new ChunkCoordIntPair(x, z);
				OrbitalStation station = new OrbitalStation(orbiting, x, z);
				station.target = target;
				station.state = state;
				station.stateTimer = stateTimer;
				station.maxStateTimer = maxStateTimer;
				station.hasStation = hasStation;
				station.name = name;
				station.gravityMultiplier = gravityMultiplier;
				station.freq = freq;
				station.dockOccupied = dockOccupied;
				station.moduleDocked = moduleDocked;

				stations.put(pos, station);
			}
		}
	}

	private static CelestialBody readBody(NBTTagCompound tag, String key) {
		String id = tag.getString(key);
		CelestialBody body = CelestialRegistry.byId(id);
		if(body == null) {
			MainRegistry.logger.warn("Unknown celestial body '" + id + "' in orbital station save data, falling back to kerbin");
			body = CelestialRegistry.kerbin();
		}
		return body;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList stationList = new NBTTagList();
		for(OrbitalStation station : getStations()) {
			NBTTagCompound stationTag = new NBTTagCompound();
			stationTag.setInteger("x", station.dX);
			stationTag.setInteger("z", station.dZ);
			stationTag.setString("orbiting", station.orbiting.id);
			stationTag.setString("target", station.target.id);
			stationTag.setInteger("state", station.state.ordinal());
			stationTag.setInteger("stateTimer", station.stateTimer);
			stationTag.setInteger("maxStateTimer", station.maxStateTimer);
			stationTag.setBoolean("hasStation", station.hasStation);
			stationTag.setString("name", station.name);
			stationTag.setFloat("gravity", station.gravityMultiplier);
			stationTag.setInteger("freq", station.freq);
			stationTag.setBoolean("dockOccupied", station.dockOccupied);
			stationTag.setBoolean("moduleDocked", station.moduleDocked);

			stationList.appendTag(stationTag);
		}
		nbt.setTag("stations", stationList);
	}

	/** Stable client phase key for a station, derived from its dX/dZ identity key. */
	public static int stationPhaseKey(long key) {
		return (int) (key ^ (key >>> 32));
	}

	/** Returns a copy of the current stations so callers can iterate safely. */
	public List<OrbitalStation> getStations() {
		synchronized(stationsLock) {
			return new ArrayList<OrbitalStation>(stations.values());
		}
	}

	public OrbitalStation getStationFromPosition(int x, int z) {
		// yeah they aren't exactly chunks but this is a nice little hashable that already exists
		ChunkCoordIntPair pos = new ChunkCoordIntPair(MathHelper.floor_float((float)x / OrbitalStation.STATION_SIZE), MathHelper.floor_float((float)z / OrbitalStation.STATION_SIZE));
		synchronized(stationsLock) {
			return stations.get(pos);
		}
	}

	/** Looks a station up by its grid coordinates ({@link OrbitalStation#dX}, {@link OrbitalStation#dZ}). */
	public OrbitalStation getStationAt(int dX, int dZ) {
		synchronized(stationsLock) {
			return stations.get(new ChunkCoordIntPair(dX, dZ));
		}
	}

	private ChunkCoordIntPair findFreeSpace() {
		int size = SpaceConfig.maxStationDistance / OrbitalStation.STATION_SIZE;

		// First half of the loop will attempt to find a completely empty station spot
		// Second half will accept reserved but unlaunched station spots
		ChunkCoordIntPair pos = null;
		for(int i = 0; i < 512; i++) {
			pos = new ChunkCoordIntPair(rand.nextInt(size * 2) - size, rand.nextInt(size * 2) - size);
			if(!stations.containsKey(pos)) return pos;
			if(i > 256 && !stations.get(pos).hasStation) return pos;
		}

		return pos;
	}

	// Finds an unoccupied space and adds a new station
	public OrbitalStation addStation(CelestialBody orbiting) {
		synchronized(stationsLock) {
			ChunkCoordIntPair pos = findFreeSpace();
			return addStation(pos.chunkXPos, pos.chunkZPos, orbiting);
		}
	}

	// Adds a station at a given set of coordinates (used for debug stations)
	// Won't overwrite existing stations
	public OrbitalStation addStation(int x, int z, CelestialBody orbiting) {
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x, z);

		synchronized(stationsLock) {
			OrbitalStation station = stations.get(pos);

			if(station == null) {
				station = new OrbitalStation(orbiting, x, z);
				stations.put(pos, station);
			}

			markDirty();

			return station;
		}
	}

	public void removeStation(OrbitalStation station) {
		removeStation(station.dX, station.dZ);
	}

	public void removeStation(int x, int z) {
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x, z);

		synchronized(stationsLock) {
			// Don't remove stations with launched cores, only temporary stations!
			OrbitalStation station = stations.get(pos);
			if(station == null || station.hasStation) return;

			stations.remove(pos);
			markDirty();
		}
	}

}
