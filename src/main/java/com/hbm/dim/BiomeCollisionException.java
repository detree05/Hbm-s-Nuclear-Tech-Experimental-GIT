package com.hbm.dim;

import net.minecraft.world.biome.BiomeGenBase;

public class BiomeCollisionException extends RuntimeException {

	public BiomeCollisionException(BiomeGenBase biome) {
		super("Biome ID conflict: " + (biome == null ? "unknown" : biome.biomeID + " (" + biome.biomeName + ")"));
	}
}
