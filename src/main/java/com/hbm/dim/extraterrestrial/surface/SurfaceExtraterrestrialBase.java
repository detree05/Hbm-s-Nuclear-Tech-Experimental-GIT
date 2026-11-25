package com.hbm.dim.extraterrestrial.surface;

import java.util.Random;

import net.minecraft.block.Block;

import com.hbm.dim.noise.OpenSimplexNoise;

// Port of RTG's SurfaceBase, reduced to the top/filler pair the Grav surfaces paint with.
public abstract class SurfaceExtraterrestrialBase {

	protected final Block topBlock;
	protected final Block fillerBlock;

	public SurfaceExtraterrestrialBase(Block top, Block fill) {
		topBlock = top;
		fillerBlock = fill;
	}

	public abstract void paintTerrain(Block[] blocks, byte[] metadata, int i, int j, int x, int y, Random rand,
		OpenSimplexNoise simplex, float[] noise);
}
