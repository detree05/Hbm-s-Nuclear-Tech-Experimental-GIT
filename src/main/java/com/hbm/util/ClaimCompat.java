package com.hbm.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.event.world.ExplosionEvent;

/** ServerUtilities claim checks through reflection, so NTM needs no compile dependency on it; every check allows when SU is absent. */
public class ClaimCompat {

	private static Method onDetonate;
	private static Method blockEditing;
	private static Method blockInteractions;
	private static Method isActive;
	private static Field claims;
	private static Method getChunk;
	private static Constructor<?> chunkPos;
	private static Method getTeam;
	private static final Method blockLogExplosion = lookupBlockLog();
	private static final boolean SU_LOADED = lookup();

	/** Separate lookup so a missing BlockLog class leaves claim checks working. */
	private static Method lookupBlockLog() {
		try {
			return Class.forName("serverutils.blocklog.BlockLog").getMethod("logExplosion", World.class, double.class, double.class, double.class, EntityPlayer.class, String.class);
		} catch(ReflectiveOperationException e) {
			return null;
		}
	}

	private static boolean lookup() {
		try {
			Class<?> chunks = Class.forName("serverutils.data.ClaimedChunks");
			Class<?> pos = Class.forName("serverutils.lib.math.ChunkDimPos");
			onDetonate = Class.forName("serverutils.handlers.ServerUtilitiesWorldEventHandler").getMethod("onExplosionDetonate", ExplosionEvent.Detonate.class);
			blockEditing = chunks.getMethod("blockBlockEditing", EntityPlayer.class, int.class, int.class, int.class, int.class);
			blockInteractions = chunks.getMethod("blockBlockInteractions", EntityPlayer.class, int.class, int.class, int.class, int.class);
			isActive = chunks.getMethod("isActive");
			claims = chunks.getField("instance");
			getChunk = chunks.getMethod("getChunk", pos);
			chunkPos = pos.getConstructor(int.class, int.class, int.class);
			getTeam = Class.forName("serverutils.data.ClaimedChunk").getMethod("getTeam");
			return true;
		} catch(ReflectiveOperationException e) {
			return false;
		}
	}

	/** The last answer, valid for one tick; immutable so it is safe if dimensions tick on different threads. */
	private static final class Cache {
		final int dim;
		final long from;
		final long to;
		final long time;
		final boolean allowed;

		Cache(int dim, long from, long to, long time, boolean allowed) {
			this.dim = dim;
			this.from = from;
			this.to = to;
			this.time = time;
			this.allowed = allowed;
		}

		boolean matches(int dim, long from, long to, long time) {
			return this.dim == dim && this.from == from && this.to == to && this.time == time;
		}
	}

	private static volatile Cache explosionCache;
	private static volatile Cache machineCache;

	private static long chunkKey(int x, int z) {
		return ((long) (x >> 4) << 32) | ((z >> 4) & 0xFFFFFFFFL);
	}

	/** Reports an explosion to SU's block log; does nothing when SU lacks BlockLog or on the client. */
	public static void logExplosion(World world, double x, double y, double z, EntityPlayer player, String source) {
		if(blockLogExplosion == null || world.isRemote) return;

		try {
			blockLogExplosion.invoke(null, world, x, y, z, player, source);
		} catch(ReflectiveOperationException e) {
		}
	}

	/** Reports a successful detonation of bomb to SU's block log. */
	public static void logDetonation(World world, int x, int y, int z, EntityPlayer player, Block bomb) {
		logExplosion(world, x, y, z, player, "detonator:" + Block.blockRegistry.getNameForObject(bomb));
	}

	/** Whether the chunk's claim lets explosions change blocks. Calls SU's handler directly so other Detonate listeners never see this probe explosion. */
	public static boolean explosionsAllowed(World world, int x, int z) {
		if(!SU_LOADED) return true;

		int dim = world.provider.dimensionId;
		long key = chunkKey(x, z);
		long time = world.getTotalWorldTime();
		Cache c = explosionCache;
		if(c != null && c.matches(dim, key, key, time)) return c.allowed;

		boolean allowed;
		try {
			Explosion probe = new Explosion(world, null, x, 0, z, 0F);
			ChunkPosition pos = new ChunkPosition(x, 0, z);
			probe.affectedBlockPositions.add(pos);
			onDetonate.invoke(null, new ExplosionEvent.Detonate(world, probe, new ArrayList()));
			allowed = probe.affectedBlockPositions.contains(pos);
		} catch(ReflectiveOperationException e) {
			allowed = true;
		}

		explosionCache = new Cache(dim, key, key, time, allowed);
		return allowed;
	}

	/** A machine at fromX/fromZ may edit its own chunk, unclaimed chunks and chunks claimed by the team owning its own chunk. */
	public static boolean machineMayEdit(World world, int fromX, int fromZ, int x, int z) {
		long from = chunkKey(fromX, fromZ);
		long to = chunkKey(x, z);
		if(!SU_LOADED || from == to) return true;

		int dim = world.provider.dimensionId;
		long time = world.getTotalWorldTime();
		Cache c = machineCache;
		if(c != null && c.matches(dim, from, to, time)) return c.allowed;

		boolean allowed;
		try {
			if(!(Boolean) isActive.invoke(null)) {
				allowed = true;
			} else {
				Object instance = claims.get(null);
				Object target = getChunk.invoke(instance, chunkPos.newInstance(x >> 4, z >> 4, dim));
				Object source = target == null ? null : getChunk.invoke(instance, chunkPos.newInstance(fromX >> 4, fromZ >> 4, dim));
				allowed = target == null || (source != null && getTeam.invoke(source) == getTeam.invoke(target));
			}
		} catch(ReflectiveOperationException e) {
			allowed = true;
		}

		machineCache = new Cache(dim, from, to, time, allowed);
		return allowed;
	}

	/** SU's own check for this player breaking the block at x, y, z. */
	public static boolean playerMayEdit(EntityPlayer player, int x, int y, int z) {
		return !playerBlocked(blockEditing, player, x, y, z);
	}

	/** SU's own check for this player interacting with the block at x, y, z. */
	public static boolean playerMayInteract(EntityPlayer player, int x, int y, int z) {
		return !playerBlocked(blockInteractions, player, x, y, z);
	}

	private static boolean playerBlocked(Method check, EntityPlayer player, int x, int y, int z) {
		if(!SU_LOADED) return false;

		try {
			return (Boolean) check.invoke(null, player, x, y, z, 0);
		} catch(ReflectiveOperationException e) {
			return false;
		}
	}

	/** Whether the player who threw this item may interact at x, y, z; unknown throwers are allowed. */
	public static boolean throwerMayInteract(EntityItem item, int x, int y, int z) {
		String name = item.func_145800_j();
		EntityPlayer player = name == null ? null : item.worldObj.getPlayerEntityByName(name);
		return player == null || playerMayInteract(player, x, y, z);
	}
}
