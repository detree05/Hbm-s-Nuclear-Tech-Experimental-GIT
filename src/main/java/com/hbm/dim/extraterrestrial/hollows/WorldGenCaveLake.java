package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;

public class WorldGenCaveLake extends WorldGenerator {

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		// Centre the 16x16 box on the origin like vanilla WorldGenLakes, so it stays inside the
		// chunks loaded during populate.
		x -= 8;
		z -= 8;

		while (y > HollowsGenUtil.MIN_Y && world.isAirBlock(x, y, z)) {
			y--;
		}
		if (y <= HollowsGenUtil.MIN_Y) {
			return false;
		}

		// Their lake is placed at the floor block found by environment_scan; the vanilla shape
		// then works four blocks down, hence the offset here.
		y -= 4;

		if (y < HollowsGenUtil.MIN_Y || y + 7 > HollowsGenUtil.MAX_Y) {
			return false;
		}

		boolean[] blob = new boolean[2048];
		int ellipsoids = rand.nextInt(4) + 4;

		for (int i = 0; i < ellipsoids; i++) {
			double d0 = rand.nextDouble() * 6.0D + 3.0D;
			double d1 = rand.nextDouble() * 4.0D + 2.0D;
			double d2 = rand.nextDouble() * 6.0D + 3.0D;
			double d3 = rand.nextDouble() * (16.0D - d0 - 2.0D) + 1.0D + d0 / 2.0D;
			double d4 = rand.nextDouble() * (8.0D - d1 - 4.0D) + 2.0D + d1 / 2.0D;
			double d5 = rand.nextDouble() * (16.0D - d2 - 2.0D) + 1.0D + d2 / 2.0D;

			for (int j = 1; j < 15; j++) {
				for (int k = 1; k < 15; k++) {
					for (int l = 1; l < 7; l++) {
						double d6 = ((double) j - d3) / (d0 / 2.0D);
						double d7 = ((double) l - d4) / (d1 / 2.0D);
						double d8 = ((double) k - d5) / (d2 / 2.0D);
						double d9 = d6 * d6 + d7 * d7 + d8 * d8;

						if (d9 < 1.0D) {
							blob[(j * 16 + k) * 8 + l] = true;
						}
					}
				}
			}
		}

		// Nothing may stand on, hang from or grow out of the cells the lake carves: a tree, boulder or amethyst
		// in those columns would be left in mid-air, so such a spot is abandoned.
		// Validate the whole shape before touching the world.
		for (int a = 0; a < 16; a++) {
			for (int b = 0; b < 16; b++) {
				if (carvedTop(blob, a, b) >= 0) {
					for (int c = 4; c < 8; c++) {
						Block block = world.getBlock(x + a, y + c, z + b);
						if (block.getMaterial().isSolid() && !GravHollows.isRock(block) && !HollowsGenUtil.isSoil(block)) {
							return false;
						}
					}
				}

				for (int c = 0; c < 8; c++) {
					if (!isEdge(blob, a, b, c)) continue;

					Block block = world.getBlock(x + a, y + c, z + b);
					if (c >= 4 && block.getMaterial().isLiquid()) {
						return false;
					}
					if (c < 4 && !block.getMaterial().isSolid() && block != Blocks.water) {
						return false;
					}
				}
			}
		}

		// Lower half is water, upper half is air, exactly like the vanilla lake.
		for (int a = 0; a < 16; a++) {
			for (int b = 0; b < 16; b++) {
				for (int c = 0; c < 8; c++) {
					if (!blob[(a * 16 + b) * 8 + c]) continue;

					Block fluid = c < 4 ? Blocks.water : Blocks.air;
					world.setBlock(x + a, y + c, z + b, fluid, 0, 2);
				}
			}
		}

		// Plants that stood on, or hung from, the cells just carved would be left in mid-air.
		for (int a = 0; a < 16; a++) {
			for (int b = 0; b < 16; b++) {
				int top = carvedTop(blob, a, b);
				if (top < 0) continue;

				for (int plantY = y + top + 1; HollowsGenUtil.isLoose(world.getBlock(x + a, plantY, z + b)); plantY++) {
					world.setBlock(x + a, plantY, z + b, Blocks.air, 0, 2);
				}
			}
		}

		// Turn cave soil under the upper air cells into loam grass, as their shore rule does.
		for (int a = 0; a < 16; a++) {
			for (int b = 0; b < 16; b++) {
				for (int c = 4; c < 8; c++) {
					if (!blob[(a * 16 + b) * 8 + c]) continue;

					int soilY = y + c - 1;
					if (soilY < HollowsGenUtil.MIN_Y) continue;

					if (HollowsGenUtil.isSoil(world.getBlock(x + a, soilY, z + b))
						&& world.isAirBlock(x + a, y + c, z + b)) {
						world.setBlock(x + a, soilY, z + b, ModBlocks.grav_cave_loam_grass, 0, 2);
					}
				}
			}
		}

		// Their barrier, packed mud in 1.20, is grav_cave_loam here.
		for (int a = 0; a < 16; a++) {
			for (int b = 0; b < 16; b++) {
				for (int c = 0; c < 8; c++) {
					if (!isEdge(blob, a, b, c)) continue;

					if (c < 4 || rand.nextInt(2) != 0) {
						if (world.getBlock(x + a, y + c, z + b).getMaterial().isSolid()) {
							world.setBlock(x + a, y + c, z + b, ModBlocks.grav_cave_loam, 0, 2);
						}
					}
				}
			}
		}

		return true;
	}

	/** Highest air cell the lake carves in this column, or -1 when only water is placed there. */
	private int carvedTop(boolean[] blob, int a, int b) {
		for (int c = 7; c >= 4; c--) {
			if (blob[(a * 16 + b) * 8 + c]) return c;
		}

		return -1;
	}

	private boolean isEdge(boolean[] blob, int x, int y, int z) {
		return !blob[(x * 16 + y) * 8 + z]
			&& (x < 15 && blob[((x + 1) * 16 + y) * 8 + z]
				|| x > 0 && blob[((x - 1) * 16 + y) * 8 + z]
				|| y < 15 && blob[(x * 16 + y + 1) * 8 + z]
				|| y > 0 && blob[(x * 16 + y - 1) * 8 + z]
				|| z < 7 && blob[(x * 16 + y) * 8 + z + 1]
				|| z > 0 && blob[(x * 16 + y) * 8 + z - 1]);
	}

}
