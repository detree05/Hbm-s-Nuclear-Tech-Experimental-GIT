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

import java.util.List;

import com.hbm.dim.OrbitalMechanics.AstroMetric;
import com.hbm.dim.OrbitalMechanics.AstroPosition;

/** Apparent magnitude, occultation and shadow for the metrics of one observer. */
public final class SkyPhotometry {

	private static final double MAX_OCCULTATION_MAGNITUDE = 50.0D;
	private static final double MAX_SHADOW_MAGNITUDE = 10.0D;
	private static final double ANGULAR_RADIUS_EPSILON = 1.0E-9D;

	private SkyPhotometry() { }

	public static void apply(List<AstroMetric> metrics, AstroPosition observer, CelestialBody star) {
		if(metrics == null || observer == null) return;

		for(int i = 0; i < metrics.size(); i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == null) continue;

			if(metric.distance == 0.0D) {
				metric.magnitude = 0.0D;
				metric.occulted = 0.0D;
				metric.inShadow = 0.0D;
				continue;
			}

			double magnitude = baseMagnitude(metric);
			metric.occulted = calculateOccultation(metrics, i, observer);
			metric.inShadow = calculateShadow(metrics, metric, star);

			metric.magnitude = magnitude + occultationTerm(metric.occulted) + shadowTerm(metric.inShadow);
		}
	}

	private static double baseMagnitude(AstroMetric metric) {
		double diameter = 2.0D * metric.body.radiusKm;
		double albedoTerm = diameter * Math.sqrt(metric.body.albedo);
		double starDistance = length(metric.position);

		if(albedoTerm <= 0.0D || starDistance <= 0.0D || metric.distance <= 0.0D) {
			return Double.POSITIVE_INFINITY;
		}

		double absolute = 5.0D * Math.log10(1329.0D / albedoTerm);
		double phaseAngle = Math.abs(metric.phase) * 180.0D;
		double phaseOffset = metric.body.phaseCurve.getMagnitudeOffset(phaseAngle);
		double distanceTerm = 5.0D * Math.log10((starDistance / SolarSystem.AU_KM) * (metric.distance / SolarSystem.AU_KM));

		return absolute + phaseOffset + distanceTerm;
	}

	private static double calculateOccultation(List<AstroMetric> metrics, int index, AstroPosition observer) {
		AstroMetric target = metrics.get(index);
		double targetRadius = angularRadius(target);

		double sum = 0.0D;

		for(int j = index + 1; j < metrics.size(); j++) {
			AstroMetric other = metrics.get(j);
			if(other.body == null || other.distance == 0.0D) continue;

			double otherRadius = angularRadius(other);
			double theta = Math.toDegrees(angleBetween(observer, target.position, other.position));
			double overlap;

			if(targetRadius <= ANGULAR_RADIUS_EPSILON) {
				overlap = theta < otherRadius ? 1.0D : 0.0D;
			} else {
				double inner = Math.min(targetRadius, theta + otherRadius);
				double outer = Math.max(-targetRadius, theta - otherRadius);
				overlap = Math.max(0.0D, inner - outer) / targetRadius / 2.0D;
			}

			sum += overlap;
			if(sum >= 1.0D) return 1.0D;
		}

		return Math.min(1.0D, sum);
	}

	private static double calculateShadow(List<AstroMetric> metrics, AstroMetric target, CelestialBody star) {
		if(star == null) return 0.0D;

		double targetDistance = length(target.position);
		if(targetDistance <= 0.0D) return 0.0D;

		double sunRadius = Math.asin(Math.min(1.0D, star.radiusKm / targetDistance));
		double maxCovered = 0.0D;

		for(int i = 0; i < metrics.size(); i++) {
			AstroMetric other = metrics.get(i);
			if(other == target || other.body == null || other.body == star) continue;

			double vx = other.position.x - target.position.x;
			double vy = other.position.y - target.position.y;
			double vz = other.position.z - target.position.z;
			double otherDistance = Math.sqrt(vx * vx + vy * vy + vz * vz);

			if(otherDistance <= 0.0D || otherDistance >= targetDistance) continue;

			double otherRadius = Math.asin(Math.min(1.0D, other.body.radiusKm / otherDistance));
			double theta = angleBetween(vx, vy, vz, -target.position.x, -target.position.y, -target.position.z);

			if(theta >= sunRadius + otherRadius) continue;

			double covered;
			if(theta <= Math.abs(otherRadius - sunRadius)) {
				covered = sunRadius <= 0.0D ? 0.0D : Math.min(1.0D, (otherRadius / sunRadius) * (otherRadius / sunRadius));
			} else {
				double denominator = sunRadius + otherRadius - Math.abs(otherRadius - sunRadius);
				covered = denominator <= 0.0D ? 0.0D : (sunRadius + otherRadius - theta) / denominator;
			}

			covered = Math.max(0.0D, Math.min(1.0D, covered));
			if(covered > maxCovered) maxCovered = covered;
		}

		return maxCovered;
	}

	private static double occultationTerm(double occulted) {
		if(occulted >= 1.0D) return MAX_OCCULTATION_MAGNITUDE;
		return Math.min(MAX_OCCULTATION_MAGNITUDE, -5.0D * Math.log10(1.0D - occulted));
	}

	private static double shadowTerm(double inShadow) {
		if(inShadow >= 1.0D) return MAX_SHADOW_MAGNITUDE;
		return Math.min(MAX_SHADOW_MAGNITUDE, -5.0D * Math.log10(1.0D - inShadow));
	}

	private static double angularRadius(AstroMetric metric) {
		return Math.toDegrees(metric.body.radiusKm / metric.distance);
	}

	private static double angleBetween(AstroPosition observer, AstroPosition a, AstroPosition b) {
		return angleBetween(a.x - observer.x, a.y - observer.y, a.z - observer.z, b.x - observer.x, b.y - observer.y, b.z - observer.z);
	}

	private static double angleBetween(double ax, double ay, double az, double bx, double by, double bz) {
		double aLength = Math.sqrt(ax * ax + ay * ay + az * az);
		double bLength = Math.sqrt(bx * bx + by * by + bz * bz);

		if(aLength <= 0.0D || bLength <= 0.0D) return 0.0D;

		double dot = (ax * bx + ay * by + az * bz) / (aLength * bLength);
		dot = Math.max(-1.0D, Math.min(1.0D, dot));

		return Math.acos(dot);
	}

	private static double length(AstroPosition position) {
		return Math.sqrt(position.x * position.x + position.y * position.y + position.z * position.z);
	}
}
