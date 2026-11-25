package com.hbm.dim.extraterrestrial.terrain;

import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.SimplexCellularNoise;

public class TerrainExtraterrestrialLonelyMountain extends TerrainExtraterrestrialBase {

	private final float width;
	private final float strength;
	private final float terrainHeight;

	public TerrainExtraterrestrialLonelyMountain(float mountainWidth, float mountainStrength, float height) {
		width = mountainWidth;
		strength = mountainStrength;
		terrainHeight = height;
	}

	@Override
	public float generateNoise(OpenSimplexNoise simplex, SimplexCellularNoise cell, int x, int y, float border, float river) {
		float h = blendedHillHeight(simplex.noise2(x / 20f, y / 20f), 0) * 3;
		h += blendedHillHeight(simplex.noise2(x / 7f, y / 7f), 0) * 1.3f;

		float m = simplex.noise2(x / width, y / width) * strength * river;
		m *= m / 35f;
		m = m > 70f ? 70f + (m - 70f) / 2.5f : m;

		float st = m * 0.7f;
		st = st > 20f ? 20f : st;
		float c = (float) simplex.octave(4)
			.noise(x / 30f, y / 30f, 1D) * (5f + st);

		float sm = simplex.noise2(x / 30f, y / 30f) * 8f + simplex.noise2(x / 8f, y / 8f);
		sm *= (m + 10f) / 20f > 2.5f ? 2.5f : (m + 10f) / 20f;
		m += sm;

		m += c;

		// the parameters can "blow through the ceiling" so pull more extreme values down a bit
		// this should allow a height parameter up to about 120
		if (m > 90) {
			m = 90f + (m - 90f) * .75f;
			if (m > 110) {
				m = 110f + (m - 110f) * .75f;
			}
		}
		return riverized(terrainHeight + h + m, river);
	}
}
