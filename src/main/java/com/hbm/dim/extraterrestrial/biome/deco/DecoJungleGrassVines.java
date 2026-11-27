package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.GRASS;

import java.util.Random;

import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenGrass;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenVines;

/**
 * 
 * @author WhichOnesPink
 *
 */
public class DecoJungleGrassVines extends DecoBase {

	private final WorldGenerator worldgeneratorGrass = new WorldGenGrass(Blocks.tallgrass, 1);
	private final WorldGenerator worldgeneratorDoubleTallgrass = new WorldGenGrass(Blocks.double_plant, 2);
	private final WorldGenerator worldgeneratorFern = new WorldGenGrass(Blocks.tallgrass, 2);
	private final WorldGenerator worldgeneratorLargeFern = new WorldGenGrass(Blocks.double_plant, 3);
	private final WorldGenerator worldgeneratorVines;

	/** Vines trail 1-in-hangChance, for minHang..maxHang blocks below where they take hold. */
	public DecoJungleGrassVines(int minHang, int maxHang, int hangChance) {
		this.worldgeneratorVines = new WorldGenVines(minHang, maxHang, hangChance);
	}

	@Override
	public void generate(World world, Random rand, int worldX, int worldY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, worldX, worldY, GRASS)) {

			for (int l14 = 0; l14 < 16; l14++) {
				int l19 = worldX + rand.nextInt(16);
				int j24 = worldY + rand.nextInt(16);
				int k22 = world.getHeightValue(l19, j24);

				if (rand.nextInt(8) == 0) {
					if (rand.nextBoolean()) {
						this.worldgeneratorGrass.generate(world, rand, l19, k22, j24);
					} else {
						this.worldgeneratorFern.generate(world, rand, l19, k22, j24);
					}
				}

				for (int h44 = 0; h44 < 4 && k22 > GravLevels.offset(63); h44++) {
					worldgeneratorVines.generate(world, rand, l19, k22, j24);
				}
			}

			for (int l14 = 0; l14 < 12; l14++) {
				int l19 = worldX + rand.nextInt(16);
				int j24 = worldY + rand.nextInt(16);
				int k22 = world.getHeightValue(l19, j24);

				if (rand.nextInt(5) == 0) {
					if (rand.nextBoolean()) {
						this.worldgeneratorDoubleTallgrass.generate(world, rand, l19, k22, j24);
					} else {
						this.worldgeneratorLargeFern.generate(world, rand, l19, k22, j24);
					}
				}
			}

			for (int l14 = 0; l14 < 16; l14++) {
				int l19 = worldX + rand.nextInt(16);
				int j24 = worldY + rand.nextInt(16);
				int k22 = world.getHeightValue(l19, j24);

				if (rand.nextInt(8) == 0) {
					if (rand.nextBoolean()) {
						this.worldgeneratorGrass.generate(world, rand, l19, k22, j24);
					} else {
						this.worldgeneratorFern.generate(world, rand, l19, k22, j24);
					}
				}

				if (k22 > GravLevels.offset(63)) {

					for (int h44 = 0; h44 < 8; h44++) {
						worldgeneratorVines.generate(world, rand, l19, k22, j24);
					}
				}
			}
		}
	}
}
