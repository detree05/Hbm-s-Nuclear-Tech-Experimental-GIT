package com.hbm.dim.extraterrestrial.terrain;

import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.SimplexCellularNoise;

// Port of RTG's TerrainBase, reduced to the helpers the Grav terrains share.
public abstract class TerrainExtraterrestrialBase {

	public abstract float generateNoise(OpenSimplexNoise simplex, SimplexCellularNoise cell, int x, int y, float border, float river);

	protected static float blendedHillHeight(float simplex) {
		// this takes a simplex supposed to vary from -1 to 1
		// and produces an output which varies from 0 to 1 non-linearly
		// with the value of 0 mapped to about 0.15 and smooth transition
		// the purpose is to make hills above plains without significant deadvalleys
		float result = simplex + 1;
		result = result * result * result + 10;
		result = (float) Math.pow(result, .33333333333333);
		result = result / 0.46631f;// this is the different between the values for -1 and 1,
								   // so normalizing to a distance of 1
		result = result - 4.62021f;// subtracting the result for input -1 so we actually get 0 to 1
		return result;
	}

	protected static float blendedHillHeight(float simplex, float turnAt) {
		// like blendedHillHeight, but the effect of zero occurs at the turnAt parameter instead
		float adjusted = (1f - (1f - simplex) / (1f - turnAt));
		return blendedHillHeight(adjusted);
	}

	protected static float hills(float x, float y, float hillStrength, OpenSimplexNoise simplex) {
		float m = simplex.noise2(x / 150f, y / 150f);
		m = blendedHillHeight(m, 0.2f);

		float sm = simplex.octave(2)
			.noise2(x / 55, y / 55);// there are artifacts if this is close to a multiple of 16
		sm = blendedHillHeight(sm, 0.2f);
		sm *= sm * m;
		m += sm / 3f;

		return m * hillStrength;
	}

	protected static float groundNoise(int x, int y, float amplitude, OpenSimplexNoise simplex) {
		float h = blendedHillHeight(simplex.noise2((float) x / 49f, (float) y / 49f), 0.2f) * amplitude;
		h += blendedHillHeight(
			simplex.octave(1)
				.noise2((float) x / 23f, (float) y / 23f),
			0.2f) * amplitude / 2f;
		h += blendedHillHeight(
			simplex.octave(2)
				.noise2((float) x / 11f, (float) y / 11f),
			0.2f) * amplitude / 4f;
		return h;
	}

	protected static float riverized(float height, float river) {
		if (height < 62.95f) return height;
		return 62.95f + (height - 62.95f) * river;
	}
}
