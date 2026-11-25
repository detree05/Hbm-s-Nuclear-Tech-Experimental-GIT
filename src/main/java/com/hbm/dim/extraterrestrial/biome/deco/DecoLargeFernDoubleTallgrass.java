package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.GRASS;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.extraterrestrial.worldgen.WorldGenGrass;
import com.hbm.dim.noise.OpenSimplexNoise;

/**
 * Large ferns, with double tallgrass for the rest.
 *
 * @author WhichOnesPink
 *
 */
public class DecoLargeFernDoubleTallgrass extends DecoBase {

	private final WorldGenerator worldgeneratorDoubleTallgrass = new WorldGenGrass(Blocks.double_plant, 2);
	private final WorldGenerator worldgeneratorLargeFern = new WorldGenGrass(Blocks.double_plant, 3);

	public float strengthFactor = 0f; // Attempts per chunk.
	public int maxY = 255;
	public int fernChance = 2; // 1-in-N attempts are ferns.

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, GRASS)) {

			int loops = (this.strengthFactor > 0f) ? (int) this.strengthFactor : 1;
			for (int i = 0; i < loops; i++) {
				int intX = chunkX + rand.nextInt(16) + 8;
				int intY = rand.nextInt(this.maxY);
				int intZ = chunkY + rand.nextInt(16) + 8;

				if (rand.nextInt(this.fernChance) == 0) {
					worldgeneratorLargeFern.generate(world, rand, intX, intY, intZ);
				} else {
					worldgeneratorDoubleTallgrass.generate(world, rand, intX, intY, intZ);
				}
			}
		}
	}
}
