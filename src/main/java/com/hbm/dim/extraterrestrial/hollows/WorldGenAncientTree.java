package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

public class WorldGenAncientTree extends WorldGenerator {

	protected final int maxY;

	public WorldGenAncientTree(int maxY) {
		this.maxY = maxY;
	}

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		int height = 3 + rand.nextInt(4);

		if (!checkCanTreePlace(world, x, y, z, height)) {
			return false;
		}

		int[][] directions = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

		for (int[] direction : directions) {
			int rootHeight = rand.nextInt(2);
			for (int i = 0; i < rootHeight; i++) {
				if (HollowsGenUtil.hasSupport(world, x + direction[0], y + i, z + direction[1])) {
					HollowsGenUtil.placeLog(world, x + direction[0], y + i, z + direction[1], maxY);
				}
			}

			int canopyY = y + height;
			int branchOut = 1 + rand.nextInt(2);
			int branchUp = 1;

			for (int i = 1; i <= branchOut; i++) {
				HollowsGenUtil.placeLog(world, x + direction[0] * i, canopyY, z + direction[1] * i, maxY);
			}
			for (int i = 0; i <= branchUp + 1; i++) {
				HollowsGenUtil.placeLog(world, x + direction[0] * (branchOut + 1), canopyY + i,
					z + direction[1] * (branchOut + 1), maxY);
			}

			HollowsGenUtil.placeLeafOrb(world, rand, x + direction[0] * branchOut, canopyY + branchUp + 2,
				z + direction[1] * branchOut, 2 + rand.nextInt(2), 4 + rand.nextInt(2),
				2 + rand.nextInt(2), 7.0F, maxY);
		}

		for (int i = 0; i <= height; i++) {
			HollowsGenUtil.placeLog(world, x, y + i, z, maxY);
		}

		return true;
	}

	private boolean checkCanTreePlace(World world, int x, int y, int z, int height) {
		if (!HollowsGenUtil.isSoil(world.getBlock(x, y - 1, z))) {
			return false;
		}

		for (int i = 0; i < height; i++) {
			if (!HollowsGenUtil.canReplace(world, x, y + i, z, maxY)) {
				return false;
			}
		}

		int topY = y + height;
		for (int dy = -1; dy <= 3; dy++) {
			for (int dz = -3; dz <= 3; dz++) {
				for (int dx = -3; dx <= 3; dx++) {
					if (!HollowsGenUtil.canReplace(world, x + dx, topY + dy, z + dz, maxY)) {
						return false;
					}
				}
			}
		}

		return true;
	}

}
