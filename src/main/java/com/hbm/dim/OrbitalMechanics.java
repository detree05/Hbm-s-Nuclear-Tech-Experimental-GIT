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

	private static final double ECLIPSE_MIN_ARC_RATIO = 0.05D; // bodies this much smaller than the sun cannot eclipse it
	private static final double DEFAULT_ROTATION_OFFSET = -120.0D;
	private static final double LOCKED_ROTATION_OFFSET = 180.0D;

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
		double ticks = getCelestialTicks(world, 0F);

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

		return Math.sqrt(position.x * position.x + position.y * position.y + position.z * position.z);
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

		double sunSize = calculateSunSize(body);
		double amount = getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_SURFACE);

		cachedEclipseBody = body;
		cachedEclipseTime = time;
		cachedEclipseAmount = amount;

		return amount;
	}

	/** Ported from the space fork: how much of the sun is obscured by other bodies. */
	public static double getEclipseFactor(List<AstroMetric> metrics, double sunSize, double maxSize) {
		double factor = 0;
		double sunArc = getArc(sunSize);

		for(AstroMetric metric : metrics) {
			double planetArc = getArc(MathHelper.clamp_double(metric.apparentSize, 0, maxSize));
			if(planetArc < sunArc * ECLIPSE_MIN_ARC_RATIO) continue;

			double minPhase = 1 - (planetArc + sunArc);
			double maxPhase = 1 - (planetArc - sunArc);
			if(metric.phaseObscure < minPhase) continue;

			double thisFactor = 1 - (metric.phaseObscure - maxPhase) / (minPhase - maxPhase);

			// A body smaller than the sun can only ever cover part of it
			if(planetArc < sunArc) {
				double ratio = planetArc / sunArc;
				thisFactor = Math.min(thisFactor, ratio * ratio);
			}

			factor = Math.min(Math.max(factor, thisFactor), 1.0);
		}

		return factor;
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

	public static void calculateMetricsFromSatellite(World world, float partialTicks, CelestialBody orbiting, double altitude, List<AstroMetric> metrics) {
		calculateMetricsFromSatellite(world, partialTicks, orbiting, altitude, metrics, null);
	}

	public static void calculateMetricsFromSatellite(World world, float partialTicks, CelestialBody orbiting, double altitude, List<AstroMetric> metrics, AstroPosition observerOut) {
		if(world == null || orbiting == null || metrics == null) return;

		double ticks = getCelestialTicks(world, partialTicks);

		int count = calculatePositionsRecursive(metrics, 0, orbiting.getStar(), 0, 0, 0, ticks, null, 0, 0, new AstroPosition());
		trim(metrics, count);

		AstroPosition position = calculatePositionSatellite(orbiting, altitude, ticks);
		for(int i = 0; i < count; i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == orbiting) {
				position.x += metric.position.x;
				position.y += metric.position.y;
				position.z += metric.position.z;
				break;
			}
		}

		calculateMetricsFromPosition(metrics, position);
		if(observerOut != null) observerOut.set(position.x, position.y, position.z);

		Collections.sort(metrics, FAR_TO_NEAR);
		SkyPhotometry.apply(metrics, position, orbiting.getStar());
	}

	public static void calculateMetricsBetweenSatelliteOrbits(World world, float partialTicks, CelestialBody from, CelestialBody to, double fromAltitude, double toAltitude, double t, List<AstroMetric> metrics) {
		calculateMetricsBetweenSatelliteOrbits(world, partialTicks, from, to, fromAltitude, toAltitude, t, metrics, null);
	}

	public static void calculateMetricsBetweenSatelliteOrbits(World world, float partialTicks, CelestialBody from, CelestialBody to, double fromAltitude, double toAltitude, double t, List<AstroMetric> metrics, AstroPosition observerOut) {
		if(world == null || from == null || to == null || metrics == null) return;

		double ticks = getCelestialTicks(world, partialTicks);

		int count = calculatePositionsRecursive(metrics, 0, from.getStar(), 0, 0, 0, ticks, null, 0, 0, new AstroPosition());
		trim(metrics, count);

		AstroPosition fromPos = calculatePositionSatellite(from, fromAltitude, ticks);
		AstroPosition toPos = calculatePositionSatellite(to, toAltitude, ticks);
		for(int i = 0; i < count; i++) {
			AstroMetric metric = metrics.get(i);
			if(metric.body == from) {
				fromPos.x += metric.position.x;
				fromPos.y += metric.position.y;
				fromPos.z += metric.position.z;
			}
			if(metric.body == to) {
				toPos.x += metric.position.x;
				toPos.y += metric.position.y;
				toPos.z += metric.position.z;
			}
		}

		AstroPosition position = new AstroPosition();
		position.set(lerp(fromPos.x, toPos.x, t), lerp(fromPos.y, toPos.y, t), lerp(fromPos.z, toPos.z, t));

		calculateMetricsFromPosition(metrics, position);
		if(observerOut != null) observerOut.set(position.x, position.y, position.z);

		Collections.sort(metrics, FAR_TO_NEAR);
		SkyPhotometry.apply(metrics, position, from.getStar());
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

	private static double lerp(double from, double to, double t) {
		if(t < 0) t = 0;
		if(t > 1) t = 1;
		return from + (to - from) * t;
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

	public static double getDeltaVBetween(CelestialBody start, CelestialBody end) {
		if(start == null || end == null || start == end) return 0;
		if(start.parent == null || end.parent == null) return 0;

		return calculateHohmannTransfer(start, end);
	}

	private static double calculateHohmannTransfer(CelestialBody start, CelestialBody end) {
		if(start == end) {
			return 0;
		} else if(start.parent == null || end.parent == null) {
			return 0;
		} else if(start.parent == end.parent) {
			double firstBurnCost = calculateSingleHohmannTransfer(start.parent.massKg, start.semiMajorAxisKm, end.semiMajorAxisKm, start.massKg, start.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM);
			double secondBurnCost = calculateSingleHohmannTransfer(start.parent.massKg, end.semiMajorAxisKm, start.semiMajorAxisKm, end.massKg, end.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM);

			return firstBurnCost + secondBurnCost;
		} else if(start == end.parent) {
			double firstBurnCost = calculateSingleHohmannTransfer(start.massKg, start.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM, end.semiMajorAxisKm);
			double secondBurnCost = calculateSingleHohmannTransfer(start.massKg, end.semiMajorAxisKm, start.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM, end.massKg, end.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM);

			return firstBurnCost + secondBurnCost;
		} else if(start.parent == end) {
			double firstBurnCost = calculateSingleHohmannTransfer(end.massKg, start.semiMajorAxisKm, end.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM, start.massKg, start.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM);
			double secondBurnCost = calculateSingleHohmannTransfer(end.massKg, end.radiusKm + AstronomyUtil.DEFAULT_ALTITUDE_KM, start.semiMajorAxisKm);

			return firstBurnCost + secondBurnCost;
		}

		CelestialBody commonParent = getCommonParent(start, end);
		if(commonParent == null) return 0;

		CelestialBody fromBody = start;
		CelestialBody toBody = end;
		double currentFromOrbitRadius = fromBody.semiMajorAxisKm;
		double currentToOrbitRadius = toBody.semiMajorAxisKm;

		double burnCost = 0;

		while(fromBody.parent != commonParent) {
			burnCost += calculateSingleHohmannTransfer(fromBody.parent.massKg, fromBody.semiMajorAxisKm, fromBody.semiMajorAxisKm, fromBody.massKg, fromBody.semiMajorAxisKm);
			currentFromOrbitRadius = fromBody.semiMajorAxisKm;
			fromBody = fromBody.parent;
		}

		while(toBody.parent != commonParent) {
			burnCost += calculateSingleHohmannTransfer(toBody.parent.massKg, toBody.semiMajorAxisKm, toBody.semiMajorAxisKm, toBody.massKg, toBody.semiMajorAxisKm);
			currentToOrbitRadius = toBody.semiMajorAxisKm;
			toBody = toBody.parent;
		}

		burnCost += calculateSingleHohmannTransfer(commonParent.massKg, fromBody.semiMajorAxisKm, toBody.semiMajorAxisKm, fromBody.massKg, currentFromOrbitRadius);
		burnCost += calculateSingleHohmannTransfer(commonParent.massKg, toBody.semiMajorAxisKm, fromBody.semiMajorAxisKm, toBody.massKg, currentToOrbitRadius);

		return burnCost;
	}

	private static CelestialBody getCommonParent(CelestialBody start, CelestialBody end) {
		CelestialBody startParent = start.parent;

		while(startParent != null) {
			CelestialBody endParent = end.parent;
			while(endParent != null) {
				if(startParent == endParent) return startParent;

				endParent = endParent.parent;
			}
			startParent = startParent.parent;
		}

		return null;
	}

	private static double calculateSingleHohmannTransfer(double parentMassKg, double fromRadiusKm, double toRadiusKm) {
		double parentGravitationalParameter = parentMassKg * AstronomyUtil.GRAVITATIONAL_CONSTANT;

		double startOrbitalRadius = fromRadiusKm * 1_000;
		double endOrbitalRadius = toRadiusKm * 1_000;

		double transferSemiMajorAxis = (startOrbitalRadius + endOrbitalRadius) / 2;

		double currentOrbitalVelocity = Math.sqrt(parentGravitationalParameter / startOrbitalRadius);
		double requiredVelocity = Math.sqrt(parentGravitationalParameter * ((2 / startOrbitalRadius) - (1 / transferSemiMajorAxis)));

		return Math.abs(requiredVelocity - currentOrbitalVelocity);
	}

	private static double calculateSingleHohmannTransfer(double parentMassKg, double fromRadiusKm, double toRadiusKm, double fromMassKg, double parkingOrbitRadiusKm) {
		double hyperbolicVelocity = calculateSingleHohmannTransfer(parentMassKg, fromRadiusKm, toRadiusKm);

		double fromGravitationalParameter = fromMassKg * AstronomyUtil.GRAVITATIONAL_CONSTANT;

		double parkingOrbitRadius = parkingOrbitRadiusKm * 1_000;
		double parkingOrbitVelocity = Math.sqrt(fromGravitationalParameter / parkingOrbitRadius);

		double escapeVelocity = Math.sqrt((2 * fromGravitationalParameter) / parkingOrbitRadius);
		double escapeHyperVelocity = Math.sqrt(hyperbolicVelocity * hyperbolicVelocity + escapeVelocity * escapeVelocity);

		return escapeHyperVelocity - parkingOrbitVelocity;
	}

	public static int getFuelCost(double deltaV, int mass, int isp) {
		double g0 = 9.81;
		double exhaustVelocity = isp * g0;
		double massFraction = 1 - Math.exp(-(deltaV / exhaustVelocity));

		double totalMass = mass / (1 - massFraction);
		double propellantMass = totalMass - mass;
		double propellantVolume = propellantMass / 2;

		return propellantVolume + 100 > Integer.MAX_VALUE ? Integer.MAX_VALUE : MathHelper.ceiling_double_int(propellantVolume * 0.01D) * 100;
	}
}
