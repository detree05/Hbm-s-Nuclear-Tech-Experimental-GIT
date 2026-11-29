package com.hbm.saveddata;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

/**
 * Login spots for Apollo crew members who were offline when their vehicle moved or came down. A player who logs
 * in back is taken to the stored spot once, so he never appears at the old position in mid-air or in orbit.
 */
public class CrewRescueSavedData extends WorldSavedData {

	private static final String DATA_NAME = "hbm_crew_rescue";

	private final Map<UUID, Spot> spots = new HashMap<UUID, Spot>();

	public CrewRescueSavedData(String name) {
		super(name);
	}

	/** Server side only. */
	public static CrewRescueSavedData get() {
		MinecraftServer server = MinecraftServer.getServer();
		if(server == null) return null;

		WorldServer overworld = server.worldServerForDimension(0);
		CrewRescueSavedData data = (CrewRescueSavedData) overworld.mapStorage.loadData(CrewRescueSavedData.class, DATA_NAME);

		if(data == null) {
			data = new CrewRescueSavedData(DATA_NAME);
			overworld.mapStorage.setData(DATA_NAME, data);
		}

		return data;
	}

	/** Server side only: stores a login spot, doing nothing when there is no server yet. */
	public static void put(UUID id, int dim, double x, double y, double z) {
		CrewRescueSavedData data = get();
		if(data == null) return;

		data.putSpot(id, dim, x, y, z);
	}

	/** Server side only: removes and returns the login spot of a player, or null when none was stored. */
	public static Spot take(UUID id) {
		CrewRescueSavedData data = get();
		return data == null ? null : data.takeSpot(id);
	}

	/** Stores a login spot, touching the data only when it actually changed. */
	private void putSpot(UUID id, int dim, double x, double y, double z) {
		Spot old = spots.get(id);

		if(old != null && old.dim == dim && old.x == x && old.y == y && old.z == z) return;

		spots.put(id, new Spot(dim, x, y, z));
		markDirty();
	}

	private Spot takeSpot(UUID id) {
		Spot spot = spots.remove(id);
		if(spot != null) markDirty();

		return spot;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		spots.clear();
		NBTTagList list = nbt.getTagList("spots", 10);

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);

			try {
				UUID id = UUID.fromString(tag.getString("uuid"));
				spots.put(id, new Spot(tag.getInteger("dim"), tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z")));
			} catch(IllegalArgumentException ex) { }
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		NBTTagList list = new NBTTagList();

		for(Map.Entry<UUID, Spot> entry : spots.entrySet()) {
			Spot spot = entry.getValue();
			NBTTagCompound tag = new NBTTagCompound();
			tag.setString("uuid", entry.getKey().toString());
			tag.setInteger("dim", spot.dim);
			tag.setDouble("x", spot.x);
			tag.setDouble("y", spot.y);
			tag.setDouble("z", spot.z);
			list.appendTag(tag);
		}

		nbt.setTag("spots", list);
	}

	public static class Spot {
		public final int dim;
		public final double x;
		public final double y;
		public final double z;

		public Spot(int dim, double x, double y, double z) {
			this.dim = dim;
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}
}
