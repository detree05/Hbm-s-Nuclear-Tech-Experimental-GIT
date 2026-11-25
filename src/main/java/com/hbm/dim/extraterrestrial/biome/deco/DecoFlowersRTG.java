package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.FLOWERS;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.extraterrestrial.worldgen.WorldGenFlowersRTG;
import com.hbm.dim.noise.OpenSimplexNoise;

/**
 * Roses and dandelions at random heights.
 *
 * @author WhichOnesPink
 *
 */
public class DecoFlowersRTG extends DecoBase {

	private final WorldGenerator worldGenerator = new WorldGenFlowersRTG();

	public float strengthFactor = 0f; // Higher = more flowers; batches of 16 attempts.
	public int maxY = 255; // Height restriction.
	public int chance = 1; // Higher = more rare.

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, FLOWERS)) {

			int loops = (this.strengthFactor > 0f) ? (int) this.strengthFactor : 1;
			for (int i = 0; i < loops * 16; i++) {
				int intX = chunkX + rand.nextInt(16);
				int intZ = chunkY + rand.nextInt(16);
				int intY = rand.nextInt(this.maxY);

				if (rand.nextInt(this.chance) == 0) {
					this.worldGenerator.generate(world, rand, intX, intY, intZ);
				}
			}
		}
	}
}
