package com.hbm.dim.route;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.util.AstronomyUtil;

/**
 * Shared orbital maths for rocket routes: body states, a universal-variable Lambert
 * solver and the Hohmann/hyperbolic helpers the planner builds on.
 *
 * <p>All vectors are plain {@code double[3]} in metres, velocities in m/s and times in
 * seconds unless a method says otherwise. Only celestial ticks are used as the clock.
 * The class is deliberately free of anything client side so it can run on either side.</p>
 */
public final class RouteMath {

	/** Physical seconds that pass for every celestial tick (21600 / 24000). */
	public static final double SECONDS_PER_TICK = (double)AstronomyUtil.SECONDS_IN_KSP_DAY / (double)AstronomyUtil.TICKS_IN_DAY;

	/** Drag factor of an open parachute in the descent model, per atm and (blocks/tick)^2. */
	private static final double CHUTE_DRAG = 0.65D;
	/** Drag factor of a capsule without a parachute. */
	private static final double BARE_DRAG = 0.02D;
	/** Atmosphere pressure (atm) from which a parachute alone brings a capsule down; thinner air needs a lander. */
	public static final double MIN_CHUTE_PRESSURE = 0.05D;
	/** Fastest a descending capsule can fall, in blocks/tick. */
	private static final double MAX_DESCENT_SPEED = 4.0D;
	/** Hardest a parachute brakes a capsule, in blocks/tick^2 (about 4 g); without it the opening would stop it dead. */
	private static final double MAX_DECELERATION = 0.1D;
	/** Deorbit burn that starts a descent from the parking orbit, in m/s. */
	private static final double DEORBIT_DELTA_V = 100.0D;

	private static final double LAMBERT_TOLERANCE = 1.0E-6D;
	private static final int LAMBERT_MAX_ITERATIONS = 256;
	private static final double LAMBERT_SINGULARITY = 1.0E-10D;

	private RouteMath() { }

	/* ------------------------------------------------------------------ */
	/* Vector helpers                                                      */
	/* ------------------------------------------------------------------ */

	public static double[] sub(double[] a, double[] b, double[] out) {
		out[0] = a[0] - b[0];
		out[1] = a[1] - b[1];
		out[2] = a[2] - b[2];
		return out;
	}

	public static double dot(double[] a, double[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	public static double length(double[] a) {
		return Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
	}

	/* ------------------------------------------------------------------ */
	/* Body state                                                          */
	/* ------------------------------------------------------------------ */

	/** Fills {@code posOut} (metres) and {@code velOut} (m/s) for the body relative to its parent. */
	public static void getBodyState(CelestialBody body, double ticks, double[] posOut, double[] velOut) {
		calculatePosition(body, ticks, posOut);
		calculateVelocity(body, ticks, velOut);
	}

	private static void calculatePosition(CelestialBody body, double ticks, double[] out) {
		if(body == null || body.parent == null) {
			out[0] = 0;
			out[1] = 0;
			out[2] = 0;
			return;
		}

		OrbitalMechanics.AstroPosition position = new OrbitalMechanics.AstroPosition();
		OrbitalMechanics.calculateOrbitPosition(body, OrbitalMechanics.getMeanAnomaly(body, ticks),
			body.semiMajorAxisKm, body.eccentricity, position);

		out[0] = position.x * 1000.0D;
		out[1] = position.y * 1000.0D;
		out[2] = position.z * 1000.0D;
	}

	private static void calculateVelocity(CelestialBody body, double ticks, double[] out) {
		if(body == null || body.parent == null) {
			out[0] = 0;
			out[1] = 0;
			out[2] = 0;
			return;
		}

		double periodTicks = getOrbitalPeriodTicks(body);
		double dtTicks = periodTicks > 0 ? periodTicks / 2000.0D : 1.0D;

		double[] before = new double[3];
		double[] after = new double[3];
		calculatePosition(body, ticks - dtTicks, before);
		calculatePosition(body, ticks + dtTicks, after);

		double dtSeconds = 2.0D * dtTicks * SECONDS_PER_TICK;
		out[0] = (after[0] - before[0]) / dtSeconds;
		out[1] = (after[1] - before[1]) / dtSeconds;
		out[2] = (after[2] - before[2]) / dtSeconds;
	}

	/** Orbital period of the body in celestial ticks, or 0 for a star. */
	public static double getOrbitalPeriodTicks(CelestialBody body) {
		if(body == null || body.parent == null) return 0;
		return body.getOrbitalPeriod() * (double)AstronomyUtil.TICKS_IN_DAY;
	}

	/** Standard gravitational parameter of the body in m^3/s^2. */
	public static double getMu(CelestialBody body) {
		if(body == null) return 0;
		return AstronomyUtil.GRAVITATIONAL_CONSTANT * body.massKg;
	}

	/* ------------------------------------------------------------------ */
	/* Lambert solver                                                      */
	/* ------------------------------------------------------------------ */

	/**
	 * Allocation free Lambert solver: writes the departure and arrival velocity into
	 * the given arrays and returns false on failure.
	 */
	public static boolean lambert(double[] r1v, double[] r2v, double mu, double tof, double[] v1Out, double[] v2Out) {
		if(mu <= 0 || tof <= 0) return false;

		double r1 = length(r1v);
		double r2 = length(r2v);
		if(r1 <= 0 || r2 <= 0) return false;

		double cosDnu = dot(r1v, r2v) / (r1 * r2);
		if(cosDnu > 1.0D) cosDnu = 1.0D;
		if(cosDnu < -1.0D) cosDnu = -1.0D;

		// 180 degree transfer: the transfer plane is undefined
		if(1.0D + cosDnu < LAMBERT_SINGULARITY) return false;
		// departure and arrival on the same radius: no meaningful plane
		if(1.0D - cosDnu < LAMBERT_SINGULARITY) return false;

		double sinDnu = Math.sqrt(1.0D - cosDnu * cosDnu);

		double hz = r1v[0] * r2v[1] - r1v[1] * r2v[0];
		// The short way is retrograde: travel the long way to stay prograde
		if(hz < 0) sinDnu = -sinDnu;

		double A = sinDnu * Math.sqrt(r1 * r2 / (1.0D - cosDnu));
		if(!Double.isFinite(A) || Math.abs(A) < LAMBERT_SINGULARITY) return false;

		double psiLow = -4.0D * Math.PI * Math.PI;
		double psiUp = 4.0D * Math.PI * Math.PI;
		double psi = 0.0D;
		double dt = 0.0D;
		double y = 0.0D;

		boolean converged = false;
		for(int i = 0; i < LAMBERT_MAX_ITERATIONS; i++) {
			double c = stumpffC(psi);
			double s = stumpffS(psi);
			if(c <= 0) {
				psiUp = psi;
				psi = 0.5D * (psiLow + psiUp);
				continue;
			}

			y = r1 + r2 + A * (psi * s - 1.0D) / Math.sqrt(c);

			if(A > 0 && y < 0) {
				// Push into the elliptic branch until y becomes valid
				psi += 0.1D;
				if(psi >= psiUp) return false;
				continue;
			}
			if(y < 0) return false;

			double chi = Math.sqrt(y / c);
			dt = (chi * chi * chi * s + A * Math.sqrt(y)) / Math.sqrt(mu);
			if(!Double.isFinite(dt)) return false;

			if(Math.abs(dt - tof) <= LAMBERT_TOLERANCE * Math.max(1.0D, tof)) {
				converged = true;
				break;
			}

			if(dt <= tof) {
				psiLow = psi;
			} else {
				psiUp = psi;
			}
			psi = 0.5D * (psiLow + psiUp);

			if(psiUp - psiLow <= 1.0E-14D) break;
		}

		if(!converged) return false;

		double f = 1.0D - y / r1;
		double g = A * Math.sqrt(y / mu);
		if(Math.abs(g) < LAMBERT_SINGULARITY) return false;
		double gdot = 1.0D - y / r2;

		v1Out[0] = (r2v[0] - f * r1v[0]) / g;
		v1Out[1] = (r2v[1] - f * r1v[1]) / g;
		v1Out[2] = (r2v[2] - f * r1v[2]) / g;

		v2Out[0] = (gdot * r2v[0] - r1v[0]) / g;
		v2Out[1] = (gdot * r2v[1] - r1v[1]) / g;
		v2Out[2] = (gdot * r2v[2] - r1v[2]) / g;

		return Double.isFinite(v1Out[0]) && Double.isFinite(v1Out[1]) && Double.isFinite(v1Out[2])
			&& Double.isFinite(v2Out[0]) && Double.isFinite(v2Out[1]) && Double.isFinite(v2Out[2]);
	}

	private static double stumpffC(double z) {
		if(z > 1.0E-8D) {
			double s = Math.sqrt(z);
			return (1.0D - Math.cos(s)) / z;
		}
		if(z < -1.0E-8D) {
			double s = Math.sqrt(-z);
			return (Math.cosh(s) - 1.0D) / -z;
		}
		return 0.5D - z / 24.0D + z * z / 720.0D;
	}

	private static double stumpffS(double z) {
		if(z > 1.0E-8D) {
			double s = Math.sqrt(z);
			return (s - Math.sin(s)) / (s * s * s);
		}
		if(z < -1.0E-8D) {
			double s = Math.sqrt(-z);
			return (Math.sinh(s) - s) / (s * s * s);
		}
		return 1.0D / 6.0D - z / 120.0D + z * z / 5040.0D;
	}

	/* ------------------------------------------------------------------ */
	/* Hohmann and hyperbolic helpers                                      */
	/* ------------------------------------------------------------------ */

	/** Time of flight of a Hohmann transfer between two circular radii, in seconds. */
	public static double hohmannTransferTime(double r1, double r2, double mu) {
		if(r1 <= 0 || r2 <= 0 || mu <= 0) return 0;
		double a = 0.5D * (r1 + r2);
		return Math.PI * Math.sqrt(a * a * a / mu);
	}

	/** Delta-v of the first Hohmann burn, from the circular orbit at r1, in m/s. */
	public static double hohmannBurn1(double r1, double r2, double mu) {
		if(r1 <= 0 || r2 <= 0 || mu <= 0) return 0;
		double a = 0.5D * (r1 + r2);
		return Math.abs(Math.sqrt(mu * (2.0D / r1 - 1.0D / a)) - Math.sqrt(mu / r1));
	}

	/** Delta-v of the second Hohmann burn, circularising at r2, in m/s. */
	public static double hohmannBurn2(double r1, double r2, double mu) {
		if(r1 <= 0 || r2 <= 0 || mu <= 0) return 0;
		double a = 0.5D * (r1 + r2);
		return Math.abs(Math.sqrt(mu / r2) - Math.sqrt(mu * (2.0D / r2 - 1.0D / a)));
	}

	/**
	 * Delta-v to launch from the surface (at rest) to the circular parking orbit r,
	 * as a Hohmann transfer with 10% gravity and drag losses, in m/s.
	 */
	public static double ascentBurn(double mu, double R, double r) {
		if(mu <= 0 || R <= 0 || r <= 0) return 0;
		r = clampedRadius(R, r);
		double vp = Math.sqrt(2.0D * mu * r / (R * (R + r)));
		double va = vp * R / r;
		return (vp + (Math.sqrt(mu / r) - va)) * 1.1D;
	}

	/** Time to climb from the surface to the circular parking orbit r, in celestial ticks. */
	public static double ascentTime(double mu, double R, double r) {
		if(mu <= 0 || R <= 0 || r <= 0) return 0;
		r = clampedRadius(R, r);
		double a = 0.5D * (R + r);
		return Math.PI * Math.sqrt(a * a * a / mu) / SECONDS_PER_TICK;
	}

	/** Downward acceleration at the body's surface, in blocks/tick^2. */
	public static double gravityPerTick(CelestialBody body) {
		return body.getSurfaceGravity() * AstronomyUtil.PLAYER_GRAVITY_MODIFIER * 0.05D;
	}

	/** Terminal speed of a capsule under an open parachute, in blocks/tick. Needs {@code pressureAtm >= MIN_CHUTE_PRESSURE}. */
	private static double chuteTerminalSpeed(CelestialBody body, double pressureAtm) {
		return Math.sqrt(gravityPerTick(body) / (CHUTE_DRAG * pressureAtm));
	}

	/** One tick of a falling capsule: gravity minus drag, in blocks/tick. */
	public static double descentSpeed(double speed, double gravity, double pressureAtm, boolean chute) {
		double drag = (chute ? CHUTE_DRAG : BARE_DRAG) * pressureAtm * speed * speed;
		double next = Math.max(speed + gravity - drag, speed - MAX_DECELERATION);
		return Math.max(0.0D, Math.min(MAX_DESCENT_SPEED, next));
	}

	/**
	 * Delta-v of a capsule descent from the target's parking orbit to the surface, in m/s. Where the air can
	 * carry a parachute it is a deorbit burn plus the chute terminal speed at 20 ticks per second, never more
	 * than the orbital speed; below {@link #MIN_CHUTE_PRESSURE} it is a powered descent at 1.1 times the
	 * circular orbital speed, the extra tenth for gravity losses.
	 */
	public static double landingDeltaV(CelestialBody target, double pressureAtm) {
		if(target == null) return 0;

		double mu = getMu(target);
		double r = OrbitalMechanics.getOrbitalAltitude(target);
		if(mu <= 0 || r <= 0) return 0;

		if(pressureAtm < MIN_CHUTE_PRESSURE) return 1.1D * Math.sqrt(mu / r);

		return Math.min(DEORBIT_DELTA_V + chuteTerminalSpeed(target, pressureAtm) * 20.0D, Math.sqrt(mu / r));
	}

	private static double clampedRadius(double R, double r) {
		return r <= R ? R * 1.05D : r;
	}

	/** Delta-v to escape a circular orbit of radius r into a hyperbolic excess vinf, in m/s. */
	public static double hyperbolicBurn(double vinf, double mu, double r) {
		if(mu <= 0 || r <= 0) return 0;
		return Math.sqrt(vinf * vinf + 2.0D * mu / r) - Math.sqrt(mu / r);
	}

	/** Delta-v from a circular orbit of radius r to escape velocity, in m/s. */
	public static double escapeBurn(double mu, double r) {
		return hyperbolicBurn(0, mu, r);
	}

}
