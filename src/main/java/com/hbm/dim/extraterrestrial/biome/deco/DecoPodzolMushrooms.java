package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.SHROOM;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.noise.OpenSimplexNoise;

/** Brown and red mushrooms on podzol only, placed at the surface height rather than a random Y. */
public class DecoPodzolMushrooms extends DecoBase {

	private static final int MIN_Y = GravLevels.offset(63);
	private static final int MAX_Y = GravLevels.offset(130);

	private final int loops;
	private final int chance;

	/** strength is the attempts per chunk, chance a 1-in-N roll per attempt. */
	public DecoPodzolMushrooms(float strength, int chance) {
		this.loops = (int) strength;
		this.chance = chance;
	}

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, SHROOM)) {

			for (int i = 0; i < this.loops; i++) {
				if (this.chance > 1 && rand.nextInt(this.chance) != 0) continue;

				int x = chunkX + rand.nextInt(16);
				int z = chunkY + rand.nextInt(16);
				int y = world.getHeightValue(x, z);

				if (y < MIN_Y || y > MAX_Y) continue;

				Block ground = world.getBlock(x, y - 1, z);
				if (ground != Blocks.dirt || world.getBlockMetadata(x, y - 1, z) != 2) continue;
				if (!world.isAirBlock(x, y, z)) continue;

				// Podzol keeps mushrooms alive regardless of light, so no light check is needed.
				Block shroom = rand.nextBoolean() ? Blocks.brown_mushroom : Blocks.red_mushroom;
				world.setBlock(x, y, z, shroom, 0, 2);
			}
		}
	}
}
