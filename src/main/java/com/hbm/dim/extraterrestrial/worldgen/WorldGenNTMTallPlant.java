package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

/**
 * Scatters a patch of one two-block NTM plant around a seed point. The upper half is meta + 8 and both
 * halves must be written together, or the stalk gets demoted back to a plant_flower on the next update.
 */
public class WorldGenNTMTallPlant extends WorldGenerator {

	private static final int ATTEMPTS = 24;

	private final Block plant;
	private final int meta;

	public WorldGenNTMTallPlant(Block plant, int meta) {
		this.plant = plant;
		this.meta = meta;
	}

	@Override
	public boolean generate(World world, Random rand, int blockX, int blockY, int blockZ) {
		boolean placed = false;

		for (int i = 0; i < ATTEMPTS; i++) {
			int x = blockX + rand.nextInt(8) - rand.nextInt(8);
			int y = blockY + rand.nextInt(4) - rand.nextInt(4);
			int z = blockZ + rand.nextInt(8) - rand.nextInt(8);

			if (y < 1 || y > 253) continue;

			// canBlockStay reads meta at the target, still air (0) here, so it tests as a lower half --
			// the only public route to the soil check, as canPlaceBlockOn is protected.
			if (!world.isAirBlock(x, y, z) || !world.isAirBlock(x, y + 1, z)) continue;
			if (!this.plant.canBlockStay(world, x, y, z)) continue;

			world.setBlock(x, y, z, this.plant, this.meta, 2);
			world.setBlock(x, y + 1, z, this.plant, this.meta + 8, 2);
			placed = true;
		}

		return placed;
	}
}
