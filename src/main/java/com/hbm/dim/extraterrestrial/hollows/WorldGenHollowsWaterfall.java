package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.hbm.dim.extraterrestrial.biome.BiomeGenBaseGrav;

// Two static falls for the hollows. The roof-reservoir variant carves a small reservoir up into the
// roof and feeds a falling sheet that lands in an underground lake at the tier's water level; the
// ocean-fed variant opens a shaft from the cave ceiling through the roof into the ocean above and
// pours that water down into a micro lake at whatever height it sits. Both only spawn where every
// column of the sheet ends on still lake water with air above, and where the lake is wide enough
// around the fall and at least two blocks deep under the landing columns. Every block is written
// with flag 2 (no block update), and the falling sheet is still water with falling metadata:
// flowing water would schedule a tick in onBlockAdded. Checks run before the first write; a failed
// spot is abandoned without touching the world.
public class WorldGenHollowsWaterfall {

	private static final int MIN_Y = 5;
	private static final int MIN_DROP = 20;
	private static final int OCEAN_MIN_DROP = 8;
	private static final int ATTEMPTS = 24;

	public boolean generate(World world, Random rand, int baseX, int baseZ) {
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			if (tryGenerate(world, rand, baseX, baseZ)) return true;
		}

		return false;
	}

	private boolean tryGenerate(World world, Random rand, int baseX, int baseZ) {
		boolean alongX = rand.nextBoolean();
		int width = 2 + rand.nextInt(3);
		int centerX = baseX + 5 + rand.nextInt(6);
		int centerZ = baseZ + 5 + rand.nextInt(6);
		int half = (width - 1) / 2;
		int rowStartX = alongX ? centerX - half : centerX;
		int rowStartZ = alongX ? centerZ : centerZ - half;

		int[] ceilings = new int[width];
		int floor = -1;

		for (int i = 0; i < width; i++) {
			int x = alongX ? rowStartX + i : centerX;
			int z = alongX ? centerZ : rowStartZ + i;

			int ceiling = findCeiling(world, x, z);
			if (ceiling < 0) return false;
			if (!roofIsSolid(world, x, ceiling, z)) return false;

			int columnFloor = findDropFloor(world, x, ceiling, z);
			if (columnFloor < 0) return false;
			if (floor < 0) floor = columnFloor;
			else if (floor != columnFloor) return false;

			ceilings[i] = ceiling;
		}

		if (floor <= MIN_Y - 1) return false;

		int depth = 1 + rand.nextInt(2);
		for (int i = 0; i < width; i++) {
			int capacity = GravHollows.CEILING_CAP + 1 - ceilings[i];
			if (capacity < depth) depth = capacity;
		}
		if (depth < 1) return false;

		if (!canCarveReservoir(world, alongX, rowStartX, rowStartZ, width, ceilings, centerX, centerZ, depth)) return false;

		int radius = width / 2 + 2;

		// Validate the whole lake surface before writing anything, so a bad spot leaves no half-built fall.
		for (int dz = -radius; dz <= radius; dz++) {
			for (int dx = -radius; dx <= radius; dx++) {
				if (dx * dx + dz * dz > radius * radius) continue;

				if (!isLakeSurface(world, centerX + dx, centerZ + dz, floor)) return false;
			}
		}

		// The sheet has to land on open lake water, not a puddle at the shore.
		for (int i = 0; i < width; i++) {
			int x = alongX ? rowStartX + i : centerX;
			int z = alongX ? centerZ : rowStartZ + i;
			if (!isLakeSurface(world, x, z, floor)) return false;
			if (!isLakeDepth(world, x, z, floor)) return false;
		}

		for (int i = 0; i < width; i++) {
			int x = alongX ? rowStartX + i : centerX;
			int z = alongX ? centerZ : rowStartZ + i;

			for (int level = 0; level < depth; level++) {
				world.setBlock(x, ceilings[i] + level, z, Blocks.water, 0, 2);
			}
		}

		for (int i = 0; i < width; i++) {
			int x = alongX ? rowStartX + i : centerX;
			int z = alongX ? centerZ : rowStartZ + i;

			for (int y = ceilings[i] - 1; y >= floor + 1; y--) {
				world.setBlock(x, y, z, Blocks.water, 8, 2);
			}
		}

		return true;
	}

	public boolean generateOceanFed(World world, Random rand, int baseX, int baseZ) {
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			if (tryGenerateOceanFed(world, rand, baseX, baseZ)) return true;
		}

		return false;
	}

	private boolean tryGenerateOceanFed(World world, Random rand, int baseX, int baseZ) {
		int size = 1 + rand.nextInt(2);
		int startX = baseX + 5 + rand.nextInt(6);
		int startZ = baseZ + 5 + rand.nextInt(6);

		int[] ceilings = new int[size * size];
		int[] oceans = new int[size * size];
		int surface = -1;

		for (int dz = 0; dz < size; dz++) {
			for (int dx = 0; dx < size; dx++) {
				int x = startX + dx;
				int z = startZ + dz;
				int index = dz * size + dx;

				if (world.getBiomeGenForCoords(x, z) != BiomeGenBaseGrav.gravOcean) return false;

				int ceiling = findCeiling(world, x, z);
				if (ceiling < 0) return false;

				int ocean = findOceanAbove(world, x, ceiling, z);
				if (ocean < 0) return false;

				int columnSurface = findLakeBelow(world, x, ceiling, z);
				if (columnSurface < 0) return false;
				if (surface < 0) surface = columnSurface;
				else if (surface != columnSurface) return false;

				if (!isLakeDepth(world, x, z, surface)) return false;

				// The roof shaft has to be watertight, or the sea would drain into nearby caves.
				for (int y = ceiling; y < ocean; y++) {
					if (!isShaftWall(world, x - 1, y, z) || !isShaftWall(world, x + 1, y, z) || !isShaftWall(world, x, y, z - 1) || !isShaftWall(world, x, y, z + 1)) return false;
				}

				ceilings[index] = ceiling;
				oceans[index] = ocean;
			}
		}

		// Validate the lake surface and the ring around the footprint before writing anything, so a
		// bad spot leaves no half-built fall.
		for (int dz = -1; dz <= size; dz++) {
			for (int dx = -1; dx <= size; dx++) {
				if (!isLakeSurface(world, startX + dx, startZ + dz, surface)) return false;
			}
		}

		for (int dz = 0; dz < size; dz++) {
			for (int dx = 0; dx < size; dx++) {
				int x = startX + dx;
				int z = startZ + dz;
				int index = dz * size + dx;

				for (int y = ceilings[index]; y < oceans[index]; y++) {
					world.setBlock(x, y, z, Blocks.water, 0, 2);
				}

				for (int y = ceilings[index] - 1; y >= surface + 1; y--) {
					world.setBlock(x, y, z, Blocks.water, 8, 2);
				}
			}
		}

		return true;
	}

	// The first still ocean water found above the ceiling. Everything on the way up has to be rock
	// or the sand and gravel of the sea floor; any cave, flowing water or other gap rejects the spot.
	private int findOceanAbove(World world, int x, int ceiling, int z) {
		for (int y = ceiling + 1; y < 256; y++) {
			if (!world.blockExists(x, y, z)) return -1;

			Block block = world.getBlock(x, y, z);
			if (block == Blocks.water) {
				if (world.getBlockMetadata(x, y, z) != 0) return -1;
				return y;
			}
			if (block != Blocks.sand && block != Blocks.gravel && !GravHollows.isRock(block)) return -1;
		}

		return -1;
	}

	// The first block below the ceiling has to be the lake surface itself: still source water with
	// air above, at whatever height this micro lake sits. Rock, grass, flowing water or lava reject.
	private int findLakeBelow(World world, int x, int ceiling, int z) {
		for (int y = ceiling - 1; y >= MIN_Y; y--) {
			if (!world.blockExists(x, y, z)) return -1;

			Block block = world.getBlock(x, y, z);
			if (block == Blocks.air) continue;
			if (ceiling - y - 1 < OCEAN_MIN_DROP) return -1;
			if (block != Blocks.water || world.getBlockMetadata(x, y, z) != 0) return -1;
			return y;
		}

		return -1;
	}

	private boolean isShaftWall(World world, int x, int y, int z) {
		if (!world.blockExists(x, y, z)) return false;

		Block block = world.getBlock(x, y, z);
		if (block == Blocks.water) return world.getBlockMetadata(x, y, z) == 0;
		return block.getMaterial().isSolid();
	}

	private boolean canCarveReservoir(World world, boolean alongX, int rowStartX, int rowStartZ, int width,
		int[] ceilings, int centerX, int centerZ, int depth) {
		for (int i = 0; i < width; i++) {
			int x = alongX ? rowStartX + i : centerX;
			int z = alongX ? centerZ : rowStartZ + i;
			int ceiling = ceilings[i];

			for (int level = 0; level < depth; level++) {
				int y = ceiling + level;
				if (y > GravHollows.CEILING_CAP + 1) return false;
				if (!GravHollows.isRock(world.getBlock(x, y, z))) return false;

				int sideX1 = alongX ? x : x - 1;
				int sideZ1 = alongX ? z - 1 : z;
				int sideX2 = alongX ? x : x + 1;
				int sideZ2 = alongX ? z + 1 : z;
				if (!GravHollows.isRock(world.getBlock(sideX1, y, sideZ1))) return false;
				if (!GravHollows.isRock(world.getBlock(sideX2, y, sideZ2))) return false;

				int endX1 = alongX ? rowStartX - 1 : x;
				int endZ1 = alongX ? z : rowStartZ - 1;
				int endX2 = alongX ? rowStartX + width : x;
				int endZ2 = alongX ? z : rowStartZ + width;
				if (!GravHollows.isRock(world.getBlock(endX1, y, endZ1))) return false;
				if (!GravHollows.isRock(world.getBlock(endX2, y, endZ2))) return false;
			}

			if (!GravHollows.isRock(world.getBlock(x, ceiling + depth, z))) return false;
		}

		return true;
	}

	private int findCeiling(World world, int x, int z) {
		for (int y = GravHollows.CEILING_CAP + 1; y > MIN_Y; y--) {
			if (!world.blockExists(x, y, z)) return -1;
			if (!GravHollows.isRock(world.getBlock(x, y, z))) continue;
			if (world.getBlock(x, y - 1, z) != Blocks.air) continue;
			return y;
		}

		return -1;
	}

	// The first non-air block under the ceiling has to be the lake surface itself: still source water
	// at the tier's water level. Rock, grass, flowing water or lava all reject the spot.
	private int findDropFloor(World world, int x, int ceiling, int z) {
		for (int y = ceiling - 1; y >= MIN_Y; y--) {
			if (!world.blockExists(x, y, z)) return -1;

			Block block = world.getBlock(x, y, z);
			if (block == Blocks.air) continue;
			if (ceiling - y - 1 < MIN_DROP) return -1;
			if (y != GravHollows.WATER_LEVEL) return -1;
			if (block != Blocks.water || world.getBlockMetadata(x, y, z) != 0) return -1;
			return y;
		}

		return -1;
	}

	private boolean isLakeSurface(World world, int x, int z, int surface) {
		if (!world.blockExists(x, surface, z)) return false;
		if (world.getBlock(x, surface, z) != Blocks.water) return false;
		if (world.getBlockMetadata(x, surface, z) != 0) return false;
		if (!world.blockExists(x, surface + 1, z)) return false;
		return world.getBlock(x, surface + 1, z) == Blocks.air;
	}

	private boolean isLakeDepth(World world, int x, int z, int surface) {
		if (surface - 1 < MIN_Y) return false;
		if (!world.blockExists(x, surface - 1, z)) return false;
		return world.getBlock(x, surface - 1, z) == Blocks.water
			&& world.getBlockMetadata(x, surface - 1, z) == 0;
	}

	// A reservoir in the roof must have rock above it and no sea within reach, or it would leak out.
	private boolean roofIsSolid(World world, int x, int y, int z) {
		for (int i = 1; i <= 8; i++) {
			Block above = world.getBlock(x, y + i, z);
			if (above.getMaterial().isLiquid()) return false;
			if (i <= 3 && !above.getMaterial().isSolid()) return false;
		}

		return true;
	}
}
