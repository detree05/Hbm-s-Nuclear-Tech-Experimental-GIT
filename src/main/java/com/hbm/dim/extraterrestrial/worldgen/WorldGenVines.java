package com.hbm.dim.extraterrestrial.worldgen;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.Direction;
import net.minecraft.util.Facing;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.BlockExtraterrestrialVine;
import com.hbm.blocks.ModBlocks;
import com.hbm.dim.extraterrestrial.GravLevels;

/**
 * Created by VelocityRa on 13/5/2016.
 */
public class WorldGenVines extends WorldGenerator {

	// Worldgen only seeds a single vine block; hanging length normally comes from later block ticks.
	private int minHangLength;
	private int maxHangLength;
	private int hangChance; // 1-in-N seeded vines trail downwards.

	public WorldGenVines(int minHangLength, int maxHangLength, int hangChance) {
		this.minHangLength = minHangLength;
		this.maxHangLength = maxHangLength;
		this.hangChance = hangChance;
	}

	public boolean generate(World world, Random rand, int blockX, int blockY, int blockZ) {
		int l = blockX;

		for (int i1 = blockZ; blockY < GravLevels.offset(128); ++blockY) {
			if (world.isAirBlock(blockX, blockY, blockZ)) {
				for (int j1 = 2; j1 <= 5; ++j1) {
					if (Blocks.vine.canPlaceBlockOnSide(world, blockX, blockY, blockZ, j1)) {
						int meta = 1 << Direction.facingToDirection[Facing.oppositeSide[j1]];
						Block vine = vineFor(world, blockX, blockY, blockZ, j1);
						world.setBlock(blockX, blockY, blockZ, vine, meta, 2);
						trailDown(world, rand, blockX, blockY, blockZ, meta, vine);
						break;
					}
				}
			} else {
				blockX = l + rand.nextInt(4) - rand.nextInt(4);
				blockZ = i1 + rand.nextInt(4) - rand.nextInt(4);
			}
		}
		return true;
	}

	/**
	 * Vines take the colour of whatever they take hold of, so the ones climbing extraterrestrial trees match
	 * their foliage while everything else keeps the vanilla greens.
	 */
	private Block vineFor(World world, int x, int y, int z, int side) {
		int support = Facing.oppositeSide[side];
		Block block = world.getBlock(
			x + Facing.offsetsXForSide[support],
			y + Facing.offsetsYForSide[support],
			z + Facing.offsetsZForSide[support]);

		return BlockExtraterrestrialVine.growsOn(block) ? ModBlocks.extraterrestrial_vine : Blocks.vine;
	}

	/**
	 * Extends a placed vine downwards. The trailing blocks keep the seed's facing meta so they stay attached
	 * once the column leaves the supporting block behind.
	 */
	private void trailDown(World world, Random rand, int x, int y, int z, int meta, Block vine) {
		if (this.maxHangLength < 1 || this.hangChance < 1) return;
		if (rand.nextInt(this.hangChance) != 0) return;

		int length = this.minHangLength;
		if (this.maxHangLength > this.minHangLength) {
			length += rand.nextInt(this.maxHangLength - this.minHangLength + 1);
		}

		for (int i = 1; i <= length; i++) {
			int belowY = y - i;
			if (belowY < 1 || !world.isAirBlock(x, belowY, z)) return;

			world.setBlock(x, belowY, z, vine, meta, 2);
		}
	}
}
