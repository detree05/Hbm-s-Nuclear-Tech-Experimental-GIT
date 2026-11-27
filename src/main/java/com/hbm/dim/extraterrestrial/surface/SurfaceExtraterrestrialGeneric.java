package com.hbm.dim.extraterrestrial.surface;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.OpenSimplexNoise;

public class SurfaceExtraterrestrialGeneric extends SurfaceExtraterrestrialBase {

	public SurfaceExtraterrestrialGeneric(Block top, Block filler) {
		super(top, filler);
	}

	@Override
	public void paintTerrain(Block[] blocks, byte[] metadata, int i, int j, int x, int y, Random rand,
		OpenSimplexNoise simplex, float[] noise) {
		int depth = -1;

		for (int k = 255; k > -1; k--) {
			Block b = blocks[(y * 16 + x) * 256 + k];

			if (b == Blocks.air) {
				depth = -1;
			} else if (b == Blocks.stone) {
				depth++;

				if (depth == 0 && k > GravLevels.offset(61)) {
					blocks[(y * 16 + x) * 256 + k] = topBlock;
					metadata[(y * 16 + x) * 256 + k] = 0;
				} else if (depth < 4) {
					blocks[(y * 16 + x) * 256 + k] = fillerBlock;
					metadata[(y * 16 + x) * 256 + k] = 0;
				}
			}
		}
	}
}
