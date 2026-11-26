package com.hbm.dim.moon.genlayer;

import com.hbm.dim.moon.BiomeGenMoon;

import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;

// Neutral Mun slightly more common than the tinted variants; later zoom layers grow these cells into regions.
public class GenLayerMoonBiomes extends GenLayer {

	private final int[] biomes = new int[] {
		BiomeGenMoon.biome.biomeID,
		BiomeGenMoon.biome.biomeID,
		BiomeGenMoon.ashlands.biomeID,
		BiomeGenMoon.ochreFlats.biomeID,
		BiomeGenMoon.silverPlains.biomeID,
	};

	public GenLayerMoonBiomes(long seed) {
		super(seed);
	}

	@Override
	public int[] getInts(int x, int z, int width, int depth) {
		int[] dest = IntCache.getIntCache(width * depth);

		for(int k = 0; k < depth; k++) {
			for(int i = 0; i < width; i++) {
				initChunkSeed(x + i, z + k);
				dest[i + k * width] = biomes[nextInt(biomes.length)];
			}
		}

		return dest;
	}
}
