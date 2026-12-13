package com.hbm.render.world.sky;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.OrbitalMechanics.AstroMetric;
import com.hbm.dim.SkyFrameState;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteOrbit;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Lists the sky objects a telescope can aim at for the current client frame.
 *
 * The transform chains mirror the ones used by the celestial sky renderer, so a direction here
 * points exactly where the renderer draws the object. Only surface objects at or above the horizon
 * are returned; virtual orbit targets are not culled.
 */
@SideOnly(Side.CLIENT)
public final class SkyTargets {

	private static final float VISIBLE_THRESHOLD = 0.35F;

	private static final Map<String, Float> VISIBILITY = new HashMap<String, Float>();

	private SkyTargets() {
	}

	public static String starId(CelestialBody star) {
		return "star:" + star.getUnlocalizedName();
	}

	public static String bodyId(CelestialBody body) {
		return "body:" + body.getUnlocalizedName();
	}

	public static String satelliteId(int frequency) {
		return "sat:" + frequency;
	}

	public static String satelliteSlotId(int slot) {
		return "sat:slot:" + slot;
	}

	public static String stationId(long key) {
		return "station:" + key;
	}

	/** Clears the visibility reported by the sky renderers for the previous frame. */
	public static void beginFrame() {
		VISIBILITY.clear();
	}

	/** Records how clearly an object was drawn this frame, keeping the largest value per id. */
	public static void report(String id, float visibility) {
		if(id == null || !(visibility > 0F)) return;

		Float current = VISIBILITY.get(id);
		if(current == null || visibility > current.floatValue()) VISIBILITY.put(id, visibility);
	}

	private static float getVisibility(String id) {
		Float visibility = VISIBILITY.get(id);
		return visibility != null ? visibility.floatValue() : 0F;
	}

	/** Returns only the targets that the renderer drew clearly enough to aim at. */
	public static List<SkyTarget> filterVisible(List<SkyTarget> targets) {
		List<SkyTarget> visible = new ArrayList<SkyTarget>();

		for(SkyTarget target : targets) {
			if(target.visibility >= VISIBLE_THRESHOLD) visible.add(target);
		}

		return visible;
	}

	/** Returns every targetable sky object for the given client world and frame. */
	public static List<SkyTarget> get(World world, float partialTicks) {
		List<SkyTarget> targets = new ArrayList<SkyTarget>();

		if(world == null) return targets;

		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		if(body == null) return targets;

		if(frame.getVirtualOrbitBody() != null) {
			addVirtualTargets(targets, frame, body);
			return targets;
		}

		if(!(world.provider instanceof WorldProviderCelestial)) return targets;

		double solarDegrees = frame.getSolarAngle() * 360.0D;

		CelestialBody star = body.getStar();
		if(star != null) {
			double[] direction = { 0.0D, 1.0D, 0.0D };
			SolarSystem.rotateX(direction, solarDegrees);
			SolarSystem.rotateY(direction, -90.0D);
			SolarSystem.rotateX(direction, body.axialTilt);

			addTarget(targets, starId(star), direction);
		}

		double gain = SkyView.getMagnitudeGain();

		for(AstroMetric metric : frame.getMetrics()) {
			if(metric.distance == 0.0D || metric.body == null) continue;
			if(!Double.isFinite(metric.magnitude) || metric.magnitude - gain > 20.0D) continue;

			double[] direction = metricDirection(metric, solarDegrees, body);
			addTarget(targets, bodyId(metric.body), direction);
		}

		CBT_Atmosphere atmosphere = frame.getAtmosphere();
		float pressure = atmosphere != null ? (float) atmosphere.getPressure() : 0.0F;
		float visibility = atmosphere != null ? MathHelper.clamp_float(2.0F - pressure, 0.1F, 1.0F) : 1.0F;

		if(visibility > 0.2F) {
			double worldTicks = world.getTotalWorldTime() + partialTicks;

			for(Map.Entry<Integer, SatelliteOrbit> entry : SatelliteSavedData.clientOrbits.entrySet()) {
				SatelliteOrbit orbit = entry.getValue();
				if(orbit == null) continue;

				int frequency = entry.getKey();

				addTarget(targets, satelliteId(frequency), orbitDirection(orbit, worldTicks, frequency, body));
			}

			int[] slots = SatelliteSavedData.clientSlotTypes;
			for(int slot = 0; slot < slots.length; slot++) {
				if(slots[slot] == SatelliteSavedData.SLOT_EMPTY) continue;

				SatelliteOrbit orbit = SatelliteSavedData.createSlotOrbit(slot);

				addTarget(targets, satelliteSlotId(slot), orbitDirection(orbit, worldTicks, 0, body));
			}

			for(long key : OrbitalStationSavedData.clientStations) {
				addTarget(targets, stationId(key), orbitDirection(SatelliteOrbit.STATION_ORBIT, worldTicks, OrbitalStationSavedData.stationPhaseKey(key), body));
			}
		}

		return targets;
	}

	// A virtual orbit has no horizon: the orbited planet below is a valid target, so nothing is culled
	private static void addVirtualTargets(List<SkyTarget> targets, SkyFrameState frame, CelestialBody orbiting) {
		CelestialBody star = orbiting.getStar();

		if(star != null) {
			addVirtualTarget(targets, starId(star), orbitStarDirection(frame));
		}

		for(AstroMetric metric : frame.getMetrics()) {
			if(metric.body == null) continue;

			addVirtualTarget(targets, bodyId(metric.body), virtualMetricDirection(metric, frame, orbiting));
		}

		CelestialBody other = SolarSystem.getOtherStar(star);
		if(other != null) {
			addVirtualTarget(targets, starId(other), virtualDistantStarDirection(frame, star));
		}
	}

	private static void addVirtualTarget(List<SkyTarget> targets, String id, double[] direction) {
		if(direction == null) return;

		targets.add(new SkyTarget(id, direction[0], direction[1], direction[2], getVisibility(id)));
	}

	/** Sun direction of the orbit sky, matching RenderOrbitSky.renderOrbitBodies. */
	private static double[] orbitStarDirection(SkyFrameState frame) {
		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateZ(direction, frame.getSunInclination() + frame.getArrivalHoldRoll());
		SolarSystem.rotateX(direction, frame.getTravelSolarAngle() * 360.0D);
		SolarSystem.rotateY(direction, -90.0D);
		SolarSystem.rotateX(direction, OrbitalMechanics.ORBITAL_TILT);
		return direction;
	}

	private static double[] virtualMetricDirection(AstroMetric metric, SkyFrameState frame, CelestialBody orbiting) {
		double axialTilt = metric.body == orbiting ? 0.0D : metric.body.axialTilt;

		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateY(direction, axialTilt + 90.0D);
		SolarSystem.rotateZ(direction, metric.inclination);
		SolarSystem.rotateX(direction, metric.angle);
		SolarSystem.rotateX(direction, frame.getTravelSolarAngle() * 360.0D);
		SolarSystem.rotateY(direction, -90.0D);
		SolarSystem.rotateX(direction, OrbitalMechanics.ORBITAL_TILT);
		return direction;
	}

	private static double[] virtualDistantStarDirection(SkyFrameState frame, CelestialBody star) {
		return virtualDistantStarDirection(frame, SolarSystem.getDistantStar(star));
	}

	private static double[] virtualDistantStarDirection(SkyFrameState frame, SolarSystem.DistantStar distant) {
		if(distant == null) return null;

		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateZ(direction, distant.roll);
		SolarSystem.rotateX(direction, distant.pitch);
		SolarSystem.rotateX(direction, frame.getStarFieldAngle() * 360.0D);
		SolarSystem.rotateY(direction, -90.0D);
		SolarSystem.rotateX(direction, OrbitalMechanics.ORBITAL_TILT);
		return direction;
	}

	/** World-space unit direction of an artificial sun as the current sky draws it. */
	public static double[] getArtificialStarDirection(World world, float partialTicks, SolarSystem.DistantStar distant) {
		SkyFrameState frame = SkyFrameState.get(world, partialTicks);

		if(world.provider instanceof WorldProviderOrbit) {
			return virtualDistantStarDirection(frame, distant);
		}

		if(world.provider instanceof WorldProviderCelestial && frame.getBody() != null) {
			return SolarSystem.getDistantStarDirection(world, partialTicks, frame.getBody(), distant);
		}

		return null;
	}

	/**
	 * Returns the world-space unit direction of a celestial body, as seen from the given world, without any
	 * visibility or horizon filtering. Returns {@code null} when the body is unknown or not in the sky of that world.
	 */
	public static double[] getBodyDirection(World world, float partialTicks, String bodyId) {
		if(!(world.provider instanceof WorldProviderCelestial)) return null;

		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		if(body == null) return null;

		CelestialBody star = body.getStar();

		if(star != null && bodyId.equals(star.id)) {
			return surfaceStarDirection(frame, body);
		}

		CelestialBody other = SolarSystem.getOtherStar(star);
		if(other != null && bodyId.equals(other.id)) {
			return surfaceDistantStarDirection(world, partialTicks, body);
		}

		double solarDegrees = frame.getSolarAngle() * 360.0D;

		for(AstroMetric metric : frame.getMetrics()) {
			if(metric.distance == 0.0D || metric.body == null || !bodyId.equals(metric.body.id)) continue;

			return metricDirection(metric, solarDegrees, body);
		}

		return null;
	}

	/** World-space unit direction of a point fixed on the celestial sphere at the given inclination and angle. */
	public static double[] getSkyPointDirection(World world, float partialTicks, double inclination, double angle) {
		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateZ(direction, inclination);
		SolarSystem.rotateX(direction, angle);

		SkyFrameState frame = SkyFrameState.get(world, partialTicks);

		if(world.provider instanceof WorldProviderCelestial && frame.getBody() != null) {
			return skyRotation(direction, frame.getSolarAngle() * 360.0D, frame.getBody().axialTilt);
		}

		return skyRotation(direction, world.getCelestialAngle(partialTicks) * 360.0D, 0.0D);
	}

	/** World-space unit direction of the sun as the current sky draws it. */
	public static double[] getStarDirection(World world, float partialTicks) {
		SkyFrameState frame = SkyFrameState.get(world, partialTicks);

		if(world.provider instanceof WorldProviderOrbit) {
			return orbitStarDirection(frame);
		}

		if(world.provider instanceof WorldProviderCelestial && frame.getBody() != null) {
			return surfaceStarDirection(frame, frame.getBody());
		}

		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateX(direction, world.getCelestialAngle(partialTicks) * 360.0D);
		SolarSystem.rotateY(direction, -90.0D);
		return direction;
	}

	private static double[] surfaceStarDirection(SkyFrameState frame, CelestialBody body) {
		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateX(direction, frame.getSolarAngle() * 360.0D);
		SolarSystem.rotateY(direction, -90.0D);
		SolarSystem.rotateX(direction, body.axialTilt);
		return direction;
	}

	// Matches the star pass's transform chain in RenderCelestialSky, where the distant star is a point at +Y
	private static double[] surfaceDistantStarDirection(World world, float partialTicks, CelestialBody body) {
		SolarSystem.DistantStar distant = SolarSystem.getDistantStar(body.getStar());
		if(distant == null) return null;

		return SolarSystem.getDistantStarDirection(world, partialTicks, body, distant);
	}

	private static double[] metricDirection(AstroMetric metric, double solarDegrees, CelestialBody body) {
		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateZ(direction, metric.inclination);
		SolarSystem.rotateX(direction, metric.angle);
		return skyRotation(direction, solarDegrees, body.axialTilt);
	}

	// The sky-turning rotations shared by planets and points fixed on the celestial sphere
	private static double[] skyRotation(double[] direction, double solarDegrees, double axialTilt) {
		SolarSystem.rotateX(direction, solarDegrees);
		SolarSystem.rotateY(direction, -90.0D);
		SolarSystem.rotateX(direction, axialTilt);
		return direction;
	}

	private static double[] orbitDirection(SatelliteOrbit orbit, double worldTicks, int frequency, CelestialBody body) {
		double[] direction = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateX(direction, orbit.getAngle(worldTicks, frequency));
		SolarSystem.rotateZ(direction, orbit.inclination);
		SolarSystem.rotateY(direction, -90.0D);
		SolarSystem.rotateX(direction, body.axialTilt);
		return direction;
	}

	private static void addTarget(List<SkyTarget> targets, String id, double[] direction) {
		if(direction[1] < 0.0D) return;

		targets.add(new SkyTarget(id, direction[0], direction[1], direction[2], getVisibility(id)));
	}

	/** A targetable sky object with a stable id and a world-space direction. */
	public static final class SkyTarget {

		public final String id;
		public final double x;
		public final double y;
		public final double z;
		public final float visibility;

		public SkyTarget(String id, double x, double y, double z, float visibility) {
			this.id = id;
			this.x = x;
			this.y = y;
			this.z = z;
			this.visibility = visibility;
		}
	}
}
