package com.hbm.dim.extraterrestrial.terrain;

import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.SimplexCellularNoise;

public class TerrainExtraterrestrialRollingHills extends TerrainExtraterrestrialBase {

	private static final float GROUND_NOISE_AMPLITUDE = 6f;

	private final float minHeight;
	private final float hillStrength;

	public TerrainExtraterrestrialRollingHills(float minHeight, float hillStrength) {
		this.minHeight = minHeight;
		this.hillStrength = hillStrength;
	}

	@Override
	public float generateNoise(OpenSimplexNoise simplex, SimplexCellularNoise cell, int x, int y, float border, float river) {
		float groundNoise = groundNoise(x, y, GROUND_NOISE_AMPLITUDE, simplex);

		float m = hills(x, y, hillStrength, simplex);

		return riverized(minHeight + groundNoise, river) + m;
	}
}
