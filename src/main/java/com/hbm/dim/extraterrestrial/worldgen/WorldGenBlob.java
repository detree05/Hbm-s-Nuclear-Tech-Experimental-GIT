package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;

public class WorldGenBlob extends WorldGenerator {

	private final Block blobBlock;
	private final Block blobBlockAlt; // Speckled through the boulder.
	private final int altChance; // 1-in-N blocks within the boulder use the alt block.
	private final int blobSize;

	public WorldGenBlob(Block b, Block alt, int altChance, int s, Random rand) {
		super(false);
		this.blobBlock = b;
		this.blobBlockAlt = alt;
		this.altChance = altChance;
		this.blobSize = s;

		// RTG's 1-in-cobblestoneBoulderChance roll for cobble boulders (chance 1, so it always passes).
		// Kept only because it is part of the world's random sequence.
		if (b == Blocks.mossy_cobblestone || b == Blocks.cobblestone) {
			rand.nextInt(1);
		}
	}

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		while (true) {
			if (y > 3) {
				label63: {
					if (!world.isAirBlock(x, y - 1, z)) {
						Block block = world.getBlock(x, y - 1, z);

						if (ModBlocks.isGrass(block) || block == Blocks.dirt
							|| block == Blocks.stone
							|| block == Blocks.gravel
							|| block == Blocks.sand) {
							break label63;
						}
					}

					--y;
					continue;
				}
			}

			if (y <= 3) {
				return false;
			}

			int k2 = this.blobSize;

			// Radius at least 1: at 0 a pass can emit a single block, which reads as a solid-colour boulder.
			for (int l = 0; k2 >= 0 && l < 3; ++l) {
				int i1 = Math.max(k2 + rand.nextInt(2), 1);
				int j1 = Math.max(k2 + rand.nextInt(2), 1);
				int k1 = Math.max(k2 + rand.nextInt(2), 1);
				float f = (float) (i1 + j1 + k1) * 0.333F + 0.5F;

				for (int l1 = x - i1; l1 <= x + i1; ++l1) {
					for (int i2 = z - k1; i2 <= z + k1; ++i2) {
						for (int j2 = y - j1; j2 <= y + j1; ++j2) {
							float f1 = (float) (l1 - x);
							float f2 = (float) (i2 - z);
							float f3 = (float) (j2 - y);

							if (f1 * f1 + f2 * f2 + f3 * f3 <= f * f) {
								if (rand.nextInt(this.altChance) == 0) {
									world.setBlock(l1, j2, i2, this.blobBlockAlt, 0, 2);
								} else {
									world.setBlock(l1, j2, i2, this.blobBlock, 0, 2);
								}
							}
						}
					}
				}

				x += -(k2 + 1) + rand.nextInt(2 + k2 * 2);
				z += -(k2 + 1) + rand.nextInt(2 + k2 * 2);
				y += 0 - rand.nextInt(2);

				// The drift ignores terrain, so a pass that wanders off a ledge would hang in the air.
				int ground = surfaceY(world, x, y, z);
				if (y - ground > 2) break; // Dropped off a cliff; leave the rest of the boulder unplaced.
				y = Math.min(y, ground);
			}

			return true;
		}
	}

	/** First y at or below the given one whose block below is solid. */
	private static int surfaceY(World world, int x, int y, int z) {
		while (y > 3 && world.isAirBlock(x, y - 1, z)) --y;
		return y;
	}
}
