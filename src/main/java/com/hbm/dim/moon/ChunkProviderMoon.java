package com.hbm.dim.moon;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.ChunkProviderCelestial;
import com.hbm.dim.mapgen.MapGenGreg;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.NoiseGeneratorPerlin;

public class ChunkProviderMoon extends ChunkProviderCelestial {

	private final NoiseGeneratorPerlin hillsLargeNoise;
	private final NoiseGeneratorPerlin hillsMediumNoise;
	private final NoiseGeneratorPerlin hillsSmallNoise;
	private final NoiseGeneratorPerlin hillinessNoise;
	private final NoiseGeneratorPerlin giantLargeNoise;
	private final MoonCraters craters;
	private final MoonMeteorites meteorites;
	private final MapGenGreg caves = new MapGenGreg();
	private final int[] columnHeights = new int[256];
	private List<MoonCraters.Crater> chunkCraters;
	private List<MoonCraters.Crater> chunkGiants;

	public ChunkProviderMoon(World world, long seed) {
		super(world, seed);

		Random random = new Random(world.getSeed());
		hillsLargeNoise = new NoiseGeneratorPerlin(random, 1);
		hillsMediumNoise = new NoiseGeneratorPerlin(random, 1);
		hillsSmallNoise = new NoiseGeneratorPerlin(random, 1);
		hillinessNoise = new NoiseGeneratorPerlin(random, 1);
		giantLargeNoise = new NoiseGeneratorPerlin(random, 1);
		craters = new MoonCraters(world.getSeed(), this);
		meteorites = new MoonMeteorites(world.getSeed());
		caves.stoneBlock = ModBlocks.moon_rock;

		stoneBlock = ModBlocks.moon_rock;
		seaBlock = ModBlocks.basalt;
		seaLevel = 64;
	}

	@Override
	protected Block getFlatWorldBlock(Block block) {
		if(block == Blocks.water || block == Blocks.flowing_water) return ModBlocks.basalt;
		if(block == Blocks.grass || block == Blocks.sand) return ModBlocks.moon_turf;
		if(block == Blocks.dirt || block == Blocks.stone || block == Blocks.sandstone) return ModBlocks.moon_rock;
		if(block == Blocks.snow_layer) return Blocks.air;
		return block;
	}

	public double getBaseHeight(int x, int z) {
		return 65.0D + getHills(x, z);
	}

	public double getHills(int x, int z) {
		double hills = hillsLargeNoise.func_151601_a(x / 110.0D, z / 110.0D) * 6.0D
			+ hillsMediumNoise.func_151601_a(x / 45.0D, z / 45.0D) * 3.0D
			+ hillsSmallNoise.func_151601_a(x / 18.0D, z / 18.0D) * 1.2D;

		double hilliness = 0.6D + (hillinessNoise.func_151601_a(x / 400.0D, z / 400.0D) + 1.0D) * 0.35D;

		return hills * hilliness;
	}

	@Override
	protected void generateBlocks(int x, int z, Block[] blocks) {
		chunkCraters = craters.getCratersForChunk(x, z);
		chunkGiants = new ArrayList<MoonCraters.Crater>();

		for(int i = 0; i < chunkCraters.size(); i++) {
			MoonCraters.Crater crater = chunkCraters.get(i);
			if(crater.population == MoonCraters.GIANT_POPULATION) {
				chunkGiants.add(crater);
			}
		}

		for(int localX = 0; localX < 16; localX++) {
			for(int localZ = 0; localZ < 16; localZ++) {
				int worldX = x * 16 + localX;
				int worldZ = z * 16 + localZ;
				int column = localX * 16 + localZ;
				int index = column * 256;
				double base = getBaseHeight(worldX, worldZ);
				double height = craters.combine(worldX, worldZ, base, chunkCraters);

				if(height < 30.0D) height = 30.0D;
				if(height > 100.0D) height = 100.0D;

				int top = (int) Math.floor(height);
				int bedrock = rand.nextInt(5);

				for(int y = 0; y < 256; y++) {
					if(y <= bedrock) {
						blocks[index + y] = Blocks.bedrock;
					} else if(y <= top) {
						blocks[index + y] = ModBlocks.moon_rock;
					} else {
						blocks[index + y] = Blocks.air;
					}
				}

				columnHeights[column] = top;
			}
		}
	}

	@Override
	protected void replaceBlocksForBiome(int x, int z, Block[] blocks, byte[] metas, BiomeGenBase[] biomes) {
		for(int localX = 0; localX < 16; localX++) {
			for(int localZ = 0; localZ < 16; localZ++) {
				int worldX = x * 16 + localX;
				int worldZ = z * 16 + localZ;
				int column = localX * 16 + localZ;
				int index = column * 256;
				int top = columnHeights[column];

				MoonCraters.Crater giant = null;
				double giantDistance = Double.MAX_VALUE;

				for(int i = 0; i < chunkGiants.size(); i++) {
					MoonCraters.Crater crater = chunkGiants.get(i);
					double distance = MoonCraters.normalizedDistance(crater, worldX, worldZ);
					if(distance < giantDistance) {
						giantDistance = distance;
						giant = crater;
					}
				}

				if(giant != null) {
					double d = giantDistance
						+ giantLargeNoise.func_151601_a(worldX / 48.0D, worldZ / 48.0D) * 0.06D;

					if(d < 0.5D) {
						for(int y = 0; y < 4; y++) {
							int depth = top - y;
							blocks[index + depth] = ModBlocks.basalt;
						}

						continue;
					}

					if(d < 0.85D) {
						blocks[index + top] = ModBlocks.moon_rock;

						continue;
					}
				}

				blocks[index + top] = ModBlocks.moon_turf;
			}
		}
	}

	@Override
	public BlockMetaBuffer getChunkPrimer(int x, int z) {
		BlockMetaBuffer buffer = super.getChunkPrimer(x, z);
		caves.func_151539_a(this, worldObj, x, z, buffer.blocks);
		meteorites.generate(x, z, buffer.blocks, columnHeights, chunkCraters);
		MoonRegolithDistillate.generate(x, z, buffer.blocks, columnHeights, chunkGiants);
		return buffer;
	}

}
