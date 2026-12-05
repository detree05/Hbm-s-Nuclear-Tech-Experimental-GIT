package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.REED;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.blocks.BlockCoral;
import com.hbm.blocks.BlockKelp;
import com.hbm.blocks.ModBlocks;
import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.OpenSimplexNoise;

// Grav seagrass, kelp and coral on the sea floor; the RTG-based biomes don't run BiomeDecoratorCelestial's flora.
public class DecoSeaFlora extends DecoBase {

	public int plantLoops = 24;
	public int coralLoops = 8;
	private static final int SEA_LEVEL = GravLevels.SEA_LEVEL;
	private static final int MIN_Y = GravLevels.offset(20);

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (!TerrainGen.decorate(world, rand, chunkX, chunkY, REED)) return;

		for (int i = 0; i < this.plantLoops; i++) {
			int x = chunkX + rand.nextInt(16);
			int z = chunkY + rand.nextInt(16);
			int y = seabedY(world, x, z);
			if (y > 0) plant(world, rand, x, y, z);
		}

		for (int i = 0; i < this.coralLoops; i++) {
			int x = chunkX + rand.nextInt(16);
			int z = chunkY + rand.nextInt(16);
			int y = seabedY(world, x, z);
			if (y > 0) coral(world, rand, x, y, z);
		}
	}

	/** Y of the first water block sitting on a valid seabed, or -1 if this column isn't submerged ground. */
	private int seabedY(World world, int x, int z) {
		if (!world.blockExists(x, SEA_LEVEL, z)) return -1;

		for (int y = SEA_LEVEL - 1; y > MIN_Y; y--) {
			Block block = world.getBlock(x, y, z);

			if (block.getMaterial() == Material.water) {
				if (BlockKelp.isSeabed(world.getBlock(x, y - 1, z))) return y;
				continue;
			}

			return -1;
		}

		return -1;
	}

	private void plant(World world, Random rand, int x, int y, int z) {
		// Keeps a water block above the tallest growth so nothing pokes out into the air.
		int ceiling = surfaceY(world, x, y, z) - 2;
		if (y > ceiling) return;

		switch (rand.nextInt(7)) {
			case 0:
			case 1:
			case 2:
				world.setBlock(x, y, z, ModBlocks.grav_seagrass, 0, 2);
				break;
			case 3:
				world.setBlock(x, y, z, ModBlocks.grav_glowgrass, 0, 2);
				break;
			case 4:
			case 5:
				if (y + 1 <= ceiling) {
					world.setBlock(x, y, z, ModBlocks.plant_tall_grav, 0, 2);
					world.setBlock(x, y + 1, z, ModBlocks.plant_tall_grav, 8, 2);
				}
				break;
			case 6:
				int room = ceiling - y + 1;
				if (room >= 2) {
					int height = 2 + rand.nextInt(Math.min(8, room) - 1);
					for (int h = 0; h < height; h++) {
						world.setBlock(x, y + h, z, ModBlocks.grav_kelp, 0, 1);
					}
				}
				break;
		}
	}

	private void coral(World world, Random rand, int x, int y, int z) {
		if (world.getBlock(x, y, z) != Blocks.water) return;

		int meta = rand.nextInt(BlockCoral.EnumCoral.values().length) + 8;

		// Lakes sit at arbitrary heights, so measure against this column's real surface.
		int ceiling = surfaceY(world, x, y, z) - 2;
		if (y > ceiling) return;

		world.setBlock(x, y - 1, z, ModBlocks.grav_coral_block, meta, 2);

		int oy = 0;
		int ox = 0;
		int oz = 0;

		while (oy < 8) {
			if (y + oy > ceiling) break;
			if (rand.nextBoolean()) break;

			if (oy > 0 && rand.nextBoolean()) {
				int nx = ox;
				int nz = oz;
				if (rand.nextBoolean()) {
					nx += rand.nextBoolean() ? 1 : -1;
				} else {
					nz += rand.nextBoolean() ? 1 : -1;
				}

				// Bridge into the new column at the previous level so the trunk stays face-connected.
				if (setCoral(world, rand, x + nx, y + oy - 1, z + nz, ModBlocks.grav_coral_block, meta, false,
					ceiling)) {
					ox = nx;
					oz = nz;
				}
			}

			if (!setCoral(world, rand, x + ox, y + oy, z + oz, ModBlocks.grav_coral_block, meta, false, ceiling)) {
				return;
			}

			setCoral(world, rand, x + ox + 1, y + oy, z + oz, ModBlocks.grav_coral, meta, true, ceiling);
			setCoral(world, rand, x + ox - 1, y + oy, z + oz, ModBlocks.grav_coral, meta, true, ceiling);
			setCoral(world, rand, x + ox, y + oy, z + oz + 1, ModBlocks.grav_coral, meta, true, ceiling);
			setCoral(world, rand, x + ox, y + oy, z + oz - 1, ModBlocks.grav_coral, meta, true, ceiling);

			oy++;
		}

		setCoral(world, rand, x + ox, y + oy, z + oz, ModBlocks.grav_coral, meta, false, ceiling);
	}

	/** Y of the lowest air block above this column's water, i.e. the water surface. */
	private int surfaceY(World world, int x, int y, int z) {
		for (int py = y; py < world.getHeight(); py++) {
			if (world.getBlock(x, py, z).getMaterial() != Material.water) return py;
		}

		return world.getHeight();
	}

	// Only replaces water, so coral never punches through terrain or pokes into air pockets.
	private boolean setCoral(World world, Random rand, int x, int y, int z, Block block, int meta, boolean chance,
		int ceiling) {
		if (y > ceiling) return false;
		if (chance && !rand.nextBoolean()) return false;
		if (!world.blockExists(x, y, z)) return false;
		Block existing = world.getBlock(x, y, z);
		// A trunk may overgrow a fan, otherwise a sideways step would almost always hit the previous level's fan.
		if (existing != Blocks.water
			&& !(block == ModBlocks.grav_coral_block && existing == ModBlocks.grav_coral)) return false;

		world.setBlock(x, y, z, block, meta, 2);
		return true;
	}
}
