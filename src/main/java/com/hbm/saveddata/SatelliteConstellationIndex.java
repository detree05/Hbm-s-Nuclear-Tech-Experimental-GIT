package com.hbm.saveddata;

import java.util.LinkedHashMap;
import java.util.Map;

import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.saveddata.satellites.SatelliteConstellation;
import com.hbm.saveddata.satellites.SatelliteHubble;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class SatelliteConstellationIndex extends WorldSavedData {

	private static final String DATA_NAME = "hbm_satellite_constellations";
	private static final ConstellationCounts ZERO = new ConstellationCounts(0, 0);

	private final Map<Integer, Map<Integer, Map<String, ConstellationCounts>>> dimensions = new LinkedHashMap<Integer, Map<Integer, Map<String, ConstellationCounts>>>();
	private final Map<Integer, Map<Integer, String>> hubbleBodies = new LinkedHashMap<Integer, Map<Integer, String>>();
	private final Map<Integer, ConstellationCounts> drawnCounts = new LinkedHashMap<Integer, ConstellationCounts>();
	private static volatile Map<Integer, ConstellationCounts> clientDrawn = new LinkedHashMap<Integer, ConstellationCounts>();

	public SatelliteConstellationIndex(String name) {
		super(name);
	}

	/** Server side only. */
	public static SatelliteConstellationIndex get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		return SavedDataUtil.getOrCreate(overworld, SatelliteConstellationIndex.class, DATA_NAME, () -> new SatelliteConstellationIndex(DATA_NAME));
	}

	/** Rebuilds the entry of the given (loaded, server) world. Dimensions that are not loaded are never touched and keep their last entry. */
	public void refresh(SatelliteSavedData data, World world) {
		Map<Integer, Map<String, ConstellationCounts>> entries = new LinkedHashMap<Integer, Map<String, ConstellationCounts>>();

		for(Map.Entry<Integer, SatelliteBase> entry : data.sats.entrySet()) {
			SatelliteBase satellite = entry.getValue();
			if(!(satellite instanceof SatelliteConstellation)) continue;

			// Every body of the constellation is indexed: a relay launched towards another body is stored in this
			// dimension's data, but still helps triangulation around its own body.
			SatelliteConstellation constellation = (SatelliteConstellation) satellite;

			Map<String, ConstellationCounts> bodyEntries = new LinkedHashMap<String, ConstellationCounts>();

			for(Map.Entry<String, SatelliteConstellation.BodyCounts> bodyEntry : constellation.getBodyCounts().entrySet()) {
				SatelliteConstellation.BodyCounts counts = bodyEntry.getValue();
				bodyEntries.put(bodyEntry.getKey(), new ConstellationCounts(counts.dataRelayCount, counts.kerboNetCount));
			}

			if(!bodyEntries.isEmpty()) entries.put(entry.getKey(), bodyEntries);
		}

		Map<Integer, String> hubbleEntries = new LinkedHashMap<Integer, String>();

		for(Map.Entry<Integer, SatelliteBase> entry : data.sats.entrySet()) {
			SatelliteBase satellite = entry.getValue();
			if(!(satellite instanceof SatelliteHubble)) continue;

			SatelliteHubble hubble = (SatelliteHubble) satellite;
			String body = hubble.body;
			if(!body.isEmpty()) hubbleEntries.put(entry.getKey(), body);
		}

		int dimension = world.provider.dimensionId;

		int drawnDataRelay = 0;
		int drawnKerboNet = 0;

		for(int slot = 0; slot < SatelliteSavedData.SLOT_COUNT; slot++) {
			int type = data.slotTypes[slot];
			if(type == SatelliteSavedData.SLOT_DATA_RELAY) drawnDataRelay++;
			if(type == SatelliteSavedData.SLOT_KERBONET) drawnKerboNet++;
		}

		synchronized(this) {
			Map<Integer, Map<String, ConstellationCounts>> old = dimensions.get(dimension);
			Map<Integer, String> oldHubble = hubbleBodies.get(dimension);
			boolean hubbleChanged = !hubbleEntries.equals(oldHubble);

			ConstellationCounts oldDrawn = drawnCounts.get(dimension);
			boolean drawnChanged = oldDrawn == null || oldDrawn.dataRelayCount != drawnDataRelay || oldDrawn.kerboNetCount != drawnKerboNet;

			if(old == null && entries.isEmpty() && hubbleEntries.isEmpty() && oldHubble == null) return; // nothing to index, don't create empty entries for every dimension

			if(!entries.equals(old) || drawnChanged || hubbleChanged) {
				dimensions.put(dimension, entries);

				if(drawnDataRelay == 0 && drawnKerboNet == 0) {
					drawnCounts.remove(dimension);
				} else {
					drawnCounts.put(dimension, new ConstellationCounts(drawnDataRelay, drawnKerboNet));
				}

				if(hubbleEntries.isEmpty()) {
					hubbleBodies.remove(dimension);
				} else {
					hubbleBodies.put(dimension, hubbleEntries);
				}

				markDirty();
			}
		}
	}

	/** Returns the relay constellation counts per celestial body for the given frequency, summed over all dimensions. */
	public synchronized Map<String, ConstellationCounts> getCounts(int frequency) {
		Map<String, ConstellationCounts> counts = new LinkedHashMap<String, ConstellationCounts>();

		for(Map<Integer, Map<String, ConstellationCounts>> dimension : dimensions.values()) {
			Map<String, ConstellationCounts> bodyEntries = dimension.get(frequency);

			if(bodyEntries == null) continue;

			for(Map.Entry<String, ConstellationCounts> bodyEntry : bodyEntries.entrySet()) {
				ConstellationCounts existing = counts.get(bodyEntry.getKey());
				ConstellationCounts bodyCounts = bodyEntry.getValue();

				if(existing == null) {
					counts.put(bodyEntry.getKey(), bodyCounts);
				} else {
					counts.put(bodyEntry.getKey(), new ConstellationCounts(existing.dataRelayCount + bodyCounts.dataRelayCount, existing.kerboNetCount + bodyCounts.kerboNetCount));
				}
			}
		}

		return counts;
	}

	/** Returns the celestial body id the Hubble on this frequency orbits, or null. */
	public synchronized String findHubble(int frequency) {
		for(Map<Integer, String> entries : hubbleBodies.values()) {
			String body = entries.get(frequency);
			if(body != null) return body;
		}

		return null;
	}

	/** Returns the number of drawn slots per type for every dimension, omitting dimensions without drawn relay satellites. */
	public synchronized Map<Integer, ConstellationCounts> getDrawn() {
		return new LinkedHashMap<Integer, ConstellationCounts>(drawnCounts);
	}

	/** Client side only. Replaces the per-dimension drawn slot counts synced by {@link com.hbm.packet.PermaSyncHandler}. */
	public static void setClientDrawn(Map<Integer, ConstellationCounts> counts) {
		clientDrawn = counts;
	}

	/** Client side only. Drawn slot counts for a dimension, never null. */
	public static ConstellationCounts getClientDrawn(int dimension) {
		ConstellationCounts counts = clientDrawn.get(dimension);
		return counts != null ? counts : ZERO;
	}

	@Override
	public synchronized void readFromNBT(NBTTagCompound nbt) {
		dimensions.clear();
		hubbleBodies.clear();
		drawnCounts.clear();
		NBTTagList dimensionList = nbt.getTagList("dimensions", 10);

		for(int i = 0; i < dimensionList.tagCount(); i++) {
			NBTTagCompound dimensionTag = dimensionList.getCompoundTagAt(i);
			Map<Integer, Map<String, ConstellationCounts>> entries = new LinkedHashMap<Integer, Map<String, ConstellationCounts>>();

			NBTTagList entryList = dimensionTag.getTagList("entries", 10);
			for(int j = 0; j < entryList.tagCount(); j++) {
				NBTTagCompound entryTag = entryList.getCompoundTagAt(j);
				Map<String, ConstellationCounts> bodyEntries = new LinkedHashMap<String, ConstellationCounts>();

				NBTTagList bodyList = entryTag.getTagList("bodies", 10);
				for(int k = 0; k < bodyList.tagCount(); k++) {
					NBTTagCompound bodyTag = bodyList.getCompoundTagAt(k);
					bodyEntries.put(bodyTag.getString("body"), new ConstellationCounts(bodyTag.getInteger("dataRelayCount"), bodyTag.getInteger("kerboNetCount")));
				}

				entries.put(entryTag.getInteger("frequency"), bodyEntries);
			}

			int dimension = dimensionTag.getInteger("dimension");
			dimensions.put(dimension, entries);

			int drawnDataRelay = dimensionTag.getInteger("drawnDataRelay");
			int drawnKerboNet = dimensionTag.getInteger("drawnKerboNet");
			if(drawnDataRelay > 0 || drawnKerboNet > 0) drawnCounts.put(dimension, new ConstellationCounts(drawnDataRelay, drawnKerboNet));
		}

		NBTTagList hubbleList = nbt.getTagList("hubbleDimensions", 10);

		for(int i = 0; i < hubbleList.tagCount(); i++) {
			NBTTagCompound dimensionTag = hubbleList.getCompoundTagAt(i);
			Map<Integer, String> entries = new LinkedHashMap<Integer, String>();

			NBTTagList entryList = dimensionTag.getTagList("entries", 10);
			for(int j = 0; j < entryList.tagCount(); j++) {
				NBTTagCompound entryTag = entryList.getCompoundTagAt(j);
				entries.put(entryTag.getInteger("frequency"), entryTag.getString("body"));
			}

			hubbleBodies.put(dimensionTag.getInteger("dimension"), entries);
		}
	}

	@Override
	public synchronized void writeToNBT(NBTTagCompound nbt) {
		NBTTagList dimensionList = new NBTTagList();

		for(Map.Entry<Integer, Map<Integer, Map<String, ConstellationCounts>>> dimension : dimensions.entrySet()) {
			NBTTagCompound dimensionTag = new NBTTagCompound();
			dimensionTag.setInteger("dimension", dimension.getKey());

			NBTTagList entryList = new NBTTagList();
			for(Map.Entry<Integer, Map<String, ConstellationCounts>> entry : dimension.getValue().entrySet()) {
				NBTTagCompound entryTag = new NBTTagCompound();
				entryTag.setInteger("frequency", entry.getKey());

				NBTTagList bodyList = new NBTTagList();
				for(Map.Entry<String, ConstellationCounts> bodyEntry : entry.getValue().entrySet()) {
					NBTTagCompound bodyTag = new NBTTagCompound();
					bodyTag.setString("body", bodyEntry.getKey());
					bodyTag.setInteger("dataRelayCount", bodyEntry.getValue().dataRelayCount);
					bodyTag.setInteger("kerboNetCount", bodyEntry.getValue().kerboNetCount);
					bodyList.appendTag(bodyTag);
				}

				entryTag.setTag("bodies", bodyList);
				entryList.appendTag(entryTag);
			}

			ConstellationCounts drawn = drawnCounts.get(dimension.getKey());
			if(drawn != null) {
				dimensionTag.setInteger("drawnDataRelay", drawn.dataRelayCount);
				dimensionTag.setInteger("drawnKerboNet", drawn.kerboNetCount);
			}

			dimensionTag.setTag("entries", entryList);
			dimensionList.appendTag(dimensionTag);
		}

		nbt.setTag("dimensions", dimensionList);

		NBTTagList hubbleList = new NBTTagList();

		for(Map.Entry<Integer, Map<Integer, String>> dimension : hubbleBodies.entrySet()) {
			NBTTagCompound dimensionTag = new NBTTagCompound();
			dimensionTag.setInteger("dimension", dimension.getKey());

			NBTTagList entryList = new NBTTagList();
			for(Map.Entry<Integer, String> entry : dimension.getValue().entrySet()) {
				NBTTagCompound entryTag = new NBTTagCompound();
				entryTag.setInteger("frequency", entry.getKey());
				entryTag.setString("body", entry.getValue());
				entryList.appendTag(entryTag);
			}

			dimensionTag.setTag("entries", entryList);
			hubbleList.appendTag(dimensionTag);
		}

		nbt.setTag("hubbleDimensions", hubbleList);
	}

	public static class ConstellationCounts {

		public final int dataRelayCount;
		public final int kerboNetCount;

		public ConstellationCounts(int dataRelayCount, int kerboNetCount) {
			this.dataRelayCount = dataRelayCount;
			this.kerboNetCount = kerboNetCount;
		}

		@Override
		public boolean equals(Object object) {
			if(this == object) return true;
			if(!(object instanceof ConstellationCounts)) return false;

			ConstellationCounts counts = (ConstellationCounts) object;
			return this.dataRelayCount == counts.dataRelayCount && this.kerboNetCount == counts.kerboNetCount;
		}

		@Override
		public int hashCode() {
			int result = this.dataRelayCount;
			result = 31 * result + this.kerboNetCount;
			return result;
		}
	}
}
