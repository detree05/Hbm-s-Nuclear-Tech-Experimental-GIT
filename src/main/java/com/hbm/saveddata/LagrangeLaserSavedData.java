package com.hbm.saveddata;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class LagrangeLaserSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_lagrange_lasers";
	private static final String[] POINTS = { "neidon", "sarnus", "thehub", "theall" };
	// TEMP TESTING: 10 s instead of 288_000L (4 h). Restore before release, see docs/agents/10 "Temporary testing values".
	private static final long BUILD_TICKS = 200L;

	private final Map<String, Laser> lasers = new LinkedHashMap<String, Laser>();

	public LagrangeLaserSavedData(String name) {
		super(name);
	}

	/** Server side only. */
	public static LagrangeLaserSavedData get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		LagrangeLaserSavedData data = (LagrangeLaserSavedData) overworld.mapStorage.loadData(LagrangeLaserSavedData.class, DATA_NAME);
		if(data == null) {
			data = new LagrangeLaserSavedData(DATA_NAME);
			overworld.mapStorage.setData(DATA_NAME, data);
		}

		return data;
	}

	public static boolean isPoint(String point) {
		return Arrays.asList(POINTS).contains(point);
	}

	private static long now() {
		return MinecraftServer.getServer().worldServerForDimension(0).getTotalWorldTime();
	}

	private static String key(int frequency, String point) {
		return frequency + ":" + point;
	}

	public boolean has(int frequency, String point) {
		return lasers.containsKey(key(frequency, point));
	}

	public void startBuild(int frequency, String point) {
		String key = key(frequency, point);
		if(lasers.containsKey(key)) return;

		Laser laser = new Laser();
		laser.frequency = frequency;
		laser.point = point;
		laser.start = now();

		lasers.put(key, laser);
		markDirty();
	}

	public float getProgress(int frequency, String point) {
		Laser laser = lasers.get(key(frequency, point));
		if(laser == null) return 0F;

		float progress = (float) (now() - laser.start) / (float) BUILD_TICKS;
		return Math.max(0F, Math.min(1F, progress));
	}

	public boolean isReady(int frequency, String point) {
		Laser laser = lasers.get(key(frequency, point));
		return laser != null && now() - laser.start >= BUILD_TICKS;
	}

	public Collection<Laser> lasers() {
		return lasers.values();
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		lasers.clear();
		NBTTagList list = nbt.getTagList("lasers", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			Laser laser = new Laser();
			laser.frequency = tag.getInteger("frequency");
			laser.point = tag.getString("point");
			laser.start = tag.getLong("start");
			lasers.put(key(laser.frequency, laser.point), laser);
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Laser laser : lasers.values()) {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setInteger("frequency", laser.frequency);
			tag.setString("point", laser.point);
			tag.setLong("start", laser.start);
			list.appendTag(tag);
		}

		nbt.setTag("lasers", list);
	}

	public static class Laser {
		public int frequency;
		public String point;
		public long start;
	}
}
