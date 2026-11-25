package com.hbm.dim.extraterrestrial.worldgen.tree.rtg;

import com.hbm.blocks.ModBlocks;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

/**
 * Rhizophora Mucronata (Asiatic Mangrove)
 */
public class TreeRTGRhizophoraMucronata extends TreeRTG {

	protected int minBranches;
	protected int maxBranches;
	protected float branchLength;
	protected float verStart;
	protected float verRand;

	public TreeRTGRhizophoraMucronata() {
		super();

		this.minBranches = 3;
		this.maxBranches = 4;
		this.branchLength = 13f;
		this.verStart = 0.32f;
		this.verRand = 0.1f;
	}

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		Block b = world.getBlock(x, y - 1, z);

		this.trunkLogMeta = getTrunkLogMeta(this.logMeta);

		if (b == Blocks.sand) {
			return false;
		}

		if (!ModBlocks.isGrass(b) && b != Blocks.dirt && b != Blocks.sand) {
			// In water, root on any seabed valid on dry land, not just sand.
			Block seabed = world.getBlock(x, y - 2, z);
			boolean rootable = seabed == Blocks.sand || seabed == Blocks.dirt || ModBlocks.isGrass(seabed);
			if (!(b == Blocks.water && rootable && world.getBlock(x, y, z) == Blocks.air)) {
				return false;
			}
		}

		int branch = this.minBranches + rand.nextInt(this.maxBranches - this.minBranches + 1);

		if (this.trunkSize > 0) {
			// Mangrove stilts splay from up the trunk, but full trunk height draws pyramid beams.
			int rootHeight = Math.min(4, this.trunkSize);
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
					rootHeight * 2f,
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
			generateBranch(world, rand, x, y + this.crownSize, z, horDir, verDir, branchLength, 1f, false);

			eX = x + (int) (Math.cos(horDir * Math.PI / 180D) * verDir * branchLength);
			eZ = z + (int) (Math.sin(horDir * Math.PI / 180D) * verDir * branchLength);
			eY = y + this.crownSize + (int) ((1f - verDir) * branchLength);

			for (int m = 0; m < 1; m++) {
				generateLeaves(world, rand, eX, eY, eZ, 4f, 1.2f);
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
