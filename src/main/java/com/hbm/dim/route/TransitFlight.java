package com.hbm.dim.route;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.OrbitalMechanics.AstroPosition;
import com.hbm.lib.Library;
import com.hbm.util.BobMathUtil;

import net.minecraft.util.MathHelper;

/**
 * The path of a crew module through the solar system: legs between the bodies of the route, split evenly
 * over the flight time, with the observer eased between each leg's two satellite orbits. Both sides evaluate
 * it from the route string and the synced ticks, the client for the sky and the stack, the server for the seats.
 */
public final class TransitFlight {

	/** The sky's reference swings from the leg's start body to its end body over this share of the leg, or this many ticks if that is less. */
	private static final double MAX_BLEND_SHARE = 0.15D;
	private static final double MAX_BLEND_TICKS = 400D;
	/**
	 * The velocity is the displacement over this many ticks around now, not an instant one: at a flyby the route turns
	 * a corner and the instant direction would snap, this way the nose swings round over a few seconds.
	 */
	private static final double HEADING_WINDOW = 160D;

	/** A point of the flight: the observer and the two route bodies of the leg it is on. */
	public static final class Point {

		public CelestialBody from;
		public CelestialBody to;
		public final AstroPosition observer = new AstroPosition();
		/** 0 while the sky is held on the leg's start body, 1 on its end body, eased in between around the middle of the leg. */
		public double blend;
	}

	private final List<CelestialBody> bodies = new ArrayList<CelestialBody>();
	private final long launchTick;
	private final long arrivalTick;

	private final AstroPosition fromOrbit = new AstroPosition();
	private final AstroPosition toOrbit = new AstroPosition();
	private final Point now = new Point();
	private final Point before = new Point();
	private final Point later = new Point();
	private final AstroPosition fromBody = new AstroPosition();
	private final AstroPosition toBody = new AstroPosition();
	private final AstroPosition fromBefore = new AstroPosition();
	private final AstroPosition toBefore = new AstroPosition();
	private final AstroPosition fromLater = new AstroPosition();
	private final AstroPosition toLater = new AstroPosition();

	public TransitFlight(String route, long launchTick, long arrivalTick) {
		this.launchTick = launchTick;
		this.arrivalTick = arrivalTick;

		for(String id : route.split(",")) {
			CelestialBody body = CelestialRegistry.byId(id);
			if(body != null) bodies.add(body);
		}
	}

	/** A flight needs a start and an end. */
	public boolean isValid() {
		return bodies.size() >= 2;
	}

	/** The last body of the route, the flight's destination. */
	public CelestialBody getLastBody() {
		return bodies.isEmpty() ? null : bodies.get(bodies.size() - 1);
	}

	/** Puts the observer at its point of the flight at the given celestial ticks. */
	public void pointAt(double ticks, Point out) {
		double progress = arrivalTick > launchTick ? (ticks - (double) launchTick) / ((double) arrivalTick - (double) launchTick) : 1.0D;
		progress = MathHelper.clamp_double(progress, 0.0D, 1.0D);

		int legs = bodies.size() - 1;
		double legPosition = progress * legs;
		int legIndex = Math.min((int) Math.floor(legPosition), legs - 1);
		double legProgress = Library.smoothstep(legPosition - legIndex, 0.0D, 1.0D);

		double legTicks = arrivalTick > launchTick ? (double) (arrivalTick - launchTick) / legs : 0D;
		double blendShare = legTicks > 0D ? Math.min(MAX_BLEND_SHARE, MAX_BLEND_TICKS / legTicks) : MAX_BLEND_SHARE;
		out.blend = Library.smoothstep(legPosition - legIndex, 0.5D - blendShare / 2D, 0.5D + blendShare / 2D);

		out.from = bodies.get(legIndex);
		out.to = bodies.get(legIndex + 1);

		OrbitalMechanics.calculateSatellitePosition(out.from, ticks, fromOrbit);
		OrbitalMechanics.calculateSatellitePosition(out.to, ticks, toOrbit);

		out.observer.set(
			BobMathUtil.lerp(legProgress, fromOrbit.x, toOrbit.x),
			BobMathUtil.lerp(legProgress, fromOrbit.y, toOrbit.y),
			BobMathUtil.lerp(legProgress, fromOrbit.z, toOrbit.z));
	}

	/**
	 * In-plane direction (radians) from the observer to the body the orbit sky is held on. The sky keeps one reference
	 * body fixed in view; mid-leg that changes from the start body to the end body, which sit on opposite sides of the
	 * observer, so the direction is swept the same way round over the blend window instead of jumping half a turn.
	 */
	public static double referenceAngle(Point point, AstroPosition fromBody, AstroPosition toBody) {
		double toFrom = Math.atan2(fromBody.y - point.observer.y, fromBody.x - point.observer.x);
		double toTo = Math.atan2(toBody.y - point.observer.y, toBody.x - point.observer.x);
		double sweep = toTo - toFrom;
		sweep -= 2D * Math.PI * Math.floor(sweep / (2D * Math.PI));

		return toFrom + point.blend * sweep;
	}

	/**
	 * The way the observer is flying, as a unit vector in the frame the orbit sky is drawn in (what a body would
	 * look like that sits straight ahead). The sky holds its reference body fixed in view (see {@link #referenceAngle}),
	 * so the motion that counts is the one relative to that reference, a blend of the two bodies' motions.
	 */
	public double[] heading(double ticks) {
		pointAt(ticks, now);
		OrbitalMechanics.calculateBodyPosition(now.from, ticks, fromBody);
		OrbitalMechanics.calculateBodyPosition(now.to, ticks, toBody);

		double start = ticks - HEADING_WINDOW / 2D;
		double end = ticks + HEADING_WINDOW / 2D;
		pointAt(start, before);
		pointAt(end, later);
		OrbitalMechanics.calculateBodyPosition(now.from, start, fromBefore);
		OrbitalMechanics.calculateBodyPosition(now.to, start, toBefore);
		OrbitalMechanics.calculateBodyPosition(now.from, end, fromLater);
		OrbitalMechanics.calculateBodyPosition(now.to, end, toLater);

		double keep = 1D - now.blend;
		double vx = (later.observer.x - before.observer.x) - (keep * (fromLater.x - fromBefore.x) + now.blend * (toLater.x - toBefore.x));
		double vy = (later.observer.y - before.observer.y) - (keep * (fromLater.y - fromBefore.y) + now.blend * (toLater.y - toBefore.y));
		double vz = (later.observer.z - before.observer.z) - (keep * (fromLater.z - fromBefore.z) + now.blend * (toLater.z - toBefore.z));

		return skyDirection(vx, vy, vz);
	}

	/** Unit vector pointing away from the leg's start body, in the frame the orbit sky is drawn in (see {@link #heading}). */
	public double[] outward(double ticks) {
		pointAt(ticks, now);
		OrbitalMechanics.calculateBodyPosition(now.from, ticks, fromBody);
		OrbitalMechanics.calculateBodyPosition(now.to, ticks, toBody);

		return skyDirection(now.observer.x - fromBody.x, now.observer.y - fromBody.y, now.observer.z - fromBody.z);
	}

	/** Sky-frame unit vector of an orbit-plane direction, with the reference body held fixed in view. */
	private double[] skyDirection(double vx, double vy, double vz) {
		// the sky is rolled so that the reference stays put, a body ahead sits by the difference of their in-plane directions
		double roll = 180D + MathHelper.wrapAngleTo180_double(Math.toDegrees(referenceAngle(now, fromBody, toBody) - Math.atan2(vy, vx)));
		double elevation = Math.toDegrees(Math.atan2(-vz, Math.hypot(vx, vy)));

		return skyVector(roll, elevation);
	}

	/**
	 * What the orbit sky does to a body at the given in-plane roll and elevation (RenderOrbitSky.renderOrbitBodies and
	 * RenderCelestialSky.renderCelestials): the tilt about X, a quarter turn about Y, the roll about X, then the
	 * body's own rotations lift it out of the plane. Applied to (0, 1, 0) in that order from the inside.
	 */
	private static double[] skyVector(double rollDegrees, double elevationDegrees) {
		double roll = Math.toRadians(rollDegrees);
		double elevation = Math.toRadians(elevationDegrees);
		double tilt = Math.toRadians(OrbitalMechanics.ORBITAL_TILT);

		double x = -Math.cos(elevation) * Math.sin(roll);
		double y = Math.cos(elevation) * Math.cos(roll);
		double z = -Math.sin(elevation);

		return new double[] { x, y * Math.cos(tilt) - z * Math.sin(tilt), y * Math.sin(tilt) + z * Math.cos(tilt) };
	}

	/** Turns a vector of the upright stack by the shortest rotation that takes +Y onto the nose. */
	public static double[] turnFromUp(double[] vector, double[] nose) {
		double axisX = nose[2];
		double axisZ = -nose[0];
		double sin = Math.sqrt(axisX * axisX + axisZ * axisZ);

		if(sin < 1.0E-9D) return new double[] { vector[0], vector[1], vector[2] };

		axisX /= sin;
		axisZ /= sin;
		double cos = nose[1];

		// Rodrigues' rotation formula about the unit axis (axisX, 0, axisZ)
		double dot = axisX * vector[0] + axisZ * vector[2];
		double crossX = -axisZ * vector[1];
		double crossY = axisZ * vector[0] - axisX * vector[2];
		double crossZ = axisX * vector[1];

		return new double[] {
			vector[0] * cos + crossX * sin + axisX * dot * (1D - cos),
			vector[1] * cos + crossY * sin,
			vector[2] * cos + crossZ * sin + axisZ * dot * (1D - cos)
		};
	}
}
