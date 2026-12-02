package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.hbm.dim.orbit.OrbitTeleporter;
import com.hbm.saveddata.CrewRescueSavedData;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/**
 * The ordered crew of an Apollo vehicle as player UUIDs. It also holds the shared rescue logic: mounting online
 * members into the vehicle's seats, remembering login spots for offline members, and moving players to a
 * remembered spot when they log in.
 */
public final class ApolloCrew {

	private final List<UUID> members = new ArrayList<UUID>();

	public void add(UUID id) {
		if(id == null || members.size() >= EntityApolloModule.MAX_CREW || members.contains(id)) return;

		members.add(id);
	}

	public void remove(UUID id) {
		members.remove(id);
	}

	public boolean isEmpty() {
		return members.isEmpty();
	}

	public int size() {
		return members.size();
	}

	public UUID get(int index) {
		return members.get(index);
	}

	public void clear() {
		members.clear();
	}

	public void addAll(ApolloCrew other) {
		for(UUID id : other.members) add(id);
	}

	/** Writes the members as a tag list of UUID strings, the format the module has always used for its "crew". */
	public void writeToNBT(NBTTagCompound nbt, String key) {
		NBTTagList list = new NBTTagList();

		for(UUID id : members) {
			list.appendTag(new NBTTagString(id.toString()));
		}

		nbt.setTag(key, list);
	}

	/** Reads the members back from a tag list of UUID strings, ignoring malformed entries and extra members. */
	public void readFromNBT(NBTTagCompound nbt, String key) {
		members.clear();
		NBTTagList list = nbt.getTagList(key, 8);

		for(int i = 0; i < list.tagCount() && members.size() < EntityApolloModule.MAX_CREW; i++) {
			try {
				add(UUID.fromString(list.getStringTagAt(i)));
			} catch(IllegalArgumentException ex) { }
		}
	}

	/** The player of this UUID in the server's player list, in any dimension, or null when he is offline. */
	public static EntityPlayerMP findOnline(UUID id) {
		MinecraftServer server = MinecraftServer.getServer();
		if(server == null) return null;

		for(Object o : server.getConfigurationManager().playerEntityList) {
			if(o instanceof EntityPlayerMP && ((EntityPlayerMP) o).getUniqueID().equals(id)) return (EntityPlayerMP) o;
		}

		return null;
	}

	/** The members who are in {@code world}, in crew order. */
	public List<EntityPlayerMP> online(World world) {
		List<EntityPlayerMP> online = new ArrayList<EntityPlayerMP>();

		for(UUID id : members) {
			EntityPlayer player = world.func_152378_a(id);
			if(player instanceof EntityPlayerMP) online.add((EntityPlayerMP) player);
		}

		return online;
	}

	/**
	 * Seats every member who is online in {@code world} near the given point: each one not already in one of the
	 * seats takes the first ready, empty seat and loses any fall distance.
	 */
	public void mount(World world, EntityCrewSeat[] seats, double x, double y, double z) {
		for(UUID id : members) {
			EntityPlayer player = world.func_152378_a(id);
			if(player == null || player.worldObj != world || isRiding(player, seats)) continue;
			if(player.getDistanceSq(x, y, z) > 64D * 64D) continue;

			for(EntityCrewSeat seat : seats) {
				if(seat != null && seat.isReady() && seat.riddenByEntity == null) {
					player.mountEntity(seat);
					player.fallDistance = 0F;
					break;
				}
			}
		}
	}

	static boolean isRiding(EntityPlayer player, EntityCrewSeat[] seats) {
		for(EntityCrewSeat seat : seats) {
			if(seat != null && seat == player.ridingEntity) return true;
		}

		return false;
	}

	/** Remembers a login spot for every member who is not online, so he returns to the vehicle after a restart. */
	public void rememberOffline(int dim, double x, double y, double z) {
		for(UUID id : members) {
			if(findOnline(id) == null) CrewRescueSavedData.put(id, dim, x, y, z);
		}
	}

	/**
	 * Called on login: puts the player at his saved rescue spot once, if there is one. How a seat restored as the
	 * player's mount is released lives in {@link EntityCrewSeat}.
	 */
	public static void handleLogin(EntityPlayerMP player) {
		CrewRescueSavedData.Spot spot = CrewRescueSavedData.take(player.getUniqueID());
		if(spot == null) return;

		if(player.dimension == spot.dim) {
			player.playerNetServerHandler.setPlayerLocation(spot.x, spot.y, spot.z, player.rotationYaw, player.rotationPitch);
		} else {
			OrbitTeleporter.teleport(player, spot.dim, spot.x, spot.y, spot.z, false);
		}

		player.fallDistance = 0F;
	}
}
