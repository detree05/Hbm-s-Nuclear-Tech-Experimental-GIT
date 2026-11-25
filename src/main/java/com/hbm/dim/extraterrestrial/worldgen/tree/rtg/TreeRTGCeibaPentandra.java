package com.hbm.dim.extraterrestrial.worldgen.tree.rtg;

import com.hbm.blocks.ModBlocks;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

/**
 * Ceiba Pentandra (White Silk-Cotton Tree)
 */
public class TreeRTGCeibaPentandra extends TreeRTG {

	protected float length;
	protected int branch;
	protected float verStart;
	protected float verRand;

	public TreeRTGCeibaPentandra() {
		super();

		this.length = 13f;
		this.branch = 3;
		this.verStart = 0.32f;
		this.verRand = 0.1f;
	}

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		Block b = world.getBlock(x, y - 1, z);
		if (!ModBlocks.isGrass(b) && b != Blocks.dirt) {
			return false;
		}

		this.trunkLogMeta = getTrunkLogMeta(this.logMeta);

		if (this.trunkSize > 0) {
			// Buttress roots flare from the trunk base; launching from the top draws pyramid beams.
			int rootHeight = Math.min(3, this.trunkSize);
			float rootSpread = rand.nextFloat() * 360f;
			this.rootBottomY = y;
			this.rootTopY = y + rootHeight;
			this.placingRoots = true;
			for (int k = 0; k < 3; k++) {
				generateBranch(
					world,
					rand,
					x,
					y + rootHeight,
					z,
					(120 * k) - 40 + rand.nextInt(80) + rootSpread,
					1.6f + rand.nextFloat() * 0.1f,
					rootHeight * 1.7f,
					1f,
					true);
			}
			this.placingRoots = false;
		}

		for (int i = y; i < y + this.crownSize; i++) {
			this.placeLogBlock(world, x, i, z, this.logBlock, this.logMeta, this.generateFlag);
		}

		float horDir, verDir;
		int eX, eY, eZ;
		for (int j = 0; j < branch; j++) {
			horDir = (120 * j) - 60 + rand.nextInt(120);
			verDir = verStart + rand.nextFloat() * verRand;
			generateBranch(world, rand, x, y + this.crownSize, z, horDir, verDir, length, 1f, false);

			eX = x + (int) (Math.cos(horDir * Math.PI / 180D) * verDir * length);
			eZ = z + (int) (Math.sin(horDir * Math.PI / 180D) * verDir * length);
			eY = y + this.crownSize + (int) ((1f - verDir) * length);

			for (int m = 0; m < 1; m++) {
				generateLeaves(world, rand, eX, eY, eZ, 4f, 1.5f);
			}
		}

		return true;
	}

	/*
	 * horDir = number between -180D and 180D
	 * verDir = number between 1F (horizontal) and 0F (vertical)
	 */
	public void generateBranch(World world, Random rand, float x, float y, float z, double horDir, float verDir,
		float length, float speed, boolean isTrunk) {
		if (verDir < 0f) {
			verDir = -verDir;
		}

		float c = 0f;
		float velY = 1f - verDir;

		if (verDir > 1f) {
			verDir = 1f - (verDir - 1f);
		}

		float velX = (float) Math.cos(horDir * Math.PI / 180D) * verDir;
		float velZ = (float) Math.sin(horDir * Math.PI / 180D) * verDir;

		while (c < length) {
			if (isTrunk) {
				this.placeLogBlock(
					world,
					(int) x,
					(int) y,
					(int) z,
					this.logBlock,
					(byte) this.trunkLogMeta,
					this.generateFlag);
			} else {
				this.placeLogBlock(world, (int) x, (int) y, (int) z, this.logBlock, this.logMeta, this.generateFlag);
			}

			x += velX;
			y += velY;
			z += velZ;

			c += speed;
		}
	}

	public void generateLeaves(World world, Random rand, int x, int y, int z, float size, float width) {
		float dist;
		int i, j, k, s = (int) (size - 1f), w = (int) ((size - 1f) * width);
		for (i = -w; i <= w; i++) {
			for (j = -s; j <= s; j++) {
				for (k = -w; k <= w; k++) {
					float dX = (float) i / width, dZ = (float) k / width;
					dist = (float) Math.sqrt(dX * dX + (float) (j * j) + dZ * dZ);
					if (dist <= size - 0.5f || (dist <= size && rand.nextBoolean())) {
						if (dist < 0.6f) {
							this.placeLogBlock(
								world,
								x + i,
								y + j,
								z + k,
								this.logBlock,
								this.logMeta,
								this.generateFlag);
						}

						if (world.isAirBlock(x + i, y + j, z + k)) {
							this.placeLeavesBlock(
								world,
								x + i,
								y + j,
								z + k,
								this.leavesBlock,
								this.leavesMeta,
								this.generateFlag);
						}
					}
				}
			}
		}
	}

}
