package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockHibiscus.EnumHibiscusType;

/** Scatters a hibiscus patch, rolling the colour per flower as the Eido-Flora original does. */
public class WorldGenHibiscus extends WorldGenerator {

	private static final int VARIANTS = EnumHibiscusType.values().length;

	private static final int ATTEMPTS = 32;

	@Override
	public boolean generate(World world, Random rand, int blockX, int blockY, int blockZ) {
		boolean placed = false;

		for (int i = 0; i < ATTEMPTS; i++) {
			int x = blockX + rand.nextInt(8) - rand.nextInt(8);
			int y = blockY + rand.nextInt(4) - rand.nextInt(4);
			int z = blockZ + rand.nextInt(8) - rand.nextInt(8);

			if (y < 1 || y > 254) continue;

			if (world.isAirBlock(x, y, z) && ModBlocks.plant_hibiscus.canBlockStay(world, x, y, z)) {
				world.setBlock(x, y, z, ModBlocks.plant_hibiscus, rand.nextInt(VARIANTS), 2);
				placed = true;
			}
		}

		return placed;
	}
}
