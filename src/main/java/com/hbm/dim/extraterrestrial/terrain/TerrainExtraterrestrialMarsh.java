package com.hbm.dim.extraterrestrial.terrain;

import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.SimplexCellularNoise;

public class TerrainExtraterrestrialMarsh extends TerrainExtraterrestrialBase {

	@Override
	public float generateNoise(OpenSimplexNoise simplex, SimplexCellularNoise cell, int x, int y, float border, float river) {
		float h = simplex.noise2(x / 130f, y / 130f) * 20f;

		h += simplex.noise2(x / 12f, y / 12f) * 2f;
		h += simplex.noise2(x / 18f, y / 18f) * 4f;

		h = h < 8f ? 0f : h - 8f;

		if (h == 0f) {
			h += simplex.noise2(x / 20f, y / 20f) + simplex.noise2(x / 5f, y / 5f);
			h *= 2f;
		}

		return 62f + h;
	}
}
