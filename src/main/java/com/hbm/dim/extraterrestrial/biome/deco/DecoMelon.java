package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.PUMPKIN;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenMelon;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.noise.OpenSimplexNoise;

/**
 * Scattered melon patches. WorldGenMelon makes 64 attempts around the given
 * point and only sticks where the block below is grass, so seeding it from the surface height gives the
 * loose clusters instead of a solid slab.
 */
public class DecoMelon extends DecoBase {

	private final WorldGenerator worldGenerator = new WorldGenMelon();

	public int minY = 1; // Height restriction.
	public int maxY = 255; // Height restriction.
	public int chance = 1; // 1-in-N chunks get a patch.

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		// COMPAT(other mods): vanilla melons ride the pumpkin decoration event, so third-party terrain control sees them.
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, PUMPKIN)) {

			if (rand.nextInt(this.chance) == 0) {
				int intX = chunkX + rand.nextInt(16);
				int intZ = chunkY + rand.nextInt(16);
				int intY = world.getHeightValue(intX, intZ);

				if (intY >= this.minY && intY <= this.maxY) {
					this.worldGenerator.generate(world, rand, intX, intY, intZ);
				}
			}
		}
	}
}
