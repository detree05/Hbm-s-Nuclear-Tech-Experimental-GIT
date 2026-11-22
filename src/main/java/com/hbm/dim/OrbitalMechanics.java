package com.hbm.dim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.hbm.util.AstronomyUtil;

import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

public class OrbitalMechanics {

	private static final int KEPLER_MAX_ITERATIONS = 10;
	private static final double KEPLER_TOLERANCE = 1.0E-9D;

	private static final double APPARENT_RADIUS_LIMIT_KM = 3_000D;
	private static final double DEFAULT_ROTATION_OFFSET = -120.0D;
	private static final double LOCKED_ROTATION_OFFSET = 180.0D;

	private static final Comparator<AstroMetric> FAR_TO_NEAR = new Comparator<AstroMetric>() {
		@Override
		public int compare(AstroMetric a, AstroMetric b) {
			return Double.compare(b.distance, a.distance);
		}
	};

	private OrbitalMechanics() { }

	public static class AstroPosition {

		public double x;
		public double y;
		public double z;

		public void set(double x, double y, double z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}

		public double distanceTo(AstroPosition other) {
			double dx = x - other.x;
			double dy = y - other.y;
			double dz = z - other.z;
			return Math.sqrt(dx * dx + dy * dy + dz * dz);
		}
	}

	public static class AstroMetric {

		public CelestialBody body;
		public final AstroPosition position = new AstroPosition();

		public double distance;
		public double angle;
		public double inclination;
		public double apparentSize;
		public double phase;
		public double phaseObscure;

		public void reset() {
			body = null;
			position.set(0, 0, 0);
			distance = 0;
			angle = 0;
			inclination = 0;
			apparentSize = 0;
			phase = 0;
			phaseObscure = 0;
		}
	}

	public static void calculateMetricsFromBody(World world, float partialTicks, CelestialBody body, float solarAngle, List<AstroMetric> metrics) {
		if(body == null) throw new IllegalArgumentException("Observer body cannot be null");
		if(metrics == null) throw new IllegalArgumentException("Destination metrics cannot be null");

		double rotOffset = DEFAULT_ROTATION_OFFSET;
		CelestialBody lockBody = body.getTidallyLockedTo();
		if(lockBody != null && lockBody.getPlanet() != body) {
			lockBody = body;
			rotOffset += LOCKED_ROTATION_OFFSET;
		}

		double ticks = ((double)world.getTotalWorldTime() + partialTicks) * (double)AstronomyUtil.TIME_MULTIPLIER;

		int count = calculatePositionsRecursive(metrics, 0, body.getStar(), 0, 0, 0, ticks, lockBody, solarAngle * 360.0D, rotOffset, new AstroPosition());
		trim(metrics, count);

		calculateMetricsFromBody(metrics, body);

		Collections.sort(metrics, FAR_TO_NEAR);
	}

	private static void calculateMetricsFromBody(List<AstroMetric> metrics, CelestialBody body) {
		AstroMetric from = null;
		for(int i = 0; i < metrics.size(); i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == body) {
				from = metric;
				break;
			}
		}

		if(from == null) throw new IllegalStateException("No orbital metric was calculated for observer body '" + body.id + "'");

		for(int i = 0; i < metrics.size(); i++) {
			AstroMetric to = metrics.get(i);
			if(to == from) continue;

			calculateMetric(to, from.position);
		}
	}

	private static void calculateMetric(AstroMetric metric, AstroPosition from) {
		metric.distance = from.distanceTo(metric.position);
		metric.apparentSize = getApparentSize(Math.min(metric.body.radiusKm, APPARENT_RADIUS_LIMIT_KM), metric.distance);
		metric.angle = getApparentAngleDegrees(from, metric.position);
		metric.inclination = getApparentInclinationDegrees(from, metric.position);
		metric.phase = getPhase(from, metric.position);
		metric.phaseObscure = getPhaseObscure(from, metric.position);
	}

	private static int calculatePositionsRecursive(List<AstroMetric> metrics, int index, CelestialBody parent, double parentX, double parentY, double parentZ, double ticks, CelestialBody lockBody, double solarAngle, double rotOffset, AstroPosition scratch) {
		for(CelestialBody satellite : parent.satellites) {
			AstroMetric metric = obtain(metrics, index);
			index++;

			metric.reset();
			metric.body = satellite;

			if(satellite == lockBody) {
				double angle = solarAngle + calculateSiderealAngle(satellite, ticks, scratch)
					- Math.toDegrees(satellite.argumentPeriapsis) - Math.toDegrees(satellite.ascendingNode) + rotOffset;
				calculatePosition(satellite, Math.toRadians(angle), satellite.semiMajorAxisKm, metric.position);
			} else {
				calculatePositionFromTime(satellite, ticks, metric.position);
			}

			metric.position.x += parentX;
			metric.position.y += parentY;
			metric.position.z += parentZ;

			index = calculatePositionsRecursive(metrics, index, satellite, metric.position.x, metric.position.y, metric.position.z, ticks, lockBody, solarAngle, rotOffset, scratch);
		}

		return index;
	}

	private static AstroMetric obtain(List<AstroMetric> metrics, int index) {
		if(index < metrics.size()) return metrics.get(index);

		AstroMetric metric = new AstroMetric();
		metrics.add(metric);
		return metric;
	}

	private static void trim(List<AstroMetric> metrics, int size) {
		while(metrics.size() > size) {
			metrics.remove(metrics.size() - 1);
		}
	}

	private static void calculatePositionFromTime(CelestialBody body, double ticks, AstroPosition out) {
		double yearTicks = body.getOrbitalPeriod() * (double)AstronomyUtil.TICKS_IN_DAY;
		double meanAnomaly = 2.0D * Math.PI * (ticks / yearTicks);

		calculatePosition(body, meanAnomaly, body.semiMajorAxisKm, out);
	}

	private static void calculatePosition(CelestialBody body, double meanAnomaly, double semiMajorAxis, AstroPosition out) {
		double eccentricAnomaly = calculateEccentricAnomaly(meanAnomaly, body.eccentricity);

		double x = semiMajorAxis * (Math.cos(eccentricAnomaly) - body.eccentricity);
		double y = semiMajorAxis * body.semiMinorAxisFactor * Math.sin(eccentricAnomaly);

		double px = x;
		x = Math.cos(body.argumentPeriapsis) * px - Math.sin(body.argumentPeriapsis) * y;
		y = Math.sin(body.argumentPeriapsis) * px + Math.cos(body.argumentPeriapsis) * y;

		double z = Math.sin(body.inclination) * y;
		y = Math.cos(body.inclination) * y;

		px = x;
		x = Math.cos(body.ascendingNode) * px - Math.sin(body.ascendingNode) * y;
		y = Math.sin(body.ascendingNode) * px + Math.cos(body.ascendingNode) * y;

		out.set(x, y, z);
	}

	private static double calculateEccentricAnomaly(double meanAnomaly, double eccentricity) {
		double eccentricAnomaly = meanAnomaly;

		for(int i = 0; i < KEPLER_MAX_ITERATIONS; i++) {
			double delta = (eccentricAnomaly - eccentricity * Math.sin(eccentricAnomaly) - meanAnomaly)
				/ (1.0D - eccentricity * Math.cos(eccentricAnomaly));
			eccentricAnomaly -= delta;

			if(Math.abs(delta) < KEPLER_TOLERANCE) break;
		}

		return eccentricAnomaly;
	}

	private static double getApparentSize(double radius, double distance) {
		return 2.0D * Math.atan((2.0D * radius) / (2.0D * distance)) * SolarSystem.RENDER_SCALE;
	}

	private static double getApparentAngleDegrees(AstroPosition from, AstroPosition to) {
		double angleToOrigin = Math.atan2(-from.y, -from.x);
		double angleToTarget = Math.atan2(to.y - from.y, to.x - from.x);

		return MathHelper.wrapAngleTo180_double(Math.toDegrees(angleToOrigin - angleToTarget));
	}

	private static double getApparentInclinationDegrees(AstroPosition from, AstroPosition to) {
		double x = from.x - to.x;
		double y = from.y - to.y;
		double planeDistance = Math.sqrt(x * x + y * y);
		double offsetDistance = from.z - to.z;

		return MathHelper.wrapAngleTo180_double(Math.toDegrees(Math.atan2(offsetDistance, planeDistance)));
	}

	private static double getPhase(AstroPosition from, AstroPosition to) {
		return getApparentAngleDegrees(to, from) / 180.0D;
	}

	private static double getPhaseObscure(AstroPosition from, AstroPosition to) {
		return Math.min(Math.abs(getPhase(from, to)), 1.0D - Math.abs(getApparentInclinationDegrees(from, to) / 180.0D));
	}

	public static double calculateSunSize(CelestialBody from) {
		if(from == null || from.parent == null) return 0;
		if(from.parent.parent != null) return calculateSunSize(from.parent);

		return getApparentSize(from.parent.radiusKm, from.semiMajorAxisKm);
	}

	public static double calculateSingleAngle(List<AstroMetric> metrics, CelestialBody from, CelestialBody to) {
		if(from == null || to == null) return 0;

		AstroMetric metricFrom = null;
		AstroMetric metricTo = null;

		for(int i = 0; i < metrics.size(); i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == from) {
				metricFrom = metric;
			} else if(metric.body == to) {
				metricTo = metric;
			}
		}

		if(metricFrom == null || metricTo == null) return 0;

		return getApparentAngleDegrees(metricFrom.position, metricTo.position);
	}

	public static double calculateSingleAngle(World world, CelestialBody from, CelestialBody to) {
		if(from == null || to == null) return 0;

		List<AstroMetric> metrics = new ArrayList<AstroMetric>();
		double ticks = (double)world.getTotalWorldTime() * (double)AstronomyUtil.TIME_MULTIPLIER;

		int count = calculatePositionsRecursive(metrics, 0, from.getStar(), 0, 0, 0, ticks, null, 0, 0, new AstroPosition());

		AstroMetric metricFrom = null;
		AstroMetric metricTo = null;

		for(int i = 0; i < count; i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == from) {
				metricFrom = metric;
			} else if(metric.body == to) {
				metricTo = metric;
			}
		}

		if(metricFrom == null || metricTo == null) return 0;

		return getApparentAngleDegrees(metricFrom.position, metricTo.position);
	}

	public static double calculateSiderealAngle(World world, float partialTicks, CelestialBody body) {
		double ticks = ((double)world.getTotalWorldTime() + partialTicks) * (double)AstronomyUtil.TIME_MULTIPLIER;

		return calculateSiderealAngle(body, ticks);
	}

	public static double calculateSiderealAngle(CelestialBody body, double ticks) {
		return calculateSiderealAngle(body, ticks, new AstroPosition());
	}

	private static double calculateSiderealAngle(CelestialBody body, double ticks, AstroPosition scratch) {
		body = body.getPlanet();

		calculatePositionFromTime(body, ticks, scratch);

		return Math.toDegrees(Math.atan2(scratch.y, scratch.x));
	}
}
