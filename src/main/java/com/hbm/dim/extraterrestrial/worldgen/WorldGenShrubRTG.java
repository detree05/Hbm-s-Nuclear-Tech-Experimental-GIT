package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

public class WorldGenShrubRTG extends WorldGenerator {

	private final int size;
	private final Block logBlock;
	private final int logMeta;
	private final Block leaveBlock;
	private final int leaveMeta;

	public WorldGenShrubRTG(int s, Block log, byte logByte, Block leav, byte leavByte) {
		size = s;

		logBlock = log;
		logMeta = logByte;

		leaveBlock = leav;
		leaveMeta = leavByte;
	}

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		int width = size > 6 ? 6 : size;
		int height = size > 3 ? 2 : 1;

		for (int i = 0; i < size; i++) {
			int rX = rand.nextInt(width * 2) - width;
			int rY = rand.nextInt(height);
			int rZ = rand.nextInt(width * 2) - width;

			if (i == 0 && size > 4) {
				buildLeaves(world, x + rX, y, z + rZ, 3);
			} else if (i == 1 && size > 2) {
				buildLeaves(world, x + rX, y, z + rZ, 2);
			} else {
				buildLeaves(world, x + rX, y + rY, z + rZ, 1);
			}
		}
		return true;
	}

	private void buildLeaves(World world, int x, int y, int z, int size) {
		Block b = world.getBlock(x, y - 2, z);
		Block b1 = world.getBlock(x, y - 1, z);

		if (b == Blocks.sand || b1 == Blocks.sand) {
			return;
		}

		if (b.getMaterial() == Material.grass || b.getMaterial() == Material.ground) {
			if (b1 != Blocks.water) {
				for (int i = -size; i <= size; i++) {
					for (int j = -1; j <= 1; j++) {
						for (int k = -size; k <= size; k++) {
							if (Math.abs(i) + Math.abs(j) + Math.abs(k) <= size) {
								buildBlock(world, x + i, y + j, z + k, leaveBlock, leaveMeta);
							}
						}
					}
				}
				world.setBlock(x, y - 1, z, logBlock, logMeta, 0);
			}
		}
	}

	private void buildBlock(World world, int x, int y, int z, Block block, int meta) {
		Block b = world.getBlock(x, y, z);
		if (b.getMaterial() == Material.air || b.getMaterial() == Material.vine
			|| b.getMaterial() == Material.plants
			|| b == Blocks.snow_layer) {
			world.setBlock(x, y, z, block, meta, 0);
		}
	}
}
