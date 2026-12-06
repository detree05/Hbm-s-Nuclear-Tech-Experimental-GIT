package com.hbm.saveddata;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

public class SpaceElevatorSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_space_elevators";

	private final Map<String, int[]> links = new LinkedHashMap<String, int[]>();
	private final Map<String, KnownElevator> names = new LinkedHashMap<String, KnownElevator>();

	private static final class KnownElevator {
		final int[] pos;
		final String name;

		KnownElevator(int[] pos, String name) {
			this.pos = pos;
			this.name = name;
		}
	}

	public SpaceElevatorSavedData(String name) {
		super(name);
	}

	/** Server side only. */
	public static SpaceElevatorSavedData get() {
		WorldServer overworld = MinecraftServer.getServer().worldServerForDimension(0);

		SpaceElevatorSavedData data = (SpaceElevatorSavedData) overworld.mapStorage.loadData(SpaceElevatorSavedData.class, DATA_NAME);
		if(data == null) {
			data = new SpaceElevatorSavedData(DATA_NAME);
			overworld.mapStorage.setData(DATA_NAME, data);
		}

		return data;
	}

	private static String key(int dim, int x, int y, int z) {
		return dim + ":" + x + ":" + y + ":" + z;
	}

	private static String key(int[] pos) {
		return key(pos[0], pos[1], pos[2], pos[3]);
	}

	public int[] getPartner(int dim, int x, int y, int z) {
		int[] record = links.get(key(dim, x, y, z));
		return record != null ? Arrays.copyOfRange(record, 4, 8) : null;
	}

	public void link(int[] a, int[] b) {
		unlink(a[0], a[1], a[2], a[3]);
		unlink(b[0], b[1], b[2], b[3]);

		links.put(key(a), record(a, b));
		links.put(key(b), record(b, a));
		markDirty();
	}

	private static int[] record(int[] self, int[] partner) {
		return new int[] { self[0], self[1], self[2], self[3], partner[0], partner[1], partner[2], partner[3] };
	}

	public void unlink(int dim, int x, int y, int z) {
		int[] record = links.remove(key(dim, x, y, z));
		if(record == null) return;

		links.remove(key(record[4], record[5], record[6], record[7]));
		markDirty();
	}

	public void setName(int dim, int x, int y, int z, String name) {
		names.put(key(dim, x, y, z), new KnownElevator(new int[] { dim, x, y, z }, name));
		markDirty();
	}

	public String getName(int dim, int x, int y, int z) {
		KnownElevator elevator = names.get(key(dim, x, y, z));
		return elevator != null ? elevator.name : null;
	}

	public void remove(int dim, int x, int y, int z) {
		if(names.remove(key(dim, x, y, z)) != null) markDirty();
		unlink(dim, x, y, z);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		links.clear();
		names.clear();

		NBTTagList list = nbt.getTagList("links", 10);
		for(int i = 0; i < list.tagCount(); i++) {
			int[] record = list.getCompoundTagAt(i).getIntArray("p");
			if(record.length != 8) continue;

			links.put(key(record[0], record[1], record[2], record[3]), record);
		}

		NBTTagList nameList = nbt.getTagList("names", 10);
		for(int i = 0; i < nameList.tagCount(); i++) {
			NBTTagCompound tag = nameList.getCompoundTagAt(i);
			int[] pos = tag.getIntArray("p");
			if(pos.length != 4) continue;

			names.put(key(pos[0], pos[1], pos[2], pos[3]), new KnownElevator(pos, tag.getString("n")));
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(int[] record : links.values()) {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setIntArray("p", record);
			list.appendTag(tag);
		}

		nbt.setTag("links", list);

		NBTTagList nameList = new NBTTagList();

		for(KnownElevator elevator : names.values()) {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setIntArray("p", elevator.pos);
			tag.setString("n", elevator.name);
			nameList.appendTag(tag);
		}

		nbt.setTag("names", nameList);
	}
}
