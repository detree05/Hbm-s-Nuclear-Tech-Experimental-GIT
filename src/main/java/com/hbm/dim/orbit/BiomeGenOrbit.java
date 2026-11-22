package com.hbm.dim.orbit;

import com.hbm.config.SpaceConfig;

import net.minecraft.world.biome.BiomeGenBase;

public class BiomeGenOrbit extends BiomeGenBase {

	public static final BiomeGenBase biome = register(new BiomeGenOrbit(SpaceConfig.orbitBiome));

	public BiomeGenOrbit(int id) {
		super(id);
		this.setBiomeName("Space");
		this.setDisableRain();
	}

	private static BiomeGenBase register(BiomeGenBase biome) {
		BiomeGenBase[] biomeList = BiomeGenBase.getBiomeGenArray();
		if(biome.biomeID >= 0 && biome.biomeID < biomeList.length) {
			biomeList[biome.biomeID] = biome;
		}
		return biome;
	}

}
