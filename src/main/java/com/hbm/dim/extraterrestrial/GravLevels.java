package com.hbm.dim.extraterrestrial;

// The whole Grav world was raised by OFFSET; terrain formulas still produce old-world heights.
public final class GravLevels {

	public static final int OFFSET = 50;
	public static final int SEA_LEVEL = 63 + OFFSET;

	private GravLevels() {}

	/** Translates an old-world Y (sea level, decoration band, ...) into the raised Grav world. */
	public static int offset(int y) {
		return y + OFFSET;
	}
}
