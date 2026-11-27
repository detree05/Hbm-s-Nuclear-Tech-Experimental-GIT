package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;

public class WorldGenForestRock extends WorldGenerator {

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		// Their feature scans to the dirt/stone under the origin; environment_scan already
		// stopped on the first non-air, so only an intervening plant moves it down.
		while (y > HollowsGenUtil.MIN_Y + 3) {
			Block below = world.getBlock(x, y - 1, z);
			if (HollowsGenUtil.isSoil(below) || GravHollows.isRock(below)) {
				break;
			}
			y--;
		}

		if (y <= HollowsGenUtil.MIN_Y + 3) {
			return false;
		}

		for (int blob = 0; blob < 3; blob++) {
			int i = rand.nextInt(2);
			int j = rand.nextInt(2);
			int k = rand.nextInt(2);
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
						// Layers run bottom-up, so a cell in open space needs a solid block (or an earlier cell) below it.
						if (!GravHollows.isRock(block) && !HollowsGenUtil.isSoil(block)
							&& !HollowsGenUtil.hasSupport(world, blockX, blockY, blockZ)) {
							continue;
						}

						HollowsGenUtil.placeSolid(world, blockX, blockY, blockZ, ModBlocks.grav_travertine, 0);

						int coverY = blockY + 1;
						if (coverY > HollowsGenUtil.MAX_Y) {
							continue;
						}
						if (dx * dx + (dy + 1) * (dy + 1) + dz * dz > radius
							&& world.isAirBlock(blockX, coverY, blockZ)) {
							world.setBlock(blockX, coverY, blockZ, ModBlocks.grav_travertine_mossy, 0, 2);
						}
					}
				}
			}

			x += -1 + rand.nextInt(2);
			y -= rand.nextInt(2);
			z += -1 + rand.nextInt(2);
		}

		return true;
	}

}
