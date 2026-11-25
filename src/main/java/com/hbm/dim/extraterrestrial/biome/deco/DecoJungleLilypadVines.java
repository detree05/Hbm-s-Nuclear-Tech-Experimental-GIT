package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.LILYPAD;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenWaterlily;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenVines;

/**
 *
 * @author WhichOnesPink
 *
 */
public class DecoJungleLilypadVines extends DecoBase {

	@Override
	public void generate(World world, Random rand, int blockX, int blockY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, blockX, blockY, LILYPAD)) {

			WorldGenerator worldgeneratorLilypads = new WorldGenWaterlily();
			WorldGenerator worldgeneratorVines = new WorldGenVines();
			Block vb;

			for (int b33 = 0; b33 < 5; b33++) {
				int j6 = blockX + rand.nextInt(16);
				int k10 = blockY + rand.nextInt(16);
				int z52 = world.getHeightValue(j6, k10);

				for (int h44 = 0; h44 < 8; h44++) {

					if (z52 > 64) {
						worldgeneratorLilypads.generate(world, rand, j6, z52, k10);
					}
				}

				boolean blocked = false;

				for (int h44 = 100; h44 > 0; h44--) {
					vb = world.getBlock(j6, h44, k10);
					if (vb == Blocks.obsidian || vb == Blocks.stone
						|| vb == Blocks.cobblestone
						|| vb == Blocks.gravel) {
						blocked = true;
						break;
					}
				}

				if (blocked) continue;

				worldgeneratorVines.generate(world, rand, j6, z52, k10);
			}
		}
	}
}
