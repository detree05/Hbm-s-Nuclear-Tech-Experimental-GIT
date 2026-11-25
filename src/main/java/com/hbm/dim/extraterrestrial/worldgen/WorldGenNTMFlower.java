package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

/**
 * Scatters a patch of one NTM flower type around a seed point. Defers to the block's own canBlockStay
 * rather than vanilla's placement test, so oil-fed types can't land on plain grass.
 */
public class WorldGenNTMFlower extends WorldGenerator {

	private static final int ATTEMPTS = 32;

	private final Block flower;
	private final int meta;

	public WorldGenNTMFlower(Block flower, int meta) {
		this.flower = flower;
		this.meta = meta;
	}

	@Override
	public boolean generate(World world, Random rand, int blockX, int blockY, int blockZ) {
		boolean placed = false;

		for (int i = 0; i < ATTEMPTS; i++) {
			int x = blockX + rand.nextInt(8) - rand.nextInt(8);
			int y = blockY + rand.nextInt(4) - rand.nextInt(4);
			int z = blockZ + rand.nextInt(8) - rand.nextInt(8);

			if (y < 1 || y > 254) continue;

			if (world.isAirBlock(x, y, z) && this.flower.canBlockStay(world, x, y, z)) {
				world.setBlock(x, y, z, this.flower, this.meta, 2);
				placed = true;
			}
		}

		return placed;
	}
}
