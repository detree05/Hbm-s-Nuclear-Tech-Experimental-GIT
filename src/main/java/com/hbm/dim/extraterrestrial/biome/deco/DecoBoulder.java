package com.hbm.dim.extraterrestrial.biome.deco;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenBlob;
import com.hbm.dim.noise.OpenSimplexNoise;

/**
 *
 * @author WhichOnesPink
 *
 */
public class DecoBoulder extends DecoBase {

	private static final int FORMATION_CHANCE = 40; // 1-in-N boulders becomes a rock formation.
	private static final int FORMATION_BOULDERS = 5;
	private static final int FORMATION_SPREAD = 5;
	private static final int FORMATION_SIZE_BONUS = 2;
	private static final int MAX_SLOPE = 3; // Max height difference across the footprint; steeper ground is skipped.

	private final Block boulderBlock;
	private final Block boulderBlockAlt; // Speckled through each boulder.
	private final int altChance; // 1-in-N blocks within a boulder use the alt block.
	public int boulderSize = 0; // Blob radius seed.
	public float strengthFactor = 2f; // Attempts per chunk.
	public int minY = GravLevels.offset(60); // Lower height restriction.
	public int maxY = 255; // Upper height restriction.
	public int chance = 10; // Higher = more rare.

	public DecoBoulder(Block boulderBlock, Block boulderBlockAlt, int altChance) {
		this.boulderBlock = boulderBlock;
		this.boulderBlockAlt = boulderBlockAlt;
		this.altChance = altChance;
	}

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		WorldGenBlob worldGenerator = new WorldGenBlob(this.boulderBlock, this.boulderBlockAlt, this.altChance,
			this.boulderSize, rand);

		for (int l1 = 0; l1 < this.strengthFactor; ++l1) {
			int i1 = chunkX + rand.nextInt(16);
			int j1 = chunkY + rand.nextInt(16);
			int k1 = world.getHeightValue(i1, j1);

			if (k1 >= this.minY && k1 <= this.maxY
				&& rand.nextInt(this.chance) == 0
				&& !isTooSteep(world, i1, k1, j1)) {

				if (rand.nextInt(FORMATION_CHANCE) == 0) {
					this.generateFormation(world, rand, i1, k1, j1);
				} else {
					worldGenerator.generate(world, rand, i1, k1, j1);
				}
			}
		}
	}

	/** Rejects cliff faces and ledges by comparing surface heights across the boulder's footprint. */
	private boolean isTooSteep(World world, int x, int y, int z) {
		int radius = Math.max(this.boulderSize, 1) + 1;

		for (int dx = -radius; dx <= radius; dx += radius) {
			for (int dz = -radius; dz <= radius; dz += radius) {
				if (dx == 0 && dz == 0) continue;

				if (Math.abs(world.getHeightValue(x + dx, z + dz) - y) > MAX_SLOPE) return true;
			}
		}

		return false;
	}

	private void generateFormation(World world, Random rand, int x, int y, int z) {
		int count = 2 + rand.nextInt(Math.max(FORMATION_BOULDERS - 1, 1));

		for (int i = 0; i < count; i++) {
			int size = this.boulderSize + rand.nextInt(FORMATION_SIZE_BONUS + 1);

			WorldGenBlob blob = new WorldGenBlob(this.boulderBlock, this.boulderBlockAlt, this.altChance, size, rand);

			int bx = i == 0 ? x : x + rand.nextInt(FORMATION_SPREAD * 2 + 1) - FORMATION_SPREAD;
			int bz = i == 0 ? z : z + rand.nextInt(FORMATION_SPREAD * 2 + 1) - FORMATION_SPREAD;
			int by = i == 0 ? y : world.getHeightValue(bx, bz);

			if (by < this.minY || by > this.maxY) continue;
			if (isTooSteep(world, bx, by, bz)) continue;

			blob.generate(world, rand, bx, by, bz);
		}
	}
}
