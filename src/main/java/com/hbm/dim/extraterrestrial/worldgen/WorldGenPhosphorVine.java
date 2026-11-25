package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.BlockExtraterrestrialVine;
import com.hbm.blocks.ModBlocks;

/**
 * Hanging vines dangling from tree canopies. BlockHangingVine anchors upwards, so these hang straight
 * down from leaves rather than clinging to trunk sides like vanilla vines.
 */
public class WorldGenPhosphorVine extends WorldGenerator {

	private final int minLength;
	private final int maxLength;
	private final int attempts;

	public WorldGenPhosphorVine(int minLength, int maxLength, int attempts) {
		this.minLength = minLength;
		this.maxLength = maxLength;
		this.attempts = attempts;
	}

	@Override
	public boolean generate(World world, Random rand, int blockX, int blockY, int blockZ) {
		boolean placed = false;

		for (int i = 0; i < this.attempts; i++) {
			int x = blockX + rand.nextInt(8) - rand.nextInt(8);
			int z = blockZ + rand.nextInt(8) - rand.nextInt(8);

			int y = findCanopyUnderside(world, x, blockY, z);
			if (y == -1) continue;

			int length = this.minLength;
			if (this.maxLength > this.minLength) {
				length += rand.nextInt(this.maxLength - this.minLength + 1);
			}

			// Extraterrestrial canopies get their own glowing blue vines, anything else keeps the phosphor ones
			Block vine = BlockExtraterrestrialVine.growsOn(world.getBlock(x, y + 1, z)) ? ModBlocks.extraterrestrial_vine_glowing : ModBlocks.vine_phosphor;

			for (int j = 0; j < length; j++) {
				int vineY = y - j;
				if (vineY < 1 || !world.isAirBlock(x, vineY, z)) break;

				world.setBlock(x, vineY, z, vine, 0, 2);
				placed = true;
			}
		}

		return placed;
	}

	/**
	 * First air block sitting under foliage. Matches leaves and wood explicitly rather than isSideSolid,
	 * which reports leaves as non-solid whenever fancy graphics are on.
	 */
	private int findCanopyUnderside(World world, int x, int seedY, int z) {
		int top = Math.min(seedY + 2, 254);
		int bottom = Math.max(seedY - 16, 2);

		for (int y = top; y >= bottom; y--) {
			if (!world.isAirBlock(x, y, z)) continue;

			Material above = world.getBlock(x, y + 1, z).getMaterial();

			if (above == Material.leaves || above == Material.wood) {
				return y;
			}
		}

		return -1;
	}
}
