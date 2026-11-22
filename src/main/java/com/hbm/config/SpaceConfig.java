package com.hbm.config;

import net.minecraft.world.World;
import net.minecraftforge.common.config.Configuration;

public class SpaceConfig {

	public static int orbitDimension = -413;
	public static int orbitBiome = 126;
	public static int maxStationDistance = 32_000;

	public static void loadFromConfig(Configuration config) {
		final String CATEGORY_DIM = CommonConfig.CATEGORY_DIMS;
		orbitDimension = CommonConfig.createConfigInt(config, CATEGORY_DIM, "19.00_orbitDimension", "Orbital dimension ID", orbitDimension);

		final String CATEGORY_GENERAL = CommonConfig.CATEGORY_GENERAL;
		maxStationDistance = CommonConfig.createConfigInt(config, CATEGORY_GENERAL, "1.93_maxStationDistance", "How far from the center of the dimension can orbital stations be generated", maxStationDistance);

		final String CATEGORY_BIOME = CommonConfig.CATEGORY_BIOMES;
		orbitBiome = CommonConfig.createConfigInt(config, CATEGORY_BIOME, "17.B03_orbitBiome", "Space Biome ID", orbitBiome);
	}

	public static boolean inOrbit(World world) {
		return world != null && world.provider != null && world.provider.dimensionId == orbitDimension;
	}
}
