package com.hbm.dim.extraterrestrial.biome.deco;

import java.util.Random;

import net.minecraft.world.World;

import com.hbm.dim.noise.OpenSimplexNoise;

/**
 * One decoration pass of an extraterrestrial biome, run once per populated chunk.
 * Documentation for the RTG biome decoration system this is ported from:
 * https://teamrtg.gitbooks.io/rtg-code-documentation/content/biome_decoration.html
 *
 * @author WhichOnesPink
 *
 */
public abstract class DecoBase {

	public abstract void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex);

	/** Whole loop count, rolling the fractional remainder as a chance instead of flooring it away. */
	protected static int scaledCount(float count, Random rand) {
		if (count <= 0f) return 0;

		int whole = (int) count;
		return (rand.nextFloat() < count - whole) ? whole + 1 : whole;
	}
}
