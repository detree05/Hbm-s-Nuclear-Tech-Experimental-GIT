package com.hbm.dim.extraterrestrial.biome;

import java.util.ArrayList;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;

import com.hbm.dim.BiomeGenBaseCelestial;
import com.hbm.dim.extraterrestrial.biome.deco.DecoBase;
import com.hbm.dim.extraterrestrial.surface.SurfaceExtraterrestrialBase;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialBase;
import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.SimplexCellularNoise;
import com.hbm.dim.noise.SimplexOctave;
import com.hbm.main.MainRegistry;

// Port of RTG's RealisticBiomeBase merged into a real NTM celestial biome.
public abstract class BiomeGenBaseExtraterrestrial extends BiomeGenBaseCelestial {

	private static final float ACTUAL_RIVER_PROPORTION = 300f / 1600f;

	private static final float LARGE_BEND = 100f;
	private static final float MEDIUM_BEND = 40f;
	private static final float SMALL_BEND = 15f;

	private final TerrainExtraterrestrialBase terrain;
	private final SurfaceExtraterrestrialBase surface;

	private final ArrayList<DecoBase> decos = new ArrayList<DecoBase>();

	protected float lakeInterval = 989.0f;
	protected float lakeShoreLevel = 0.15f;
	protected float lakeWaterLevel = 0.11f;
	protected float lakeDepressionLevel = 0.30f;
	public boolean noLakes = false;
	public boolean noFloatingIslands = false;

	public BiomeGenBaseExtraterrestrial(int id, TerrainExtraterrestrialBase terrain, SurfaceExtraterrestrialBase surface) {
		super(id);
		this.terrain = terrain;
		this.surface = surface;
	}

	public float rNoise(OpenSimplexNoise simplex, SimplexCellularNoise cell, int x, int y, float border, float river) {
		float lakeStrength = lakePressure(simplex, cell, x, y);
		float lakeFlattening = lakeFlattening(lakeStrength, lakeShoreLevel, lakeDepressionLevel);
		float riverFlattening = river * 1.25f - 0.25f;
		if (riverFlattening < 0) riverFlattening = 0;
		if ((river < 1) && (lakeFlattening < 1)) {
			riverFlattening = (1f - riverFlattening) / riverFlattening + (1f - lakeFlattening) / lakeFlattening;
			riverFlattening = (1f / (riverFlattening + 1f));
		} else {
			if (lakeFlattening < riverFlattening) riverFlattening = lakeFlattening;
		}
		lakeFlattening = lakeFlattening(lakeStrength, lakeWaterLevel, lakeDepressionLevel);

		if ((river < 1) && (lakeFlattening < 1)) {
			river = (1f - river) / river + (1f - lakeFlattening) / lakeFlattening;
			river = (1f / (river + 1f));
		} else {
			if (lakeFlattening < river) river = lakeFlattening;
		}
		float terrainNoise = terrain.generateNoise(simplex, cell, x, y, border, riverFlattening);
		return erodedNoise(simplex, x, y, river, terrainNoise);
	}

	private static float erodedNoise(OpenSimplexNoise simplex, int x, int y, float river, float biomeHeight) {
		float riverFlattening = river;
		if (riverFlattening < 0) riverFlattening = 0;

		float r = riverFlattening / ACTUAL_RIVER_PROPORTION;

		if ((r < 1f && biomeHeight > 57f)) {
			return (biomeHeight * (r))
				+ ((57f + simplex.noise2(x / 12f, y / 12f) * 2f + simplex.noise2(x / 8f, y / 8f) * 1.5f) * (1f - r));
		} else {
			return biomeHeight;
		}
	}

	private float lakePressure(OpenSimplexNoise simplex, SimplexCellularNoise simplexCell, int x, int y) {
		if (noLakes) return 1f;
		SimplexOctave.Disk jitter = new SimplexOctave.Disk();
		simplex.riverJitter()
			.evaluateNoise((float) x / 240.0, (float) y / 240.0, jitter);
		double pX = x + jitter.deltax() * LARGE_BEND;
		double pY = y + jitter.deltay() * LARGE_BEND;
		simplex.mountain()
			.evaluateNoise((float) x / 80.0, (float) y / 80.0, jitter);
		pX += jitter.deltax() * MEDIUM_BEND;
		pY += jitter.deltay() * MEDIUM_BEND;
		simplex.octave(4)
			.evaluateNoise((float) x / 30.0, (float) y / 30.0, jitter);
		pX += jitter.deltax() * SMALL_BEND;
		pY += jitter.deltay() * SMALL_BEND;
		double[] lakeResults = simplexCell.eval((float) pX / lakeInterval, (float) pY / lakeInterval);
		return 1f - (float) ((lakeResults[1] - lakeResults[0]) / lakeResults[1]);
	}

	private static float lakeFlattening(float pressure, float bottomLevel, float topLevel) {
		if (pressure > topLevel) return 1;
		if (pressure < bottomLevel) return 0;
		return (pressure - bottomLevel) / (topLevel - bottomLevel);
	}

	public void rReplace(Block[] blocks, byte[] metadata, int i, int j, int x, int y, Random rand, OpenSimplexNoise simplex,
		float[] noise) {
		surface.paintTerrain(blocks, metadata, i, j, x, y, rand, simplex, noise);
	}

	// The +8 is required: decos scatter over [origin, origin+15] but populate() may only safely touch
	// [origin+8, origin+23]; without it neighbour-probing decos (vines) hit ungenerated chunks.
	@Override
	public void decorate(World world, Random rand, int worldX, int worldZ) {
		// The celestial decorator only adds ores, no vanilla plant life; the RTG decos below handle the flora.
		// Without this the planet had no ores at all.
		super.decorate(world, rand, worldX, worldZ);

		OpenSimplexNoise simplex = simplexNoise(world);
		for (DecoBase deco : this.decos) {
			try {
				deco.generate(world, rand, worldX + 8, worldZ + 8, simplex);
			} catch (Exception e) {
				MainRegistry.logger.error("Decoration " + deco.getClass().getSimpleName() + " failed at " + (worldX + 8)
					+ "," + (worldZ + 8) + " in " + this.biomeName + ": " + e);
			}
		}
	}

	// Biomes are singletons that outlive a world, so the noise is rebuilt whenever the seed changes
	// (another save loaded in the same session) instead of being cached once forever.
	private OpenSimplexNoise cachedSimplex;
	private long cachedSeed;

	private OpenSimplexNoise simplexNoise(World world) {
		long seed = world.getSeed();
		if (cachedSimplex == null || cachedSeed != seed) {
			cachedSimplex = new OpenSimplexNoise(seed);
			cachedSeed = seed;
		}
		return cachedSimplex;
	}

	public void addDeco(DecoBase deco) {
		this.decos.add(deco);
	}
}
