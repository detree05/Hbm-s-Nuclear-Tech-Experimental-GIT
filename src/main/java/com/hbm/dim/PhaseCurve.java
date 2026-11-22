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
package com.hbm.dim;

/** Polynomial phase curve, as a magnitude offset in magnitudes for a given phase angle. */
public enum PhaseCurve {

	ROCKY(new double[] { 0.0D, 0.06328D, -0.0016336D, 0.000033644D, -0.00000034265D, 0.0000000016893D, -0.0000000000030334D }),
	CLOUDY(new double[] { 0.0D, -0.001044D, 0.0003687D, -0.000002814D, 0.000000008938D });

	private final double[] coefficients;

	private PhaseCurve(double[] coefficients) {
		this.coefficients = coefficients;
	}

	public double getMagnitudeOffset(double phaseAngleDegrees) {
		double offset = 0.0D;
		double power = 1.0D;

		for(int i = 0; i < coefficients.length; i++) {
			offset += coefficients[i] * power;
			power *= phaseAngleDegrees;
		}

		return offset;
	}
}
