package com.hbm.blocks.generic;

import com.hbm.dim.moon.BiomeGenMoon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.material.Material;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;

public class BlockMoonTurf extends BlockFalling {

	private static final int SAMPLE_RANGE = 16;
	private static final int SAMPLE_STEP = 4;
	private static final int SAMPLE_COUNT = (SAMPLE_RANGE * 2) / SAMPLE_STEP + 1;
	private static final double FALLOFF_RADIUS = 18.0D;
	private static final double[] WEIGHTS = new double[SAMPLE_COUNT * SAMPLE_COUNT];

	static {
		double radiusSq = FALLOFF_RADIUS * FALLOFF_RADIUS;
		for(int ix = 0; ix < SAMPLE_COUNT; ix++) {
			int dx = -SAMPLE_RANGE + ix * SAMPLE_STEP;
			for(int iz = 0; iz < SAMPLE_COUNT; iz++) {
				int dz = -SAMPLE_RANGE + iz * SAMPLE_STEP;
				double distSq = dx * dx + dz * dz;
				if(distSq >= radiusSq) continue;
				double weight = 1.0D - distSq / radiusSq;
				WEIGHTS[ix * SAMPLE_COUNT + iz] = weight * weight;
			}
		}
	}

	public BlockMoonTurf(Material material) {
		super(material);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
		double red = 0.0D;
		double green = 0.0D;
		double blue = 0.0D;
		double total = 0.0D;

		for(int ix = 0; ix < SAMPLE_COUNT; ix++) {
			int dx = -SAMPLE_RANGE + ix * SAMPLE_STEP;
			for(int iz = 0; iz < SAMPLE_COUNT; iz++) {
				double weight = WEIGHTS[ix * SAMPLE_COUNT + iz];
				if(weight <= 0.0D) continue;

				int dz = -SAMPLE_RANGE + iz * SAMPLE_STEP;
				int tint = getTint(world, x + dx, y, z + dz);
				red += weight * ((tint >> 16) & 0xFF);
				green += weight * ((tint >> 8) & 0xFF);
				blue += weight * (tint & 0xFF);
				total += weight;
			}
		}

		if(total <= 0.0D) return 0xFFFFFF;

		return ((int) (red / total) & 0xFF) << 16 | ((int) (green / total) & 0xFF) << 8 | ((int) (blue / total) & 0xFF);
	}

	@SideOnly(Side.CLIENT)
	private static int getTint(IBlockAccess world, int x, int y, int z) {
		BiomeGenBase biome = world.getBiomeGenForCoords(x, z);

		if(biome instanceof BiomeGenMoon) return biome.getBiomeGrassColor(x, y, z);

		return 0xFFFFFF;
	}
}
