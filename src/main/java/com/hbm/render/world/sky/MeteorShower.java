/**
 * Adapted from Astrocraft by lwhrvw (https://modrinth.com/mod/astrocraft)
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
package com.hbm.render.world.sky;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class MeteorShower {

	public static final MeteorShower[] SHOWERS = new MeteorShower[] {
		new MeteorShower(271.5D, 34.0D, 32.32D, 10.51D, 18.0D),
		new MeteorShower(337.5D, -1.0D, 45.5D, 26.28D, 50.0D),
		new MeteorShower(291.0D, 43.0D, 50.0D, 7.228D, 3.0D),
		new MeteorShower(43.5D, 24.0D, 76.6D, 26.28D, 30.0D),
		new MeteorShower(340.5D, 15.0D, 107.5D, 6.57D, 5.0D),
		new MeteorShower(340.5D, -25.0D, 125.0D, 16.42D, 5.0D),
		new MeteorShower(280.5D, 51.0D, 125.3D, 3.942D, 5.0D),
		new MeteorShower(307.5D, -10.0D, 127.0D, 28.25D, 5.0D),
		new MeteorShower(340.5D, -16.0D, 127.0D, 26.94D, 25.0D),
		new MeteorShower(40.5D, -11.0D, 135.0D, 13.14D, 3.0D),
		new MeteorShower(48.0D, 58.0D, 140.0D, 24.97D, 100.0D),
		new MeteorShower(91.5D, 39.0D, 158.6D, 11.17D, 6.0D),
		new MeteorShower(48.0D, 40.0D, 166.7D, 10.51D, 5.0D),
		new MeteorShower(151.5D, 0.0D, 184.3D, 20.37D, 5.0D),
		new MeteorShower(163.5D, 79.0D, 192.6D, 0.657D, 5.0D),
		new MeteorShower(262.5D, 54.0D, 195.4D, 2.628D, 10.0D),
		new MeteorShower(84.0D, 44.0D, 198.0D, 5.257D, 2.0D),
		new MeteorShower(102.0D, 27.0D, 205.0D, 8.542D, 3.0D),
		new MeteorShower(94.5D, 16.0D, 208.0D, 23.0D, 20.0D),
		new MeteorShower(162.0D, 37.0D, 211.0D, 5.257D, 2.0D),
		new MeteorShower(52.5D, 15.0D, 223.0D, 19.71D, 7.0D),
		new MeteorShower(58.5D, 22.0D, 230.0D, 13.14D, 5.0D),
		new MeteorShower(151.5D, 22.0D, 235.3D, 15.77D, 10.0D, 33.83D),
		new MeteorShower(91.5D, 16.0D, 246.0D, 15.11D, 3.0D),
		new MeteorShower(122.99999999999999D, -45.0D, 255.0D, 9.199D, 10.0D),
		new MeteorShower(124.50000000000001D, 2.0D, 257.0D, 11.17D, 7.0D),
		new MeteorShower(100.5D, 8.0D, 257.0D, 9.856D, 3.0D),
		new MeteorShower(112.5D, 33.0D, 262.2D, 10.51D, 150.0D),
		new MeteorShower(157.5D, 30.0D, 264.0D, 19.06D, 3.0D),
		new MeteorShower(217.5D, 76.0D, 270.7D, 5.914D, 10.0D),
		new MeteorShower(22.95D, 49.0D, 283.1D, 4.928D, 220.0D),
		new MeteorShower(228.0D, 67.0D, 298.0D, 7.885D, 3.0D),
		new MeteorShower(210.0D, -59.0D, 319.2D, 13.8D, 6.0D)
	};

	private static final double ACTIVE_OFFSET = 0.73921D;
	private static final double DEFAULT_YEAR_TICKS = 365.25636D * 24000.0D;

	private static double yearAngle;
	private static long worldTime;
	private static double yearTicks = DEFAULT_YEAR_TICKS;

	private final double ra;
	private final double de;
	private final double peak;
	private final double range;
	private final double intensity;
	private final double stormPeriod;

	public MeteorShower(double ra, double de, double peak, double range, double intensity) {
		this(ra, de, peak, range, intensity, 0.0D);
	}

	public MeteorShower(double ra, double de, double peak, double range, double intensity, double stormPeriod) {
		this.ra = ra;
		this.de = de;
		this.peak = peak;
		this.range = range;
		this.intensity = intensity;
		this.stormPeriod = stormPeriod;
	}

	public static void update(double yearAngle, long worldTime, double yearTicks) {
		MeteorShower.yearAngle = yearAngle;
		MeteorShower.worldTime = worldTime;
		MeteorShower.yearTicks = yearTicks > 0.0D ? yearTicks : DEFAULT_YEAR_TICKS;
	}

	public boolean isActive() {
		double diff = yearAngle + ACTIVE_OFFSET - peak;
		return diff > -range && diff < range / 2.0D;
	}

	public double getIntensity() {
		double stormMult = 1.0D;

		if(stormPeriod > Double.MIN_NORMAL) {
			stormMult = 0.5D + 180.0D / mod(getTimeAngle(stormPeriod, -37.0D * stormPeriod), 360.0D);
		}

		double peakIntensity = min(1000.0D, intensity * stormMult * stormMult);
		double trueRange = range / stormMult;
		double prog = clamp(1.0D - abs(yearAngle - peak) / (yearAngle < peak ? trueRange : trueRange / 2.0D), 0.0D, 1.0D);

		return peakIntensity * prog;
	}

	public double[] getRadiant() {
		return SkyCoordinates.equatorialToSky(ra, de);
	}

	private static double getTimeAngle(double years, double startAngle) {
		return 360.0D * worldTime / yearTicks / years + startAngle;
	}

	private static double mod(double value, double div) {
		return (value % div + div) % div;
	}

	private static double min(double a, double b) {
		return Math.min(a, b);
	}

	private static double abs(double value) {
		return Math.abs(value);
	}

	private static double clamp(double value, double min, double max) {
		return value < min ? min : value > max ? max : value;
	}
}
