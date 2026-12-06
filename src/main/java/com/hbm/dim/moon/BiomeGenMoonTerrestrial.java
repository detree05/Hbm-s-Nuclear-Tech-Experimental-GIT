package com.hbm.dim.moon;

import java.util.List;
import java.util.Random;

import com.hbm.dim.BiomeGenBaseCelestial;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.feature.WorldGenAbstractTree;
import net.minecraft.world.gen.feature.WorldGenCanopyTree;
import net.minecraft.world.gen.feature.WorldGenForest;

/**
 * Greened Mun surface: grass over dirt with trees. Deliberately not a {@link BiomeGenMoon}, so the
 * turf tint does not apply here. Unlike the other celestial biomes it keeps vanilla's spawn lists.
 */
public class BiomeGenMoonTerrestrial extends BiomeGenBaseCelestial {

	public static final int MEADOW = 0;
	public static final int FOREST = 1;
	public static final int DARK_FOREST = 2;

	private final int type;
	private final WorldGenAbstractTree birch = new WorldGenForest(false, false);
	private final WorldGenAbstractTree canopy = new WorldGenCanopyTree(false);

	public BiomeGenMoonTerrestrial(int id, String name, int type) {
		super(id);
		this.type = type;
		this.setBiomeName(name);
		this.setHeight(new BiomeGenBase.Height(0.125F, 0.05F));

		this.topBlock = Blocks.grass;
		this.fillerBlock = Blocks.dirt;

		this.theBiomeDecorator.generateLakes = false;
		this.theBiomeDecorator.sandPerChunk = 0;
		this.theBiomeDecorator.sandPerChunk2 = 0;
		this.theBiomeDecorator.clayPerChunk = 0;

		if(type == MEADOW) {
			this.setTemperatureRainfall(0.8F, 0.4F);
			this.theBiomeDecorator.treesPerChunk = -999; // vanilla plains: a tree only on the 1-in-10 bonus roll
			this.theBiomeDecorator.flowersPerChunk = 4;
			this.theBiomeDecorator.grassPerChunk = 10;
		} else if(type == FOREST) {
			this.setTemperatureRainfall(0.7F, 0.8F);
			this.theBiomeDecorator.treesPerChunk = 10;
			this.theBiomeDecorator.flowersPerChunk = 2;
			this.theBiomeDecorator.grassPerChunk = 2;
		} else {
			this.setTemperatureRainfall(0.7F, 0.8F);
			this.theBiomeDecorator.treesPerChunk = 8;
			this.theBiomeDecorator.flowersPerChunk = 2;
			this.theBiomeDecorator.grassPerChunk = 2;
		}
	}

	@Override
	public WorldGenAbstractTree func_150567_a(Random rand) {
		if(type == DARK_FOREST) {
			if(rand.nextInt(4) != 0) return canopy;
			return rand.nextBoolean() ? birch : worldGeneratorTrees;
		}
		if(type == FOREST) return rand.nextInt(3) == 0 ? birch : worldGeneratorTrees;
		return worldGeneratorTrees;
	}

	// Vanilla lists, which BiomeGenBase's constructor fills and the celestial base class drops
	@SuppressWarnings("rawtypes")
	@Override
	public List getSpawnableList(EnumCreatureType creatureType) {
		if(creatureType == EnumCreatureType.monster) return spawnableMonsterList;
		if(creatureType == EnumCreatureType.creature) return spawnableCreatureList;
		if(creatureType == EnumCreatureType.waterCreature) return spawnableWaterCreatureList;
		return spawnableCaveCreatureList;
	}

}
