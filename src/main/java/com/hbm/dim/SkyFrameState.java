package com.hbm.dim;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.route.TransitFlight;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.entity.missile.EntityApolloModule;
import com.hbm.entity.missile.EntityCrewSeat;
import com.hbm.lib.Library;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Per-frame memoised celestial sky data.
 *
 * The sky renderer and the world provider both need the same orbital calculations several
 * times per frame. Everything is computed once for a given (world, total world time, partial
 * ticks) key and reused until that key changes. The metric list is kept allocated and refilled,
 * so steady-state rendering does not create per-body objects.
 *
 * Inside the orbit dimension ({@link WorldProviderOrbit}) the frame is filled from
 * {@link OrbitalStation#clientStation} instead of the dimension's body. This class is the single
 * source of truth for that: it never calls {@code world.getCelestialAngle}, and the orbit
 * provider only mirrors {@link #getSolarAngle()} / {@link #getEclipseAmount()} into its own memo
 * (see {@code WorldProviderOrbit#updateSky}), so there is no recursion.
 */
@SideOnly(Side.CLIENT)
public final class SkyFrameState {

	private static final SkyFrameState INSTANCE = new SkyFrameState();

	// Client-only override: while set, frames are filled as if a station orbited this body
	private static CelestialBody virtualOrbit;
	// While set, the virtual orbit is frozen at this sky time so a Hubble photo does not move
	private static FrozenTime virtualOrbitFrozenTime;

	private final List<OrbitalMechanics.AstroMetric> metrics = new ArrayList<OrbitalMechanics.AstroMetric>();
	private final TransitFlight.Point transitPoint = new TransitFlight.Point();

	private World world;
	private long worldTime;
	private float partialTicks;
	private boolean valid;

	private CelestialBody frameVirtualOrbit;
	private FrozenTime frameFrozenTime;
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
	private boolean transitOverride;

	private SkyFrameState() { }

	/** An immutable snapshot of the sky time a Hubble photo is taken at. */
	public static final class FrozenTime {

		private final double celestialTicks;
		private final double totalWorldTicks;
		private final double worldTicks;

		public FrozenTime(double celestialTicks, double totalWorldTicks, double worldTicks) {
			this.celestialTicks = celestialTicks;
			this.totalWorldTicks = totalWorldTicks;
			this.worldTicks = worldTicks;
		}

		public double getCelestialTicks() {
			return celestialTicks;
		}

		public double getTotalWorldTicks() {
			return totalWorldTicks;
		}

		public double getWorldTicks() {
			return worldTicks;
		}
	}

	/** Returns the cached state, recomputing it only when the frame key changed. */
	public static SkyFrameState get(World world, float partialTicks) {
		if(world == null) throw new IllegalArgumentException("Sky frame state needs a world");

		boolean frozen = virtualOrbitFrozenTime != null;

		if(!INSTANCE.valid || INSTANCE.world != world || INSTANCE.frameVirtualOrbit != virtualOrbit
			|| INSTANCE.frameFrozenTime != virtualOrbitFrozenTime
			|| (!frozen && (INSTANCE.worldTime != world.getTotalWorldTime()
				|| Float.compare(INSTANCE.partialTicks, partialTicks) != 0))) {
			INSTANCE.update(world, partialTicks);
		}

		return INSTANCE;
	}

	/**
	 * Draws this frame as if a station were orbiting the given body, frozen at the given sky time.
	 * The frozen time only applies while the virtual orbit is set and is cleared with it.
	 */
	public static void setVirtualOrbit(CelestialBody body, FrozenTime frozenTime) {
		virtualOrbit = body;
		virtualOrbitFrozenTime = frozenTime;
	}

	public static void clearVirtualOrbit() {
		setVirtualOrbit(null, null);
	}

	public static boolean isVirtualOrbit() {
		return virtualOrbit != null;
	}

	/** Captures the current sky time, to be replayed later through {@link #setVirtualOrbit(CelestialBody, FrozenTime)}. */
	public static FrozenTime captureFrozenTime(World world, float partialTicks) {
		return new FrozenTime(OrbitalMechanics.getCelestialTicks(world, partialTicks),
			world.getTotalWorldTime() + partialTicks, world.getWorldTime() + partialTicks);
	}

	/** The celestial clock a virtual-orbit photo is frozen at, or NaN while it is not frozen. */
	static double getFrozenCelestialTicks() {
		return virtualOrbitFrozenTime != null ? virtualOrbitFrozenTime.celestialTicks : Double.NaN;
	}

	/** Total world time plus partial ticks, frozen while a virtual-orbit photo is active. */
	public static double getTotalWorldTicks(World world, float partialTicks) {
		if(virtualOrbitFrozenTime != null) return virtualOrbitFrozenTime.totalWorldTicks;

		return world.getTotalWorldTime() + partialTicks;
	}

	/** Day world time plus partial ticks, frozen while a virtual-orbit photo is active. */
	public static double getWorldTicks(World world, float partialTicks) {
		if(virtualOrbitFrozenTime != null) return virtualOrbitFrozenTime.worldTicks;

		return world.getWorldTime() + partialTicks;
	}

	private void update(World world, float partialTicks) {
		this.world = world;
		this.worldTime = world.getTotalWorldTime();
		this.partialTicks = partialTicks;
		this.valid = true;
		this.sunInclination = 0;
		this.starAzimuth = 0;
		this.arrivalHoldRoll = 0;
		this.transitOverride = false;
		this.frameVirtualOrbit = virtualOrbit;
		this.frameFrozenTime = virtualOrbitFrozenTime;

		if(this.frameVirtualOrbit != null) {
			updateVirtualOrbit(world, partialTicks, this.frameVirtualOrbit);
			return;
		}

		if(world.provider instanceof WorldProviderOrbit) {
			EntityApolloModule transit = getTransitModule();
			if(transit != null) {
				updateTransit(world, partialTicks, transit);
				return;
			}

			updateOrbit(world, partialTicks);
			return;
		}

		this.body = CelestialRegistry.getBody(world);
		this.solarAngle = world.getCelestialAngle(partialTicks);
		this.travelSolarAngle = this.solarAngle;

		if(this.body == null || this.body.isStandalone()) {
			metrics.clear();
			sunSize = 0;
			starDistanceKm = 0;
			eclipseAmount = 0;
			atmosphere = this.body == null ? null : CelestialState.getTrait(world, body, CBT_Atmosphere.class);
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
			clearFrame();
			return;
		}

		CelestialBody orbiting = station.orbiting;
		double altitude = OrbitalMechanics.getOrbitalAltitude(orbiting);

		OrbitalMechanics.AstroPosition observer = new OrbitalMechanics.AstroPosition();

		OrbitalMechanics.calculateMetricsFromSatellite(world, partialTicks, orbiting, altitude, metrics, observer);

		starDistanceKm = observer.length();
		sunSize = OrbitalMechanics.calculateSunSize(orbiting, starDistanceKm);

		OrbitalMechanics.AstroPosition origin = new OrbitalMechanics.AstroPosition();
		sunInclination = OrbitalMechanics.getApparentInclinationDegrees(observer, origin);
		starAzimuth = Math.toDegrees(Math.atan2(-observer.y, -observer.x));

		// The sun angle as seen from the station
		float angle = (float)OrbitalMechanics.calculateSingleAngle(world, partialTicks, metrics, orbiting, altitude);

		solarAngle = 0.5F - (angle / 360.0F);
		eclipseAmount = station.state == StationState.FTL
			? 1
			: station.getWarpEclipseAmount(OrbitalMechanics.getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_ORBIT, orbiting, sunInclination, getWorldTicks(world, partialTicks)), partialTicks);

		body = orbiting;
		travelSolarAngle = calculateTravelAngle(station, partialTicks);
	}

	/** The Apollo module the client player is riding in TRANSIT, or null when not on a crew flight. */
	private static EntityApolloModule getTransitModule() {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.thePlayer == null) return null;

		Entity riding = mc.thePlayer.ridingEntity;
		if(!(riding instanceof EntityCrewSeat)) return null;

		Entity owner = ((EntityCrewSeat) riding).getOwner();
		if(!(owner instanceof EntityApolloModule)) return null;

		return (EntityApolloModule) owner;
	}

	/**
	 * Fills the frame from the module's current point on its route: legs between the route bodies
	 * split evenly over the flight time, with the observer eased between each leg's two satellite
	 * orbits. The camera body is whichever end of the current leg is nearer; the sky's roll is held on a reference
	 * that turns from one end to the other over a window around the middle of the leg.
	 */
	private void updateTransit(World world, float partialTicks, EntityApolloModule module) {
		this.transitOverride = true;
		this.atmosphere = null;

		TransitFlight flight = module.getFlight();
		if(!flight.isValid()) {
			clearFrame();
			return;
		}

		flight.pointAt(OrbitalMechanics.getCelestialTicks(world, partialTicks), transitPoint);

		CelestialBody from = transitPoint.from;
		CelestialBody to = transitPoint.to;
		OrbitalMechanics.AstroPosition observer = transitPoint.observer;

		OrbitalMechanics.calculateMetricsFromObserver(world, partialTicks, from.getStar(), observer, metrics);

		OrbitalMechanics.AstroMetric fromMetric = findMetric(metrics, from);
		OrbitalMechanics.AstroMetric toMetric = findMetric(metrics, to);
		if(fromMetric == null || toMetric == null) {
			clearFrame();
			return;
		}

		boolean fromNearer = observer.distanceTo(fromMetric.position) <= observer.distanceTo(toMetric.position);
		CelestialBody orbiting = fromNearer ? from : to;

		starDistanceKm = observer.length();
		sunSize = OrbitalMechanics.calculateSunSize(orbiting, starDistanceKm);

		OrbitalMechanics.AstroPosition origin = new OrbitalMechanics.AstroPosition();
		sunInclination = OrbitalMechanics.getApparentInclinationDegrees(observer, origin);
		starAzimuth = Math.toDegrees(Math.atan2(-observer.y, -observer.x));

		// the sky is held on a reference that swings from the leg's start body to its end body around the middle of the leg
		double reference = TransitFlight.referenceAngle(transitPoint, fromMetric.position, toMetric.position);
		float angle = (float) MathHelper.wrapAngleTo180_double(Math.toDegrees(Math.atan2(-observer.y, -observer.x) - reference));
		solarAngle = 0.5F - (angle / 360.0F);
		travelSolarAngle = solarAngle;
		eclipseAmount = OrbitalMechanics.getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_ORBIT, orbiting, sunInclination, getWorldTicks(world, partialTicks));

		body = orbiting;
	}

	private static OrbitalMechanics.AstroMetric findMetric(List<OrbitalMechanics.AstroMetric> metrics, CelestialBody body) {
		for(int i = 0; i < metrics.size(); i++) {
			OrbitalMechanics.AstroMetric metric = metrics.get(i);
			if(metric.body == body) return metric;
		}

		return null;
	}

	private void clearFrame() {
		body = null;
		solarAngle = 0;
		travelSolarAngle = 0;
		sunInclination = 0;
		starAzimuth = 0;
		metrics.clear();
		sunSize = 0;
		starDistanceKm = 0;
		eclipseAmount = 0;
	}

	/** Fills the frame as a station in ORBIT around the body, used by the virtual orbit override. */
	private void updateVirtualOrbit(World world, float partialTicks, CelestialBody orbiting) {
		atmosphere = null;
		lastBody = orbiting;

		double altitude = OrbitalMechanics.getOrbitalAltitude(orbiting);
		OrbitalMechanics.AstroPosition observer = new OrbitalMechanics.AstroPosition();

		OrbitalMechanics.calculateMetricsFromSatellite(world, partialTicks, orbiting, altitude, metrics, observer);

		starDistanceKm = observer.length();
		sunSize = OrbitalMechanics.calculateSunSize(orbiting, starDistanceKm);

		OrbitalMechanics.AstroPosition origin = new OrbitalMechanics.AstroPosition();
		sunInclination = OrbitalMechanics.getApparentInclinationDegrees(observer, origin);
		starAzimuth = Math.toDegrees(Math.atan2(-observer.y, -observer.x));

		float angle = (float)OrbitalMechanics.calculateSingleAngle(world, partialTicks, metrics, orbiting, altitude);
		solarAngle = 0.5F - (angle / 360.0F);
		travelSolarAngle = solarAngle;
		eclipseAmount = OrbitalMechanics.getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_ORBIT, orbiting, sunInclination, getWorldTicks(world, partialTicks));
		body = orbiting;
	}

	// All angles within are normalized to -180/180. Only an arrival swings the sun, from the tunnel
	// axis onto its normal orbital position as the tear closes.
	private float calculateTravelAngle(OrbitalStation station, float partialTicks) {
		// Remember the body for the next frame unless an arrival is holding the one we left
		if(station.state != StationState.ARRIVING) {
			lastBody = station.orbiting;
			return solarAngle;
		}

		// Joining mid-arrival leaves no body to swing away from, so keep the plain view
		if(lastBody == null) return solarAngle;

		float orbitAngle = solarAngle * 360.0F - 180.0F;

		// Hold on the tunnel axis while the tear closes, then smoothstep to the normal orbit view
		double progress = station.getUnscaledProgress(partialTicks);
		double swing = Library.smoothstep(progress, 0.3D, 1.0D);

		// +X on the tunnel axis is 90 degrees in this function's -180..180 space
		arrivalHoldRoll = -sunInclination * (1.0D - swing);
		return ((float)clerp(swing, 90.0D, orbitAngle) + 180.0F) / 360.0F;
	}

	/** Interpolates two angles in degrees along the shortest way round. */
	private static double clerp(double t, double from, double to) {
		double delta = ((to - from + 180.0D) % 360.0D + 360.0D) % 360.0D - 180.0D;
		return from + delta * t;
	}

	public CelestialBody getBody() {
		return body;
	}

	/** The body this frame was filled for by the virtual orbit override, or null when it was not set. */
	public CelestialBody getVirtualOrbitBody() {
		return frameVirtualOrbit;
	}

	/** True while the frame follows an Apollo module in transit instead of the station. */
	public boolean isTransitOverride() {
		return transitOverride;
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
	 * while an arrival swings the sun off the tunnel axis. Equals the solar angle elsewhere.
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
	 * relative to the planets. Zero outside an arrival.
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
