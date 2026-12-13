package com.hbm.saveddata;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class StarRingsSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_star_rings";

	public static final String KERBOL = "kerbol";
	public static final String NEW_ARTIFICIAL = "new";
	public static final int SECTIONS = 36;
	public static final int SECTIONS_PER_PAYLOAD = 2;
	public static final int FUEL_PER_PAYLOAD = 128_000;
	private static final int TANK_CAPACITY = 256_000;
	private static final int BURN_PER_TICK = 10;
	// a full park of four MHD turbines gives about 1e9 HE/t on D+T (1.7e8 x 1.5 x 1.7 x 1.75 x 1.35)
	private static final long BASE_POWER = 170_000_000L;

	private final Map<String, Star> stars = new LinkedHashMap<String, Star>();
	private final Map<String, Map<String, Long>> receivers = new HashMap<String, Map<String, Long>>();
	private boolean syncDirty;

	public StarRingsSavedData(String name) {
		super(name);
	}

	/** Server side only. */
	public static StarRingsSavedData get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		return SavedDataUtil.getOrCreate(overworld, StarRingsSavedData.class, DATA_NAME, () -> new StarRingsSavedData(DATA_NAME));
	}

	private static long now() {
		return MinecraftServer.getServer().worldServerForDimension(0).getTotalWorldTime();
	}

	public static String artificialKey(int freq) {
		return "a" + freq;
	}

	public static boolean isArtificial(String key) {
		return key != null && key.startsWith("a");
	}

	public static float getFuelEfficiency(FluidType type) {
		if(type == Fluids.HYDROGEN)
			return 1.0F;
		if(type == Fluids.OXYGEN)
			return 1.2F;
		if(type == Fluids.PEROXIDE)
			return 1.4F;
		if(type == Fluids.DEUTERIUM)
			return 1.5F;
		if(type == Fluids.XENON)
			return 1.5F;
		if(type == Fluids.TRITIUM)
			return 1.7F;
		if(type == Fluids.SAS3)
			return 2.0F;
		if(type == Fluids.AMAT)
			return 2.2F;
		if(type == Fluids.BALEFIRE)
			return 2.5F;
		if(type == Fluids.ASCHRAB)
			return 2.7F;
		return 0;
	}

	private static float[] fuelColor(FluidType type) {
		if(type == Fluids.HYDROGEN) return new float[] { 0.80F, 0.88F, 1.00F };
		if(type == Fluids.OXYGEN) return new float[] { 0.70F, 0.95F, 1.00F };
		if(type == Fluids.PEROXIDE) return new float[] { 1.00F, 0.95F, 0.70F };
		if(type == Fluids.DEUTERIUM) return new float[] { 0.55F, 0.70F, 1.00F };
		if(type == Fluids.XENON) return new float[] { 0.70F, 0.60F, 1.00F };
		if(type == Fluids.TRITIUM) return new float[] { 0.60F, 1.00F, 0.75F };
		if(type == Fluids.SAS3) return new float[] { 0.40F, 1.00F, 1.00F };
		if(type == Fluids.AMAT) return new float[] { 0.75F, 0.35F, 1.00F };
		if(type == Fluids.BALEFIRE) return new float[] { 0.35F, 1.00F, 0.30F };
		if(type == Fluids.ASCHRAB) return new float[] { 1.00F, 0.30F, 0.40F };
		return new float[] { 1.00F, 1.00F, 1.00F };
	}

	public static float[] getFuelTint(FluidType a, FluidType b) {
		float[] ca = fuelColor(a);
		float[] cb = fuelColor(b);
		float[] mixed = new float[] { (ca[0] + cb[0]) * 0.5F, (ca[1] + cb[1]) * 0.5F, (ca[2] + cb[2]) * 0.5F };
		float max = Math.max(mixed[0], Math.max(mixed[1], mixed[2]));
		return new float[] { mixed[0] / max, mixed[1] / max, mixed[2] / max };
	}

	private void burn(Star star, long now) {
		long elapsed = now - star.last;
		star.last = now;

		if(!star.isBurning() || elapsed <= 0) return;

		int amount = (int) Math.min(elapsed * BURN_PER_TICK, Math.min(star.fill[0], star.fill[1]));

		for(int i = 0; i < 2; i++) {
			star.fill[i] -= amount;
			if(star.fill[i] <= 0) {
				star.fill[i] = 0;
				star.fuel[i] = Fluids.NONE;
				syncDirty = true;
			}
		}

		markDirty();
	}

	private static int fuelTank(Star star, FluidType type, int amount) {
		if(!star.isComplete() || getFuelEfficiency(type) <= 0) return -1;
		for(int i = 0; i < 2; i++) {
			if(star.fuel[i] == type && star.fill[i] + amount <= TANK_CAPACITY) return i;
		}
		for(int i = 0; i < 2; i++) {
			if(star.fuel[i] == Fluids.NONE) return i;
		}
		return -1;
	}

	private static boolean putFuel(Star star, FluidType type, int amount) {
		int tank = fuelTank(star, type, amount);
		if(tank < 0) return false;

		star.fuel[tank] = type;
		star.fill[tank] += amount;
		return true;
	}

	public synchronized Star get(String key) {
		Star star = stars.get(key);
		if(star == null) return null;

		burn(star, now());
		return star.copy();
	}

	/** Key of the star this frequency owns, or null when it owns none. */
	public synchronized String getOwnedKey(int freq) {
		for(Map.Entry<String, Star> entry : stars.entrySet()) {
			if(entry.getValue().frequency == freq) return entry.getKey();
		}
		return null;
	}

	public synchronized boolean canLight(int freq) {
		return getOwnedKey(freq) == null;
	}

	public synchronized boolean light(int freq) {
		if(!canLight(freq)) return false;

		Star star = new Star();
		star.frequency = freq;
		star.last = now();
		stars.put(artificialKey(freq), star);
		syncDirty = true;
		markDirty();
		return true;
	}

	public synchronized boolean canUse(String key, int freq) {
		Star star = stars.get(key);
		if(star == null) {
			if(isArtificial(key)) return false;
			return getOwnedKey(freq) == null;
		}
		return star.frequency == freq;
	}

	public synchronized void addSections(String key, int freq, int count) {
		Star star = stars.get(key);

		if(star == null) {
			if(!canUse(key, freq)) return;

			star = new Star();
			star.frequency = freq;
			star.last = now();
			stars.put(key, star);
			syncDirty = true;
			markDirty();
		} else {
			if(star.frequency != freq) return;
			burn(star, now());
		}

		int before = star.sections;
		star.sections = Math.min(SECTIONS, star.sections + count);
		if(star.sections != before) {
			syncDirty = true;
			markDirty();
		}
	}

	/** Pending payloads are simulated on a copy in arrival order, without crediting burn during transit. */
	public synchronized boolean canAcceptFuel(String key, int freq, FluidType type, List<FluidType> pending) {
		Star star = stars.get(key);
		if(star == null || star.frequency != freq) return false;

		burn(star, now());

		Star copy = star.copy();
		for(FluidType queued : pending) {
			if(!putFuel(copy, queued, FUEL_PER_PAYLOAD)) return false;
		}

		return putFuel(copy, type, FUEL_PER_PAYLOAD);
	}

	public synchronized void addFuel(String key, int freq, FluidType type, int amount) {
		Star star = stars.get(key);
		if(star == null || star.frequency != freq) return;

		burn(star, now());
		if(!putFuel(star, type, amount)) return;

		star.lit = true;
		syncDirty = true;
		markDirty();
	}

	/** The star's power is split equally between receivers that took power in the last 20 ticks. */
	public synchronized long takeReceiverShare(String key, String receiver) {
		Map<String, Long> takes = receivers.get(key);
		if(takes == null) {
			takes = new HashMap<String, Long>();
			receivers.put(key, takes);
		}

		long now = now();
		takes.put(receiver, now);

		Iterator<Map.Entry<String, Long>> it = takes.entrySet().iterator();
		while(it.hasNext()) {
			if(now - it.next().getValue() > 20) it.remove();
		}

		return getPower(key) / takes.size();
	}

	public synchronized long getPower(String key) {
		Star star = stars.get(key);
		if(star == null) return 0;

		burn(star, now());
		if(!star.isBurning()) return 0;

		return (long) (BASE_POWER * getFuelEfficiency(star.fuel[0]) * getFuelEfficiency(star.fuel[1]));
	}

	public synchronized boolean hasCompleteStar() {
		for(Star star : stars.values()) {
			if(star.isComplete()) return true;
		}

		return false;
	}

	public synchronized void update() {
		long now = now();

		for(Star star : stars.values()) {
			burn(star, now);
		}
	}

	public synchronized boolean takeSyncDirty() {
		boolean dirty = syncDirty;
		syncDirty = false;
		return dirty;
	}

	public synchronized Map<String, Star> snapshot() {
		Map<String, Star> copy = new LinkedHashMap<String, Star>();
		long now = now();

		for(Map.Entry<String, Star> entry : stars.entrySet()) {
			burn(entry.getValue(), now);
			copy.put(entry.getKey(), entry.getValue().copy());
		}

		return copy;
	}

	public synchronized void debugSetSections(String key, int freq, int n) {
		if(n <= 0) {
			if(stars.remove(key) != null) {
				syncDirty = true;
				markDirty();
			}
			return;
		}

		Star star = stars.get(key);
		if(star == null) {
			star = new Star();
			star.last = now();
			stars.put(key, star);
		}

		star.frequency = freq;
		star.sections = Math.min(SECTIONS, n);
		syncDirty = true;
		markDirty();
	}

	public synchronized void debugSetFuel(String key, int tank, FluidType type, int mB) {
		Star star = stars.get(key);

		int amount = Math.max(0, Math.min(TANK_CAPACITY, mB));

		if(amount == 0 || type == Fluids.NONE) {
			star.fuel[tank] = Fluids.NONE;
			star.fill[tank] = 0;
		} else {
			star.fuel[tank] = type;
			star.fill[tank] = amount;
			star.lit = true;
		}

		star.last = now();
		syncDirty = true;
		markDirty();
	}

	@Override
	public synchronized void readFromNBT(NBTTagCompound nbt) {
		stars.clear();
		NBTTagList list = nbt.getTagList("stars", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			Star star = new Star();
			star.frequency = tag.getInteger("frequency");
			star.sections = tag.getInteger("sections");
			star.fuel[0] = Fluids.fromID(tag.getInteger("fuel0"));
			star.fuel[1] = Fluids.fromID(tag.getInteger("fuel1"));
			star.fill[0] = tag.getInteger("fill0");
			star.fill[1] = tag.getInteger("fill1");
			star.last = tag.getLong("last");
			star.lit = tag.getBoolean("lit");
			stars.put(tag.getString("key"), star);
		}
	}

	@Override
	public synchronized void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Map.Entry<String, Star> entry : stars.entrySet()) {
			Star star = entry.getValue();
			NBTTagCompound tag = new NBTTagCompound();
			tag.setString("key", entry.getKey());
			tag.setInteger("frequency", star.frequency);
			tag.setInteger("sections", star.sections);
			tag.setInteger("fuel0", star.fuel[0].getID());
			tag.setInteger("fuel1", star.fuel[1].getID());
			tag.setInteger("fill0", star.fill[0]);
			tag.setInteger("fill1", star.fill[1]);
			tag.setLong("last", star.last);
			tag.setBoolean("lit", star.lit);
			list.appendTag(tag);
		}

		nbt.setTag("stars", list);
	}

	public static class Star {
		public int frequency;
		public int sections;
		public FluidType[] fuel = { Fluids.NONE, Fluids.NONE };
		public int[] fill = new int[2];
		public long last;
		public boolean lit;

		public Star copy() {
			Star copy = new Star();
			copy.frequency = frequency;
			copy.sections = sections;
			copy.fuel = new FluidType[] { fuel[0], fuel[1] };
			copy.fill = new int[] { fill[0], fill[1] };
			copy.last = last;
			copy.lit = lit;
			return copy;
		}

		public boolean isComplete() {
			return sections >= SECTIONS;
		}

		public boolean isBurning() {
			return isComplete() && fuel[0] != Fluids.NONE && fuel[1] != Fluids.NONE && fill[0] > 0 && fill[1] > 0;
		}
	}
}
