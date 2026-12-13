package com.hbm.dim.state;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.SolarSystem;
import com.hbm.saveddata.StarRingsSavedData;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Vec3;

@SideOnly(Side.CLIENT)
public class StarRingsClient {

	private static volatile Map<String, StarRingsSavedData.Star> stars = Collections.emptyMap();
	private static volatile Map<CelestialBody, List<ArtificialSun>> artificialSuns = Collections.emptyMap();
	// Minecraft.getSystemTime() when each section appeared, 0 = before the first sync, so joining never flashes
	private static volatile Map<String, long[]> appeared = Collections.emptyMap();
	private static volatile boolean synced;
	private static volatile Map<String, float[]> fuelTints = Collections.emptyMap();
	private static volatile double sizeScale = 1.0D;
	private static volatile int syncCounter;

	private StarRingsClient() { }

	public static final class ArtificialSun {
		public final SolarSystem.DistantStar distant;
		public final float[] color;
		public final double magnitude;

		private ArtificialSun(SolarSystem.DistantStar distant, float[] color, double magnitude) {
			this.distant = distant;
			this.color = color;
			this.magnitude = magnitude;
		}
	}

	public static void receive(Map<String, StarRingsSavedData.Star> received) {
		Map<String, StarRingsSavedData.Star> oldStars = stars;
		Map<String, long[]> oldAppeared = appeared;
		boolean wasSynced = synced;
		Map<String, long[]> times = new LinkedHashMap<String, long[]>();
		List<ArtificialSun> kerbolSuns = new ArrayList<ArtificialSun>();
		List<ArtificialSun> kerrSuns = new ArrayList<ArtificialSun>();
		Map<String, float[]> tints = new LinkedHashMap<String, float[]>();
		long now = Minecraft.getSystemTime();

		for(Map.Entry<String, StarRingsSavedData.Star> entry : received.entrySet()) {
			StarRingsSavedData.Star star = entry.getValue();
			boolean burning = star.isBurning();
			float[] tint = burning ? StarRingsSavedData.getFuelTint(star.fuel[0], star.fuel[1]) : null;
			if(burning) tints.put(entry.getKey(), tint);
			if(StarRingsSavedData.isArtificial(entry.getKey()) && star.lit) {
				SolarSystem.DistantStar kerbolDistant = SolarSystem.getArtificialStar(star.frequency, SolarSystem.kerbol);
				SolarSystem.DistantStar kerrDistant = SolarSystem.getArtificialStar(star.frequency, SolarSystem.kerr);
				float[] color = burning ? tint : kerbolDistant.color;
				double brightening = 0.0D;

				if(burning) {
					double efficiency = StarRingsSavedData.getFuelEfficiency(star.fuel[0]) * StarRingsSavedData.getFuelEfficiency(star.fuel[1]);
					brightening = 2.5D * Math.log10(efficiency);
				}

				kerbolSuns.add(new ArtificialSun(kerbolDistant, color, kerbolDistant.magnitude - brightening));
				kerrSuns.add(new ArtificialSun(kerrDistant, color, kerrDistant.magnitude - brightening));
			}

			long[] sectionTimes = new long[StarRingsSavedData.SECTIONS];
			long[] previous = oldAppeared.get(entry.getKey());
			if(previous != null) System.arraycopy(previous, 0, sectionTimes, 0, StarRingsSavedData.SECTIONS);

			StarRingsSavedData.Star oldStar = oldStars.get(entry.getKey());
			int oldSections = oldStar != null ? oldStar.sections : 0;
			int sections = star.sections;

			if(wasSynced) {
				for(int i = oldSections; i < sections; i++) {
					sectionTimes[i] = now;
				}
			}

			times.put(entry.getKey(), sectionTimes);
		}

		StarRingsSavedData.Star kerbol = received.get(StarRingsSavedData.KERBOL);
		if(kerbol != null && kerbol.isBurning()) {
			sizeScale = 1.15D * Math.cbrt(StarRingsSavedData.getFuelEfficiency(kerbol.fuel[0]) * StarRingsSavedData.getFuelEfficiency(kerbol.fuel[1]));
		} else {
			sizeScale = 1.0D;
		}

		Map<CelestialBody, List<ArtificialSun>> systemSuns = new LinkedHashMap<CelestialBody, List<ArtificialSun>>();
		systemSuns.put(SolarSystem.kerbol, Collections.unmodifiableList(kerbolSuns));
		systemSuns.put(SolarSystem.kerr, Collections.unmodifiableList(kerrSuns));

		stars = Collections.unmodifiableMap(received);
		fuelTints = Collections.unmodifiableMap(tints);
		artificialSuns = Collections.unmodifiableMap(systemSuns);
		appeared = Collections.unmodifiableMap(times);
		synced = true;
		syncCounter++;
	}

	public static void reset() {
		stars = Collections.emptyMap();
		artificialSuns = Collections.emptyMap();
		appeared = Collections.emptyMap();
		synced = false;
		fuelTints = Collections.emptyMap();
		sizeScale = 1.0D;
		syncCounter++;
	}

	public static int getSyncCounter() {
		return syncCounter;
	}

	public static StarRingsSavedData.Star getStar(String key) {
		return stars.get(key);
	}

	public static List<ArtificialSun> getArtificialSuns(CelestialBody star) {
		List<ArtificialSun> suns = artificialSuns.get(star);
		return suns != null ? suns : Collections.emptyList();
	}

	public static float[] getFuelTint(String key) {
		return fuelTints.get(key);
	}

	public static long[] getAppeared(String key) {
		return appeared.get(key);
	}

	public static long[] getAppeared(CelestialBody sun) {
		return sun == CelestialRegistry.kerbol() ? getAppeared(StarRingsSavedData.KERBOL) : null;
	}

	public static int getSections(CelestialBody body) {
		if(body != CelestialRegistry.kerbol()) return 0;
		StarRingsSavedData.Star star = stars.get(StarRingsSavedData.KERBOL);
		return star != null ? star.sections : 0;
	}

	public static float[] getFuelTint(CelestialBody sun) {
		return sun == CelestialRegistry.kerbol() ? fuelTints.get(StarRingsSavedData.KERBOL) : null;
	}

	/** Fuel tint of the star lighting the observer body's system, or null when it burns no fuel. */
	public static float[] getSystemTint(CelestialBody body) {
		return body != null ? getFuelTint(body.getStar()) : null;
	}

	/** Mixes a light channel toward the star tint by the given share. */
	public static float mixStarLight(float channel, float tint, float share) {
		return channel * (1.0F - share * (1.0F - tint));
	}

	/** Mixes a light colour toward the star tint by the given share. */
	public static void mixStarLight(Vec3 color, float[] tint, float share) {
		color.xCoord = mixStarLight((float) color.xCoord, tint[0], share);
		color.yCoord = mixStarLight((float) color.yCoord, tint[1], share);
		color.zCoord = mixStarLight((float) color.zCoord, tint[2], share);
	}

	public static double getSizeScale(CelestialBody sun) {
		return sun == CelestialRegistry.kerbol() ? sizeScale : 1.0D;
	}

	// full rings end at 1.5x the visible sun: outer hoop ~5.0, visible sun ~1.6 disk radii, 2.4 / 5.0 = 0.48
	private static final double RING_SHRINK_FULL = 0.48D;

	public static double getRingShrink(CelestialBody sun) {
		return 1.0D - (1.0D - RING_SHRINK_FULL) * getSections(sun) / StarRingsSavedData.SECTIONS;
	}
}
