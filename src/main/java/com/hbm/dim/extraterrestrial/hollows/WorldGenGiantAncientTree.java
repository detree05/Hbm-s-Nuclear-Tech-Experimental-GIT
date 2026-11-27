package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

public class WorldGenGiantAncientTree extends WorldGenerator {

	private static final int TRUNK_THICKNESS = 3;
	private static final int TRUNK_MIN = -(int) Math.floor(TRUNK_THICKNESS / 2F);
	private static final int TRUNK_MAX = (int) Math.ceil(TRUNK_THICKNESS / 2F);

	protected final int maxY;

	public WorldGenGiantAncientTree(int maxY) {
		this.maxY = maxY;
	}

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		int maxHeight = 20 + rand.nextInt(10);

		if (!checkCanTreePlace(world, x, y, z, maxHeight)) {
			return false;
		}

		int lastLeavesY = 0;
		int trunkRootY = y - 2;

		for (int height = 0; height <= maxHeight; height++) {
			trunkRootY++;

			double radShrink = 1F - 0.8 * Math.pow(height / (float) maxHeight, 2);
			double leavesShrink = 1F - 0.45F * (height / (float) maxHeight);

			for (int width = TRUNK_MIN; width < TRUNK_MAX; width++) {
				for (int length = TRUNK_MIN; length < TRUNK_MAX; length++) {
					double dx = width;
					double dz = length;
					double reach = (TRUNK_THICKNESS * TRUNK_THICKNESS / 4D) * radShrink;

					if (dx * dx + dz * dz <= reach) {
						if (HollowsGenUtil.canReplace(world, x + width, trunkRootY, z + length, maxY)) {
							world.setBlock(x + width, trunkRootY, z + length, Blocks.log, 3, 2);
						}
					}
				}
			}

			if (height == maxHeight || height > 3 && (height - lastLeavesY > 4 + rand.nextInt(2) || rand.nextInt(5) == 0)) {
				lastLeavesY = height;

				int offsetX = (int) ((rand.nextInt(2) - 1) * radShrink);
				int offsetZ = (int) ((rand.nextInt(2) - 1) * radShrink);

				HollowsGenUtil.placeLeafOrb(world, rand, x + offsetX, trunkRootY, z + offsetZ,
					(int) Math.ceil(4 * leavesShrink) + rand.nextInt(2), 1 + rand.nextInt(2),
					(int) Math.ceil(4 * leavesShrink) + rand.nextInt(2), 2.0F, maxY);
			}
		}

		return true;
	}

	private boolean checkCanTreePlace(World world, int x, int y, int z, int height) {
		if (!HollowsGenUtil.isSoil(world.getBlock(x, y - 1, z))) {
			return false;
		}

		// The trunk is wider than one block: every base column needs ground, or its logs would hang over the drop.
		for (int dz = TRUNK_MIN; dz < TRUNK_MAX; dz++) {
			for (int dx = TRUNK_MIN; dx < TRUNK_MAX; dx++) {
				if (!HollowsGenUtil.hasSupport(world, x + dx, y, z + dz)) {
					return false;
				}
			}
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
