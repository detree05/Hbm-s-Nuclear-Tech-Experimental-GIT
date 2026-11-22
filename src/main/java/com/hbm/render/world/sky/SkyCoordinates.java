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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class SkyCoordinates {

	private static final double OBLIQUITY = Math.toRadians(23.4393D);

	public static double[] equatorialToSky(double raDeg, double decDeg) {
		double ra = Math.toRadians(raDeg);
		double dec = Math.toRadians(decDeg);
		double sinDec = Math.sin(dec);
		double cosDec = Math.cos(dec);
		double sinEps = Math.sin(OBLIQUITY);
		double cosEps = Math.cos(OBLIQUITY);

		double sinBeta = sinDec * cosEps - cosDec * sinEps * Math.sin(ra);
		double cosBetaSinLambda = sinDec * sinEps + cosDec * cosEps * Math.sin(ra);
		double cosBetaCosLambda = cosDec * Math.cos(ra);
		double beta = Math.asin(clamp(sinBeta, -1.0D, 1.0D));
		double lambda = Math.atan2(cosBetaSinLambda, cosBetaCosLambda);

		return new double[] { Math.sin(beta), Math.cos(beta) * Math.cos(lambda), Math.cos(beta) * Math.sin(lambda) };
	}

	public static double parseAngle(JsonElement element) {
		if(element == null || element.isJsonNull()) return 0.0D;
		if(element.isJsonPrimitive()) return toDouble(element, 0.0D);
		if(!element.isJsonObject()) return 0.0D;

		JsonObject obj = element.getAsJsonObject();
		double d = toDouble(obj.get("d"), 0.0D);
		double m = toDouble(obj.get("m"), 0.0D);
		double s = toDouble(obj.get("s"), 0.0D);
		double r = toDouble(obj.get("r"), 0.0D);
		double sign = d < 0.0D ? -1.0D : 1.0D;

		return sign * (Math.abs(d) + Math.abs(m) / 60.0D + Math.abs(s) / 3600.0D + Math.abs(r) / Math.PI * 180.0D);
	}

	public static double parseRightAscension(JsonElement element) {
		if(element == null || element.isJsonNull()) return 0.0D;
		if(element.isJsonPrimitive()) return toDouble(element, 0.0D);
		if(!element.isJsonObject()) return 0.0D;

		JsonObject obj = element.getAsJsonObject();
		double d = toDouble(obj.get("d"), 0.0D);
		double h = toDouble(obj.get("h"), 0.0D);
		double m = toDouble(obj.get("m"), 0.0D);
		double s = toDouble(obj.get("s"), 0.0D);

		return d + h * 15.0D + m / 4.0D + s / 240.0D;
	}

	public static double toDouble(JsonElement element, double fallback) {
		if(element == null || element.isJsonNull()) return fallback;

		try {
			return element.getAsDouble();
		} catch(Exception e) {
			return fallback;
		}
	}

	private static double clamp(double value, double min, double max) {
		return value < min ? min : value > max ? max : value;
	}
}
