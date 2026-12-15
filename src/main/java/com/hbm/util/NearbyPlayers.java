package com.hbm.util;

import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

public class NearbyPlayers {

	private static final ConcurrentHashMap<Integer, double[]> SNAPSHOTS = new ConcurrentHashMap<Integer, double[]>();

	public static void snapshot(World world) {
		double[] positions;
		synchronized(world.playerEntities) {
			positions = new double[world.playerEntities.size() * 3];
			int i = 0;
			for(Object o : world.playerEntities) {
				EntityPlayer player = (EntityPlayer) o;
				positions[i++] = player.posX;
				positions[i++] = player.posY;
				positions[i++] = player.posZ;
			}
		}
		SNAPSHOTS.put(world.provider.dimensionId, positions);
	}

	public static boolean anyWithin(World world, double x, double y, double z, double range) {
		double[] positions = SNAPSHOTS.get(world.provider.dimensionId);
		if(positions == null) return true;
		double rangeSq = range * range;
		for(int i = 0; i < positions.length; i += 3) {
			double dx = positions[i] - x;
			double dy = positions[i + 1] - y;
			double dz = positions[i + 2] - z;
			if(dx * dx + dy * dy + dz * dz < rangeSq) return true;
		}
		return false;
	}

	public static void forget(World world) {
		SNAPSHOTS.remove(world.provider.dimensionId);
	}
}
