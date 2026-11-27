package com.hbm.dim.extraterrestrial.hollows;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.hbm.dim.extraterrestrial.biome.BiomeGenBaseGrav;

public class GravHollowsDecorator {

	private static final int MIN_Y = HollowsGenUtil.MIN_Y;
	private static final int MAX_Y = HollowsGenUtil.MAX_Y;
	private static final int SCAN = 32;

	private final WorldGenAncientTree ancientTree = new WorldGenAncientTree(MAX_Y);
	private final WorldGenGiantAncientTree giantAncientTree = new WorldGenGiantAncientTree(MAX_Y);
	private final WorldGenAmethyst amethyst = new WorldGenAmethyst();
	private final WorldGenArchaicVine archaicVine = new WorldGenArchaicVine();
	private final WorldGenForestRock forestRock = new WorldGenForestRock();
	private final WorldGenCaveLake caveLake = new WorldGenCaveLake();
	private final WorldGenCaveGrass caveGrass = new WorldGenCaveGrass();
	private final WorldGenVolcanoBoulder volcanoBoulder = new WorldGenVolcanoBoulder();
	private final WorldGenHollowsWaterfall waterfall = new WorldGenHollowsWaterfall();
	private final WorldGenMossPatch mossFloor = new WorldGenMossPatch(false, 1, 1, 0.8F, 4, 7, 0.3F);
	private final WorldGenMossPatch mossCeiling = new WorldGenMossPatch(true, 1, 2, 0.08F, 4, 7, 0.3F);

	public void decorate(World world, Random rand, int chunkX, int chunkZ) {
		int baseX = chunkX * 16 + 8;
		int baseZ = chunkZ * 16 + 8;

		decorateMossPatches(world, rand, baseX, baseZ);
		decorateAncientTrees(world, rand, baseX, baseZ, chunkX, chunkZ);
		decorateGiantTrees(world, rand, baseX, baseZ);
		decorateArchaicVines(world, rand, baseX, baseZ);
		decorateGrassPatches(world, rand, baseX, baseZ);
		decorateForestRocks(world, rand, baseX, baseZ);
		decorateLakes(world, rand, baseX, baseZ);
		decorateAmethyst(world, rand, baseX, baseZ);
		decorateVolcanoBoulders(world, rand, baseX, baseZ);
		decorateWaterfalls(world, rand, baseX, baseZ);
	}

	private void decorateMossPatches(World world, Random rand, int baseX, int baseZ) {
		for (int i = 0; i < 4; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int floor = findFloor(world, x, randomStartY(rand), z);
			if (floor < 0 || floor + 1 > MAX_Y) continue;

			mossFloor.generate(world, rand, x, floor + 1, z);
		}

		for (int i = 0; i < 3; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int ceiling = findCeiling(world, x, randomStartY(rand), z);
			if (ceiling < 0) continue;

			int y = ceiling - 1;
			if (y < MIN_Y) continue;

			mossCeiling.generate(world, rand, x, y, z);
		}
	}

	private void decorateAncientTrees(World world, Random rand, int baseX, int baseZ, int chunkX, int chunkZ) {
		int count = ancientTreeCount(chunkX, chunkZ);

		for (int i = 0; i < count; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int floor = findFloor(world, x, randomStartY(rand), z);
			if (floor < 0 || floor + 1 > MAX_Y) continue;

			ancientTree.generate(world, rand, x, floor + 1, z);
		}
	}

	private void decorateGiantTrees(World world, Random rand, int baseX, int baseZ) {
		int count = rand.nextInt(3);

		for (int i = 0; i < count; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int floor = findFloor(world, x, randomStartY(rand), z);
			if (floor < 0 || floor + 1 > MAX_Y) continue;

			giantAncientTree.generate(world, rand, x, floor + 1, z);
		}
	}

	private void decorateArchaicVines(World world, Random rand, int baseX, int baseZ) {
		int count = 15 + rand.nextInt(16);

		for (int i = 0; i < count; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int ceiling = findCeiling(world, x, randomStartY(rand), z);
			if (ceiling < 0) continue;

			int y = ceiling - 1;
			if (y < MIN_Y) continue;

			archaicVine.generate(world, rand, x, y, z);
		}
	}

	private void decorateGrassPatches(World world, Random rand, int baseX, int baseZ) {
		int patches = 60;

		for (int i = 0; i < patches; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int floor = findFloor(world, x, randomStartY(rand), z);
			if (floor < 0 || floor + 1 > MAX_Y) continue;

			caveGrass.generate(world, rand, x, floor + 1, z);
		}
	}

	private void decorateForestRocks(World world, Random rand, int baseX, int baseZ) {
		int count = 10 + rand.nextInt(11);

		for (int i = 0; i < count; i++) {
			if (rand.nextInt(4) != 0) continue;

			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int floor = findFloor(world, x, randomStartY(rand), z);
			if (floor < 0) continue;

			forestRock.generate(world, rand, x, floor, z);
		}
	}

	private void decorateLakes(World world, Random rand, int baseX, int baseZ) {
		int count = 10 + rand.nextInt(11);

		for (int i = 0; i < count; i++) {
			if (rand.nextInt(7) != 0) continue;

			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int floor = findFloor(world, x, randomStartY(rand), z);
			if (floor < MIN_Y + 4) continue;

			caveLake.generate(world, rand, x, floor, z);
		}
	}

	private void decorateAmethyst(World world, Random rand, int baseX, int baseZ) {
		int count = 1 + rand.nextInt(2);

		for (int i = 0; i < count; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int ceiling = findCeiling(world, x, randomStartY(rand), z);
			if (ceiling < 0) continue;

			int y = ceiling - 1;
			if (y < MIN_Y) continue;

			amethyst.generate(world, rand, x, y, z);
		}
	}

	private void decorateVolcanoBoulders(World world, Random rand, int baseX, int baseZ) {
		int count = (20 + rand.nextInt(16)) / 6;

		for (int i = 0; i < count; i++) {
			int x = baseX + rand.nextInt(16);
			int z = baseZ + rand.nextInt(16);
			int floor = findFloor(world, x, randomStartY(rand), z);
			if (floor < 0) continue;

			volcanoBoulder.generate(world, rand, x, floor, z);
		}
	}

	private void decorateWaterfalls(World world, Random rand, int baseX, int baseZ) {
		// Roughly one static fall per three chunks; a rejected spot (no lake beneath) leaves no fall.
		if (rand.nextInt(3) == 0) {
			waterfall.generate(world, rand, baseX, baseZ);
		}

		// Under the ocean a separate fall pours sea water through the roof into a micro lake below.
		if (world.getBiomeGenForCoords(baseX, baseZ) == BiomeGenBaseGrav.gravOcean && rand.nextInt(2) == 0) {
			waterfall.generateOceanFed(world, rand, baseX, baseZ);
		}
	}

	/** Their noise_based_count (factor 35, offset 0.1, ratio 40), cut to about a third. */
	private int ancientTreeCount(int chunkX, int chunkZ) {
		double noise = ACSimplexNoise.noise(chunkX * 16 / 35.0D, chunkZ * 16 / 35.0D);
		int count = (int) ((noise + 0.1D) * 40.0D);
		if (count < 0) count = 0;
		return count / 3;
	}

	private int randomStartY(Random rand) {
		return MIN_Y + rand.nextInt(MAX_Y - MIN_Y + 1);
	}

	/** Environment scan down: first solid top face below an air column, ignoring plants. */
	private int findFloor(World world, int x, int startY, int z) {
		if (!world.blockExists(x, startY, z)) return -1;
		if (!HollowsGenUtil.isAirLike(world, x, startY, z)) return -1;

		int min = Math.max(MIN_Y, startY - SCAN);

		for (int y = startY; y >= min; y--) {
			if (!world.blockExists(x, y, z)) return -1;

			Block block = world.getBlock(x, y, z);
			if (HollowsGenUtil.isAirLike(world, x, y, z)) continue;
			if (block.isReplaceable(world, x, y, z) && !block.getMaterial().isLiquid()) continue;

			if (!block.isSideSolid(world, x, y, z, ForgeDirection.UP)) return -1;
			if (block.isLeaves(world, x, y, z) || block.isWood(world, x, y, z)) return -1;
			return y;
		}

		return -1;
	}

	/** Environment scan up: first block with a sturdy bottom face within 32 air steps. */
	private int findCeiling(World world, int x, int startY, int z) {
		if (!world.blockExists(x, startY, z)) return -1;
		if (!HollowsGenUtil.isAirLike(world, x, startY, z)) return -1;

		int max = Math.min(MAX_Y, startY + SCAN);

		for (int y = startY + 1; y <= max; y++) {
			if (!world.blockExists(x, y, z)) return -1;

			Block block = world.getBlock(x, y, z);
			if (block.isSideSolid(world, x, y, z, ForgeDirection.DOWN)) return y;
			if (!HollowsGenUtil.isAirLike(world, x, y, z)) return -1;
		}

		return -1;
	}

}
