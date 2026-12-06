package com.hbm.dim.moon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.ChunkProviderCelestial;
import com.hbm.dim.mapgen.MapGenGreg;
import com.hbm.dim.trait.CBT_Terraform;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.NoiseGeneratorPerlin;

public class ChunkProviderMoon extends ChunkProviderCelestial {

	private static final int LAKE_CACHE_LIMIT = 4096;

	private final NoiseGeneratorPerlin hillsLargeNoise;
	private final NoiseGeneratorPerlin hillsMediumNoise;
	private final NoiseGeneratorPerlin hillsSmallNoise;
	private final NoiseGeneratorPerlin hillinessNoise;
	private final NoiseGeneratorPerlin giantLargeNoise;
	private final MoonCraters craters;
	private final MoonMeteorites meteorites;
	private final MapGenGreg caves = new MapGenGreg();
	private final int[] columnHeights = new int[256];
	private int[] lakeSurfaces;
	private final HashMap<Long, Integer> lakeCache = new HashMap<Long, Integer>();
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

	public List<MoonCraters.Crater> getCratersForChunk(int chunkX, int chunkZ) {
		return craters.getCratersForChunk(chunkX, chunkZ);
	}

	public List<MoonCraters.Crater> getGiantsForChunk(int chunkX, int chunkZ) {
		return giantsOf(getCratersForChunk(chunkX, chunkZ));
	}

	private static List<MoonCraters.Crater> giantsOf(List<MoonCraters.Crater> craters) {
		List<MoonCraters.Crater> giants = new ArrayList<MoonCraters.Crater>();

		for(MoonCraters.Crater crater : craters) {
			if(crater.population == MoonCraters.GIANT_POPULATION) giants.add(crater);
		}

		return giants;
	}

	public double giantBasinDistance(List<MoonCraters.Crater> nearby, int worldX, int worldZ) {
		if(nearby.isEmpty()) return Double.MAX_VALUE;

		double giantDistance = Double.MAX_VALUE;

		for(int i = 0; i < nearby.size(); i++) {
			giantDistance = Math.min(giantDistance, MoonCraters.normalizedDistance(nearby.get(i), worldX, worldZ));
		}

		return giantDistance + giantLargeNoise.func_151601_a(worldX / 48.0D, worldZ / 48.0D) * 0.06D;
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
		chunkGiants = giantsOf(chunkCraters);

		for(int localX = 0; localX < 16; localX++) {
			for(int localZ = 0; localZ < 16; localZ++) {
				int worldX = x * 16 + localX;
				int worldZ = z * 16 + localZ;
				int column = localX * 16 + localZ;
				int index = column * 256;
				int top = terrainTop(worldX, worldZ, chunkCraters);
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

	int terrainTop(int worldX, int worldZ, List<MoonCraters.Crater> nearby) {
		double base = getBaseHeight(worldX, worldZ);
		double height = craters.combine(worldX, worldZ, base, nearby);

		if(height < 30.0D) height = 30.0D;
		if(height > 100.0D) height = 100.0D;

		return (int) Math.floor(height);
	}

	public int lakeLevel(MoonCraters.Crater crater) {
		long key = MoonCraters.cacheKey(crater.population, crater.chunkX, crater.chunkZ);
		Integer cached = lakeCache.get(key);
		if(cached != null) return cached.intValue();

		int reach = (int) Math.ceil(crater.radius * crater.outer);
		List<MoonCraters.Crater> nearby = craters.getCratersForArea(crater.x - reach, crater.z - reach, crater.x + reach, crater.z + reach);
		int samples = Math.max(8, (int) (Math.PI * 2.0D * crater.radius));
		int lowest = sampleRing(nearby, crater, samples, 1.0D, Integer.MAX_VALUE);
		lowest = sampleRing(nearby, crater, samples, 1.0D + 1.5D / crater.radius, lowest);

		if(lakeCache.size() >= LAKE_CACHE_LIMIT) lakeCache.clear();
		int level = lowest - 1;
		lakeCache.put(key, level);

		return level;
	}

	private int sampleRing(List<MoonCraters.Crater> nearby, MoonCraters.Crater crater, int samples, double scale, int lowest) {
		for(int i = 0; i < samples; i++) {
			double angle = (double) i / (double) samples * Math.PI * 2.0D;
			double distance = MoonCraters.radiusAt(crater, angle) * scale;
			int worldX = crater.x + (int) Math.round(Math.cos(angle) * distance);
			int worldZ = crater.z + (int) Math.round(Math.sin(angle) * distance);
			int top = terrainTop(worldX, worldZ, nearby);

			if(top < lowest) lowest = top;
		}

		return lowest;
	}

	@Override
	protected void replaceBlocksForBiome(int x, int z, Block[] blocks, byte[] metas, BiomeGenBase[] biomes) {
		MoonTerraform terraform = ((WorldProviderMoon) worldObj.provider).getTerraform();
		lakeSurfaces = terraform.lakeSurface(x, z, chunkCraters, CBT_Terraform.progressOf(worldObj));

		for(int localX = 0; localX < 16; localX++) {
			for(int localZ = 0; localZ < 16; localZ++) {
				int worldX = x * 16 + localX;
				int worldZ = z * 16 + localZ;
				int column = localX * 16 + localZ;
				int index = column * 256;
				int top = columnHeights[column];

				double d = giantBasinDistance(chunkGiants, worldX, worldZ);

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

				if(biomes[localZ * 16 + localX] instanceof BiomeGenMoonTerrestrial && lakeSurfaces[localZ * 16 + localX] <= top) {
					blocks[index + top] = Blocks.grass;

					for(int y = 1; y <= 3; y++) {
						if(blocks[index + top - y] == ModBlocks.moon_rock) blocks[index + top - y] = Blocks.dirt;
					}

					continue;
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

		if(CBT_Terraform.waterOf(worldObj) >= 1.0F) {
			for(int localX = 0; localX < 16; localX++) {
				for(int localZ = 0; localZ < 16; localZ++) {
					int column = localX * 16 + localZ;
					int top = columnHeights[column];
					int surface = lakeSurfaces[localZ * 16 + localX];
					if(surface <= top) continue;

					int index = column * 256;
					if(buffer.blocks[index + top] == Blocks.air) buffer.blocks[index + top] = ModBlocks.moon_turf;

					for(int y = top + 1; y <= surface; y++) {
						if(buffer.blocks[index + y] == Blocks.air) buffer.blocks[index + y] = Blocks.water;
					}
				}
			}
		}

		return buffer;
	}

}
