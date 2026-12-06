package com.hbm.dim.moon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

public class MoonCraters {

	public static class Crater {
		public final int population;
		public final int chunkX; // chunkX/chunkZ are the region index for GIANT_POPULATION
		public final int chunkZ;
		public final int x;
		public final int z;
		public final double radius;
		public final double age;
		public final double depth;
		public final double rim;
		public final double outer;
		public final double wobble;
		public final double wobblePhase;
		public double refHeight;
		public double groundHeight;

		private Crater(int population, int chunkX, int chunkZ, int x, int z, double radius, double age, double depth, double rim, double outer, double wobble, double wobblePhase) {
			this.population = population;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.x = x;
			this.z = z;
			this.radius = radius;
			this.age = age;
			this.depth = depth;
			this.rim = rim;
			this.outer = outer;
			this.wobble = wobble;
			this.wobblePhase = wobblePhase;
		}
	}

	private static final double MIN_OUTER = 1.6D;
	private static final double MAX_OUTER = 2.0D;
	private static final double SCAN_MARGIN = 1.1D;
	private static final double MAX_STACK_DEPTH = 28.0D;
	private static final double CENTRAL_PEAK_RADIUS = 60.0D;

	private static final int REF_CACHE_LIMIT = 4096;

	private static final int SMALL_CELL = 6;
	public static final int SMALL_MIN_RADIUS = 8;
	public static final int SMALL_MAX_RADIUS = 32;
	private static final long SMALL_SALT = 0x9E3779B97F4A7C15L;
	public static final int SMALL_POPULATION = 0;

	private static final int LARGE_CELL = 64;
	public static final int LARGE_MIN_RADIUS = 72;
	public static final int LARGE_MAX_RADIUS = 100;
	private static final long LARGE_SALT = 0xC2B2AE3D27D4EB4FL;
	public static final int LARGE_POPULATION = 1;

	private static final int GIANT_REGION = 1024;
	private static final int GIANT_MARGIN = 260;
	private static final int GIANT_CHANCE = 30;
	private static final int GIANT_MIN_RADIUS = 160;
	private static final int GIANT_MAX_RADIUS = 240;
	private static final long GIANT_SALT = 0x165667B19E3779F9L;
	public static final int GIANT_POPULATION = 2;
	private static final double GIANT_DEPTH = 22.0D;
	private static final double GIANT_RIM = 10.0D;

	private static final Comparator<Crater> AGE_COMPARATOR = (first, second) -> Double.compare(first.age, second.age);

	private final long worldSeed;
	private final ChunkProviderMoon heights;
	private final HashMap<Long, Double> refCache = new HashMap<Long, Double>();

	public MoonCraters(long worldSeed, ChunkProviderMoon heights) {
		this.worldSeed = worldSeed;
		this.heights = heights;
	}

	public List<Crater> getCratersForChunk(int chunkX, int chunkZ) {
		return getCratersForArea(chunkX * 16, chunkZ * 16, chunkX * 16 + 15, chunkZ * 16 + 15);
	}

	public List<Crater> getCratersForArea(int minX, int minZ, int maxX, int maxZ) {
		List<Crater> craters = new ArrayList<Crater>();

		collectPopulation(craters, minX, minZ, maxX, maxZ, SMALL_SALT, SMALL_CELL, SMALL_MIN_RADIUS, SMALL_MAX_RADIUS, SMALL_POPULATION);
		collectPopulation(craters, minX, minZ, maxX, maxZ, LARGE_SALT, LARGE_CELL, LARGE_MIN_RADIUS, LARGE_MAX_RADIUS, LARGE_POPULATION);
		collectGiants(craters, minX, minZ, maxX, maxZ);

		Collections.sort(craters, AGE_COMPARATOR);

		return craters;
	}

	private void collectPopulation(List<Crater> craters, int minX, int minZ, int maxX, int maxZ, long salt, int cell, int minRadius, int maxRadius, int population) {
		int scan = (int) Math.ceil(maxRadius * MAX_OUTER * SCAN_MARGIN / 16.0D);
		int minChunkX = Math.floorDiv(minX, 16) - scan;
		int maxChunkX = Math.floorDiv(maxX, 16) + scan;
		int minChunkZ = Math.floorDiv(minZ, 16) - scan;
		int maxChunkZ = Math.floorDiv(maxZ, 16) + scan;
		Random random = new Random(0L);

		for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
			for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
				Crater crater = rawCraterAt(random, chunkX, chunkZ, salt, cell, minRadius, maxRadius, population);
				if(crater == null) {
					continue;
				}

				addIfInRange(craters, crater, minX, minZ, maxX, maxZ);
			}
		}
	}

	private void collectGiants(List<Crater> craters, int minX, int minZ, int maxX, int maxZ) {
		int minRegionX = Math.floorDiv(minX, GIANT_REGION) - 1;
		int maxRegionX = Math.floorDiv(maxX, GIANT_REGION) + 1;
		int minRegionZ = Math.floorDiv(minZ, GIANT_REGION) - 1;
		int maxRegionZ = Math.floorDiv(maxZ, GIANT_REGION) + 1;
		Random random = new Random(0L);

		for(int regionX = minRegionX; regionX <= maxRegionX; regionX++) {
			for(int regionZ = minRegionZ; regionZ <= maxRegionZ; regionZ++) {
				Crater crater = giantAt(random, regionX, regionZ);
				if(crater == null) {
					continue;
				}

				addIfInRange(craters, crater, minX, minZ, maxX, maxZ);
			}
		}
	}

	private void addIfInRange(List<Crater> craters, Crater crater, int minX, int minZ, int maxX, int maxZ) {
		double reach = crater.radius * crater.outer * SCAN_MARGIN;

		if(crater.x + reach >= minX && crater.x - reach <= maxX && crater.z + reach >= minZ && crater.z - reach <= maxZ) {
			craters.add(buildCrater(crater));
		}
	}

	private Crater giantAt(Random random, int regionX, int regionZ) {
		long populationSeed = worldSeed ^ GIANT_SALT;
		random.setSeed(populationSeed);
		long a = random.nextLong();
		long b = random.nextLong();
		random.setSeed(((long) regionX * a) ^ ((long) regionZ * b) ^ populationSeed);

		if(random.nextInt(100) >= GIANT_CHANCE) {
			return null;
		}

		int radius = random.nextInt(GIANT_MAX_RADIUS - GIANT_MIN_RADIUS + 1) + GIANT_MIN_RADIUS;
		int span = GIANT_REGION - GIANT_MARGIN * 2;
		int x = regionX * GIANT_REGION + GIANT_MARGIN + random.nextInt(span);
		int z = regionZ * GIANT_REGION + GIANT_MARGIN + random.nextInt(span);
		double age = -1.0D;
		double outer = MIN_OUTER + random.nextDouble() * (MAX_OUTER - MIN_OUTER);
		double wobble = 0.03D + random.nextDouble() * 0.05D;
		double wobblePhase = random.nextDouble() * Math.PI * 2.0D;

		return new Crater(GIANT_POPULATION, regionX, regionZ, x, z, radius, age, GIANT_DEPTH, GIANT_RIM, outer, wobble, wobblePhase);
	}

	private Crater rawCraterAt(Random random, int chunkX, int chunkZ, long salt, int cell, int minRadius, int maxRadius, int population) {
		long populationSeed = worldSeed ^ salt;
		random.setSeed(populationSeed);
		long a = random.nextLong();
		long b = random.nextLong();
		random.setSeed(((long) chunkX * a) ^ ((long) chunkZ * b) ^ populationSeed);

		if(random.nextInt(cell) != Math.abs(chunkX) % cell) {
			return null;
		}
		if(random.nextInt(cell) != Math.abs(chunkZ) % cell) {
			return null;
		}

		int radius = random.nextInt(maxRadius - minRadius) + minRadius;
		double age = random.nextDouble();
		double outer = MIN_OUTER + random.nextDouble() * (MAX_OUTER - MIN_OUTER);
		double depth = Math.min(20.0D, radius * 0.35D);
		double rim = Math.min(8.0D, depth * 0.35D);
		double wobble = 0.03D + random.nextDouble() * 0.05D;
		double wobblePhase = random.nextDouble() * Math.PI * 2.0D;

		return new Crater(population, chunkX, chunkZ, chunkX * 16, chunkZ * 16, radius, age, depth, rim, outer, wobble, wobblePhase);
	}

	private Crater buildCrater(Crater crater) {
		crater.groundHeight = heights.getBaseHeight(crater.x, crater.z);

		if(crater.population == GIANT_POPULATION) {
			crater.refHeight = crater.groundHeight;
		} else {
			crater.refHeight = resolveRef(crater, crater.groundHeight);
		}

		return crater;
	}

	private double resolveRef(Crater self, double ground) {
		long key = cacheKey(self.population, self.chunkX, self.chunkZ);
		Double cached = refCache.get(key);

		if(cached != null) {
			return cached.doubleValue();
		}

		double ref = computeRef(self, ground);

		if(refCache.size() >= REF_CACHE_LIMIT) {
			refCache.clear();
		}
		refCache.put(key, ref);

		return ref;
	}

	private double computeRef(Crater self, double ground) {
		List<Crater> older = new ArrayList<Crater>();
		collectOlderCratersAt(older, self.x, self.z, self);

		Collections.sort(older, AGE_COMPARATOR);

		return combine(self.x, self.z, ground, older, false);
	}

	private void collectOlderCratersAt(List<Crater> craters, int px, int pz, Crater self) {
		Random random = new Random(0L);

		collectOlderPopulation(craters, px, pz, self, random, SMALL_SALT, SMALL_CELL, SMALL_MIN_RADIUS, SMALL_MAX_RADIUS, SMALL_POPULATION);
		collectOlderPopulation(craters, px, pz, self, random, LARGE_SALT, LARGE_CELL, LARGE_MIN_RADIUS, LARGE_MAX_RADIUS, LARGE_POPULATION);
		collectOlderGiants(craters, px, pz, self);
	}

	private void collectOlderGiants(List<Crater> craters, int px, int pz, Crater self) {
		int centerRegionX = Math.floorDiv(px, GIANT_REGION);
		int centerRegionZ = Math.floorDiv(pz, GIANT_REGION);
		Random random = new Random(0L);

		for(int regionX = centerRegionX - 1; regionX <= centerRegionX + 1; regionX++) {
			for(int regionZ = centerRegionZ - 1; regionZ <= centerRegionZ + 1; regionZ++) {
				Crater crater = giantAt(random, regionX, regionZ);
				if(crater == null) {
					continue;
				}

				addOlderIfHits(craters, crater, self, px, pz);
			}
		}
	}

	private void collectOlderPopulation(List<Crater> craters, int px, int pz, Crater self, Random random, long salt, int cell, int minRadius, int maxRadius, int population) {
		int scan = (int) Math.ceil(maxRadius * MAX_OUTER * SCAN_MARGIN / 16.0D);
		int minChunkX = Math.floorDiv(px, 16) - scan;
		int maxChunkX = Math.floorDiv(px, 16) + scan;
		int minChunkZ = Math.floorDiv(pz, 16) - scan;
		int maxChunkZ = Math.floorDiv(pz, 16) + scan;

		for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
			for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
				Crater crater = rawCraterAt(random, chunkX, chunkZ, salt, cell, minRadius, maxRadius, population);
				if(crater == null) {
					continue;
				}

				addOlderIfHits(craters, crater, self, px, pz);
			}
		}
	}

	private void addOlderIfHits(List<Crater> craters, Crater crater, Crater self, int px, int pz) {
		if(crater.age >= self.age) {
			return;
		}

		if(normalizedDistance(crater, px, pz) >= crater.outer) {
			return;
		}

		crater.groundHeight = heights.getBaseHeight(crater.x, crater.z);
		crater.refHeight = crater.groundHeight;
		craters.add(crater);
	}

	static long cacheKey(int population, int chunkX, int chunkZ) {
		return ((long) (population & 0x3) << 56) | (((long) chunkX & 0xFFFFFFFL) << 28) | ((long) chunkZ & 0xFFFFFFFL);
	}

	public static double normalizedDistance(Crater crater, int worldX, int worldZ) {
		double dx = worldX + 0.5D - crater.x;
		double dz = worldZ + 0.5D - crater.z;
		double distance = Math.sqrt(dx * dx + dz * dz);
		double angle = Math.atan2(dz, dx);
		return distance / radiusAt(crater, angle);
	}

	public double combine(int worldX, int worldZ, double baseHeight, List<Crater> craters) {
		return combine(worldX, worldZ, baseHeight, craters, true);
	}

	private double combine(int worldX, int worldZ, double baseHeight, List<Crater> craters, boolean clampToGround) {
		double height = baseHeight;

		for(int i = 0; i < craters.size(); i++) {
			Crater crater = craters.get(i);
			double d = normalizedDistance(crater, worldX, worldZ);

			if(d >= crater.outer) {
				continue;
			}

			double target = crater.refHeight + profile(crater, d);

			if(crater.population == GIANT_POPULATION && d < 1.0D) {
				target += heights.getHills(worldX, worldZ) * 0.25D * (1.0D - d * d * d * d);
			}

			double weight;

			if(d <= 1.0D) {
				if(clampToGround) {
					double floor = crater.groundHeight - MAX_STACK_DEPTH;
					if(target < floor) {
						target = floor;
					}
				}
				weight = 1.0D;
			} else {
				weight = 1.0D - smoothstep((d - 1.0D) / (crater.outer - 1.0D));
			}

			height += (target - height) * weight;
		}

		return height;
	}

	private static double profile(Crater crater, double d) {
		if(d < 1.0D) {
			double profile = crater.rim - (crater.depth + crater.rim) * (1.0D - d * d * d * d);

			if(crater.radius >= CENTRAL_PEAK_RADIUS) {
				double peakWidth = 0.15D;
				profile += crater.depth * 0.4D * Math.exp(-(d * d) / (2.0D * peakWidth * peakWidth));
			}

			return profile;
		}

		double invD = 1.0D / d;
		double invEdge = 1.0D / crater.outer;
		double edgeValue = invEdge * invEdge * invEdge;
		double fall = (invD * invD * invD - edgeValue) / (1.0D - edgeValue);
		return crater.rim * fall;
	}

	static double radiusAt(Crater crater, double angle) {
		double wobbleValue = Math.sin(angle * 3.0D + crater.wobblePhase) * 0.7D + Math.sin(angle * 7.0D + crater.wobblePhase * 1.7D) * 0.3D;
		return crater.radius * (1.0D + crater.wobble * wobbleValue);
	}

	private static double smoothstep(double t) {
		return t * t * (3.0D - 2.0D * t);
	}

}
