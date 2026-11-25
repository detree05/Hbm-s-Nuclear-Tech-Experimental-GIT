package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockBigLilypad;

/**
 * Big lily pads: 2x2 clusters of one colour on still water. A cluster is placed only where all four
 * columns qualify, since a partial cluster reads as a rendering fault rather than a plant.
 */
public class WorldGenBigLilypad extends WorldGenerator {

	private static final int ATTEMPTS = 3;

	/**
	 * Places at most one cluster: the attempts are retries for finding open water, not a scatter. A big
	 * pad is meant to be an occasional landmark on a pond, so seeding several per call floods the water.
	 */
	@Override
	public boolean generate(World world, Random rand, int blockX, int blockY, int blockZ) {
		for (int i = 0; i < ATTEMPTS; i++) {
			int x = blockX + rand.nextInt(8) - rand.nextInt(8);
			int z = blockZ + rand.nextInt(8) - rand.nextInt(8);

			int y = findWaterSurface(world, x, blockY, z);
			if (y == -1) continue;

			// One colour per cluster, or the quadrants won't read as one pad.
			int color = rand.nextInt(BlockBigLilypad.COLOR_COUNT);

			if (placeCluster(world, x, y, z, color)) return true;
		}

		return false;
	}

	private boolean placeCluster(World world, int x, int y, int z, int color) {
		for (int dx = 0; dx < 2; dx++) {
			for (int dz = 0; dz < 2; dz++) {
				if (!canPlaceAt(world, x + dx, y, z + dz)) return false;
			}
		}

		for (int dx = 0; dx < 2; dx++) {
			for (int dz = 0; dz < 2; dz++) {
				// nw, ne, sw, se, matching the texture split.
				int quadrant = (dz << 1) | dx;
				world.setBlock(x + dx, y, z + dz, ModBlocks.plant_big_lilypad,
					BlockBigLilypad.metaFor(color, quadrant), 2);
			}
		}

		return true;
	}

	private boolean canPlaceAt(World world, int x, int y, int z) {
		return world.isAirBlock(x, y, z) && BlockBigLilypad.canRestOn(world, x, y - 1, z);
	}

	/** @return first air Y with still water directly under it, or -1 if this column has no surface. */
	private int findWaterSurface(World world, int x, int seedY, int z) {
		int top = Math.min(seedY + 4, 254);
		int bottom = Math.max(seedY - 6, 1);

		for (int y = top; y >= bottom; y--) {
			Block below = world.getBlock(x, y - 1, z);

			// Still water only: on a flowing pond edge the pad would drop on update.
			if (below == Blocks.water && world.getBlockMetadata(x, y - 1, z) == 0 && world.isAirBlock(x, y, z)) {
				return y;
			}
		}

		return -1;
	}
}
