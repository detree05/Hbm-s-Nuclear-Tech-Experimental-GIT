package com.hbm.dim.extraterrestrial.worldgen;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import com.hbm.dim.noise.OpenSimplexNoise;

// A shallow dome over a tapering keel. Placement is the chunk provider's job; this only shapes one island.
public class WorldGenFloatingIsland {

	/** Keel depth as a multiple of radius; the provider needs it to hang the island clear of the ground. */
	public static final float KEEL_SCALE = 1.15f;

	/** Widest the noise-warped outline can push past the nominal radius. */
	public static final float EDGE_SCALE = 1.45f;

	private static final float CROWN_SCALE = 0.22f;

	public static void build(Block[] blocks, byte[] metas, int chunkX, int chunkZ, int centerX, int centerZ, int baseY,
		float radius, Block topBlock, Block fillerBlock, Block stoneBlock, OpenSimplexNoise simplex) {

		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				int worldX = chunkX * 16 + x;
				int worldZ = chunkZ * 16 + z;

				// Warping the outline rather than the radius keeps the island from reading as a disc.
				float edge = radius * (1f + simplex.noise2(worldX / 26f, worldZ / 26f) * 0.3f
					+ simplex.octave(1)
						.noise2(worldX / 9f, worldZ / 9f) * 0.12f);
				if (edge < 2f) continue;

				float dx = worldX - centerX;
				float dz = worldZ - centerZ;
				float dist = (float) Math.sqrt(dx * dx + dz * dz);
				if (dist >= edge) continue;

				float t = dist / edge;

				float top = baseY + (1f - t * t) * radius * CROWN_SCALE + simplex.octave(2)
					.noise2(worldX / 15f, worldZ / 15f) * 1.6f;

				// Frays near the tip, so the underside ends in stalactites instead of a clean cone.
				float bottom = baseY - (float) Math.pow(1f - t, 1.7f) * radius * KEEL_SCALE + simplex.octave(3)
					.noise2(worldX / 6f, worldZ / 6f) * 2.4f;

				int topY = Math.min((int) top, 254);
				int bottomY = Math.max((int) bottom, 1);

				for (int y = bottomY; y <= topY; y++) {
					int index = x << 12 | z << 8 | y;
					if (blocks[index] != Blocks.air) continue; // Never eat into terrain that reaches this high.

					blocks[index] = y == topY ? topBlock : (y > topY - 4 ? fillerBlock : stoneBlock);
					metas[index] = 0;
				}
			}
		}
	}
}
