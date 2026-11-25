package com.hbm.saveddata;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class TriangulationSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_triangulation";
	// TEMP TESTING: 10 s instead of 1_728_000L (24 h). Restore before release, see docs/agents/10 "Temporary testing values".
	public static final long TOTAL_TICKS = 200L;

	private final Map<String, Job> jobs = new LinkedHashMap<String, Job>();

	public TriangulationSavedData(String name) {
		super(name);
	}

	public static String key(int dim, int x, int y, int z) {
		return dim + ":" + x + ":" + y + ":" + z;
	}

	/** Server side only. */
	public static TriangulationSavedData get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		TriangulationSavedData data = (TriangulationSavedData) overworld.mapStorage.loadData(TriangulationSavedData.class, DATA_NAME);
		if(data == null) {
			data = new TriangulationSavedData(DATA_NAME);
			overworld.mapStorage.setData(DATA_NAME, data);
		}

		return data;
	}

	public void startJob(String key, String bodyId, int[][] dishes) {
		Job job = new Job();
		job.body = bodyId;
		job.progress = 0;
		job.dishOk = new boolean[] {true, true, true, true};
		job.dishes = new int[4][];
		for(int i = 0; i < 4; i++) job.dishes[i] = dishes[i].clone();

		jobs.put(key, job);
		markDirty();
	}

	public Job getJob(String key) {
		return jobs.get(key);
	}

	public void removeJob(String key) {
		if(jobs.remove(key) != null) markDirty();
	}

	public void setDishOk(Job job, int index, boolean ok) {
		if(job.dishOk[index] == ok) return;
		job.dishOk[index] = ok;
		markDirty();
	}

	public Collection<Job> jobs() {
		return jobs.values();
	}

	public static boolean isRunning(Job job) {
		if(job.progress >= TOTAL_TICKS) return false;
		for(int i = 0; i < 4; i++) if(!job.dishOk[i]) return false;
		return true;
	}

	public static boolean isDone(Job job) {
		return job.progress >= TOTAL_TICKS;
	}

	public static int indexOfDish(Job job, int x, int y, int z) {
		if(job == null) return -1;
		for(int i = 0; i < 4; i++) {
			int[] dish = job.dishes[i];
			if(dish[0] == x && dish[1] == y && dish[2] == z) return i;
		}
		return -1;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		jobs.clear();
		NBTTagList list = nbt.getTagList("jobs", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			Job job = new Job();
			job.body = tag.getString("body");
			job.progress = tag.getDouble("progress");
			job.chipFreq = tag.getInteger("chipFreq");
			job.accuracyBonusSum = tag.getDouble("accuracyBonusSum");
			job.dishOk = new boolean[4];
			for(int j = 0; j < 4; j++) job.dishOk[j] = tag.getBoolean("ok" + j);
			job.dishes = new int[4][3];
			int[] dishes = tag.getIntArray("dishes");
			for(int j = 0; j < 4; j++) {
				job.dishes[j][0] = dishes[j * 3];
				job.dishes[j][1] = dishes[j * 3 + 1];
				job.dishes[j][2] = dishes[j * 3 + 2];
			}

			jobs.put(tag.getString("key"), job);
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Map.Entry<String, Job> entry : jobs.entrySet()) {
			Job job = entry.getValue();
			NBTTagCompound tag = new NBTTagCompound();
			tag.setString("key", entry.getKey());
			tag.setString("body", job.body);
			tag.setDouble("progress", job.progress);
			tag.setInteger("chipFreq", job.chipFreq);
			tag.setDouble("accuracyBonusSum", job.accuracyBonusSum);
			for(int j = 0; j < 4; j++) tag.setBoolean("ok" + j, job.dishOk[j]);

			int[] dishes = new int[12];
			for(int j = 0; j < 4; j++) {
				dishes[j * 3] = job.dishes[j][0];
				dishes[j * 3 + 1] = job.dishes[j][1];
				dishes[j * 3 + 2] = job.dishes[j][2];
			}
			tag.setIntArray("dishes", dishes);

			list.appendTag(tag);
		}

		nbt.setTag("jobs", list);
	}

	public static class Job {
		public String body;
		public double progress;
		public int chipFreq = -1;
		public double accuracyBonusSum;
		public float hoursBonus;
		public float accuracyBonus;
		public boolean[] dishOk;
		public int[][] dishes;
	}
}
