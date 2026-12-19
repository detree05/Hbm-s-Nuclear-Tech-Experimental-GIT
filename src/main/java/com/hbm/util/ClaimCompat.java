package com.hbm.util;

import java.lang.reflect.Method;
import java.util.ArrayList;

import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.event.world.ExplosionEvent;

public class ClaimCompat {

	private static final Method ON_DETONATE = findHandler();

	private static final class Cache {
		final int dim;
		final int chunkX;
		final int chunkZ;
		final long time;
		final boolean allowed;

		Cache(int dim, int chunkX, int chunkZ, long time, boolean allowed) {
			this.dim = dim;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.time = time;
			this.allowed = allowed;
		}
	}

	private static volatile Cache cache;

	private static Method findHandler() {
		try {
			Class<?> handler = Class.forName("serverutils.handlers.ServerUtilitiesWorldEventHandler");
			return handler.getMethod("onExplosionDetonate", ExplosionEvent.Detonate.class);
		} catch(ReflectiveOperationException e) {
			return null;
		}
	}

	/** Calls SU's handler directly so other Detonate listeners never see this probe explosion. */
	public static boolean explosionsAllowed(World world, int x, int z) {
		if(ON_DETONATE == null) return true;

		int dim = world.provider.dimensionId;
		int chunkX = x >> 4;
		int chunkZ = z >> 4;
		long time = world.getTotalWorldTime();
		Cache c = cache;
		if(c != null && c.dim == dim && c.chunkX == chunkX && c.chunkZ == chunkZ && c.time == time) return c.allowed;

		boolean allowed;
		try {
			Explosion probe = new Explosion(world, null, x, 0, z, 0F);
			ChunkPosition pos = new ChunkPosition(x, 0, z);
			probe.affectedBlockPositions.add(pos);
			ON_DETONATE.invoke(null, new ExplosionEvent.Detonate(world, probe, new ArrayList()));
			allowed = probe.affectedBlockPositions.contains(pos);
		} catch(ReflectiveOperationException e) {
			allowed = true;
		}

		cache = new Cache(dim, chunkX, chunkZ, time, allowed);
		return allowed;
	}
}
