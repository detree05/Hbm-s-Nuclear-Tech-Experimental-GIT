package com.hbm.dim.extraterrestrial.biome.deco;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.dim.extraterrestrial.worldgen.WorldGenShrubRTG;
import com.hbm.dim.noise.OpenSimplexNoise;

/**
 *
 * @author WhichOnesPink
 *
 */
public class DecoShrub extends DecoBase {

	/**
	 * RTG starts this at -1 and rolls it once, on the first generate() call of the instance, before the
	 * min/max roll below overwrites it. That one-off roll is kept because it is part of the random sequence.
	 */
	private int size = -1;
	public float strengthFactor = 3f; // Higher = more/bigger shrubs.
	public int minY = 1; // Height restriction.
	public int maxY = 255; // Height restriction.
	public int chance = 1; // Higher = more rare.
	public int minSize = 3;
	public int maxSize = 4;
	public Block logBlock = Blocks.log;
	public byte logMeta = (byte) 0;
	public Block leavesBlock = Blocks.leaves;
	public byte leavesMeta = (byte) 0;

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (this.size == -1) rand.nextInt(4);
		this.size = this.minSize + rand.nextInt(this.maxSize - this.minSize + 1);

		WorldGenerator worldGenerator = new WorldGenShrubRTG(
			this.size,
			this.logBlock,
			this.logMeta,
			this.leavesBlock,
			this.leavesMeta);

		int loopCount = (this.strengthFactor > 0f) ? (int) this.strengthFactor : 1;
		for (int i = 0; i < loopCount; i++) {
			int intX = chunkX + rand.nextInt(16);
			int intZ = chunkY + rand.nextInt(16);
			int intY = world.getHeightValue(intX, intZ);

			if (intY >= this.minY && intY <= this.maxY && rand.nextInt(this.chance) == 0) {
				worldGenerator.generate(world, rand, intX, intY, intZ);
			}
		}
	}
}
