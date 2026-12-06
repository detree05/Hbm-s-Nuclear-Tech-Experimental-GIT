package com.hbm.dim.moon;

import com.hbm.dim.WorldChunkManagerCelestial.BiomeGenLayers;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.dim.moon.genlayer.GenLayerMoonBiomes;
import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.Fluids;

import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.GenLayerFuzzyZoom;
import net.minecraft.world.gen.layer.GenLayerSmooth;
import net.minecraft.world.gen.layer.GenLayerVoronoiZoom;
import net.minecraft.world.gen.layer.GenLayerZoom;

public class WorldProviderMoon extends WorldProviderCelestial {

	// Set once the chunk generator exists, which is never on the client
	private MoonTerraform terraform;

	@Override
	public void registerWorldChunkManager() {
		this.worldChunkMgr = new WorldChunkManagerMoon(createBiomeGenerators(worldObj.getSeed()), this);
	}

	@Override
	public String getDimensionName() {
		return "Mun";
	}

	@Override
	public FluidStack getBedrockAcid() {
		return new FluidStack(Fluids.METHANOL, 1_000);
	}

	@Override
	public IChunkProvider createChunkGenerator() {
		ChunkProviderMoon provider = new ChunkProviderMoon(this.worldObj, this.getSeed());
		terraform = new MoonTerraform(this.getSeed(), provider);
		return provider;
	}

	public MoonTerraform getTerraform() {
		return terraform;
	}

	private static BiomeGenLayers createBiomeGenerators(long seed) {
		GenLayer biomes = new GenLayerMoonBiomes(seed);

		// Zoom + smooth to grow the scattered picks into broad, softly bordered patches.
		biomes = new GenLayerFuzzyZoom(2000L, biomes);
		biomes = new GenLayerZoom(2001L, biomes);
		biomes = new GenLayerZoom(1000L, biomes);
		biomes = new GenLayerSmooth(1001L, biomes);
		biomes = new GenLayerZoom(1002L, biomes);
		biomes = new GenLayerZoom(1003L, biomes);
		biomes = new GenLayerSmooth(1004L, biomes);
		biomes = new GenLayerZoom(1005L, biomes);
		biomes = new GenLayerZoom(1006L, biomes);
		biomes = new GenLayerSmooth(1007L, biomes);

		GenLayer voronoi = new GenLayerVoronoiZoom(10L, biomes);

		return new BiomeGenLayers(biomes, voronoi, seed);
	}

}
