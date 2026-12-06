package com.hbm.dim.moon;

import com.hbm.dim.WorldChunkManagerCelestial;
import com.hbm.dim.trait.CBT_Terraform;

import net.minecraft.world.biome.BiomeGenBase;

/** Mun biomes with the terraformed surface laid over them. The coarse generation grid stays the raw Mun biomes. */
public class WorldChunkManagerMoon extends WorldChunkManagerCelestial {

	private final WorldProviderMoon provider;

	public WorldChunkManagerMoon(BiomeGenLayers layers, WorldProviderMoon provider) {
		super(layers);
		this.provider = provider;
	}

	@Override
	public BiomeGenBase[] getBiomeGenAt(BiomeGenBase[] biomes, int x, int z, int width, int length, boolean flag) {
		biomes = super.getBiomeGenAt(biomes, x, z, width, length, flag);

		// A cached chunk was already filled through this method, terraforming included
		if(flag && width == 16 && length == 16 && (x & 15) == 0 && (z & 15) == 0) return biomes;

		MoonTerraform terraform = provider.getTerraform();
		if(terraform == null) return biomes;

		terraform.apply(biomes, x, z, width, length, CBT_Terraform.progressOf(provider.worldObj));

		return biomes;
	}

}
