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
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteOrbit;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Lists the sky objects a telescope can lock on to for the current client frame.
 *
 * <p>The transform chains mirror the ones used by the celestial sky renderer, so a direction here
 * points exactly where the renderer draws the object. Only objects at or above the horizon are
 * returned.</p>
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

	/** Returns only the targets that the renderer drew clearly enough to lock on to. */
	public static List<SkyTarget> filterVisible(List<SkyTarget> targets) {
		List<SkyTarget> visible = new ArrayList<SkyTarget>();

		for(SkyTarget target : targets) {
			if(target.visibility >= VISIBLE_THRESHOLD) visible.add(target);
		}

		return visible;
	}

	/** Returns every lockable sky object for the given client world and frame. */
	public static List<SkyTarget> get(World world, float partialTicks) {
		List<SkyTarget> targets = new ArrayList<SkyTarget>();

		if(world == null || !(world.provider instanceof WorldProviderCelestial)) return targets;

		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		if(body == null) return targets;

		double solarDegrees = frame.getSolarAngle() * 360.0D;

		CelestialBody star = body.getStar();
		if(star != null) {
			double[] direction = { 0.0D, 1.0D, 0.0D };
			rotateX(direction, solarDegrees);
			rotateY(direction, -90.0D);
			rotateX(direction, body.axialTilt);

			String name = star.getUnlocalizedName();
			addTarget(targets, starId(star), I18nUtil.resolveKey("body." + name), direction);
		}

		// The other star system is reported like a distant body in the star sphere
		SolarSystem.DistantStar distantStar = SolarSystem.getDistantStar(star);
		if(distantStar != null) {
			double[] direction = { 0.0D, 1.0D, 0.0D };
			rotateZ(direction, distantStar.roll);
			rotateX(direction, distantStar.pitch);
			rotateX(direction, (frame.getSolarAngle() + OrbitalMechanics.calculateSiderealAngle(world, partialTicks, body)) * 360.0D);
			rotateY(direction, -90.0D);
			rotateX(direction, body.axialTilt);

			String name = distantStar.body.getUnlocalizedName();
			addTarget(targets, starId(distantStar.body), I18nUtil.resolveKey("body." + name), direction);
		}

		double gain = SkyView.getMagnitudeGain();

		for(AstroMetric metric : frame.getMetrics()) {
			if(metric.distance == 0.0D || metric.body == null) continue;
			if(!Double.isFinite(metric.magnitude) || metric.magnitude - gain > 20.0D) continue;

			double[] direction = metricDirection(metric, solarDegrees, body);

			String name = metric.body.getUnlocalizedName();
			addTarget(targets, bodyId(metric.body), I18nUtil.resolveKey("body." + name), direction);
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

				double[] direction = { 0.0D, 1.0D, 0.0D };
				rotateX(direction, orbit.getAngle(worldTicks, frequency));
				rotateZ(direction, orbit.inclination);
				rotateY(direction, -90.0D);
				rotateX(direction, body.axialTilt);

				ItemStack icon = XSatelliteRegistry.getItemForId(orbit.typeId);
				String name = (icon != null ? icon.getDisplayName() : "?") + " (" + frequency + ")";
				addTarget(targets, satelliteId(frequency), name, direction);
			}
		}

		return targets;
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

		double solarDegrees = frame.getSolarAngle() * 360.0D;

		for(AstroMetric metric : frame.getMetrics()) {
			if(metric.distance == 0.0D || metric.body == null || !bodyId.equals(metric.body.id)) continue;

			return metricDirection(metric, solarDegrees, body);
		}

		return null;
	}

	private static double[] metricDirection(AstroMetric metric, double solarDegrees, CelestialBody body) {
		double[] direction = { 0.0D, 1.0D, 0.0D };
		rotateZ(direction, metric.inclination);
		rotateX(direction, metric.angle);
		rotateX(direction, solarDegrees);
		rotateY(direction, -90.0D);
		rotateX(direction, body.axialTilt);
		return direction;
	}

	/** Returns the target with the given id, or {@code null} when it is not in the list. */
	public static SkyTarget find(List<SkyTarget> targets, String id) {
		if(id == null) return null;

		for(SkyTarget target : targets) {
			if(id.equals(target.id)) return target;
		}

		return null;
	}

	private static void addTarget(List<SkyTarget> targets, String id, String name, double[] direction) {
		if(direction[1] < 0.0D) return;

		targets.add(new SkyTarget(id, name, direction[0], direction[1], direction[2], getVisibility(id)));
	}

	private static void rotateX(double[] v, double degrees) {
		double radians = Math.toRadians(degrees);
		double cos = Math.cos(radians);
		double sin = Math.sin(radians);
		double y = v[1] * cos - v[2] * sin;
		double z = v[1] * sin + v[2] * cos;
		v[1] = y;
		v[2] = z;
	}

	private static void rotateY(double[] v, double degrees) {
		double radians = Math.toRadians(degrees);
		double cos = Math.cos(radians);
		double sin = Math.sin(radians);
		double x = v[0] * cos + v[2] * sin;
		double z = -v[0] * sin + v[2] * cos;
		v[0] = x;
		v[2] = z;
	}

	private static void rotateZ(double[] v, double degrees) {
		double radians = Math.toRadians(degrees);
		double cos = Math.cos(radians);
		double sin = Math.sin(radians);
		double x = v[0] * cos - v[1] * sin;
		double y = v[0] * sin + v[1] * cos;
		v[0] = x;
		v[1] = y;
	}

	/** A lockable sky object with a stable id, a resolved display name and a world-space direction. */
	public static final class SkyTarget {

		public final String id;
		public final String name;
		public final double x;
		public final double y;
		public final double z;
		public final float visibility;

		public SkyTarget(String id, String name, double x, double y, double z, float visibility) {
			this.id = id;
			this.name = name;
			this.x = x;
			this.y = y;
			this.z = z;
			this.visibility = visibility;
		}

		public float getAzimuth(float facing) {
			float azimuth = (float) Math.toDegrees(Math.atan2(-this.x, this.z)) + facing;
			azimuth %= 360F;
			if(azimuth < 0F) azimuth += 360F;
			return azimuth;
		}

		public float getElevation() {
			return (float) Math.toDegrees(Math.asin(MathHelper.clamp_double(this.y, -1.0D, 1.0D)));
		}
	}
}
