package com.hbm.saveddata;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import com.hbm.tileentity.machine.TileEntityDishController;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class TriangulationSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_triangulation";
	public static final long TOTAL_TICKS = 1_728_000L;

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

		return SavedDataUtil.getOrCreate(overworld, TriangulationSavedData.class, DATA_NAME, () -> new TriangulationSavedData(DATA_NAME));
	}

	public synchronized void startJob(String key, String bodyId, int[][] dishes) {
		Job job = new Job();
		job.body = bodyId;
		job.progress = 0;
		job.dishOk = new boolean[TileEntityDishController.MAX_DISHES];
		Arrays.fill(job.dishOk, true);
		job.dishes = new int[TileEntityDishController.MAX_DISHES][];
		for(int i = 0; i < TileEntityDishController.MAX_DISHES; i++) job.dishes[i] = dishes[i].clone();

		jobs.put(key, job);
		markDirty();
	}

	public synchronized Job getJob(String key) {
		return jobs.get(key);
	}

	public synchronized void removeJob(String key) {
		if(jobs.remove(key) != null) markDirty();
	}

	public void setDishOk(Job job, int index, boolean ok) {
		if(job.dishOk[index] == ok) return;
		job.dishOk[index] = ok;
		markDirty();
	}

	public synchronized Collection<Job> jobs() {
		return new ArrayList<Job>(jobs.values());
	}

	public static boolean isRunning(Job job) {
		if(job.progress >= TOTAL_TICKS) return false;
		for(int i = 0; i < TileEntityDishController.MAX_DISHES; i++) if(!job.dishOk[i]) return false;
		return true;
	}

	public static boolean isDone(Job job) {
		return job.progress >= TOTAL_TICKS;
	}

	public static int indexOfDish(Job job, int x, int y, int z) {
		if(job == null) return -1;
		for(int i = 0; i < TileEntityDishController.MAX_DISHES; i++) {
			int[] dish = job.dishes[i];
			if(dish[0] == x && dish[1] == y && dish[2] == z) return i;
		}
		return -1;
	}

	@Override
	public synchronized void readFromNBT(NBTTagCompound nbt) {
		jobs.clear();
		NBTTagList list = nbt.getTagList("jobs", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			Job job = new Job();
			job.body = tag.getString("body");
			job.progress = tag.getDouble("progress");
			job.chipFreq = tag.getInteger("chipFreq");
			job.accuracyBonusSum = tag.getDouble("accuracyBonusSum");
			job.dishOk = new boolean[TileEntityDishController.MAX_DISHES];
			for(int j = 0; j < TileEntityDishController.MAX_DISHES; j++) job.dishOk[j] = tag.getBoolean("ok" + j);
			job.dishes = new int[TileEntityDishController.MAX_DISHES][3];
			int[] dishes = tag.getIntArray("dishes");
			for(int j = 0; j < TileEntityDishController.MAX_DISHES; j++) {
				job.dishes[j][0] = dishes[j * 3];
				job.dishes[j][1] = dishes[j * 3 + 1];
				job.dishes[j][2] = dishes[j * 3 + 2];
			}

			jobs.put(tag.getString("key"), job);
		}
	}

	@Override
	public synchronized void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Map.Entry<String, Job> entry : jobs.entrySet()) {
			Job job = entry.getValue();
			NBTTagCompound tag = new NBTTagCompound();
			tag.setString("key", entry.getKey());
			tag.setString("body", job.body);
			tag.setDouble("progress", job.progress);
			tag.setInteger("chipFreq", job.chipFreq);
			tag.setDouble("accuracyBonusSum", job.accuracyBonusSum);
			for(int j = 0; j < TileEntityDishController.MAX_DISHES; j++) tag.setBoolean("ok" + j, job.dishOk[j]);

			int[] dishes = new int[TileEntityDishController.MAX_DISHES * 3];
			for(int j = 0; j < TileEntityDishController.MAX_DISHES; j++) {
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
