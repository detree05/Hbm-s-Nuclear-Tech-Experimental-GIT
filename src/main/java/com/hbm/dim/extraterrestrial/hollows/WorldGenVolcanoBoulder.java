package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;

public class WorldGenVolcanoBoulder extends WorldGenerator {

	private static final int MAX_ORIGIN_Y = 40;

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		if (y <= HollowsGenUtil.MIN_Y + 1 || y > MAX_ORIGIN_Y) {
			return false;
		}

		y += 1;

		for (int blob = 0; blob < 3; blob++) {
			int i = rand.nextInt(3);
			int j = rand.nextInt(3);
			int k = rand.nextInt(3);
			float f = (i + j + k) * 0.333F + 0.5F;
			double radius = f * f;

			for (int dy = -j; dy <= j; dy++) {
				for (int dz = -k; dz <= k; dz++) {
					for (int dx = -i; dx <= i; dx++) {
						if (dx * dx + dy * dy + dz * dz > radius) {
							continue;
						}

						int blockX = x + dx;
						int blockY = y + dy;
						int blockZ = z + dz;
						if (blockY < HollowsGenUtil.MIN_Y || blockY > HollowsGenUtil.MAX_Y) {
							continue;
						}

						Block block = world.getBlock(blockX, blockY, blockZ);
						if (block.isLeaves(world, blockX, blockY, blockZ) || block.isWood(world, blockX, blockY, blockZ)) {
							continue;
						}
						boolean ground = GravHollows.isRock(block) || HollowsGenUtil.isSoil(block);
						// Layers run bottom-up, so a cell in open space needs a solid block (or an earlier cell) below it.
						if (!ground && (!HollowsGenUtil.canReplace(world, blockX, blockY, blockZ, HollowsGenUtil.MAX_Y)
							|| !HollowsGenUtil.hasSupport(world, blockX, blockY, blockZ))) {
							continue;
						}

						HollowsGenUtil.placeSolid(world, blockX, blockY, blockZ, ModBlocks.basalt_smooth, 0);
					}
				}
			}

			x += -2 + rand.nextInt(4);
			y -= rand.nextInt(2);
			z += -2 + rand.nextInt(4);
		}

		return true;
	}

}
