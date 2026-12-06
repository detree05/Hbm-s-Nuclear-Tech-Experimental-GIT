package com.hbm.dim.moon;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.BiomeGenBaseCelestial;

import net.minecraft.world.biome.BiomeGenBase;

public class BiomeGenMoon extends BiomeGenBaseCelestial {

	public static final BiomeGenBase biome = new BiomeGenMoon(SpaceConfig.moonBiome, "Mun", 0xFFFFFF);
	public static final BiomeGenBase ashlands = new BiomeGenMoon(SpaceConfig.moonAshlandsBiome, "Mun Ashlands", 0xC4C4C4);
	public static final BiomeGenBase ochreFlats = new BiomeGenMoon(SpaceConfig.moonOchreFlatsBiome, "Mun Ochre Flats", 0xEEE2CF);
	public static final BiomeGenBase silverPlains = new BiomeGenMoon(SpaceConfig.moonSilverPlainsBiome, "Mun Silver Plains", 0xDDE4EE);

	// The terrestrial biomes live here too, so both sides register them whenever the Mun biomes load
	public static final BiomeGenBase meadow = new BiomeGenMoonTerrestrial(SpaceConfig.moonMeadowBiome, "Mun Meadow", BiomeGenMoonTerrestrial.MEADOW);
	public static final BiomeGenBase forest = new BiomeGenMoonTerrestrial(SpaceConfig.moonForestBiome, "Mun Forest", BiomeGenMoonTerrestrial.FOREST);
	public static final BiomeGenBase darkForest = new BiomeGenMoonTerrestrial(SpaceConfig.moonDarkForestBiome, "Mun Dark Forest", BiomeGenMoonTerrestrial.DARK_FOREST);

	private final int turfColor;

	public BiomeGenMoon(int id, String name, int turfColor) {
		super(id);
		this.turfColor = turfColor;
		this.setBiomeName(name);
		this.setDisableRain();
		this.setTemperatureRainfall(-1.0F, 0.0F);

		this.theBiomeDecorator.generateLakes = false;

		this.setHeight(new BiomeGenBase.Height(0.125F, 0.05F));

		this.topBlock = ModBlocks.moon_turf;
		this.fillerBlock = ModBlocks.moon_rock;
	}

	@Override
	public int getBiomeGrassColor(int x, int y, int z) {
		return turfColor;
	}

}
