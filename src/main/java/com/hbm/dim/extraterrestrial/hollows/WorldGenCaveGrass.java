package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.hbm.blocks.ModBlocks;

public class WorldGenCaveGrass {

	private static final int TRIES = 12;
	private static final int XZ_SPREAD = 7;
	private static final int Y_SPREAD = 3;

	public boolean generate(World world, Random rand, int centerX, int centerY, int centerZ) {
		boolean placed = false;

		for (int i = 0; i < TRIES; i++) {
			int x = centerX + rand.nextInt(XZ_SPREAD * 2 + 1) - XZ_SPREAD;
			int y = centerY + rand.nextInt(Y_SPREAD * 2 + 1) - Y_SPREAD;
			int z = centerZ + rand.nextInt(XZ_SPREAD * 2 + 1) - XZ_SPREAD;

			if (place(world, rand, x, y, z)) {
				placed = true;
			}
		}

		return placed;
	}

	private boolean place(World world, Random rand, int x, int y, int z) {
		if (y < HollowsGenUtil.MIN_Y || y > HollowsGenUtil.MAX_Y) {
			return false;
		}
		if (!world.isAirBlock(x, y, z)) {
			return false;
		}

		Block below = world.getBlock(x, y - 1, z);
		if (!HollowsGenUtil.isSoil(below)) {
			return false;
		}

		int pick = rand.nextInt(37);

		if (pick < 8) {
			world.setBlock(x, y, z, Blocks.tallgrass, 1, 2);
			return true;
		}
		if (pick < 28) {
			world.setBlock(x, y, z, Blocks.tallgrass, 2, 2);
			return true;
		}
		if (pick < 33) {
			if (y + 1 > HollowsGenUtil.MAX_Y || !world.isAirBlock(x, y + 1, z)) {
				return false;
			}
			Blocks.double_plant.func_149889_c(world, x, y, z, 3, 2);
			return true;
		}

		if (y + 1 > HollowsGenUtil.MAX_Y || !world.isAirBlock(x, y + 1, z)) {
			return false;
		}
		world.setBlock(x, y, z, ModBlocks.curly_fern, 0, 2);
		world.setBlock(x, y + 1, z, ModBlocks.curly_fern, 8, 2);
		return true;
	}

}
