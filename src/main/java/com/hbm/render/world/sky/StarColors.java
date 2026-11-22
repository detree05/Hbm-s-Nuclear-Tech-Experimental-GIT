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

import java.util.HashMap;
import java.util.Map;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class StarColors {

	private static final Map<Integer, float[]> TEMPERATURE_CACHE = new HashMap<Integer, float[]>();

	public static float[] fromHex(int hex) {
		float red = (float)((hex & 0xFF0000) >> 16) / 255.0F;
		float green = (float)((hex & 0xFF00) >> 8) / 255.0F;
		float blue = (float)(hex & 0xFF) / 255.0F;
		return new float[] { red, green, blue };
	}

	public static float[] fromTemperature(double tempK) {
		int cacheIndex = (int)Math.round(tempK / 100.0D);
		float[] cached = TEMPERATURE_CACHE.get(cacheIndex);
		if(cached != null) return cached;

		float red = 1.0F;
		float green = 1.0F;
		float blue = 1.0F;
		double t = tempK / 100.0D;

		if(t > 66.0D) {
			red = (float)clamp(329.698727446D * Math.pow(t - 60.0D, -0.13320247592D) / 256.0D, 0.0D, 1.0D);
			green = (float)clamp(288.1221695283D * Math.pow(t - 60.0D, -0.0755148492D) / 256.0D, 0.0D, 1.0D);
		} else {
			green = (float)clamp((99.4708025861D * Math.log(t) - 161.1195681661D) / 256.0D, 0.0D, 1.0D);
			blue = t < 19.0D ? 0.0F : (float)clamp((138.5177312231D * Math.log(t - 10.0D) - 305.0447927307D) / 256.0D, 0.0D, 1.0D);
		}

		float[] color = new float[] { red, green, blue };
		TEMPERATURE_CACHE.put(cacheIndex, color);
		return color;
	}

	public static double temperatureFromIndex(double bvi) {
		return 4600.0D * (1.0D / (0.92D * bvi + 1.7D) + 1.0D / (0.92D * bvi + 0.62D));
	}

	public static float[] fromIndex(double bvi) {
		return fromTemperature(temperatureFromIndex(bvi));
	}

	private static double clamp(double value, double min, double max) {
		return value < min ? min : value > max ? max : value;
	}
}
