package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

import com.hbm.blocks.ModBlocks;

public class WorldGenMossPatch {

	private static final int VERTICAL_RANGE = 5;

	private final boolean ceiling;
	private final int minDepth;
	private final int maxDepth;
	private final float vegetationChance;
	private final int minRadius;
	private final int maxRadius;
	private final float extraEdgeColumnChance;
	private final WorldGenArchaicVine vine = new WorldGenArchaicVine();

	public WorldGenMossPatch(boolean ceiling, int minDepth, int maxDepth, float vegetationChance, int minRadius, int maxRadius, float extraEdgeColumnChance) {
		this.ceiling = ceiling;
		this.minDepth = minDepth;
		this.maxDepth = maxDepth;
		this.vegetationChance = vegetationChance;
		this.minRadius = minRadius;
		this.maxRadius = maxRadius;
		this.extraEdgeColumnChance = extraEdgeColumnChance;
	}

	public boolean generate(World world, Random rand, int centerX, int centerY, int centerZ) {
		int radius = this.minRadius + rand.nextInt(this.maxRadius - this.minRadius + 1);
		boolean placed = false;

		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				boolean onXEdge = Math.abs(dx) == radius;
				boolean onZEdge = Math.abs(dz) == radius;

				if (onXEdge && onZEdge) {
					if (rand.nextFloat() >= this.extraEdgeColumnChance || rand.nextFloat() >= this.extraEdgeColumnChance) continue;
				} else if (onXEdge || onZEdge) {
					if (rand.nextFloat() >= this.extraEdgeColumnChance) continue;
				}

				int x = centerX + dx;
				int z = centerZ + dz;
				int airY = this.findSurfaceAir(world, x, centerY, z);
				if (airY < 0) continue;

				int depth = this.minDepth + rand.nextInt(this.maxDepth - this.minDepth + 1);
				boolean ground = false;

				for (int i = 0; i < depth; i++) {
					int y = this.ceiling ? airY + 1 + i : airY - 1 - i;

					if (y < 0 || y >= world.getHeight()) break;
					if (!world.blockExists(x, y, z)) break;

					world.setBlock(x, y, z, ModBlocks.moss_block, 0, 2);
					ground = true;
				}

				if (!ground) continue;

				placed = true;

				if (rand.nextFloat() >= this.vegetationChance) continue;

				if (this.ceiling) {
					this.vine.generate(world, rand, x, airY, z);
				} else {
					this.placeVegetation(world, rand, x, airY, z);
				}
			}
		}

		return placed;
	}

	private int findSurfaceAir(World world, int x, int startY, int z) {
		for (int i = 0; i <= VERTICAL_RANGE; i++) {
			int y = this.ceiling ? startY + i : startY - i;

			if (y < 0 || y >= world.getHeight()) return -1;
			if (!world.blockExists(x, y, z)) return -1;
			if (!world.isAirBlock(x, y, z)) continue;

			int surfaceY = this.ceiling ? y + 1 : y - 1;
			if (surfaceY < 0 || surfaceY >= world.getHeight()) return -1;
			if (!world.blockExists(x, surfaceY, z)) return -1;
			if (this.isReplaceable(world.getBlock(x, surfaceY, z))) return y;
		}

		return -1;
	}

	private boolean isReplaceable(Block block) {
		return block == Blocks.stone || block == Blocks.dirt || block == Blocks.grass || block == Blocks.mycelium
			|| block == ModBlocks.grav_travertine || block == ModBlocks.grav_travertine_mossy
			|| block == ModBlocks.grav_coprolith || block == ModBlocks.grav_cave_loam
			|| block == ModBlocks.grav_cave_loam_grass || block == ModBlocks.grav_grass
			|| block == ModBlocks.moss_block;
	}

	private void placeVegetation(World world, Random rand, int x, int y, int z) {
		if (y + 1 >= world.getHeight()) return;
		if (!world.blockExists(x, y + 1, z) || !world.isAirBlock(x, y + 1, z)) return;

		int pick = rand.nextInt(85);

		if (pick < 25) {
			world.setBlock(x, y, z, ModBlocks.moss_carpet, 0, 2);
		} else if (pick < 75) {
			world.setBlock(x, y, z, Blocks.tallgrass, 1, 2);
		} else {
			Blocks.double_plant.func_149889_c(world, x, y, z, 2, 2);
		}
	}
}
