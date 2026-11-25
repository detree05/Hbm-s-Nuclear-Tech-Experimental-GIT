package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.REED;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenReed;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.noise.OpenSimplexNoise;

/**
 *
 * @author WhichOnesPink
 *
 */
public class DecoReed extends DecoBase {

	private static final int MAX_Y = 255;

	private final WorldGenerator worldGenerator = new WorldGenReed();

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, REED)) {
			int intX = chunkX + rand.nextInt(16) + 8;
			int intY = rand.nextInt(MAX_Y);
			int intZ = chunkY + rand.nextInt(16) + 8;

			this.worldGenerator.generate(world, rand, intX, intY, intZ);
		}
	}
}
