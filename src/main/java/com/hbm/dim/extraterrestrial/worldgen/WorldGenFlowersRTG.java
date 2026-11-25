package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

/** A single rose or dandelion, as RTG's default flower list (red_flower meta 0, or 9 for the yellow flower). */
public class WorldGenFlowersRTG extends WorldGenerator {

	private static final int[] FLOWERS = { 0, 9 };

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		int randomFlower = FLOWERS[rand.nextInt(FLOWERS.length)];
		int j1 = y + rand.nextInt(4) - rand.nextInt(4);

		if (randomFlower == 9) {
			if (world.isAirBlock(x, j1, z) && (!world.provider.hasNoSky || j1 < 255)
				&& Blocks.yellow_flower.canBlockStay(world, x, j1, z)) {
				world.setBlock(x, j1, z, Blocks.yellow_flower, 0, 0);
			}
		} else {
			if (world.isAirBlock(x, j1, z) && (!world.provider.hasNoSky || j1 < 255)
				&& Blocks.red_flower.canBlockStay(world, x, j1, z)) {
				world.setBlock(x, j1, z, Blocks.red_flower, randomFlower, 0);
			}
		}

		return true;
	}
}
