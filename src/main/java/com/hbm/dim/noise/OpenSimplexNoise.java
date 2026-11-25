package com.hbm.dim.noise;

/**
 * A suite of independently seeded SimplexOctaves (seed, seed + 1, ...); the plain noise calls use the first.
 *
 * @author Zeno410
 * @see https://gist.github.com/KdotJPG/b1270127455a94ac5d19
 */
public class OpenSimplexNoise {

	private static final int OCTAVE_COUNT = 5; // octave(4) is the highest any caller asks for

	private final SimplexOctave[] octaves;

	public OpenSimplexNoise(long seed) {
		octaves = new SimplexOctave[OCTAVE_COUNT];

		for (int i = 0; i < OCTAVE_COUNT; i++) {
			octaves[i] = new SimplexOctave(seed + i);
		}
	}

	public float noise2(float x, float y) {
		return (float) octaves[0].noise(x, y);
	}

	public SimplexOctave octave(int index) {
		return octaves[index];
	}

	public SimplexOctave mountain() {
		return octaves[0];
	}

	public SimplexOctave riverJitter() {
		return octaves[1];
	}
}
