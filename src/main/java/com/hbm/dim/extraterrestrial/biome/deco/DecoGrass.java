package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.GRASS;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.extraterrestrial.worldgen.WorldGenGrass;
import com.hbm.dim.noise.OpenSimplexNoise;

/**
 * Tall grass at random heights.
 *
 * @author WhichOnesPink
 *
 */
public class DecoGrass extends DecoBase {

	private static final int MAX_LOOPS = 10;

	private final WorldGenGrass grassGenerator = new WorldGenGrass(Blocks.tallgrass, 1);

	public float strengthFactor = 0f; // Higher = more grass; batches of 64 attempts, at most MAX_LOOPS.
	public int minY = 1;
	public int maxY = 255;
	public int chance = 1; // Higher = more rare.

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, GRASS)) {

			int loops = (this.strengthFactor > 0f) ? (int) this.strengthFactor : 1;
			loops = (loops > MAX_LOOPS) ? MAX_LOOPS : loops;

			for (int i = 0; i < loops * 64; i++) {
				int intX = chunkX + rand.nextInt(16);
				int intY = this.minY + (rand.nextInt(this.maxY - this.minY) + 1);
				int intZ = chunkY + rand.nextInt(16);

				if (intY >= this.minY && intY <= this.maxY && rand.nextInt(this.chance) == 0) {
					grassGenerator.generate(world, rand, intX, intY, intZ);
				}
			}
		}
	}
}
