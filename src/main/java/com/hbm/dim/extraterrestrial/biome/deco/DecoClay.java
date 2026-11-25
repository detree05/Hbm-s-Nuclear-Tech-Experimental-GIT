package com.hbm.dim.extraterrestrial.biome.deco;

import com.hbm.blocks.ModBlocks;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.CLAY;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.noise.OpenSimplexNoise;

// Vanilla-style clay circles in the bed of standing water.
public class DecoClay extends DecoBase {

	private static final int DISC_SIZE = 4; // Radius seed, as vanilla: 2 to DISC_SIZE - 1.

	public float strengthFactor = 1f; // Attempts per chunk.
	public int chance = 8; // Higher = more rare.

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (!TerrainGen.decorate(world, rand, chunkX, chunkY, CLAY)) return;

		int loops = scaledCount(this.strengthFactor, rand);

		for (int i = 0; i < loops; i++) {
			if (rand.nextInt(this.chance) != 0) continue;

			int x = chunkX + rand.nextInt(16);
			int z = chunkY + rand.nextInt(16);
			int y = world.getTopSolidOrLiquidBlock(x, z);

			// The column's lowest water block; dry land tops out in air and is skipped.
			if (y > 0 && world.getBlock(x, y, z)
				.getMaterial() == Material.water) {
				generateDisc(world, rand, x, y, z);
			}
		}
	}

	private void generateDisc(World world, Random rand, int x, int y, int z) {
		int radius = rand.nextInt(DISC_SIZE - 2) + 2;

		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (dx * dx + dz * dz > radius * radius) continue;

				// One layer either side of the waterline block, so a sloping bed keeps a ragged edge.
				for (int dy = -1; dy <= 1; dy++) {
					if (!world.blockExists(x + dx, y + dy, z + dz)) continue;
					if (!isBed(world.getBlock(x + dx, y + dy, z + dz))) continue;

					world.setBlock(x + dx, y + dy, z + dz, Blocks.clay, 0, 2);
				}
			}
		}
	}

	// Grav beds are sand or gravel in the shallows and grass/dirt where a lake sits above the shore band.
	private static boolean isBed(Block block) {
		return block == Blocks.dirt || ModBlocks.isGrass(block) || block == Blocks.sand || block == Blocks.gravel;
	}
}
