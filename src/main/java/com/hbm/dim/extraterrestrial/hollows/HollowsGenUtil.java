package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.hbm.blocks.ModBlocks;

public final class HollowsGenUtil {

	public static final int MIN_Y = 5;
	public static final int MAX_Y = GravHollows.CEILING_CAP;

	private HollowsGenUtil() {
	}

	/** Air, the only block their environment scans may travel through. */
	public static boolean isAirLike(World world, int x, int y, int z) {
		return world.getBlock(x, y, z) == Blocks.air;
	}

	/** True when the block under (x, y, z) has a solid top face to carry something placed there. Leaves and fluids never count. */
	public static boolean hasSupport(World world, int x, int y, int z) {
		return world.getBlock(x, y - 1, z).isSideSolid(world, x, y - 1, z, ForgeDirection.UP);
	}

	/** A plant-like block: neither air, fluid nor solid, so it needs ground (or a roof) to stay where it is. */
	public static boolean isLoose(Block block) {
		return block != Blocks.air && !block.getMaterial().isLiquid() && !block.getMaterial().isSolid();
	}

	/** Writes a solid block over whatever was there; the orphaned upper half of a replaced two-block plant is removed. */
	public static void placeSolid(World world, int x, int y, int z, Block block, int meta) {
		Block old = world.getBlock(x, y, z);
		world.setBlock(x, y, z, block, meta, 2);

		if (isLoose(old) && world.getBlock(x, y + 1, z) == old) {
			world.setBlock(x, y + 1, z, Blocks.air, 0, 2);
		}
	}

	/** The 1.7.10 stand-in for the DIRT tag: cave loam and the two grass tops. */
	public static boolean isSoil(Block block) {
		return block == Blocks.grass || block == Blocks.dirt || block == ModBlocks.grav_grass
			|| block == ModBlocks.grav_cave_loam || block == ModBlocks.grav_cave_loam_grass
			|| block == ModBlocks.moss_block;
	}

	/** Their canReplace: air, replaceable plants and our own leaves. Bounded to the tier. */
	public static boolean canReplace(World world, int x, int y, int z, int maxY) {
		if (y < MIN_Y || y > maxY) return false;

		Block block = world.getBlock(x, y, z);
		return block == ModBlocks.ancient_leaves || block.isReplaceable(world, x, y, z);
	}

	/** Their unconditional log writes, minus bedrock and fluids so a tree cannot open a sea. */
	public static void placeLog(World world, int x, int y, int z, int maxY) {
		if (y < MIN_Y || y > maxY) return;

		Block block = world.getBlock(x, y, z);
		if (block == Blocks.bedrock || block.getMaterial().isLiquid()) return;

		world.setBlock(x, y, z, Blocks.log, 3, 2);
	}

	/** Leaves are written with metadata 4 so 1.7.10 treats them as persistent and they never decay. */
	public static void placeLeaf(World world, int x, int y, int z, int maxY) {
		if (!canReplace(world, x, y, z, maxY)) return;

		world.setBlock(x, y, z, ModBlocks.ancient_leaves, 4, 2);
	}

	public static void placeLeafOrb(World world, Random rand, int centerX, int centerY, int centerZ,
		int radiusX, int radiusY, int radiusZ, float jitter, int maxY) {
		double equalRadius = (radiusX + radiusY + radiusZ) / 3.0D;

		for (int dx = -radiusX; dx <= radiusX; dx++) {
			for (int dy = -radiusY / 3; dy <= radiusY; dy++) {
				for (int dz = -radiusZ; dz <= radiusZ; dz++) {
					// distToLowCornerSqr against the integer center is dx*dx + dy*dy + dz*dz.
					if (dx * dx + dy * dy + dz * dz > equalRadius * equalRadius - rand.nextFloat() * jitter) {
						continue;
					}

					placeLeaf(world, centerX + dx, centerY + dy, centerZ + dz, maxY);
				}
			}
		}
	}
}
