package com.hbm.config;

import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;

public class SpaceConfig {

	public static int orbitDimension = -413;
	public static int orbitBiome = 126;
	public static int maxStationDistance = 32_000;

	public static int moonDimension = 413_015;
	public static int moonBiome = 125;

	public static boolean crashOnBiomeConflict = true;

	public static void loadFromConfig(Configuration config) {
		final String CATEGORY_DIM = CommonConfig.CATEGORY_DIMS;
		orbitDimension = CommonConfig.createConfigInt(config, CATEGORY_DIM, "19.00_orbitDimension", "Orbital dimension ID", orbitDimension);
		moonDimension = CommonConfig.createConfigInt(config, CATEGORY_DIM, "17.01_moonDimension", "Mun dimension ID", moonDimension);

		final String CATEGORY_GENERAL = CommonConfig.CATEGORY_GENERAL;
		maxStationDistance = CommonConfig.createConfigInt(config, CATEGORY_GENERAL, "1.93_maxStationDistance", "How far from the center of the dimension can orbital stations be generated", maxStationDistance);
		crashOnBiomeConflict = CommonConfig.createConfigBool(config, CATEGORY_GENERAL, "1.94_crashOnBiomeConflict", "Crash if a celestial biome ID conflicts with an existing biome", crashOnBiomeConflict);

		final String CATEGORY_BIOME = CommonConfig.CATEGORY_BIOMES;
		orbitBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B03_orbitBiome", "Space Biome ID", orbitBiome);
		moonBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B04_moonBiome", "Mun Biome ID", moonBiome);
	}

	public static boolean inOrbit(World world) {
		return world != null && world.provider != null && world.provider.dimensionId == orbitDimension;
	}
}
