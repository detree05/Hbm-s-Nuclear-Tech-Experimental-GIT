package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.REED;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenNTMReed;

/** NTM reed beds fringing standing water. Seeds at surface level, where ponds and lakes sit. */
public class DecoNTMReed extends DecoBase {

	private static final int MAX_Y = GravLevels.offset(128);

	private final WorldGenerator generator;
	private final float strength;

	/**
	 * shoreRadius is how far from dry ground a reed may take hold; minOpenWater is how much water must
	 * remain free in a 7x7 around it, which keeps reeds off puddles and stops patches filling solid.
	 */
	public DecoNTMReed(float strength, int shoreRadius, int minOpenWater) {
		this.generator = new WorldGenNTMReed(16, shoreRadius, minOpenWater, 3);
		this.strength = strength;
	}

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, REED)) {

			int count = scaledCount(this.strength, rand);
			for (int i = 0; i < count; i++) {
				int x = chunkX + rand.nextInt(16);
				int z = chunkY + rand.nextInt(16);
				int y = world.getHeightValue(x, z);

				if (y <= MAX_Y) {
					this.generator.generate(world, rand, x, y, z);
				}
			}
		}
	}
}
