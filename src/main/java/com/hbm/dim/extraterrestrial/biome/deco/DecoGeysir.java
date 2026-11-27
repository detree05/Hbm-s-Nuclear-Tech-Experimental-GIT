package com.hbm.dim.extraterrestrial.biome.deco;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.OpenSimplexNoise;

/**
 * Builds a mineral mound around a geyser vent, in the style of the mountain boulders.
 * The mound is a squashed dome of stone/cobble speckled with cyan clay, hollowed by a
 * central shaft so the vent block sits at the summit with air above it.
 */
public class DecoGeysir extends DecoBase {

	private static final int MAX_Y = 254; // Upper height restriction.
	private static final int MIN_RADIUS = 3; // Smallest mound footprint.
	private static final int MAX_RADIUS = 5; // Largest mound footprint.

	public float strengthFactor = 1f; // Higher = more attempts per chunk.
	public int minY = GravLevels.offset(80); // Lower height restriction.
	public int chance = 24; // Higher = more rare.

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		for (int i = 0; i < this.strengthFactor; i++) {
			int x = chunkX + rand.nextInt(16);
			int z = chunkY + rand.nextInt(16);
			int y = world.getHeightValue(x, z);

			if (y < this.minY || y > MAX_Y) continue;
			if (rand.nextInt(this.chance) != 0) continue;

			// Only build on solid, reasonably flat ground so the mound doesn't hang off a cliff.
			if (!world.getBlock(x, y - 1, z).getMaterial().isSolid()) continue;
			if (!isFlatEnough(world, x, y, z)) continue;

			buildMound(world, rand, x, y - 1, z);
		}
	}

	/** Rejects sites where the surrounding ground varies by more than two blocks. */
	private boolean isFlatEnough(World world, int x, int y, int z) {
		for (int dx = -2; dx <= 2; dx += 2) {
			for (int dz = -2; dz <= 2; dz += 2) {
				if (Math.abs(world.getHeightValue(x + dx, z + dz) - y) > 2) return false;
			}
		}
		return true;
	}

	private void buildMound(World world, Random rand, int x, int y, int z) {
		int radius = MIN_RADIUS + rand.nextInt(MAX_RADIUS - MIN_RADIUS + 1);
		int height = radius - 1 + rand.nextInt(2);

		for (int dy = 0; dy <= height; dy++) {
			// Taper the dome towards the summit.
			double layerRadius = radius * (1.0 - (double) dy / (height + 1.0));

			for (int dx = -radius; dx <= radius; dx++) {
				for (int dz = -radius; dz <= radius; dz++) {
					double dist = Math.sqrt(dx * dx + dz * dz);

					// Ragged edge so the mound doesn't read as a perfect cone.
					if (dist > layerRadius + rand.nextDouble() * 0.6) continue;

					// Hollow the central shaft.
					if (dist < 1.0 && dy > 0) {
						world.setBlock(x + dx, y + dy, z + dz, Blocks.air, 0, 2);
						continue;
					}

					int roll = rand.nextInt(10);
					if (roll < 5) {
						world.setBlock(x + dx, y + dy, z + dz, Blocks.stone, 0, 2);
					} else if (roll < 8) {
						world.setBlock(x + dx, y + dy, z + dz, Blocks.cobblestone, 0, 2);
					} else {
						world.setBlock(x + dx, y + dy, z + dz, Blocks.stained_hardened_clay, 9, 2); // cyan
					}
				}
			}
		}

		// Vent at the summit, with clear air above so the tile entity ticks.
		world.setBlock(x, y + height, z, ModBlocks.geysir_water, 0, 3);

		for (int dy = 1; dy <= 3; dy++) {
			world.setBlock(x, y + height + dy, z, Blocks.air, 0, 2);
		}
	}
}
