package com.hbm.dim;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.lib.Library;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Per-frame memoised celestial sky data.
 *
 * <p>The sky renderer and the world provider both need the same orbital calculations several
 * times per frame. Everything is computed once for a given (world, total world time, partial
 * ticks) key and reused until that key changes. The metric list is kept allocated and refilled,
 * so steady-state rendering does not create per-body objects.</p>
 *
 * <p>Inside the orbit dimension ({@link WorldProviderOrbit}) the frame is filled from
 * {@link OrbitalStation#clientStation} instead of the dimension's body. This class is the single
 * source of truth for that: it never calls {@code world.getCelestialAngle}, and the orbit
 * provider only mirrors {@link #getSolarAngle()} / {@link #getEclipseAmount()} into its own memo
 * (see {@code WorldProviderOrbit#updateSky}), so there is no recursion.</p>
 */
@SideOnly(Side.CLIENT)
public final class SkyFrameState {

	private static final SkyFrameState INSTANCE = new SkyFrameState();

	private final List<OrbitalMechanics.AstroMetric> metrics = new ArrayList<OrbitalMechanics.AstroMetric>();

	private World world;
	private long worldTime;
	private float partialTicks;
	private boolean valid;

	private CelestialBody body;
	private float solarAngle;
	private float travelSolarAngle;
	private CelestialBody lastBody; // orbit only: the body a station left, remembered through ARRIVING
	private double sunInclination;
	private double arrivalHoldRoll; // orbit only: whole-sky roll holding the arrival sun on the tunnel axis
	private double starAzimuth;
	private double sunSize;
	private double starDistanceKm;
	private double eclipseAmount;
	private CBT_Atmosphere atmosphere;

	private SkyFrameState() { }

	/** Returns the cached state, recomputing it only when the frame key changed. */
	public static SkyFrameState get(World world, float partialTicks) {
		if(world == null) throw new IllegalArgumentException("Sky frame state needs a world");

		if(!INSTANCE.valid || INSTANCE.world != world || INSTANCE.worldTime != world.getTotalWorldTime()
			|| Float.compare(INSTANCE.partialTicks, partialTicks) != 0) {
			INSTANCE.update(world, partialTicks);
		}

		return INSTANCE;
	}

	private void update(World world, float partialTicks) {
		this.world = world;
		this.worldTime = world.getTotalWorldTime();
		this.partialTicks = partialTicks;
		this.valid = true;
		this.sunInclination = 0;
		this.starAzimuth = 0;
		this.arrivalHoldRoll = 0;

		if(world.provider instanceof WorldProviderOrbit) {
			updateOrbit(world, partialTicks);
			return;
		}

		this.body = CelestialRegistry.getBody(world);
		this.solarAngle = world.getCelestialAngle(partialTicks);
		this.travelSolarAngle = this.solarAngle;

		if(this.body == null) {
			metrics.clear();
			sunSize = 0;
			starDistanceKm = 0;
			eclipseAmount = 0;
			atmosphere = null;
			return;
		}

		OrbitalMechanics.calculateMetricsFromBody(world, partialTicks, body, solarAngle, metrics);
		starDistanceKm = OrbitalMechanics.calculateDistanceFromStar(world, body);
		sunSize = OrbitalMechanics.calculateSunSize(body, starDistanceKm);
		eclipseAmount = OrbitalMechanics.getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_SURFACE);

		atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
	}

	/** Fills the frame for the orbit dimension from the client's current station. */
	private void updateOrbit(World world, float partialTicks) {
		OrbitalStation station = OrbitalStation.clientStation;
		atmosphere = null; // there is no atmosphere in orbit

		if(station == null || station.orbiting == null || station.target == null) {
			body = null;
			solarAngle = 0;
			travelSolarAngle = 0;
			sunInclination = 0;
			starAzimuth = 0;
			metrics.clear();
			sunSize = 0;
			starDistanceKm = 0;
			eclipseAmount = 0;
			return;
		}

		CelestialBody orbiting = station.orbiting;
		double progress = station.getTransferProgress(partialTicks);
		double fromAltitude = OrbitalMechanics.getOrbitalAltitude(orbiting);

		OrbitalMechanics.AstroPosition observer = new OrbitalMechanics.AstroPosition();

		if(station.state == StationState.ORBIT) {
			OrbitalMechanics.calculateMetricsFromSatellite(world, partialTicks, orbiting, fromAltitude, metrics, observer);
		} else {
			double toAltitude = OrbitalMechanics.getOrbitalAltitude(station.target);
			OrbitalMechanics.calculateMetricsBetweenSatelliteOrbits(world, partialTicks, orbiting, station.target, fromAltitude, toAltitude, progress, metrics, observer);
		}

		starDistanceKm = observer.length();
		sunSize = OrbitalMechanics.calculateSunSize(orbiting, starDistanceKm);

		OrbitalMechanics.AstroPosition origin = new OrbitalMechanics.AstroPosition();
		sunInclination = OrbitalMechanics.getApparentInclinationDegrees(observer, origin);
		starAzimuth = Math.toDegrees(Math.atan2(-observer.y, -observer.x));

		// The sun angle as seen from the station, blended between both orbits while in transfer
		float angle = (float)OrbitalMechanics.calculateSingleAngle(world, partialTicks, metrics, orbiting, fromAltitude);
		if(progress > 0) {
			double toAngle = OrbitalMechanics.calculateSingleAngle(world, partialTicks, metrics, station.target, OrbitalMechanics.getOrbitalAltitude(station.target));
			angle = (float)clerp(progress, angle, toAngle);
		}

		solarAngle = 0.5F - (angle / 360.0F);
		eclipseAmount = station.state == StationState.FTL
			? 1
			: station.getWarpEclipseAmount(OrbitalMechanics.getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_ORBIT), partialTicks);

		body = station.state != StationState.ORBIT && progress > 0.5 ? station.target : orbiting;
		travelSolarAngle = calculateTravelAngle(station, partialTicks);
	}

	// All angles within are normalized to -180/180. While leaving or arriving the sun swings between
	// its orbital position and the direction of travel, during the transfer it points along the route.
	private float calculateTravelAngle(OrbitalStation station, float partialTicks) {
		if(station.state != StationState.ARRIVING) lastBody = station.orbiting;

		if(station.state == StationState.ORBIT) return solarAngle;

		// A jump between star systems never swings the sun towards the route, there is no shared orbiter to draw it from
		CelestialBody from = station.state == StationState.ARRIVING ? lastBody : station.orbiting;
		if(from == null) {
			return solarAngle;
		}

		float orbitAngle = solarAngle * 360.0F - 180.0F;

		if(from.getStar() != station.target.getStar()) {
			// Leaving a system keeps the plain view; only an arrival swings away from the tunnel axis
			if(station.state != StationState.ARRIVING) return solarAngle;

			// Hold on the tunnel axis while the tear closes, then smoothstep to the normal orbit view
			double progress = station.getUnscaledProgress(partialTicks);
			double swing = Library.smoothstep(progress, 0.3D, 1.0D);

			// +X on the tunnel axis is 90 degrees in this function's -180..180 space
			arrivalHoldRoll = -sunInclination * (1.0D - swing);
			return ((float)clerp(swing, 90.0D, orbitAngle) + 180.0F) / 360.0F;
		}

		double progress = station.getUnscaledProgress(partialTicks);
		float travelAngle = -(float)OrbitalMechanics.calculateSingleAngle(metrics, lastBody, station.target);
		travelAngle = MathHelper.wrapAngleTo180_float(travelAngle + 90.0F);

		if(station.state == StationState.TRANSFER) {
			return (travelAngle + 180.0F) / 360.0F;
		} else if(station.state == StationState.LEAVING) {
			return ((float)clerp(progress, orbitAngle, travelAngle) + 180.0F) / 360.0F;
		} else {
			return ((float)clerp(progress, travelAngle, orbitAngle) + 180.0F) / 360.0F;
		}
	}

	/** Interpolates two angles in degrees along the shortest way round. */
	private static double clerp(double t, double from, double to) {
		double delta = ((to - from + 180.0D) % 360.0D + 360.0D) % 360.0D - 180.0D;
		return from + delta * t;
	}

	public CelestialBody getBody() {
		return body;
	}

	/**
	 * Orbit only: the current or last orbited body, refreshed every frame except during ARRIVING,
	 * where it holds the body the jump left; null if joined mid-arrival.
	 */
	public CelestialBody getLastBody() {
		return lastBody;
	}

	/** Read-only, far-to-near metrics for the current observer body. */
	public List<OrbitalMechanics.AstroMetric> getMetrics() {
		return metrics;
	}

	public float getSolarAngle() {
		return solarAngle;
	}

	/**
	 * Orbit only: the sun angle the sky is drawn with, which differs from {@link #getSolarAngle()}
	 * while the station is leaving, travelling or arriving. Equals the solar angle elsewhere.
	 */
	public float getTravelSolarAngle() {
		return travelSolarAngle;
	}

	/** Orbit only: apparent inclination of the star (at the origin) as seen from the station. */
	public double getSunInclination() {
		return sunInclination;
	}

	/**
	 * Orbit only: whole-sky Z roll that keeps the arrival sun on the tunnel axis without moving it
	 * relative to the planets. Zero outside a cross-system arrival.
	 */
	public double getArrivalHoldRoll() {
		return arrivalHoldRoll;
	}

	/** Orbit only: sky rotation of the star field, in turns, independent of the star's azimuth flip. */
	public float getStarFieldAngle() {
		return travelSolarAngle + (float) (starAzimuth / 360.0D);
	}

	/** Orbit only: in-plane azimuth of the star as seen from the station, in degrees. */
	public double getStarAzimuth() {
		return starAzimuth;
	}

	public double getSunSize() {
		return sunSize;
	}

	public double getStarDistanceKm() {
		return starDistanceKm;
	}

	public double getEclipseAmount() {
		return eclipseAmount;
	}

	/** Effective atmosphere of the current body, or {@code null} when it has none. */
	public CBT_Atmosphere getAtmosphere() {
		return atmosphere;
	}
}
