package com.hbm.dim.route;

public class RouteResult {

	public static final String ERROR_FLYBYS = "route.error.flybys";
	public static final String ERROR_SYSTEM = "route.error.system";
	public static final String ERROR_BODY = "route.error.body";
	public static final String ERROR_ORBIT = "route.error.orbit";
	public static final String ERROR_NO_SOLUTION = "route.error.no_solution";

	public final double deltaV;
	public final long compressedFlightTicks;
	public final long[] encounterOffsets;
	public final boolean valid;
	public final String errorKey;

	private RouteResult(boolean valid, double deltaV, long compressedFlightTicks, long trueFlightTicks, long[] trueEncounters, String errorKey) {
		this.valid = valid;
		this.deltaV = deltaV;
		this.compressedFlightTicks = compressedFlightTicks;
		this.encounterOffsets = buildOffsets(trueEncounters, compressedFlightTicks, trueFlightTicks);
		this.errorKey = errorKey;
	}

	public static RouteResult invalid(String errorKey) {
		return new RouteResult(false, 0, 0, 0, null, errorKey);
	}

	public static RouteResult valid(double deltaV, long trueFlightTicks, long[] trueEncounters) {
		return new RouteResult(true, deltaV, compressedFlightTicks(trueFlightTicks), trueFlightTicks, trueEncounters, null);
	}

	/** A route with a fixed compressed flight time, no compression and no 600 tick floor. */
	public static RouteResult fixedFlight(double deltaV, long compressedFlightTicks) {
		return new RouteResult(true, deltaV, compressedFlightTicks, compressedFlightTicks,
			new long[] { 0L, compressedFlightTicks }, null);
	}

	private static long[] buildOffsets(long[] trueEncounters, long compressedFlightTicks, long trueFlightTicks) {
		if(trueEncounters == null) return null;

		long[] offsets = new long[trueEncounters.length];
		if(trueFlightTicks > 0) {
			for(int i = 0; i < trueEncounters.length; i++) {
				offsets[i] = Math.round((trueEncounters[i] - trueEncounters[0]) * (double)compressedFlightTicks / trueFlightTicks);
			}
		}
		if(offsets.length > 1) offsets[offsets.length - 1] = compressedFlightTicks;
		return offsets;
	}

	// at least 30 s, so even the short ascent to the start body's own orbit takes a moment
	private static long compressedFlightTicks(long trueFlightTicks) {
		return Math.max(600L, Math.round(0.75D * 1200.0D * Math.sqrt(trueFlightTicks / (double)RoutePlanner.TICKS_PER_REAL_HOUR)));
	}
}
