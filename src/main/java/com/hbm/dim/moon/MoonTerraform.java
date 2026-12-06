package com.hbm.dim.moon;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.NoiseGeneratorPerlin;

/**
 * Which Mun columns have turned terrestrial at a given terraforming progress. Every column gets a
 * fixed threshold in [0, 1) that is uniformly distributed (the noise is run through its own
 * empirical distribution), and is terrestrial once the threshold falls below the progress-scaled
 * cutoff, so the terrestrial set only ever grows with progress. Giant crater basins stay barren.
 */
public class MoonTerraform {

	/** Share of the surface that is terrestrial at full progress. */
	private static final double MAX_SHARE = 0.6D;

	private static final int SAMPLES = 8192;
	private static final double SAMPLE_RANGE = 80000.0D;

	private final ChunkProviderMoon provider;
	private final UniformNoise mask;
	private final UniformNoise variety;

	// One-entry giant crater cache; apply() and the repaint walk columns chunk by chunk.
	private int cachedChunkX = Integer.MIN_VALUE;
	private int cachedChunkZ = Integer.MIN_VALUE;
	private List<MoonCraters.Crater> cachedGiants;

	public MoonTerraform(long seed, ChunkProviderMoon provider) {
		this.provider = provider;
		this.mask = new UniformNoise(new Random(seed ^ 0x2545F4914F6CDD1DL), 300.0D, 110.0D);
		this.variety = new UniformNoise(new Random(seed ^ 0x9E3779B97F4A7C15L), 180.0D, 70.0D);
	}

	ChunkProviderMoon getProvider() {
		return provider;
	}

	/** Swaps the terrestrial biome into every column of the area (indexed z * width + x) the mask has reached. */
	public void apply(BiomeGenBase[] biomes, int x, int z, int width, int length, float progress) {
		for(int chunkZ = z >> 4; chunkZ <= (z + length - 1) >> 4; chunkZ++) {
			for(int chunkX = x >> 4; chunkX <= (x + width - 1) >> 4; chunkX++) {
				for(int worldZ = Math.max(z, chunkZ * 16); worldZ < Math.min(z + length, chunkZ * 16 + 16); worldZ++) {
					for(int worldX = Math.max(x, chunkX * 16); worldX < Math.min(x + width, chunkX * 16 + 16); worldX++) {
						BiomeGenBase biome = terrestrialBiome(worldX, worldZ, progress);
						if(biome != null) biomes[(worldZ - z) * width + worldX - x] = biome;
					}
				}
			}
		}
	}

	/** The terrestrial biome at the column, or null while the mask has not reached it. Craters are cached per chunk. */
	public BiomeGenBase terrestrialBiome(int worldX, int worldZ, float progress) {
		double cutoff = progress * MAX_SHARE;
		if(cutoff <= 0.0D || mask.get(worldX, worldZ) >= cutoff) return null;

		int chunkX = worldX >> 4;
		int chunkZ = worldZ >> 4;
		if(chunkX != cachedChunkX || chunkZ != cachedChunkZ) {
			cachedChunkX = chunkX;
			cachedChunkZ = chunkZ;
			cachedGiants = provider.getGiantsForChunk(chunkX, chunkZ);
		}

		if(provider.giantBasinDistance(cachedGiants, worldX, worldZ) < 0.85D) return null;

		double pick = variety.get(worldX, worldZ);
		return pick < 0.4D ? BiomeGenMoon.meadow : pick < 0.8D ? BiomeGenMoon.forest : BiomeGenMoon.darkForest;
	}

	/** The top water block y of the lake over each column (indexed localZ * 16 + localX), or -1 where there is no lake. */
	int[] lakeSurface(int chunkX, int chunkZ, List<MoonCraters.Crater> craters, float progress) {
		int[] surfaces = new int[256];
		Arrays.fill(surfaces, -1);
		int[] levels = new int[craters.size()];

		for(int i = 0; i < craters.size(); i++) {
			MoonCraters.Crater crater = craters.get(i);
			levels[i] = crater.population != MoonCraters.GIANT_POPULATION && terrestrialBiome(crater.x, crater.z, progress) != null ? provider.lakeLevel(crater) : -1;
		}

		for(int localZ = 0; localZ < 16; localZ++) {
			for(int localX = 0; localX < 16; localX++) {
				int worldX = chunkX * 16 + localX;
				int worldZ = chunkZ * 16 + localZ;
				int surface = -1;

				for(int i = 0; i < craters.size(); i++) {
					if(levels[i] <= surface) continue;
					if(MoonCraters.normalizedDistance(craters.get(i), worldX, worldZ) >= 1.0D) continue;
					surface = levels[i];
				}

				surfaces[localZ * 16 + localX] = surface;
			}
		}

		return surfaces;
	}

	/** Two octaves of Perlin noise mapped to [0, 1) through the sorted values of a fixed sample, which flattens the bell curve. */
	private static class UniformNoise {

		private final NoiseGeneratorPerlin coarse;
		private final NoiseGeneratorPerlin fine;
		private final double coarseScale;
		private final double fineScale;
		private final double[] sorted = new double[SAMPLES];

		UniformNoise(Random random, double coarseScale, double fineScale) {
			this.coarse = new NoiseGeneratorPerlin(random, 1);
			this.fine = new NoiseGeneratorPerlin(random, 1);
			this.coarseScale = coarseScale;
			this.fineScale = fineScale;

			for(int i = 0; i < SAMPLES; i++) {
				sorted[i] = raw((random.nextDouble() - 0.5D) * SAMPLE_RANGE, (random.nextDouble() - 0.5D) * SAMPLE_RANGE);
			}

			Arrays.sort(sorted);
		}

		private double raw(double x, double z) {
			return coarse.func_151601_a(x / coarseScale, z / coarseScale) + fine.func_151601_a(x / fineScale, z / fineScale) * 0.5D;
		}

		double get(int x, int z) {
			int index = Arrays.binarySearch(sorted, raw(x, z));
			if(index < 0) index = -index - 1;
			return (Math.min(index, SAMPLES - 1) + 0.5D) / SAMPLES;
		}
	}

}
