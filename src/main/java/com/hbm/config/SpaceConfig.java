package com.hbm.config;

import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;

public class SpaceConfig {

	public static int orbitDimension = -413;
	public static int orbitBiome = 126;
	public static int maxStationDistance = 32_000;
	public static int crewLandingRadius = 1_000;
	public static int terraformerSpeed = 1;

	public static int moonDimension = 413_015;
	public static int moonBiome = 125;

	public static int gravDimension = 413_026;
	// Grav biomes count down from the Mun's; see BiomeGenBaseGrav
	public static int gravOceanBiome = 124;
	public static int gravBeachBiome = 123;
	public static int gravBoulderShoreBiome = 122;
	public static int gravGroveBiome = 121;
	public static int gravMarshBiome = 120;
	public static int gravHighlandBiome = 119;
	public static int gravSpikesBiome = 118;
	public static int gravMountainsBiome = 117;
	// More Mun biomes, continuing below Grav's lowest
	public static int moonAshlandsBiome = 116;
	public static int moonOchreFlatsBiome = 115;
	public static int moonSilverPlainsBiome = 114;
	// Terrestrial Mun biomes, grown by terraforming
	public static int moonMeadowBiome = 113;
	public static int moonForestBiome = 112;
	public static int moonDarkForestBiome = 111;
	public static boolean crashOnBiomeConflict = true;

	public static void loadFromConfig(Configuration config) {
		final String CATEGORY_DIM = CommonConfig.CATEGORY_DIMS;
		orbitDimension = CommonConfig.createConfigInt(config, CATEGORY_DIM, "19.00_orbitDimension", "Orbital dimension ID", orbitDimension);
		moonDimension = CommonConfig.createConfigInt(config, CATEGORY_DIM, "17.01_moonDimension", "Mun dimension ID", moonDimension);
		gravDimension = CommonConfig.createConfigInt(config, CATEGORY_DIM, "17.02_gravDimension", "Grav dimension ID", gravDimension);

		final String CATEGORY_GENERAL = CommonConfig.CATEGORY_GENERAL;
		maxStationDistance = CommonConfig.createConfigInt(config, CATEGORY_GENERAL, "1.93_maxStationDistance", "How far from the center of the dimension can orbital stations be generated", maxStationDistance);
		crashOnBiomeConflict = CommonConfig.createConfigBool(config, CATEGORY_GENERAL, "1.94_crashOnBiomeConflict", "Crash if a celestial biome ID conflicts with an existing biome", crashOnBiomeConflict);
		crewLandingRadius = CommonConfig.createConfigInt(config, CATEGORY_GENERAL, "1.95_crewLandingRadius", "Crew capsules land at a random point within this many blocks of 0,0 on the target body", crewLandingRadius);
		terraformerSpeed = CommonConfig.createConfigInt(config, CATEGORY_GENERAL, "1.96_terraformerSpeed", "Terraformer speed multiplier (testing): terraforming rates and gas, water and item use are multiplied by this, power use is not", terraformerSpeed);

		final String CATEGORY_BIOME = CommonConfig.CATEGORY_BIOMES;
		orbitBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B03_orbitBiome", "Space Biome ID", orbitBiome);
		moonBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B04_moonBiome", "Mun Biome ID", moonBiome);
		gravOceanBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B05_gravOceanBiome", "Grav Ocean Biome ID", gravOceanBiome);
		gravBeachBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B06_gravBeachBiome", "Grav Shore Biome ID", gravBeachBiome);
		gravBoulderShoreBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B07_gravBoulderShoreBiome", "Grav Boulder Shore Biome ID", gravBoulderShoreBiome);
		gravGroveBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B08_gravGroveBiome", "Grav Grove Biome ID", gravGroveBiome);
		gravMarshBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B09_gravMarshBiome", "Grav Marshland Biome ID", gravMarshBiome);
		gravHighlandBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B10_gravHighlandBiome", "Grav Highland Biome ID", gravHighlandBiome);
		gravSpikesBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B11_gravSpikesBiome", "Grav Spires Biome ID", gravSpikesBiome);
		gravMountainsBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B12_gravMountainsBiome", "Grav Highpeaks Biome ID", gravMountainsBiome);
		moonAshlandsBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B13_moonAshlandsBiome", "Mun Ashlands Biome ID", moonAshlandsBiome);
		moonOchreFlatsBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B14_moonOchreFlatsBiome", "Mun Ochre Flats Biome ID", moonOchreFlatsBiome);
		moonSilverPlainsBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B15_moonSilverPlainsBiome", "Mun Silver Plains Biome ID", moonSilverPlainsBiome);
		moonMeadowBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B16_moonMeadowBiome", "Mun Meadow Biome ID", moonMeadowBiome);
		moonForestBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B17_moonForestBiome", "Mun Forest Biome ID", moonForestBiome);
		moonDarkForestBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B18_moonDarkForestBiome", "Mun Dark Forest Biome ID", moonDarkForestBiome);
	}

	public static boolean inOrbit(World world) {
		return world != null && world.provider != null && world.provider.dimensionId == orbitDimension;
	}
}
