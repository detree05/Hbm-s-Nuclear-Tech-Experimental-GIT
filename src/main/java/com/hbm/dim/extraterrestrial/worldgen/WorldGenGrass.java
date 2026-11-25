package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

public class WorldGenGrass extends WorldGenerator {

	private final Block block;
	private final int metadata;

	public WorldGenGrass(Block b, int m) {
		block = b;
		metadata = m;
	}

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		while (y > 0) {
			if (!world.isAirBlock(x, y, z) || world.getBlock(x, y, z)
				.isLeaves(world, x, y, z)) {
				break;
			}
			y--;
		}

		int j1 = y + rand.nextInt(4) - rand.nextInt(4);

		if (block == Blocks.double_plant) {
			if (world.isAirBlock(x, j1, z) && j1 < 254 && Blocks.double_plant.canPlaceBlockAt(world, x, j1, z)) {
				Blocks.double_plant.func_149889_c(world, x, j1, z, metadata, 0);
			}
		} else {
			if (world.isAirBlock(x, j1, z) && block.canBlockStay(world, x, j1, z)) {
				world.setBlock(x, j1, z, block, metadata, 0);
			}
		}

		return true;
	}
}
