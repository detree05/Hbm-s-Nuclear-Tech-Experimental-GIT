package com.hbm.dim.route;

public class RouteResult {

	public static final String ERROR_FLYBYS = "route.error.flybys";
	public static final String ERROR_SYSTEM = "route.error.system";
	public static final String ERROR_BODY = "route.error.body";
	public static final String ERROR_ORBIT = "route.error.orbit";
	public static final String ERROR_NO_SOLUTION = "route.error.no_solution";

	public final double deltaV;
	public final long compressedFlightTicks;
	public final long[] encounterTicks;
	public final boolean valid;
	public final String errorKey;

	private RouteResult(boolean valid, double deltaV, long compressedFlightTicks, long[] encounterTicks, String errorKey) {
		this.valid = valid;
		this.deltaV = deltaV;
		this.compressedFlightTicks = compressedFlightTicks;
		this.encounterTicks = encounterTicks;
		this.errorKey = errorKey;
	}

	public static RouteResult invalid(String errorKey) {
		return new RouteResult(false, 0, 0, null, errorKey);
	}

	public static RouteResult valid(double deltaV, long trueFlightTicks, long[] encounterTicks) {
		return new RouteResult(true, deltaV, compressedFlightTicks(trueFlightTicks), encounterTicks, null);
	}

	// at least 30 s, so even the short ascent to the start body's own orbit takes a moment
	private static long compressedFlightTicks(long trueFlightTicks) {
		return Math.max(600L, Math.round(0.75D * 1200.0D * Math.sqrt(trueFlightTicks / (double)RoutePlanner.TICKS_PER_REAL_HOUR)));
	}
}
