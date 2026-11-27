package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;

import com.hbm.blocks.ModBlocks;

public class WorldGenArchaicVine extends WorldGenerator {

	private static final int MAX_BODY = 11;

	@Override
	public boolean generate(World world, Random rand, int x, int y, int z) {
		if (y < HollowsGenUtil.MIN_Y || y > HollowsGenUtil.MAX_Y) {
			return false;
		}
		if (!HollowsGenUtil.isAirLike(world, x, y, z)) {
			return false;
		}
		if (world.getBlock(x, y + 1, z) != ModBlocks.archaic_vine
			&& world.getBlock(x, y + 1, z) != ModBlocks.archaic_vine_plant
			&& !world.getBlock(x, y + 1, z).isSideSolid(world, x, y + 1, z,
				net.minecraftforge.common.util.ForgeDirection.DOWN)) {
			return false;
		}

		int body = 1 + rand.nextInt(MAX_BODY);

		int available = 0;
		while (available < body + 1 && y - available >= HollowsGenUtil.MIN_Y
			&& HollowsGenUtil.isAirLike(world, x, y - available, z)) {
			available++;
		}
		if (available < 1) {
			return false;
		}

		int bodyCount = Math.min(body, available - 1);
		for (int i = 0; i < bodyCount; i++) {
			world.setBlock(x, y - i, z, ModBlocks.archaic_vine_plant, 0, 2);
		}

		world.setBlock(x, y - bodyCount, z, ModBlocks.archaic_vine, 0, 2);
		return true;
	}

}
