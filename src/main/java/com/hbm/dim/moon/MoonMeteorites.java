package com.hbm.dim.moon;

import java.util.List;
import java.util.Random;

import com.hbm.blocks.ModBlocks;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

public class MoonMeteorites {

	private static final long METEOR_SALT = 0x6A09E667F3BCC909L;
	private static final int SMALL_CHANCE = 35;
	private static final int BROKEN_CHANCE = 70;

	private final long worldSeed;
	private final Random random = new Random(0L);

	public MoonMeteorites(long worldSeed) {
		this.worldSeed = worldSeed;
	}

	public void generate(int chunkX, int chunkZ, Block[] blocks, int[] columnHeights, List<MoonCraters.Crater> craters) {
		for(int i = 0; i < craters.size(); i++) {
			MoonCraters.Crater crater = craters.get(i);
			random.setSeed(craterSeed(crater));

			boolean large = crater.population != MoonCraters.SMALL_POPULATION;
			if(!large && random.nextInt(100) >= SMALL_CHANCE) {
				continue;
			}

			if(random.nextInt(100) < BROKEN_CHANCE) {
				generateBroken(chunkX, chunkZ, blocks, columnHeights, crater, large);
			} else {
				generateWhole(chunkX, chunkZ, blocks, columnHeights, crater, large);
			}
		}
	}

	private void generateWhole(int chunkX, int chunkZ, Block[] blocks, int[] columnHeights, MoonCraters.Crater crater, boolean large) {
		double scale;

		if(crater.population == MoonCraters.GIANT_POPULATION) {
			scale = 1.0D;
		} else {
			double minRadius = large ? MoonCraters.LARGE_MIN_RADIUS : MoonCraters.SMALL_MIN_RADIUS;
			double maxRadius = large ? MoonCraters.LARGE_MAX_RADIUS : MoonCraters.SMALL_MAX_RADIUS;
			scale = (crater.radius - minRadius) / (maxRadius - minRadius);
		}

		if(scale < 0.0D) scale = 0.0D;
		if(scale > 1.0D) scale = 1.0D;

		double radius = (large ? 4.0D + scale * 2.0D : 1.5D + scale * 1.5D) + (random.nextDouble() - 0.5D) * 0.5D;
		if(radius < 0.8D) radius = 0.8D;
		long seed = random.nextLong();
		boolean treasureCore = random.nextBoolean();

		int offset = (int) Math.round(radius * 0.25D);

		generateSphere(chunkX, chunkZ, blocks, columnHeights, crater.x, crater.z, offset, radius, seed, (x, y, z, effective, distSq) -> {
			double shell = Math.max(0.6D, effective * 0.3D);
			double inner = effective - shell;

			if(distSq > inner * inner) {
				return ModBlocks.block_meteor_cobble;
			}
			if(distSq <= 1.44D) {
				return treasureCore ? ModBlocks.block_meteor_treasure : ModBlocks.block_meteor;
			}
			return ModBlocks.block_meteor;
		});
	}

	private void generateBroken(int chunkX, int chunkZ, Block[] blocks, int[] columnHeights, MoonCraters.Crater crater, boolean large) {
		int count = large ? 10 + random.nextInt(9) : 4 + random.nextInt(5);
		double maxOffset = crater.radius * 0.35D;
		double[] offsetX = new double[count];
		double[] offsetZ = new double[count];
		double[] radii = new double[count];
		Block[] materials = new Block[count];

		for(int i = 0; i < count; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0D;
			double spread = maxOffset * random.nextDouble();
			offsetX[i] = Math.cos(angle) * spread;
			offsetZ[i] = Math.sin(angle) * spread;

			double radius = large ? 1.2D + random.nextDouble() * 1.3D : 0.8D + random.nextDouble() * 1.2D;
			radii[i] = radius;

			int material = random.nextInt(100);
			if(material < 5) {
				materials[i] = ModBlocks.block_meteor;
			} else if(material < 35) {
				materials[i] = ModBlocks.block_meteor_cobble;
			} else {
				materials[i] = ModBlocks.block_meteor_broken;
			}
		}

		long seed = random.nextLong();

		for(int i = 0; i < count; i++) {
			generateFragment(chunkX, chunkZ, blocks, columnHeights, crater.x + offsetX[i], crater.z + offsetZ[i], radii[i], materials[i], seed + i);
		}
	}

	private void generateFragment(int chunkX, int chunkZ, Block[] blocks, int[] columnHeights, double centerX, double centerZ, double radius, Block material, long seed) {
		boolean broken = material == ModBlocks.block_meteor_broken;

		generateSphere(chunkX, chunkZ, blocks, columnHeights, centerX, centerZ, 0, radius, seed, (x, y, z, effective, distSq) -> {
			if(broken && hash(seed ^ 0xD1B54A32D192ED03L, x, y, z) < 0.01D) {
				return ModBlocks.block_meteor_treasure;
			}
			return material;
		});
	}

	private static void generateSphere(int chunkX, int chunkZ, Block[] blocks, int[] columnHeights, double centerX, double centerZ, int yOffset, double radius, long seed, SphereBlock blockAt) {
		int minX = chunkX * 16;
		int minZ = chunkZ * 16;
		int maxX = minX + 15;
		int maxZ = minZ + 15;
		int reach = (int) Math.ceil(radius * 1.3D) + 1;
		int fromX = Math.max(minX, (int) Math.floor(centerX) - reach);
		int toX = Math.min(maxX, (int) Math.floor(centerX) + reach);
		int fromZ = Math.max(minZ, (int) Math.floor(centerZ) - reach);
		int toZ = Math.min(maxZ, (int) Math.floor(centerZ) + reach);

		for(int x = fromX; x <= toX; x++) {
			int localX = x - minX;

			for(int z = fromZ; z <= toZ; z++) {
				int localZ = z - minZ;
				int column = localX * 16 + localZ;
				int centerY = columnHeights[column] + yOffset;

				int fromY = centerY - reach;
				int toY = centerY + reach;
				if(fromY < 1) fromY = 1;
				if(toY > 255) toY = 255;

				for(int y = fromY; y <= toY; y++) {
					double dx = x + 0.5D - centerX;
					double dz = z + 0.5D - centerZ;
					double dy = y + 0.5D - centerY;
					double noise = hash(seed, x, y, z);
					double effective = radius * (0.82D + 0.36D * noise);
					double distSq = dx * dx + dy * dy + dz * dz;

					if(distSq > effective * effective) {
						continue;
					}

					setBlock(blocks, chunkX, chunkZ, x, y, z, blockAt.get(x, y, z, effective, distSq));
				}
			}
		}
	}

	private static void setBlock(Block[] blocks, int chunkX, int chunkZ, int x, int y, int z, Block block) {
		int localX = x - chunkX * 16;
		int localZ = z - chunkZ * 16;
		int index = (localX * 16 + localZ) * 256 + y;
		Block target = blocks[index];

		if(target != Blocks.air && target != ModBlocks.moon_rock && target != ModBlocks.moon_turf && target != ModBlocks.basalt) {
			return;
		}

		blocks[index] = block;
	}

	private long craterSeed(MoonCraters.Crater crater) {
		long seed = worldSeed ^ METEOR_SALT;
		seed ^= (long) crater.population * 0x9E3779B97F4A7C15L;
		seed ^= (long) crater.chunkX * 0xC2B2AE3D27D4EB4FL;
		seed ^= (long) crater.chunkZ * 0x165667B19E3779F9L;
		return seed;
	}

	private static double hash(long seed, int x, int y, int z) {
		long h = seed;
		h ^= (long) x * 0x9E3779B97F4A7C15L;
		h ^= (long) y * 0xC2B2AE3D27D4EB4FL;
		h ^= (long) z * 0x165667B19E3779F9L;
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return (double) (h & 0xFFFFFFL) / (double) 0xFFFFFFL;
	}

	private interface SphereBlock {
		Block get(int x, int y, int z, double effective, double distSq);
	}

}
