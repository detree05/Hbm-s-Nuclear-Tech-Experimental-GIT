package com.hbm.dim.extraterrestrial.hollows;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.common.util.ForgeDirection;

import com.hbm.blocks.ModBlocks;

public class WorldGenAmethyst extends WorldGenerator {

	// Orbs reach at most 2 off the origin with a radius of 3.
	private static final int SPAN = 5;
	private static final int SIZE = SPAN * 2 + 1;
	/** Vanilla geode budding chance per cell. */
	private static final float BUDDING_CHANCE = 0.083F;
	/** Vanilla geode chance for a budding block to carry a crystal. */
	private static final float CRYSTAL_CHANCE = 0.35F;

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		boolean[] shape = new boolean[SIZE * SIZE * SIZE];
		List<int[]> budding = new ArrayList<int[]>();

		for (int i = 0; i < 3; i++) {
			drawOrb(shape, rand, rand.nextInt(4) - 2, rand.nextInt(4) - 2, rand.nextInt(4) - 2,
				2 + rand.nextInt(2), 2 + rand.nextInt(2), 2 + rand.nextInt(2));
		}
		drawOrb(shape, rand, 0, 0, 0, 2, 2, 2);

		// The blob hangs from the roof: top-down, a cell is only filled under rock or under amethyst already placed.
		for (int dy = SPAN; dy >= -SPAN; dy--) {
			for (int dx = -SPAN; dx <= SPAN; dx++) {
				for (int dz = -SPAN; dz <= SPAN; dz++) {
					if (!shape[index(dx, dy, dz)]) {
						continue;
					}

					int blockX = x + dx;
					int blockY = y + dy;
					int blockZ = z + dz;
					if (blockY < HollowsGenUtil.MIN_Y || blockY > HollowsGenUtil.MAX_Y) {
						continue;
					}

					Block block = world.getBlock(blockX, blockY, blockZ);
					if (!block.isReplaceable(world, blockX, blockY, blockZ)) {
						continue;
					}

					Block above = world.getBlock(blockX, blockY + 1, blockZ);
					if (!above.isSideSolid(world, blockX, blockY + 1, blockZ, ForgeDirection.DOWN)) {
						continue;
					}

					if (rand.nextFloat() < BUDDING_CHANCE) {
						HollowsGenUtil.placeSolid(world, blockX, blockY, blockZ, ModBlocks.budding_amethyst, 0);
						budding.add(new int[] {blockX, blockY, blockZ});
					} else {
						HollowsGenUtil.placeSolid(world, blockX, blockY, blockZ, ModBlocks.amethyst_block, 0);
					}
				}
			}
		}

		Block[] crystals = {ModBlocks.small_amethyst_bud, ModBlocks.medium_amethyst_bud, ModBlocks.large_amethyst_bud, ModBlocks.amethyst_cluster};

		for (int[] pos : budding) {
			if (rand.nextFloat() >= CRYSTAL_CHANCE) {
				continue;
			}

			Block crystal = crystals[rand.nextInt(crystals.length)];

			for (int side = 0; side < 6; side++) {
				ForgeDirection dir = ForgeDirection.getOrientation(side);
				int crystalX = pos[0] + dir.offsetX;
				int crystalY = pos[1] + dir.offsetY;
				int crystalZ = pos[2] + dir.offsetZ;

				if (crystalY < HollowsGenUtil.MIN_Y || crystalY > HollowsGenUtil.MAX_Y || !world.blockExists(crystalX, crystalY, crystalZ)) {
					continue;
				}

				if (world.isAirBlock(crystalX, crystalY, crystalZ)) {
					world.setBlock(crystalX, crystalY, crystalZ, crystal, side, 2);
					break;
				}
			}
		}

		return true;
	}

	private void drawOrb(boolean[] shape, Random rand, int centerX, int centerY, int centerZ,
		int radiusX, int radiusY, int radiusZ) {
		double equalRadius = (radiusX + radiusY + radiusZ) / 3.0D;

		for (int dx = -radiusX; dx <= radiusX; dx++) {
			for (int dy = -radiusY; dy <= radiusY; dy++) {
				for (int dz = -radiusZ; dz <= radiusZ; dz++) {
					if (dx * dx + dy * dy + dz * dz > equalRadius * equalRadius - rand.nextFloat() * 4) {
						continue;
					}

					shape[index(centerX + dx, centerY + dy, centerZ + dz)] = true;
				}
			}
		}
	}

	private int index(int dx, int dy, int dz) {
		return ((dx + SPAN) * SIZE + dy + SPAN) * SIZE + dz + SPAN;
	}

}
