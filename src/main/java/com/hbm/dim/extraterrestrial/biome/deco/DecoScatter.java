package com.hbm.dim.extraterrestrial.biome.deco;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.noise.OpenSimplexNoise;

/**
 * Runs a self-scattering generator (flower patch, lily pads, hanging vines...) from a few surface points
 * per chunk. strength is the number of attempts, chance a 1-in-N roll per attempt.
 */
public class DecoScatter extends DecoBase {

	private final WorldGenerator generator;
	private final EventType event;
	private final int loops;
	private final int chance;
	private final int minY;
	private final int maxY;

	public DecoScatter(WorldGenerator generator, EventType event, float strength, int chance, int minY, int maxY) {
		this.generator = generator;
		this.event = event;
		this.loops = (int) strength;
		this.chance = chance;
		this.minY = minY;
		this.maxY = maxY;
	}

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (!TerrainGen.decorate(world, rand, chunkX, chunkY, this.event)) return;

		for (int i = 0; i < this.loops; i++) {
			if (this.chance > 1 && rand.nextInt(this.chance) != 0) continue;

			int x = chunkX + rand.nextInt(16) + 8;
			int z = chunkY + rand.nextInt(16) + 8;
			int y = world.getHeightValue(x, z);

			if (y >= this.minY && y <= this.maxY) {
				this.generator.generate(world, rand, x, y, z);
			}
		}
	}
}
