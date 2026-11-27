package com.hbm.dim.extraterrestrial.biome.deco;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenPond;

/**
 *
 * @author Zeno410
 */
public class DecoPond extends DecoBase {

	private final WorldGenerator pondGenerator = new WorldGenPond();
	public int chunksPerPond;

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		int i2 = chunkX + rand.nextInt(16);
		int i8 = chunkY + rand.nextInt(16);
		int l4 = world.getHeightValue(i2, i8);

		// Surface lakes.
		if (rand.nextInt(chunksPerPond) == 0 && l4 > GravLevels.offset(63)) {
			pondGenerator.generate(world, rand, i2, l4, i8);
		}
	}
}
