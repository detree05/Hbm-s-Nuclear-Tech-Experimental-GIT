package com.hbm.dim.extraterrestrial.genlayer;

import com.hbm.dim.extraterrestrial.biome.BiomeGenBaseGrav;

import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;

// Ocean-dominant base picker; later zoom layers cluster the land cells into islands.
public class GenLayerGravBiomes extends GenLayer {

	private final int ocean = BiomeGenBaseGrav.gravOcean.biomeID;

	private final int[] land = new int[] {
		BiomeGenBaseGrav.gravGrove.biomeID,
		BiomeGenBaseGrav.gravGrove.biomeID,
		BiomeGenBaseGrav.gravGrove.biomeID,
		BiomeGenBaseGrav.gravGrove.biomeID,
		BiomeGenBaseGrav.gravGrove.biomeID,
		BiomeGenBaseGrav.gravMarsh.biomeID,
		BiomeGenBaseGrav.gravMarsh.biomeID,
		BiomeGenBaseGrav.gravHighland.biomeID,
		BiomeGenBaseGrav.gravHighland.biomeID,
		BiomeGenBaseGrav.gravSpikes.biomeID,
		BiomeGenBaseGrav.gravSpikes.biomeID,
		BiomeGenBaseGrav.gravMountains.biomeID,
		BiomeGenBaseGrav.gravMountains.biomeID,
		BiomeGenBaseGrav.gravMountains.biomeID,
	};

	public GenLayerGravBiomes(long seed) {
		super(seed);
	}

	@Override
	public int[] getInts(int x, int z, int width, int depth) {
		int[] dest = IntCache.getIntCache(width * depth);

		for (int k = 0; k < depth; ++k) {
			for (int i = 0; i < width; ++i) {
				initChunkSeed(x + i, z + k);
				if (nextInt(100) < 62) {
					dest[i + k * width] = ocean;
				} else {
					dest[i + k * width] = land[nextInt(land.length)];
				}
			}
		}

		return dest;
	}
}
