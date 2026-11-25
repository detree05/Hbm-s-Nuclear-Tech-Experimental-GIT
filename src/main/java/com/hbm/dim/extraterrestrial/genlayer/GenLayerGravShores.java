package com.hbm.dim.extraterrestrial.genlayer;

import com.hbm.dim.extraterrestrial.biome.BiomeGenBaseGrav;

import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;

// Land cells near ocean become sandy shore, or occasionally a cobblestone boulder shore.
public class GenLayerGravShores extends GenLayer {

	// Runs before the Voronoi zoom, so one cell is roughly 4 blocks; radius 2 gives 6-8 blocks of shore.
	private static final int RIM_RADIUS = 2;

	private final int ocean = BiomeGenBaseGrav.gravOcean.biomeID;
	private final int beach = BiomeGenBaseGrav.gravBeach.biomeID;
	private final int boulders = BiomeGenBaseGrav.gravBoulderShore.biomeID;

	public GenLayerGravShores(long seed, GenLayer parent) {
		super(seed);
		this.parent = parent;
	}

	@Override
	public int[] getInts(int areaX, int areaZ, int areaWidth, int areaHeight) {
		int x = areaX - RIM_RADIUS;
		int z = areaZ - RIM_RADIUS;
		int width = areaWidth + RIM_RADIUS * 2;
		int height = areaHeight + RIM_RADIUS * 2;
		int[] source = this.parent.getInts(x, z, width, height);
		int[] dest = IntCache.getIntCache(areaWidth * areaHeight);

		for (int i = 0; i < areaHeight; ++i) {
			for (int j = 0; j < areaWidth; ++j) {
				this.initChunkSeed(j + areaX, i + areaZ);
				int centre = source[j + RIM_RADIUS + (i + RIM_RADIUS) * width];

				if (centre != ocean && nearOcean(source, j, i, width)) {
					// Rocky coasts get boulders rather than sand, but still get a rim.
					boolean rocky = centre == BiomeGenBaseGrav.gravMountains.biomeID
						|| centre == BiomeGenBaseGrav.gravSpikes.biomeID;
					centre = rocky || nextInt(4) == 0 ? boulders : beach;
				}

				dest[j + i * areaWidth] = centre;
			}
		}

		return dest;
	}

	/** True if any cell within RIM_RADIUS (diamond/Manhattan) of this one is ocean. */
	private boolean nearOcean(int[] source, int j, int i, int width) {
		for (int dz = -RIM_RADIUS; dz <= RIM_RADIUS; ++dz) {
			int span = RIM_RADIUS - Math.abs(dz);

			for (int dx = -span; dx <= span; ++dx) {
				if (dx == 0 && dz == 0) continue;
				if (source[j + RIM_RADIUS + dx + (i + RIM_RADIUS + dz) * width] == ocean) return true;
			}
		}

		return false;
	}
}
