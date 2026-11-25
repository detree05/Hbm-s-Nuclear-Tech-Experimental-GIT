package com.hbm.dim.extraterrestrial.worldgen.tree.rtg;

import java.util.ArrayList;
import java.util.Arrays;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenAbstractTree;

import com.hbm.blocks.BlockGravGrass;
import com.hbm.blocks.ModBlocks;

/**
 * The base class for all RTG trees.
 *
 * @see <a href="http://imgur.com/a/uoJsU">RTG Tree Gallery</a>
 * @author WhichOnesPink
 *
 */
public abstract class TreeRTG extends WorldGenAbstractTree {

	protected final int generateFlag = 2;

	public Block logBlock;
	public byte logMeta;
	/** Placed in place of logBlock across the whole root pass, while placingRoots is set. */
	public Block rootLogBlock;
	/** Raised by the species that grow roots, around their root pass only. */
	protected boolean placingRoots;
	/** Earth line and crown of the current root pass; bound the glow gradient baked into root meta. */
	protected int rootBottomY;
	protected int rootTopY;
	public Block leavesBlock;
	public byte leavesMeta;
	public int trunkSize;
	public int crownSize;

	// Trunk range picked per tree by DecoTree; set by the biome that plants this species.
	public int minTrunkSize;
	public int maxTrunkSize;

	// Each tree sub-class is responsible for using (or not using) this list as part of its generation logic.
	protected ArrayList<Block> validGroundBlocks = new ArrayList<Block>(
		Arrays.asList(Blocks.grass, ModBlocks.grav_grass, Blocks.dirt, Blocks.sand));

	protected int trunkLogMeta;

	public TreeRTG() {
		super(false);
	}

	public TreeRTG setLogBlock(Block logBlock) {
		this.logBlock = logBlock;
		return this;
	}

	public TreeRTG setLeavesBlock(Block leavesBlock) {
		this.leavesBlock = leavesBlock;
		return this;
	}

	public TreeRTG setTrunkSize(int trunkSize) {
		this.trunkSize = trunkSize;
		return this;
	}

	public TreeRTG setCrownSize(int crownSize) {
		this.crownSize = crownSize;
		return this;
	}

	protected boolean isGroundValid(World world, int x, int y, int z) {
		return this.validGroundBlocks.contains(world.getBlock(x, y - 1, z));
	}

	protected void placeLogBlock(World world, int x, int y, int z, Block logBlock, byte logMeta, int generateFlag) {

		if (this.isReplaceable(world, x, y, z)) {

			boolean glowing = false;
			if (this.placingRoots && this.rootLogBlock != null) {
				logBlock = this.rootLogBlock;
				glowing = true;
				// Glow fades up the root: full at the earth line, 40% at the crown. Bake the level into the spare meta bits.
				logMeta = (byte) ((logMeta & 12) | rootGlowLevel(y));
			}

			world.setBlock(x, y, z, logBlock, logMeta, generateFlag);

			// Bake the blue floor tint around the stem now; nothing recomputes it later.
			if (glowing && logBlock == ModBlocks.extraterrestrial_glowing_stem) {
				BlockGravGrass.tintGround(world, x, y, z);
			}
		}
	}

	/** 0 at the earth line (full glow) up to 3 at the crown (40% glow), for the root glow gradient. */
	private int rootGlowLevel(int y) {
		int span = this.rootTopY - this.rootBottomY;
		if (span <= 0) return 0;
		float t = (float) (y - this.rootBottomY) / span;
		t = t < 0f ? 0f : (t > 1f ? 1f : t);
		return Math.round(t * 3f);
	}

	protected void placeLeavesBlock(World world, int x, int y, int z, Block leavesBlock, byte leavesMeta,
		int generateFlag) {

		if (world.isAirBlock(x, y, z)) {
			world.setBlock(x, y, z, leavesBlock, leavesMeta, generateFlag);
		}
	}

	@Override
	public boolean isReplaceable(World world, int x, int y, int z) {

		Block b = world.getBlock(x, y, z);

		return b.isAir(world, x, y, z) || b.isLeaves(world, x, y, z) || b.isWood(world, x, y, z) || canGrowInto(b);
	}

	private static boolean canGrowInto(Block blockType) {

		Material material = blockType.getMaterial();

		return material == Material.air || material == Material.leaves
			|| material == Material.plants
			|| material == Material.grass
			|| material == Material.ground
			|| material == Material.wood
			|| material == Material.vine
			|| material == Material.water
			|| material == Material.snow;
	}

	/** Bark-covered variant of a vanilla log meta (all six faces bark). */
	protected static int getTrunkLogMeta(int defaultMeta) {
		return defaultMeta + 12;
	}
}
