package com.hbm.saveddata;

import com.hbm.dim.CelestialRegistry;
import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.saveddata.satellites.SatelliteConstellation;
import com.hbm.saveddata.satellites.SatelliteOrbit;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;

public class SatelliteSavedData extends WorldSavedData {

	public static final int PATHS = 3;
	public static final float PHASE_STEP = 3F;
	public static final int SLOT_COUNT = PATHS * (int) (360F / PHASE_STEP);
	public static final int SLOT_EMPTY = -1;
	public static final int SLOT_DATA_RELAY = 0;
	public static final int SLOT_KERBONET = 1;
	public static final int COLOR_DATA_RELAY = 0xFF2020;
	public static final int COLOR_KERBONET = 0x33FF33;
	public static final float[] SLOT_INCLINATIONS = { 0F, 45F, -45F };

	public final int[] slotFrequencies = createEmptySlots();
	public final int[] slotTypes = createEmptySlots();
	public static volatile int[] clientSlotTypes = createEmptySlots();

	public final ConcurrentHashMap<Integer, SatelliteBase> sats = new ConcurrentHashMap<>();
	public static volatile Map<Integer, SatelliteOrbit> clientOrbits = new LinkedHashMap<>();

	/**
	 * Constructor used for deserialization
	 * @param name - Map data name
	 */
	public SatelliteSavedData(String name) {
		super(name);
	}

	/**
	 * Default constructor for satellites map data.
	 */
	public SatelliteSavedData() {
		super("satellites");
		this.markDirty();
	}

	public boolean isFreqTaken(int freq) { return getSatFromFreq(freq) != null; }
	public SatelliteBase getSatFromFreq(int freq) { return sats.get(freq); }

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		int satCount = nbt.getInteger("satCount");
		
		for(int i = 0; i < satCount; i++) {
			SatelliteBase sat = XSatelliteRegistry.createFromId(nbt.getInteger("sat_id_" + i));
			sat.readFromNBT((NBTTagCompound) nbt.getTag("sat_data_" + i));
			
			int freq = nbt.getInteger("sat_freq_" + i);
			sats.put(freq, sat);
		}

		System.arraycopy(nbt.getIntArray("slotFrequencies"), 0, slotFrequencies, 0, SLOT_COUNT);
		System.arraycopy(nbt.getIntArray("slotTypes"), 0, slotTypes, 0, SLOT_COUNT);
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		int i = 0;

		for(Entry<Integer, SatelliteBase> struct : sats.entrySet()) {
			NBTTagCompound data = new NBTTagCompound();
			struct.getValue().writeToNBT(data);

			nbt.setInteger("sat_id_" + i, struct.getValue().getID());
			nbt.setTag("sat_data_" + i, data);
			nbt.setInteger("sat_freq_" + i, struct.getKey());
			i++;
		}

		nbt.setInteger("satCount", i);
		nbt.setIntArray("slotFrequencies", slotFrequencies);
		nbt.setIntArray("slotTypes", slotTypes);
	}

	/** Frees invalid or surplus slots, then gives every missing unit of a constellation the lowest free slot. Returns true if anything changed. */
	public boolean reconcileSlots(World world) {
		String dimensionBodyId = CelestialRegistry.getBodyId(world);
		int[] oldFrequencies = slotFrequencies.clone();
		int[] oldTypes = slotTypes.clone();
		Map<Long, Integer> kept = new HashMap<Long, Integer>();

		for(int slot = 0; slot < SLOT_COUNT; slot++) {
			int frequency = slotFrequencies[slot];
			int type = slotTypes[slot];

			if(frequency < 0 || (type != SLOT_DATA_RELAY && type != SLOT_KERBONET)) {
				clearSlot(slot);
				continue;
			}

			SatelliteBase satellite = sats.get(frequency);
			if(!(satellite instanceof SatelliteConstellation)) {
				clearSlot(slot);
				continue;
			}

			SatelliteConstellation constellation = (SatelliteConstellation) satellite;
			int available = type == SLOT_DATA_RELAY ? constellation.getDataRelayCount(dimensionBodyId) : constellation.getKerboNetCount(dimensionBodyId);

			Long key = Long.valueOf(((long) frequency << 1) | type);
			Integer used = kept.get(key);
			int count = used != null ? used.intValue() : 0;

			if(count >= available) {
				clearSlot(slot);
				continue;
			}

			kept.put(key, count + 1);
		}

		for(Entry<Integer, SatelliteBase> entry : sats.entrySet()) {
			SatelliteBase satellite = entry.getValue();
			if(!(satellite instanceof SatelliteConstellation)) continue;

			SatelliteConstellation constellation = (SatelliteConstellation) satellite;
			if(!constellation.servesBody(dimensionBodyId)) continue;

			int frequency = entry.getKey();

			fillMissingUnits(frequency, SLOT_DATA_RELAY, constellation.getDataRelayCount(dimensionBodyId));
			fillMissingUnits(frequency, SLOT_KERBONET, constellation.getKerboNetCount(dimensionBodyId));
		}

		return !Arrays.equals(oldFrequencies, slotFrequencies) || !Arrays.equals(oldTypes, slotTypes);
	}

	private void fillMissingUnits(int frequency, int type, int target) {
		int existing = 0;

		for(int slot = 0; slot < SLOT_COUNT; slot++) {
			if(slotFrequencies[slot] == frequency && slotTypes[slot] == type) existing++;
		}

		for(int i = existing; i < target; i++) {
			if(!assignSlot(frequency, type)) break;
		}
	}

	/** Gives the unit the lowest free slot. Returns false if there is no room or the constellation serves another body. */
	public boolean assignSlot(World world, int frequency, int type) {
		SatelliteBase satellite = sats.get(frequency);
		if(satellite instanceof SatelliteConstellation && !satellite.servesBody(CelestialRegistry.getBodyId(world))) return false;

		return assignSlot(frequency, type);
	}

	private boolean assignSlot(int frequency, int type) {
		int free = findFreeSlot();
		if(free < 0) return false;

		slotFrequencies[free] = frequency;
		slotTypes[free] = type;
		return true;
	}

	private int findFreeSlot() {
		for(int slot = 0; slot < SLOT_COUNT; slot++) {
			if(slotFrequencies[slot] < 0) return slot;
		}

		return -1;
	}

	private void clearSlot(int slot) {
		slotFrequencies[slot] = SLOT_EMPTY;
		slotTypes[slot] = SLOT_EMPTY;
	}

	/** Client-side only. Builds the synthetic orbit shared by every unit in the given slot. */
	public static SatelliteOrbit createSlotOrbit(int slot) {
		int path = slot % PATHS;
		int position = slot / PATHS;

		SatelliteOrbit orbit = new SatelliteOrbit();
		orbit.inclination = SLOT_INCLINATIONS[path];
		orbit.orbitSpeed = SatelliteOrbit.DEFAULT_ORBIT_SPEED;
		orbit.phaseOffset = -position * PHASE_STEP - path * (PHASE_STEP / PATHS);
		return orbit;
	}

	private static int[] createEmptySlots() {
		int[] slots = new int[SLOT_COUNT];
		Arrays.fill(slots, SLOT_EMPTY);
		return slots;
	}
	
	public static SatelliteSavedData getData(World worldObj) {
		SatelliteSavedData data = (SatelliteSavedData) worldObj.perWorldStorage.loadData(SatelliteSavedData.class, "satellites");
		if(data == null) {
			worldObj.perWorldStorage.setData("satellites", new SatelliteSavedData());

			data = (SatelliteSavedData) worldObj.perWorldStorage.loadData(SatelliteSavedData.class, "satellites");
		}
		return data;
	}
}
