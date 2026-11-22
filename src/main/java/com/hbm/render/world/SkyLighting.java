/**
 * Formulas adapted from Astrocraft by lwhrvw (https://modrinth.com/mod/astrocraft)
 *
 * MIT License
 *
 * Copyright (c) 2021 lwhrvw
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.hbm.render.world;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Per-frame sky brightness accumulator. Lights are added with their apparent magnitude and altitude,
 * and the resulting sky brightness drives star and disk visibility.
 */
@SideOnly(Side.CLIENT)
public class SkyLighting {

	// Apparent magnitude of the reference star at the reference distance
	private static final double REFERENCE_MAGNITUDE = -26.74D;
	// Lights fainter than this cannot noticeably brighten the sky
	private static final double MIN_LIGHT_MAGNITUDE = -4.0D;
	// Altitude in degrees for each sky curve point
	private static final double[] ALTITUDES = { -18.0D, -12.0D, -6.0D, 0.0D, 30.0D, 90.0D };
	// Sky brightness factor for each altitude
	private static final double[] CURVE = { 0.015D, 0.04D, 0.15D, 0.5D, 0.9D, 1.0D };
	// Exponent applied to the altitude curve
	private static final double SKY_EXPONENT = 1.0D / 0.35D;
	// Gain applied to total sky light
	private static final double SKY_GAIN = 1.2D;
	// Exponent applied to total sky light
	private static final double SKY_POWER = 0.35D;
	// Sky brightness ratio at which stars fully fade out
	private static final double STAR_FADE_RATIO = 100.0D / 75.0D;
	// Sky brightness ratio at which deep-sky objects fully fade out
	private static final double DEEPSKY_FADE_RATIO = 100.0D / 5.0D;

	private double pressure;
	private float rainStrength;
	private double totalSky;

	public void reset(double pressure, float rainStrength) {
		this.pressure = pressure;
		this.rainStrength = rainStrength;
		this.totalSky = 0.0D;
	}

	public void addLight(double magnitude, double altitudeDegrees) {
		if(!Double.isFinite(magnitude) || magnitude > MIN_LIGHT_MAGNITUDE) return;

		double linear = Math.pow(2.512D, REFERENCE_MAGNITUDE - magnitude);
		totalSky += Math.sqrt(pressure) * linear * skyMultiplier(Math.min(90.0D, altitudeDegrees));
	}

	public double getSkyBrightness() {
		if(totalSky <= 0.0D) return 0.0D;
		return clamp(SKY_GAIN * Math.pow(totalSky, SKY_POWER), 0.0D, 1.0D);
	}

	public double getStarVisibility() {
		double skyBrightness = getSkyBrightness();
		return clamp(1.0D - Math.sqrt(skyBrightness * STAR_FADE_RATIO), 0.0D, 1.0D);
	}

	public double getDiskVisibility() {
		double skyBrightness = getSkyBrightness();
		return clamp(1.0D - Math.sqrt(skyBrightness), 0.5D, 1.0D) * (1.0D - rainStrength);
	}

	public double getDeepskyVisibility() {
		double skyBrightness = getSkyBrightness();
		return clamp(1.0D - Math.sqrt(skyBrightness * DEEPSKY_FADE_RATIO), 0.0D, 1.0D) * (1.0D - rainStrength);
	}

	private static double skyMultiplier(double altitudeDegrees) {
		return Math.pow(curve(altitudeDegrees), SKY_EXPONENT);
	}

	private static double curve(double altitudeDegrees) {
		int last = ALTITUDES.length - 1;
		if(altitudeDegrees <= ALTITUDES[0]) return CURVE[0];
		if(altitudeDegrees >= ALTITUDES[last]) return CURVE[last];

		for(int i = 1; i <= last; i++) {
			if(altitudeDegrees <= ALTITUDES[i]) {
				double t = (altitudeDegrees - ALTITUDES[i - 1]) / (ALTITUDES[i] - ALTITUDES[i - 1]);
				return CURVE[i - 1] + t * (CURVE[i] - CURVE[i - 1]);
			}
		}

		return CURVE[last];
	}

	private static double clamp(double value, double min, double max) {
		return value < min ? min : value > max ? max : value;
	}
}
