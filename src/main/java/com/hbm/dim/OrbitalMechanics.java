package com.hbm.dim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.hbm.dim.state.SolarSystemSavedData;
import com.hbm.util.AstronomyUtil;

import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

public class OrbitalMechanics {

	private static final int KEPLER_MAX_ITERATIONS = 10;
	private static final double KEPLER_TOLERANCE = 1.0E-9D;

	public static final float ORBITAL_TILT = 80.0F;

	private static final double ECLIPSE_MIN_ARC_RATIO = 0.05D; // bodies this much smaller than the sun cannot eclipse it
	private static final double DEFAULT_ROTATION_OFFSET = -120.0D;
	private static final double LOCKED_ROTATION_OFFSET = 180.0D;

	// The points of a 7x7 grid with step 1/3 over [-1, 1]^2 that lie inside the unit circle
	private static final double[][] ECLIPSE_SUN_SAMPLES;

	static {
		List<double[]> points = new ArrayList<double[]>();
		for(int i = -3; i <= 3; i++) {
			for(int j = -3; j <= 3; j++) {
				if(i * i + j * j <= 9) points.add(new double[] { i / 3.0D, j / 3.0D });
			}
		}
		ECLIPSE_SUN_SAMPLES = points.toArray(new double[points.size()][]);
	}

	public static volatile long serverCelestialTicks = -1;
	public static long clientCelestialTicks = -1;
	public static long clientDayTicks = -1;

	private static CelestialBody cachedEclipseBody;
	private static long cachedEclipseTime = Long.MIN_VALUE;
	private static double cachedEclipseAmount;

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

		public double length() {
			return Math.sqrt(x * x + y * y + z * z);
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

		public double magnitude; // apparent, after occultation and shadow
		public double occulted; // 0..1 of the body hidden by a nearer body
		public double inShadow; // 0..1 of the body in another body's shadow

		public void reset() {
			body = null;
			position.set(0, 0, 0);
			distance = 0;
			angle = 0;
			inclination = 0;
			apparentSize = 0;
			phase = 0;
			phaseObscure = 0;
			magnitude = 0;
			occulted = 0;
			inShadow = 0;
		}
	}

	public static double getCelestialTicks(World world, float partialTicks) {
		long base = -1;

		if(world != null && world.isRemote) {
			double frozen = SkyFrameState.getFrozenCelestialTicks();
			if(!Double.isNaN(frozen)) return frozen;
			base = clientCelestialTicks;
		} else {
			SolarSystemSavedData data = SolarSystemSavedData.get();
			if(data != null) base = data.celestialTicks;
		}

		if(base < 0) base = world != null ? world.getTotalWorldTime() : 0;

		return (double)base + (double)partialTicks * (double)AstronomyUtil.TIME_MULTIPLIER;
	}

	public static long reconcileClock(long local, long target, long multiplier) {
		if(target < 0) return local;
		if(local < 0 || Math.abs(target - local) > multiplier * 40) return target;
		return local + (target - local) / 8;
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

		double ticks = getCelestialTicks(world, partialTicks);

		int count = calculatePositionsRecursive(metrics, 0, body.getStar(), 0, 0, 0, ticks, lockBody, solarAngle * 360.0D, rotOffset, new AstroPosition());
		trim(metrics, count);

		AstroMetric observer = calculateMetricsFromBody(metrics, body);

		Collections.sort(metrics, FAR_TO_NEAR);
		SkyPhotometry.apply(metrics, observer.position, body.getStar());
	}

	private static AstroMetric calculateMetricsFromBody(List<AstroMetric> metrics, CelestialBody body) {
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

		return from;
	}

	private static void calculateMetric(AstroMetric metric, AstroPosition from) {
		metric.distance = from.distanceTo(metric.position);
		metric.apparentSize = getApparentSize(metric.body.radiusKm, metric.distance);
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
				calculateOrbitPosition(satellite, Math.toRadians(angle), satellite.semiMajorAxisKm, satellite.eccentricity, metric.position);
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

	public static double getMeanAnomaly(CelestialBody body, double ticks) {
		double yearTicks = body.getOrbitalPeriod() * (double)AstronomyUtil.TICKS_IN_DAY;
		return 2.0D * Math.PI * (ticks / yearTicks);
	}

	private static void calculatePositionFromTime(CelestialBody body, double ticks, AstroPosition out) {
		calculateOrbitPosition(body, getMeanAnomaly(body, ticks), body.semiMajorAxisKm, body.eccentricity, out);
	}

	/** The same orbit as {@link #calculatePositionFromTime}, with an explicit mean anomaly, orbit size and eccentricity. */
	public static void calculateOrbitPosition(CelestialBody body, double meanAnomaly, double semiMajorAxis, double eccentricity, AstroPosition out) {
		double eccentricAnomaly = calculateEccentricAnomaly(meanAnomaly, eccentricity);
		double axisScale = Math.sqrt(1.0D - eccentricity * eccentricity);

		double x = semiMajorAxis * (Math.cos(eccentricAnomaly) - eccentricity);
		double y = semiMajorAxis * axisScale * Math.sin(eccentricAnomaly);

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

	/** Half-extent of a sky quad at {@link SolarSystem#SKY_DISTANCE} that subtends the sphere's real angular size. */
	private static double getApparentSize(double radius, double distance) {
		double x = Math.min(radius / distance, 0.9999D);
		return SolarSystem.SKY_DISTANCE * x / Math.sqrt(1.0D - x * x);
	}

	private static double getApparentAngleDegrees(AstroPosition from, AstroPosition to) {
		double angleToOrigin = Math.atan2(-from.y, -from.x);
		double angleToTarget = Math.atan2(to.y - from.y, to.x - from.x);

		return MathHelper.wrapAngleTo180_double(Math.toDegrees(angleToOrigin - angleToTarget));
	}

	public static double getApparentInclinationDegrees(AstroPosition from, AstroPosition to) {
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
		double sx = -to.x;
		double sy = -to.y;
		double sz = -to.z;
		double vx = from.x - to.x;
		double vy = from.y - to.y;
		double vz = from.z - to.z;

		double starLength = Math.sqrt(sx * sx + sy * sy + sz * sz);
		double bodyLength = Math.sqrt(vx * vx + vy * vy + vz * vz);
		if(starLength == 0 || bodyLength == 0) return 0;

		double dot = sx * vx + sy * vy + sz * vz;
		double cos = MathHelper.clamp_double(dot / (starLength * bodyLength), -1.0D, 1.0D);

		return Math.toDegrees(Math.acos(cos)) / 180.0D;
	}

	public static double calculateSunSize(CelestialBody body, double distanceFromStarKm) {
		if(distanceFromStarKm <= 0) return 0;

		return getApparentSize(body.getStar().radiusKm, distanceFromStarKm);
	}

	public static double calculateSiderealAngle(World world, float partialTicks, CelestialBody body) {
		double ticks = getCelestialTicks(world, partialTicks);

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

	/** Straight line distance from the body to its star (the root of its tree), in kilometres. */
	public static double calculateDistanceFromStar(World world, CelestialBody body) {
		if(world == null || body == null || body.parent == null) return 0;

		double ticks = getCelestialTicks(world, 0F);

		AstroPosition position = new AstroPosition();
		AstroPosition offset = new AstroPosition();

		CelestialBody current = body;
		while(current.parent != null) {
			calculatePositionFromTime(current, ticks, offset);

			position.x += offset.x;
			position.y += offset.y;
			position.z += offset.z;

			current = current.parent;
		}

		return position.length();
	}

	public static double getStarMagnitude(double distanceKm) {
		return -26.74D + 5.0D * Math.log10(distanceKm / SolarSystem.AU_KM);
	}

	/** Server-safe eclipse factor for an observer on the body's surface. */
	public static double getEclipseAmount(World world, CelestialBody body) {
		if(world == null || body == null || body.parent == null) return 0;

		long time = world.getTotalWorldTime();
		if(body == cachedEclipseBody && time == cachedEclipseTime) return cachedEclipseAmount;

		List<AstroMetric> metrics = new ArrayList<AstroMetric>();
		calculateMetricsFromBody(world, 0F, body, world.getCelestialAngle(0F), metrics);

		double sunSize = calculateSunSize(body, calculateDistanceFromStar(world, body));
		double amount = getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_SURFACE);

		cachedEclipseBody = body;
		cachedEclipseTime = time;
		cachedEclipseAmount = amount;

		return amount;
	}

	/** Ported from the space fork: how much of the sun is obscured by other bodies. */
	public static double getEclipseFactor(List<AstroMetric> metrics, double sunSize, double maxSize) {
		return getEclipseFactor(metrics, sunSize, maxSize, null, 0.0D, 0.0D);
	}

	public static double getEclipseFactor(List<AstroMetric> metrics, double sunSize, double maxSize, CelestialBody orbited, double sunInclination, double worldTicks) {
		double factor = 0;
		double sunArc = getArc(sunSize);

		for(AstroMetric metric : metrics) {
			double size = MathHelper.clamp_double(metric.apparentSize, 0, maxSize);
			double planetArc = getArc(size);
			if(planetArc < sunArc * ECLIPSE_MIN_ARC_RATIO) continue;

			double thisFactor;

			if(orbited != null && metric.body == orbited && orbited.hasSpriteMask()) {
				thisFactor = getSpriteCoverage(metric, sunSize, size, sunInclination, getAsteroidSpinDegrees(worldTicks));
			} else {
				double minPhase = 1 - (planetArc + sunArc);
				double maxPhase = 1 - (planetArc - sunArc);
				if(metric.phaseObscure < minPhase) continue;

				thisFactor = 1 - (metric.phaseObscure - maxPhase) / (minPhase - maxPhase);

				// A body smaller than the sun can only ever cover part of it
				if(planetArc < sunArc) {
					double ratio = planetArc / sunArc;
					thisFactor = Math.min(thisFactor, ratio * ratio);
				}
			}

			factor = Math.min(Math.max(factor, thisFactor), 1.0);
		}

		return factor;
	}

	public static double getAsteroidSpinDegrees(double worldTicks) {
		return ((worldTicks / 1024.0D) % 1.0D) * 360.0D;
	}

	private static double getSpriteCoverage(AstroMetric metric, double sunSize, double size, double sunInclination, double spinDegrees) {
		double sun = Math.toRadians(sunInclination);
		double sunX = -100.0D * Math.sin(sun);
		double sunY = 100.0D * Math.cos(sun);
		double e1x = Math.cos(sun);
		double e1y = Math.sin(sun);

		double angle = Math.toRadians(-metric.angle);
		double cosAngle = Math.cos(angle);
		double sinAngle = Math.sin(angle);

		angle = Math.toRadians(-metric.inclination);
		double cosInclination = Math.cos(angle);
		double sinInclination = Math.sin(angle);

		angle = Math.toRadians(-(90.0D + spinDegrees));
		double cosSpin = Math.cos(angle);
		double sinSpin = Math.sin(angle);

		int covered = 0;

		for(double[] offset : ECLIPSE_SUN_SAMPLES) {
			double x = sunX + sunSize * offset[0] * e1x;
			double y = sunY + sunSize * offset[0] * e1y;
			double z = sunSize * offset[1];

			double rotatedY = y * cosAngle - z * sinAngle;
			double rotatedZ = y * sinAngle + z * cosAngle;
			y = rotatedY;
			z = rotatedZ;

			double rotatedX = x * cosInclination - y * sinInclination;
			rotatedY = x * sinInclination + y * cosInclination;
			x = rotatedX;
			y = rotatedY;

			rotatedX = x * cosSpin + z * sinSpin;
			rotatedZ = -x * sinSpin + z * cosSpin;
			x = rotatedX;
			z = rotatedZ;

			if(y <= 0.0D) continue;

			double u = (x * 100.0D / y / size + 1.0D) / 2.0D;
			double v = (z * 100.0D / y / size + 1.0D) / 2.0D;
			if(metric.body.isSpriteOpaque(u, v)) covered++;
		}

		return (double)covered / (double)ECLIPSE_SUN_SAMPLES.length;
	}

	// Angle subtended by a quad of the given half-extent at sky distance, as a fraction of 180 degrees.
	private static double getArc(double apparentSize) {
		return Math.toDegrees(Math.atan(apparentSize / SolarSystem.SKY_DISTANCE)) / 180.0D;
	}

	public static final int ORBITAL_PERIOD = 7200;

	public static double getOrbitalAltitude(CelestialBody body) {
		if(body == null) return 0;
		return getAltitudeForPeriod(body.massKg, ORBITAL_PERIOD);
	}

	// r = ∛[(G x Me x T2) / (4π2)]
	private static double getAltitudeForPeriod(double massKg, double period) {
		return Math.cbrt((AstronomyUtil.GRAVITATIONAL_CONSTANT * massKg * (period * period)) / (4 * Math.PI * Math.PI));
	}

	public static void calculateMetricsFromSatellite(World world, float partialTicks, CelestialBody orbiting, double altitude, List<AstroMetric> metrics, AstroPosition observerOut) {
		if(world == null || orbiting == null || metrics == null) return;

		double ticks = getCelestialTicks(world, partialTicks);

		AstroPosition position = new AstroPosition();
		calculateBodyPosition(orbiting, ticks, position);

		AstroPosition satellite = calculatePositionSatellite(orbiting, altitude, ticks);
		position.x += satellite.x;
		position.y += satellite.y;
		position.z += satellite.z;

		calculateMetricsFromObserver(world, partialTicks, orbiting.getStar(), position, metrics);
		observerOut.set(position.x, position.y, position.z);
	}

	/**
	 * Computes far-to-near metrics for an explicit observer position in km. The observer does not
	 * have to sit on a body or satellite orbit; callers build it themselves and pass it in.
	 */
	public static void calculateMetricsFromObserver(World world, float partialTicks, CelestialBody star, AstroPosition observer, List<AstroMetric> metrics) {
		if(world == null || star == null || observer == null || metrics == null) return;

		double ticks = getCelestialTicks(world, partialTicks);

		int count = calculatePositionsRecursive(metrics, 0, star, 0, 0, 0, ticks, null, 0, 0, new AstroPosition());
		trim(metrics, count);

		calculateMetricsFromPosition(metrics, observer);

		Collections.sort(metrics, FAR_TO_NEAR);
		SkyPhotometry.apply(metrics, observer, star);
	}

	/** Position of a body in km relative to its star at the given celestial ticks. */
	public static void calculateBodyPosition(CelestialBody body, double ticks, AstroPosition out) {
		AstroPosition orbit = new AstroPosition();
		out.set(0, 0, 0);

		for(CelestialBody current = body; current.parent != null; current = current.parent) {
			calculatePositionFromTime(current, ticks, orbit);
			out.x += orbit.x;
			out.y += orbit.y;
			out.z += orbit.z;
		}
	}

	/** Position in km of the observer orbiting the body at its station altitude, relative to the star. */
	public static void calculateSatellitePosition(CelestialBody orbiting, double ticks, AstroPosition out) {
		calculateBodyPosition(orbiting, ticks, out);

		AstroPosition satellite = calculatePositionSatellite(orbiting, getOrbitalAltitude(orbiting), ticks);
		out.x += satellite.x;
		out.y += satellite.y;
		out.z += satellite.z;
	}

	// Same but for an arbitrary satellite around a body
	private static AstroPosition calculatePositionSatellite(CelestialBody body, double altitude, double ticks) {
		double orbitalPeriod = 2 * Math.PI * Math.sqrt((altitude * altitude * altitude) / (AstronomyUtil.GRAVITATIONAL_CONSTANT * body.massKg));
		orbitalPeriod /= (double)AstronomyUtil.SECONDS_IN_KSP_DAY;
		double orbitTicks = orbitalPeriod * (double)AstronomyUtil.TICKS_IN_DAY;
		double meanAnomaly = 2 * Math.PI * (ticks / orbitTicks);

		AstroPosition out = new AstroPosition();
		out.set(altitude / 1000 * Math.cos(meanAnomaly), altitude / 1000 * Math.sin(meanAnomaly), 0);

		return out;
	}

	private static void calculateMetricsFromPosition(List<AstroMetric> metrics, AstroPosition position) {
		for(int i = 0; i < metrics.size(); i++) {
			calculateMetric(metrics.get(i), position);
		}
	}

	public static double calculateSingleAngle(World world, float partialTicks, List<AstroMetric> metrics, CelestialBody orbiting, double altitude) {
		if(world == null || orbiting == null || metrics == null) return 0;

		double ticks = getCelestialTicks(world, partialTicks);

		AstroPosition from = calculatePositionSatellite(orbiting, altitude, ticks);
		AstroPosition to = new AstroPosition();
		for(int i = 0; i < metrics.size(); i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == orbiting) {
				to = metric.position;
				from.x += to.x;
				from.y += to.y;
				from.z += to.z;
				break;
			}
		}

		return getApparentAngleDegrees(from, to);
	}

	public static double calculateDistanceBetweenTwoBodies(World world, CelestialBody from, CelestialBody to) {
		if(world == null || from == null || to == null) return 0;

		double ticks = getCelestialTicks(world, 0F);

		List<AstroMetric> metrics = new ArrayList<AstroMetric>();
		int count = calculatePositionsRecursive(metrics, 0, from.getStar(), 0, 0, 0, ticks, null, 0, 0, new AstroPosition());

		AstroPosition fromPos = null;
		AstroPosition toPos = null;
		for(int i = 0; i < count; i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == from) fromPos = metric.position;
			if(metric.body == to) toPos = metric.position;
		}

		if(fromPos == null || toPos == null) return 0;

		return fromPos.distanceTo(toPos);
	}

}
