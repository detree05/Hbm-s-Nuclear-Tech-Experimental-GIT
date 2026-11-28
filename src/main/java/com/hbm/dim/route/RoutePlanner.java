package com.hbm.dim.route;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.OrbitalMechanics;

public final class RoutePlanner {

	private static final int LAMBERT_SAMPLES = 24;
	public static final int MAX_FLYBYS = 3;
	private static final int BEAM_WIDTH = 8;
	private static final double MIN_TOF_FACTOR = 0.3D;
	private static final double MAX_TOF_FACTOR = 2.0D;

	private static final double FLYBY_PERIAPSIS_FACTOR = 1.1D;

	public static final long TICKS_PER_REAL_HOUR = 72_000L;
	private static final long MIN_HORIZON_TICKS = 24L * TICKS_PER_REAL_HOUR;
	private static final long MAX_HORIZON_TICKS = 300L * TICKS_PER_REAL_HOUR;

	private static final Comparator<Partial> PARTIAL_COMPARATOR = new Comparator<Partial>() {
		@Override
		public int compare(Partial a, Partial b) {
			return Double.compare(a.deltaV, b.deltaV);
		}
	};

	private RoutePlanner() { }

	public static RouteResult plan(CelestialBody from, CelestialBody target, List<CelestialBody> flybys, long departTick) {
		String error = validateRoute(from, target, flybys);
		if(error != null) return RouteResult.invalid(error);

		return planValidated(from, target, flybys, departTick);
	}

	private static RouteResult planValidated(CelestialBody from, CelestialBody target, List<CelestialBody> flybys, long departTick) {
		if(from == target) {
			return RouteResult.valid(ascentBurn(from), ascentTicks(from), new long[] { departTick });
		}
		if(isLocal(from, target)) return planLocal(from, target, departTick);

		return planHeliocentric(from, target, flybys, departTick);
	}

	private static double ascentBurn(CelestialBody body) {
		return RouteMath.ascentBurn(RouteMath.getMu(body), body.radiusKm * 1000.0D, OrbitalMechanics.getOrbitalAltitude(body));
	}

	private static long ascentTicks(CelestialBody body) {
		return Math.round(RouteMath.ascentTime(RouteMath.getMu(body), body.radiusKm * 1000.0D, OrbitalMechanics.getOrbitalAltitude(body)));
	}

	public static ScanResult scan(CelestialBody from, CelestialBody target, List<CelestialBody> flybys, long nowTick, int samples) {
		if(samples < 0) samples = 0;

		String error = validateRoute(from, target, flybys);
		boolean flat = error == null && isLocal(from, target);

		long horizonTicks = MIN_HORIZON_TICKS;
		if(error == null && !flat) {
			CelestialBody startPlanet = from.getPlanet();
			CelestialBody targetPlanet = target.getPlanet();
			horizonTicks = clampHorizon(synodicPeriodTicks(startPlanet, targetPlanet));
		}

		long[] departures = new long[samples];
		RouteResult[] routes = new RouteResult[samples];

		for(int i = 0; i < samples; i++) {
			long departure = departureFor(nowTick, horizonTicks, i, samples);
			departures[i] = departure;

			if(error != null) {
				routes[i] = RouteResult.invalid(error);
			} else {
				routes[i] = planValidated(from, target, flybys, departure);
			}
		}

		return new ScanResult(departures, routes, flat);
	}

	private static long departureFor(long nowTick, long horizonTicks, int index, int samples) {
		if(samples <= 1) return nowTick;
		double fraction = index / (double)(samples - 1);
		return nowTick + Math.round(horizonTicks * fraction);
	}

	private static long clampHorizon(double ticks) {
		if(!Double.isFinite(ticks) || ticks < MIN_HORIZON_TICKS) return MIN_HORIZON_TICKS;
		if(ticks > MAX_HORIZON_TICKS) return MAX_HORIZON_TICKS;
		return Math.round(ticks);
	}

	private static double synodicPeriodTicks(CelestialBody a, CelestialBody b) {
		double periodA = RouteMath.getOrbitalPeriodTicks(a);
		double periodB = RouteMath.getOrbitalPeriodTicks(b);
		if(periodA <= 0 || periodB <= 0) return MIN_HORIZON_TICKS;

		double difference = Math.abs(1.0D / periodA - 1.0D / periodB);
		if(difference <= 0) return MIN_HORIZON_TICKS;

		return 1.0D / difference;
	}

	private static String validateRoute(CelestialBody from, CelestialBody target, List<CelestialBody> flybys) {
		if(from == null || target == null) return RouteResult.ERROR_BODY;

		boolean hasFlybys = flybys != null && !flybys.isEmpty();

		if(from == target) return hasFlybys ? RouteResult.ERROR_FLYBYS : null;

		if(from.isStandalone() || target.isStandalone() || from.parent == null || target.parent == null) {
			return RouteResult.ERROR_BODY;
		}
		if(from.getStar() != target.getStar()) return RouteResult.ERROR_SYSTEM;

		if(hasFlybys) {
			if(flybys.size() > MAX_FLYBYS) return RouteResult.ERROR_FLYBYS;

			for(int i = 0; i < flybys.size(); i++) {
				CelestialBody flyby = flybys.get(i);
				if(flyby == null || flyby.isStandalone() || flyby.parent == null) return RouteResult.ERROR_FLYBYS;
				if(flyby.getPlanet() != flyby) return RouteResult.ERROR_FLYBYS;
				if(flyby.getStar() != from.getStar()) return RouteResult.ERROR_FLYBYS;
				if(i > 0 && flybys.get(i - 1) == flyby) return RouteResult.ERROR_FLYBYS;
			}

			if(isLocal(from, target)) return RouteResult.ERROR_FLYBYS;
		}

		return null;
	}

	private static boolean isLocal(CelestialBody from, CelestialBody target) {
		if(from == target) return true;
		if(from.parent == target) return true;
		if(target.parent == from) return true;
		return from.parent != null && from.parent == target.parent && from.parent.parent != null;
	}

	private static RouteResult planLocal(CelestialBody from, CelestialBody target, long departTick) {
		CelestialBody central;
		double r1;
		double r2;
		double departure;
		double capture;

		if(from.parent == target) {
			central = target;
			r1 = from.semiMajorAxisKm * 1000.0D;
			r2 = OrbitalMechanics.getOrbitalAltitude(target);

			double mu = RouteMath.getMu(central);
			departure = RouteMath.hyperbolicBurn(RouteMath.hohmannBurn1(r1, r2, mu), RouteMath.getMu(from), OrbitalMechanics.getOrbitalAltitude(from));
			capture = RouteMath.hohmannBurn2(r1, r2, mu);
		} else if(target.parent == from) {
			central = from;
			r1 = OrbitalMechanics.getOrbitalAltitude(from);
			r2 = target.semiMajorAxisKm * 1000.0D;

			double mu = RouteMath.getMu(central);
			departure = RouteMath.hohmannBurn1(r1, r2, mu);
			capture = RouteMath.hyperbolicBurn(RouteMath.hohmannBurn2(r1, r2, mu), RouteMath.getMu(target), OrbitalMechanics.getOrbitalAltitude(target));
		} else {
			central = from.parent;
			r1 = from.semiMajorAxisKm * 1000.0D;
			r2 = target.semiMajorAxisKm * 1000.0D;

			double mu = RouteMath.getMu(central);
			departure = RouteMath.hyperbolicBurn(RouteMath.hohmannBurn1(r1, r2, mu), RouteMath.getMu(from), OrbitalMechanics.getOrbitalAltitude(from));
			capture = RouteMath.hyperbolicBurn(RouteMath.hohmannBurn2(r1, r2, mu), RouteMath.getMu(target), OrbitalMechanics.getOrbitalAltitude(target));
		}

		if(r1 <= 0 || r2 <= 0) return RouteResult.invalid(RouteResult.ERROR_ORBIT);

		double flightSeconds = RouteMath.hohmannTransferTime(r1, r2, RouteMath.getMu(central));
		long ascentFlightTicks = ascentTicks(from);
		long trueFlightTicks = ascentFlightTicks + Math.round(flightSeconds / RouteMath.SECONDS_PER_TICK);

		return RouteResult.valid(departure + capture + ascentBurn(from), trueFlightTicks,
			new long[] { departTick, departTick + trueFlightTicks });
	}

	private static RouteResult planHeliocentric(CelestialBody from, CelestialBody target, List<CelestialBody> flybys, long departTick) {
		CelestialBody startPlanet = from.getPlanet();
		CelestialBody targetPlanet = target.getPlanet();

		CelestialBody star = startPlanet.getStar();
		double muStar = RouteMath.getMu(star);
		if(muStar <= 0) return RouteResult.invalid(RouteResult.ERROR_ORBIT);

		double ascentDeltaV = ascentBurn(from);
		long ascentFlightTicks = ascentTicks(from);

		int flybyCount = flybys != null ? flybys.size() : 0;
		CelestialBody[] nodes = new CelestialBody[flybyCount + 1];
		for(int i = 0; i < flybyCount; i++) {
			nodes[i] = flybys.get(i);
		}
		nodes[flybyCount] = targetPlanet;

		double[] r1 = new double[3];
		double[] r2 = new double[3];
		double[] vPlanetStart = new double[3];
		double[] vPlanetTarget = new double[3];
		double[] v1 = new double[3];
		double[] v2 = new double[3];
		double[] vInfOut = new double[3];
		double[] vInfIn = new double[3];

		List<Partial> beam = new ArrayList<Partial>();
		beam.add(new Partial(startPlanet, departTick, null, 0, null));

		double bestDeltaV = Double.MAX_VALUE;
		long bestTrueTicks = 0;
		Partial bestPrefix = null;
		double bestArrivalTime = 0D;

		for(int leg = 0; leg < nodes.length; leg++) {
			CelestialBody nextPlanet = nodes[leg];
			boolean finalLeg = leg == nodes.length - 1;
			List<Partial> candidates = finalLeg ? null : new ArrayList<Partial>();

			for(int b = 0; b < beam.size(); b++) {
				Partial partial = beam.get(b);
				CelestialBody currentPlanet = partial.planet;

				if(currentPlanet == nextPlanet) continue;

				double hohmannSeconds = RouteMath.hohmannTransferTime(
					currentPlanet.semiMajorAxisKm * 1000.0D,
					nextPlanet.semiMajorAxisKm * 1000.0D, muStar);
				if(hohmannSeconds <= 0 || !Double.isFinite(hohmannSeconds)) continue;

				RouteMath.getBodyState(currentPlanet, partial.time, r1, vPlanetStart);

				for(int s = 0; s < LAMBERT_SAMPLES; s++) {
					double factor = MIN_TOF_FACTOR + (MAX_TOF_FACTOR - MIN_TOF_FACTOR) * (s / (double)(LAMBERT_SAMPLES - 1));
					double tofSeconds = hohmannSeconds * factor;

					double arrivalTime = partial.time + tofSeconds / RouteMath.SECONDS_PER_TICK;
					RouteMath.getBodyState(nextPlanet, arrivalTime, r2, vPlanetTarget);

					if(!RouteMath.lambert(r1, r2, muStar, tofSeconds, v1, v2)) continue;

					RouteMath.sub(v1, vPlanetStart, vInfOut);
					RouteMath.sub(v2, vPlanetTarget, vInfIn);

					double legCost;
					if(partial.incoming == null) {
						legCost = departureBurn(from, RouteMath.length(vInfOut));
					} else {
						legCost = flybyCost(currentPlanet, partial.incoming, vInfOut);
					}

					double total = partial.deltaV + legCost;

					if(finalLeg) {
						double capture = captureBurn(target, RouteMath.length(vInfIn));
						if(!Double.isFinite(capture)) continue;

						double finalDeltaV = total + capture;
						if(finalDeltaV < bestDeltaV) {
							bestDeltaV = finalDeltaV;
							bestTrueTicks = Math.round(arrivalTime - departTick) + ascentFlightTicks;
							bestPrefix = partial;
							bestArrivalTime = arrivalTime;
						}
					} else {
						candidates.add(new Partial(nextPlanet, arrivalTime, vInfIn.clone(), total, partial));
					}
				}
			}

			if(finalLeg) break;
			if(candidates.isEmpty()) return RouteResult.invalid(RouteResult.ERROR_NO_SOLUTION);

			Collections.sort(candidates, PARTIAL_COMPARATOR);
			if(candidates.size() > BEAM_WIDTH) {
				candidates = new ArrayList<Partial>(candidates.subList(0, BEAM_WIDTH));
			}
			beam = candidates;
		}

		if(bestDeltaV == Double.MAX_VALUE) return RouteResult.invalid(RouteResult.ERROR_NO_SOLUTION);

		return RouteResult.valid(bestDeltaV + ascentDeltaV, bestTrueTicks, buildEncounters(bestPrefix, bestArrivalTime, ascentFlightTicks));
	}

	private static long[] buildEncounters(Partial prefix, double arrivalTime, long ascentFlightTicks) {
		int depth = 0;
		for(Partial partial = prefix; partial != null; partial = partial.previous) depth++;

		double[] times = new double[depth + 1];
		int index = depth - 1;
		for(Partial partial = prefix; partial != null; partial = partial.previous) {
			times[index--] = partial.time;
		}
		times[depth] = arrivalTime;

		long[] encounters = new long[times.length];
		for(int i = 0; i < times.length; i++) {
			long tick = Math.round(times[i]);
			if(i > 0) tick += ascentFlightTicks;
			encounters[i] = tick;
		}
		return encounters;
	}

	private static double flybyCost(CelestialBody body, double[] vInfIn, double[] vInfOut) {
		double vIn = RouteMath.length(vInfIn);
		double vOut = RouteMath.length(vInfOut);

		double cost = Math.abs(vOut - vIn);

		double vinf = 0.5D * (vIn + vOut);
		double mu = RouteMath.getMu(body);
		double rp = FLYBY_PERIAPSIS_FACTOR * body.radiusKm * 1000.0D;
		if(vIn <= 0 || vOut <= 0 || vinf <= 0 || mu <= 0 || rp <= 0) return cost;

		double cos = RouteMath.dot(vInfIn, vInfOut) / (vIn * vOut);
		if(cos > 1.0D) cos = 1.0D;
		if(cos < -1.0D) cos = -1.0D;
		double turn = Math.acos(cos);

		double periapsisArgument = 1.0D / (1.0D + rp * vinf * vinf / mu);
		if(periapsisArgument > 1.0D) periapsisArgument = 1.0D;
		if(periapsisArgument < 0.0D) periapsisArgument = 0.0D;
		double maxTurn = 2.0D * Math.asin(periapsisArgument);

		if(turn > maxTurn) {
			cost += 2.0D * vinf * Math.sin(0.5D * (turn - maxTurn));
		}

		return cost;
	}

	private static double departureBurn(CelestialBody from, double vinf) {
		CelestialBody planet = from.getPlanet();
		if(from == planet) {
			return RouteMath.hyperbolicBurn(vinf, RouteMath.getMu(from), OrbitalMechanics.getOrbitalAltitude(from));
		}

		double planetBurn = RouteMath.hyperbolicBurn(vinf, RouteMath.getMu(planet), from.semiMajorAxisKm * 1000.0D);
		double moonEscape = RouteMath.escapeBurn(RouteMath.getMu(from), OrbitalMechanics.getOrbitalAltitude(from));
		return planetBurn + moonEscape;
	}

	private static double captureBurn(CelestialBody target, double vinf) {
		CelestialBody planet = target.getPlanet();
		if(target == planet) {
			return RouteMath.hyperbolicBurn(vinf, RouteMath.getMu(target), OrbitalMechanics.getOrbitalAltitude(target));
		}

		double planetBurn = RouteMath.hyperbolicBurn(vinf, RouteMath.getMu(planet), target.semiMajorAxisKm * 1000.0D);
		double moonCapture = RouteMath.escapeBurn(RouteMath.getMu(target), OrbitalMechanics.getOrbitalAltitude(target));
		return planetBurn + moonCapture;
	}

	private static final class Partial {

		private final CelestialBody planet;
		private final double time;
		private final double[] incoming;
		private final double deltaV;
		private final Partial previous;

		private Partial(CelestialBody planet, double time, double[] incoming, double deltaV, Partial previous) {
			this.planet = planet;
			this.time = time;
			this.incoming = incoming;
			this.deltaV = deltaV;
			this.previous = previous;
		}
	}

	public static final class ScanResult {

		public final long[] departures;
		public final RouteResult[] routes;
		public final boolean flat;

		private ScanResult(long[] departures, RouteResult[] routes, boolean flat) {
			this.departures = departures;
			this.routes = routes;
			this.flat = flat;
		}

		public int size() {
			return departures.length;
		}

		public boolean isValid(int index) {
			return index >= 0 && index < routes.length && routes[index] != null && routes[index].valid;
		}

		public double getDeltaV(int index) {
			return isValid(index) ? routes[index].deltaV : Double.NaN;
		}

		public RouteResult getRoute(int index) {
			return index >= 0 && index < routes.length ? routes[index] : null;
		}

		public int cheapestIndex() {
			int best = -1;
			double bestDeltaV = Double.MAX_VALUE;

			for(int i = 0; i < routes.length; i++) {
				if(routes[i] == null || !routes[i].valid) continue;
				if(routes[i].deltaV < bestDeltaV) {
					bestDeltaV = routes[i].deltaV;
					best = i;
				}
			}

			return best;
		}
	}
}
