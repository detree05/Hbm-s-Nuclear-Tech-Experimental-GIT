package com.hbm.dim.extraterrestrial.surface;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.CliffCalculator;
import com.hbm.dim.noise.OpenSimplexNoise;

public class SurfaceExtraterrestrialGrassland extends SurfaceExtraterrestrialBase {

	private final Block cliffBlock1;
	private final Block cliffBlock2;

	public SurfaceExtraterrestrialGrassland(Block top, Block filler, Block cliff1, Block cliff2) {
		super(top, filler);

		cliffBlock1 = cliff1;
		cliffBlock2 = cliff2;
	}

	@Override
	public void paintTerrain(Block[] blocks, byte[] metadata, int i, int j, int x, int y, Random rand,
		OpenSimplexNoise simplex, float[] noise) {
		boolean cliff = CliffCalculator.calc(x, y, noise) > 1.4f;
		int depth = -1;

		for (int k = 255; k > -1; k--) {
			Block b = blocks[(y * 16 + x) * 256 + k];
			if (b == Blocks.air) {
				depth = -1;
			} else if (b == Blocks.stone) {
				depth++;

				if (cliff) {
					if (depth > -1 && depth < 2) {
						blocks[(y * 16 + x) * 256 + k] = rand.nextInt(3) == 0 ? cliffBlock2 : cliffBlock1;
					} else if (depth < 10) {
						blocks[(y * 16 + x) * 256 + k] = cliffBlock1;
					}
				} else {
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
}
