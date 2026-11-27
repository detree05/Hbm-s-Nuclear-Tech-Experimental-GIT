package com.hbm.dim.extraterrestrial.hollows;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.noise.OpenSimplexNoise;

public class GravHollows {

	public static final int CEILING_CAP = 104;
	public static final int WATER_LEVEL = 12;
	public static final int COLOR_TOP = 106;

	// Space kept between the hollow ceiling and the lowest nearby surface, and how far the ceiling
	// may drop per step. Together they keep the tier from breaking into the ocean floor.
	private static final int ROOF = 8;
	private static final int LIPSCHITZ = 2;
	private static final int CEILING_STEP = 3;

	// Extra terrain-height columns computed on each side of the chunk, and the resulting buffer size.
	public static final int PADDING = 4;
	public static final int PADDED_SIZE = 16 + PADDING * 2;

	// DinoBowl placement: random_spread spacing 4 / separation 2 in chunks, one bowl per region.
	private static final int REGION_CHUNKS = 4;
	private static final int REGION_SEPARATION = 2;
	private static final int MAX_BOWL_RADIUS = 100;
	private static final int BOWL_RADIUS = 100;
	private static final int BOWL_HEIGHT = 92;
	private static final int BOWL_CENTER_Y = 55;
	private static final int AC_BOWL_CENTER_Y = -1;

	// Sandstone bands from their surface rules: every 20 Y from y 62, one thick, plus one every
	// third layer, shifted down with the bowl's centre so they fall inside our tier.
	private static final int BAND_LAYERS = 15;
	private static final int BAND_THICKNESS = 1;
	private static final int BAND_DISTANCE = 20;
	private static final int AC_BAND_BASE_Y = 62;
	private static final int BAND_BASE_Y = AC_BAND_BASE_Y + (BOWL_CENTER_Y - AC_BOWL_CENTER_Y);
	private static final double BAND_NOISE_SCALE = 40.0;
	private static final boolean[] COPROLITH_BANDS = buildBands();

	// rawCeil/minHeight are needed for the chunk core plus the Lipschitz neighbourhood.
	private static final int Q_SIZE = 16 + LIPSCHITZ * 2;

	private final long seed;

	public GravHollows(long seed, OpenSimplexNoise simplex) {
		this.seed = seed;
	}

	/**
	 * Carves the tier into a chunk primer. {@code heights} is a PADDED_SIZE x PADDED_SIZE terrain
	 * height map indexed [x * PADDED_SIZE + z], with its origin at (chunkX * 16 - PADDING,
	 * chunkZ * 16 - PADDING).
	 */
	public void carve(int chunkX, int chunkZ, Block[] blocks, byte[] metas, float[] heights, int seaLevel) {
		int baseX = chunkX * 16;
		int baseZ = chunkZ * 16;

		int[] rawCeil = new int[Q_SIZE * Q_SIZE];
		float[] minHeight = new float[Q_SIZE * Q_SIZE];

		// Raw ceilings cover the core plus two columns either side, because the Lipschitz clamp reads
		// its neighbours. Each raw value also needs the 5x5 terrain minimum around its own column.
		for (int qz = 0; qz < Q_SIZE; qz++) {
			int localZ = qz - LIPSCHITZ;

			for (int qx = 0; qx < Q_SIZE; qx++) {
				int localX = qx - LIPSCHITZ;

				float nearbyMin = Float.MAX_VALUE;
				for (int dz = -2; dz <= 2; dz++) {
					for (int dx = -2; dx <= 2; dx++) {
						int px = localX + PADDING + dx;
						int pz = localZ + PADDING + dz;
						float h = heights[px * PADDED_SIZE + pz];
						if (h < nearbyMin) nearbyMin = h;
					}
				}

				int slot = qx * Q_SIZE + qz;
				minHeight[slot] = nearbyMin;
				rawCeil[slot] = Math.min(CEILING_CAP, (int) nearbyMin - ROOF);
			}
		}

		// Resolve every core column first so the bowl pass knows its clamped ceiling.
		int[] coreCeil = new int[256];

		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int ceil = Integer.MAX_VALUE;
				for (int dz = -LIPSCHITZ; dz <= LIPSCHITZ; dz++) {
					for (int dx = -LIPSCHITZ; dx <= LIPSCHITZ; dx++) {
						int qx = x + dx + LIPSCHITZ;
						int qz = z + dz + LIPSCHITZ;
						int dist = Math.max(Math.abs(dx), Math.abs(dz));
						int value = rawCeil[qx * Q_SIZE + qz] + CEILING_STEP * dist;
						if (value < ceil) ceil = value;
					}
				}

				coreCeil[x * 16 + z] = ceil;
			}
		}

		Bowl[] bowls = buildBowls(baseX, baseZ);
		Bowl[] candidates = new Bowl[bowls.length];
		int[] coreFloor = new int[256];

		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int slot = x * 16 + z;
				int worldX = baseX + x;
				int worldZ = baseZ + z;
				int ceil = coreCeil[slot];

				coreFloor[slot] = -1;

				// A column must test every bowl whose radius reaches it.
				int count = 0;
				for (int i = 0; i < bowls.length; i++) {
					Bowl bowl = bowls[i];
					double dx = worldX - bowl.x;
					double dz = worldZ - bowl.z;
					if (dx * dx + dz * dz >= bowl.radiusSq) continue;
					candidates[count++] = bowl;
				}

				if (count > 0 && ceil > 4) {
					carveBowls(blocks, metas, x, z, worldX, worldZ, ceil, count, candidates, coreFloor, slot);
				}

				// Under the ocean the roof has to be watertight: plug the eight blocks above the
				// ceiling so a cave or ravine coming down from the sea floor stops there. On land
				// those openings are wanted, so only seal columns whose surroundings are sea floor.
				int coreSlot = (x + LIPSCHITZ) * Q_SIZE + (z + LIPSCHITZ);
				if (minHeight[coreSlot] < seaLevel) {
					sealRoof(blocks, metas, x, z, ceil);
				}
			}
		}

		// The rock palette turns the remaining plain stone into the new strata, leaving floors,
		// ores and liquids alone.
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int slot = x * 16 + z;
				int worldX = baseX + x;
				int worldZ = baseZ + z;
				int ceil = coreCeil[slot];

				if (coreFloor[slot] >= 0) {
					decorateFloor(blocks, metas, x, z, coreFloor[slot], worldX, worldZ);
				}
				if (ceil > 4) {
					paintRock(blocks, metas, x, z, ceil, worldX, worldZ);
				}
			}
		}
	}

	/**
	 * Carves one column with the DinoBowl test, recording its lowest carved block in {@code floor}.
	 * The bowl carves cave air like theirs; fluids exposed at the rim are sealed with travertine so
	 * they cannot spill into the halls.
	 */
	private void carveBowls(Block[] blocks, byte[] metas, int x, int z, int worldX, int worldZ, int ceil,
		int count, Bowl[] candidates, int[] floor, int slot) {
		int column = (x << 12) | (z << 8);
		int lowest = -1;
		int lastQ = Integer.MIN_VALUE;
		float wallLow = 0f;
		float wallHigh = 0f;
		float wall = 0f;

		for (int y = ceil; y > 4; y--) {
			int qy = (int) (y * 0.1F);
			if (qy != lastQ) {
				lastQ = qy;
				wallLow = wallAt(worldX, qy, worldZ);
				wallHigh = wallAt(worldX, qy + 1, worldZ);
			}
			float wallFrac = y * 0.1F - qy;
			wall = wallLow + (wallHigh - wallLow) * wallFrac;

			boolean inside = false;
			for (int i = 0; i < count; i++) {
				if (inCircle(candidates[i], worldX, y, worldZ, wall)) {
					inside = true;
					break;
				}
			}

			if (!inside) continue;

			int index = column | y;
			if (blocks[index] == Blocks.bedrock) continue;

			blocks[index] = Blocks.air;
			metas[index] = 0;
			surroundCornerOfLiquid(blocks, metas, x, z, y);
			lowest = y;
		}

		floor[slot] = lowest;
	}

	private boolean inCircle(Bowl bowl, int x, int y, int z, float wallNoise) {
		float yDist = smin(1.0F - Math.abs(bowl.cy - y) / (float) (bowl.height * 0.5F), 1.0F, 0.3F);
		double dx = x - bowl.x;
		double dz = z - bowl.z;
		double targetRadius = yDist * (bowl.radius * wallNoise) * bowl.radius;
		return dx * dx + dz * dz < targetRadius;
	}

	private static float smin(float a, float b, float k) {
		float h = Math.max(k - Math.abs(a - b), 0.0F) / k;
		return Math.min(a, b) - h * h * k * (1.0F / 4.0F);
	}

	private static float sampleNoise3D(int x, int y, int z, float rate) {
		return (float) ACSimplexNoise.noise((x + rate) / rate, (y + rate) / rate, (z + rate) / rate);
	}

	private float wallAt(int worldX, int qy, int worldZ) {
		return (sampleNoise3D(worldX, qy, worldZ, 40.0F) + 1.0F) * 0.5F;
	}

	private void surroundCornerOfLiquid(Block[] blocks, byte[] metas, int x, int z, int y) {
		sealFluid(blocks, metas, x - 1, y, z);
		sealFluid(blocks, metas, x + 1, y, z);
		sealFluid(blocks, metas, x, y - 1, z);
		sealFluid(blocks, metas, x, y + 1, z);
		sealFluid(blocks, metas, x, y, z - 1);
		sealFluid(blocks, metas, x, y, z + 1);
	}

	private void sealFluid(Block[] blocks, byte[] metas, int x, int y, int z) {
		if (x < 0 || x > 15 || z < 0 || z > 15 || y < 0 || y > 255) return;

		int index = (x << 12) | (z << 8) | y;
		Block block = blocks[index];
		if (block != null && block.getMaterial().isLiquid()) {
			blocks[index] = ModBlocks.grav_travertine;
			metas[index] = 0;
		}
	}

	private void sealRoof(Block[] blocks, byte[] metas, int x, int z, int ceil) {
		int column = (x << 12) | (z << 8);
		int from = Math.max(ceil + 1, 5);
		int to = Math.min(ceil + ROOF, 255);

		for (int y = from; y <= to; y++) {
			int index = column | y;
			// Caves and ravines leave null for the air they carve, so null has to be plugged too.
			Block block = blocks[index];
			if (block == null || block == Blocks.air || block == Blocks.water) {
				blocks[index] = Blocks.stone;
				metas[index] = 0;
			}
		}
	}

	/**
	 * Port of their decorateFloor: grass on the lowest carved floor, one or two dirt (loam) below.
	 */
	private void decorateFloor(Block[] blocks, byte[] metas, int x, int z, int floorAir, int worldX, int worldZ) {
		int column = (x << 12) | (z << 8);
		int floorY = floorAir - 1;
		if (floorY <= 4) return;

		int index = column | floorY;
		Block floor = blocks[index];
		if (floor == null || floor == Blocks.air || floor.getMaterial().isLiquid()) return;

		blocks[index] = ModBlocks.grav_cave_loam_grass;
		metas[index] = 0;

		int loam = 1 + (int) ((hash(worldX, worldZ) >>> 8) & 1L);
		for (int i = 0; i < loam; i++) {
			int belowY = floorY - 1 - i;
			if (belowY <= 4) break;

			int below = column | belowY;
			Block block = blocks[below];
			if (block == null || block == Blocks.air || block.getMaterial().isLiquid()) break;

			blocks[below] = ModBlocks.grav_cave_loam;
			metas[below] = 0;
		}
	}

	/**
	 * Replaces plain stone in the tier with travertine and cuts the coprolith bands from their
	 * sandstone surface rule. Ores and any non-stone block are left untouched.
	 */
	private void paintRock(Block[] blocks, byte[] metas, int x, int z, int ceil, int worldX, int worldZ) {
		int column = (x << 12) | (z << 8);
		int top = Math.min(ceil + ROOF, 255);
		float bandNoise = (float) ACSimplexNoise.noise(worldX / BAND_NOISE_SCALE, worldZ / BAND_NOISE_SCALE);
		boolean bands = bandNoise >= -0.7 && bandNoise <= 0.8;

		for (int y = 5; y <= top; y++) {
			int index = column | y;
			if (blocks[index] != Blocks.stone) continue;

			boolean coprolith = bands && COPROLITH_BANDS[y];
			blocks[index] = coprolith ? ModBlocks.grav_coprolith : ModBlocks.grav_travertine;
			metas[index] = 0;
		}
	}

	/** The tier's rock palette, plus plain stone; shared by the populate-time features. */
	static boolean isRock(Block block) {
		return block == Blocks.stone || block == ModBlocks.grav_travertine || block == ModBlocks.grav_coprolith
			|| block == ModBlocks.grav_travertine_mossy;
	}

	private static boolean[] buildBands() {
		boolean[] bands = new boolean[256];

		for (int layer = 1; layer <= BAND_LAYERS; layer++) {
			int yDown = layer * BAND_DISTANCE;
			int extra = layer % 3 == 0 ? 1 : 0;
			int from = BAND_BASE_Y - yDown;
			int to = BAND_BASE_Y + extra + BAND_THICKNESS - yDown;

			if (to <= 0 || from >= 256) continue;
			if (from < 0) from = 0;
			if (to > 256) to = 256;

			for (int y = from; y < to; y++) {
				bands[y] = true;
			}
		}

		return bands;
	}

	private Bowl[] buildBowls(int baseX, int baseZ) {
		int regionSize = REGION_CHUNKS * 16;
		int minRegionX = Math.floorDiv(baseX - MAX_BOWL_RADIUS, regionSize) - 1;
		int maxRegionX = Math.floorDiv(baseX + 16 + MAX_BOWL_RADIUS, regionSize) + 1;
		int minRegionZ = Math.floorDiv(baseZ - MAX_BOWL_RADIUS, regionSize) - 1;
		int maxRegionZ = Math.floorDiv(baseZ + 16 + MAX_BOWL_RADIUS, regionSize) + 1;

		Bowl[] bowls = new Bowl[(maxRegionX - minRegionX + 1) * (maxRegionZ - minRegionZ + 1)];
		int count = 0;
		int offsets = REGION_CHUNKS - REGION_SEPARATION;

		for (int regionZ = minRegionZ; regionZ <= maxRegionZ; regionZ++) {
			for (int regionX = minRegionX; regionX <= maxRegionX; regionX++) {
				long hash = hash(regionX, regionZ);
				int offsetX = (int) ((hash >>> 8) & 0xFFL) % offsets;
				int offsetZ = (int) ((hash >>> 16) & 0xFFL) % offsets;

				int chunkX = regionX * REGION_CHUNKS + offsetX;
				int chunkZ = regionZ * REGION_CHUNKS + offsetZ;

				bowls[count++] = new Bowl(chunkX * 16, chunkZ * 16, BOWL_RADIUS, BOWL_CENTER_Y, BOWL_HEIGHT);
			}
		}

		return bowls;
	}

	private static final class Bowl {

		private final double x;
		private final double z;
		private final double radius;
		private final double radiusSq;
		private final int cy;
		private final int height;

		private Bowl(double x, double z, double radius, int cy, int height) {
			this.x = x;
			this.z = z;
			this.radius = radius;
			this.radiusSq = radius * radius;
			this.cy = cy;
			this.height = height;
		}
	}

	private long hash(int x, int z) {
		long h = seed;
		h ^= x * 0x9E3779B97F4A7C15L;
		h = Long.rotateLeft(h, 27);
		h ^= z * 0xC2B2AE3D27D4EB4FL;
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		return h;
	}
}
