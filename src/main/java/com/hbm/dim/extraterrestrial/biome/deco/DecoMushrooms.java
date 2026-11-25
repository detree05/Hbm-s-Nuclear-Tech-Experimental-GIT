package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.SHROOM;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenFlowers;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.noise.OpenSimplexNoise;

/**
 *
 * @author WhichOnesPink
 *
 */
public class DecoMushrooms extends DecoBase {

	private final WorldGenerator worldGeneratorBrownShrooms = new WorldGenFlowers(Blocks.brown_mushroom);
	private final WorldGenerator worldGeneratorRedShrooms = new WorldGenFlowers(Blocks.red_mushroom);

	public float strengthFactor = 0f; // Attempts per chunk.
	public int maxY = 255;
	public int chance = 1; // Higher = more rare.

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, SHROOM)) {

			int loops = (this.strengthFactor > 0f) ? (int) this.strengthFactor : 1;
			for (int i = 0; i < loops; i++) {
				if (rand.nextInt(this.chance) == 0) {
					int intX = chunkX + rand.nextInt(16);
					int intY = rand.nextInt(this.maxY);
					int intZ = chunkY + rand.nextInt(16);

					if (rand.nextBoolean()) {
						worldGeneratorBrownShrooms.generate(world, rand, intX, intY, intZ);
					} else {
						worldGeneratorRedShrooms.generate(world, rand, intX, intY, intZ);
					}
				}
			}
		}
	}
}
