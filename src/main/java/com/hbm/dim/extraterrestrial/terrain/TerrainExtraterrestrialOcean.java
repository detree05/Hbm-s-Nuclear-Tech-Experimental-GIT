package com.hbm.dim.extraterrestrial.terrain;

import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.SimplexCellularNoise;

public class TerrainExtraterrestrialOcean extends TerrainExtraterrestrialBase {

	private static final float MIN_OCEAN_FLOOR = 30.01f;

	@Override
	public float generateNoise(OpenSimplexNoise simplex, SimplexCellularNoise cell, int x, int y, float border, float river) {
		float h = simplex.noise2(x / 300f, y / 300f) * 40f * river;
		h = h > 3f ? 3f : h;
		h += simplex.noise2(x / 50f, y / 50f) * (12f - h) * 0.4f;
		h += simplex.noise2(x / 15f, y / 15f) * (12f - h) * 0.15f;

		float floNoise = 50f + h;
		floNoise = floNoise < MIN_OCEAN_FLOOR ? MIN_OCEAN_FLOOR : floNoise;

		return floNoise;
	}
}
