package com.hbm.world.gen.util;

import com.hbm.util.Compat;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;

/**
 * COMPAT(RWG2): Realistic World Gen 2 maps all terrain onto a few base biomes (plains, hot plains, ...)
 * with vanilla default heightVariation, so NTM's biome-based spawn conditions don't see cliffs. NTM then
 * sets the floor at the average surface and its air blocks cut a box into the slope. This check lets
 * surface structures skip such uneven footprints instead of carving their bounding box into cliffs.
 */
public class RWG2Compat {

	private static final int MAX_SURFACE_DEVIATION = 6;

	public static boolean isTooUneven(World world, StructureBoundingBox footprint) {
		if(!"rwg2.world.ChunkManagerRealistic".equals(world.getWorldChunkManager().getClass().getName())) return false;

		int total = 0;
		int samples = 0;
		int minSurface = Integer.MAX_VALUE;
		int maxSurface = Integer.MIN_VALUE;

		for(int x = footprint.minX; x <= footprint.maxX; x += 2) {
			for(int z = footprint.minZ; z <= footprint.maxZ; z += 2) {
				// Reading unloaded chunks during population would generate them, so skip those columns.
				if(!Compat.isPositionLoaded(world, x, z)) continue;

				int surface = world.getTopSolidOrLiquidBlock(x, z);

				// Step below tree trunks of already populated neighbours.
				while(surface > 0 && world.getBlock(x, surface - 1, z).getMaterial() == Material.wood) {
					surface--;
				}

				total += surface;
				samples++;
				if(surface < minSurface) minSurface = surface;
				if(surface > maxSurface) maxSurface = surface;
			}
		}

		if(samples == 0) return false;

		int mean = total / samples;

		return maxSurface - mean > MAX_SURFACE_DEVIATION || mean - minSurface > MAX_SURFACE_DEVIATION;
	}
}
