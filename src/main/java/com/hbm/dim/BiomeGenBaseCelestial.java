package com.hbm.dim;

import java.util.ArrayList;
import java.util.List;

import com.hbm.config.SpaceConfig;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.world.biome.BiomeGenBase;

public abstract class BiomeGenBaseCelestial extends BiomeGenBase {

	public BiomeGenBaseCelestial(int id) {
		super(checkId(id));
	}

	// Tricking Java into letting us do shit before super is called
	private static int checkId(int id) {
		if(!SpaceConfig.crashOnBiomeConflict) return id;

		BiomeGenBase[] biomeList = BiomeGenBase.getBiomeGenArray();

		// If we go outside the bounds, don't crash here, it'll crash elsewhere already, with a more useful message
		if(id < biomeList.length && biomeList[id] != null && !(biomeList[id] instanceof BiomeGenBaseCelestial))
			throw new BiomeCollisionException(biomeList[id]);

		return id;
	}

	// Nothing spawns on celestial bodies; this also drops the vanilla animals BiomeGenBase's constructor adds
	@SuppressWarnings("rawtypes")
	@Override
	public List getSpawnableList(EnumCreatureType type) {
		return new ArrayList<SpawnListEntry>();
	}

}
