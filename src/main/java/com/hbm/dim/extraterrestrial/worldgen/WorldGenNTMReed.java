package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;

/**
 * Reed beds fringing open water. NTM's BlockReeds needs water directly beneath it -- not water or another
 * reed -- so it is always exactly one block tall, standing on the surface rather than on the bank.
 *
 * Reeds want water that is close to a bank but part of something larger than a puddle, so placement needs
 * both a nearby shore and a minimum amount of open water around it. Without the latter every tile of a
 * small pond counts as shoreline and the whole thing fills in.
 */
public class WorldGenNTMReed extends WorldGenerator {

	private final int attempts;
	private final int shoreRadius;
	private final int minOpenWater;
	private final int patchChance;

	public WorldGenNTMReed(int attempts, int shoreRadius, int minOpenWater, int patchChance) {
		this.attempts = attempts;
		this.shoreRadius = shoreRadius;
		this.minOpenWater = minOpenWater;
		this.patchChance = patchChance;
	}

	@Override
	public boolean generate(World world, Random rand, int blockX, int blockY, int blockZ) {
		boolean placed = false;

		for (int i = 0; i < this.attempts; i++) {
			if (this.patchChance > 1 && rand.nextInt(this.patchChance) != 0) continue;

			int x = blockX + rand.nextInt(6) - rand.nextInt(6);
			int z = blockZ + rand.nextInt(6) - rand.nextInt(6);

			int y = findWaterSurface(world, x, blockY, z);
			if (y == -1) continue;
			if (!nearShore(world, x, y, z)) continue;
			if (openWaterAround(world, x, y, z) < this.minOpenWater) continue;

			world.setBlock(x, y, z, ModBlocks.reeds, 0, 2);
			placed = true;
		}

		return placed;
	}

	/** @return first air Y with still water directly under it, or -1 if this column has no surface. */
	private int findWaterSurface(World world, int x, int seedY, int z) {
		int top = Math.min(seedY + 4, 254);
		int bottom = Math.max(seedY - 6, 1);

		for (int y = top; y >= bottom; y--) {
			Block below = world.getBlock(x, y - 1, z);

			// Only still water: flowing water marks a pond edge, where the column would drain and drop.
			if (below == Blocks.water && world.getBlockMetadata(x, y - 1, z) == 0 && world.isAirBlock(x, y, z)) {
				return y;
			}
		}

		return -1;
	}

	/**
	 * True when solid ground rises to the waterline within shoreRadius. Checks at the reed's own level
	 * rather than below it, so a deep bed with a distant bank doesn't read as shore.
	 */
	private boolean nearShore(World world, int x, int y, int z) {
		for (int dx = -this.shoreRadius; dx <= this.shoreRadius; dx++) {
			for (int dz = -this.shoreRadius; dz <= this.shoreRadius; dz++) {
				if (dx == 0 && dz == 0) continue;

				if (world.getBlock(x + dx, y - 1, z + dz).getMaterial().isSolid()) return true;
			}
		}

		return false;
	}

	/**
	 * Counts water in a 7x7 around the candidate, ignoring tiles already taken by reeds. Doubles as the
	 * puddle test and a spacing rule: a filling patch starves its own neighbours of open water.
	 */
	private int openWaterAround(World world, int x, int y, int z) {
		int count = 0;

		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				if (world.getBlock(x + dx, y, z + dz) == ModBlocks.reeds) continue;

				if (world.getBlock(x + dx, y - 1, z + dz).getMaterial() == Material.water) count++;
			}
		}

		return count;
	}
}
