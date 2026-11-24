package com.hbm.dim;

import java.util.HashMap;
import java.util.Map;

import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Atmosphere.FluidEntry;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;

/**
 * Single lookup table for atmosphere tint colours.
 *
 * <p>Gases come in two kinds. <b>Neutral</b> gases (Rayleigh-clear: nitrogen, oxygen, noble gases,
 * hydrogen, helium) render as the vanilla sky and have no colour of their own. <b>Tinting</b> gases
 * each have an RGB, with {@link FluidType#getColor()} as fallback for gases without an explicit entry.</p>
 *
 * <p>Colour model: the tint of an atmosphere is the pressure-weighted average colour of its tinting gases,
 * its strength is the tinting share of the total pressure and the remainder (the neutral share) is filled
 * with the vanilla colour by the caller. A body with an {@link CelestialBody#atmosphereTint} override
 * is treated as fully tinted by that override.</p>
 */
public final class AtmosphereColors {

	/**
	 * How a gas mixture restyles the sunrise/sunset glow (see WorldProviderCelestial.calcSunriseSunsetColors). The glow is the vanilla band that fades from the horizon upwards. Below, 'horizon to top' describes its colour from the bottom edge of the band (f5 = 0) to the top (f5 = 1). Vanilla is RGB (0.7..1.0, 0.2..0.9, 0.2): deep red at the horizon turning orange-yellow higher up.
	 */
	public enum SunsetStyle {
		/** Vanilla Kerbin sunset: deep red at the horizon, orange-yellow above. */
		NONE,
		/** Red and blue channels swapped, RGB (0.2, 0.2..0.9, 0.7..1.0): deep blue at the horizon fading to pale sky-blue, like real Martian sunsets. Gases: CARBONDIOXIDE (Duna). */
		MARS,
		/** Own curve, RGB (~0, 0.3..1.0, 0..1.0), almost no red: dark green at the horizon turning bright turquoise/cyan higher up. Gases: POTASSIUMPERMANGANATE (Eve). */
		EVE,
		/** Green and blue channels swapped, RGB (0.7..1.0, 0.2, 0.2..0.9): red at the horizon turning pink/magenta higher up. Gases: CHLORINE (Jool). */
		MAGENTA
	}

	/** Everything the colour model needs to know about one gas, in one place. */
	public static final class GasProfile {

		private final float[] tint;
		private final boolean neutral;
		private final SunsetStyle sunsetStyle;
		private final boolean reddensSun;

		private GasProfile(float[] tint, boolean neutral, SunsetStyle sunsetStyle, boolean reddensSun) {
			this.tint = tint;
			this.neutral = neutral;
			this.sunsetStyle = sunsetStyle;
			this.reddensSun = reddensSun;
		}
	}

	/** Daytime vanilla sky blue, stands in for the neutral gases where no vanilla colour is available (body glow). */
	private static final float[] NEUTRAL_SKY = { 0.47F, 0.65F, 1.0F };
	private static final float[] WHITE = { 1.0F, 1.0F, 1.0F };

	/** Share of the total pressure a style's gases need before the style applies, so trace gases don't restyle sunsets. */
	private static final double MIN_STYLE_SHARE = 0.1D;

	private static Map<FluidType, GasProfile> profiles;

	private AtmosphereColors() { }

	private static void ensureInit() {
		if(profiles != null) return;

		Map<FluidType, GasProfile> map = new HashMap<FluidType, GasProfile>();

		neutral(map, Fluids.NITROGEN);
		neutral(map, Fluids.OXYGEN);
		neutral(map, Fluids.ARGON);
		neutral(map, Fluids.KRYPTON);
		neutral(map, Fluids.NEON);
		neutral(map, Fluids.HELIUM3);
		neutral(map, Fluids.HELIUM4);
		neutral(map, Fluids.HYDROGEN);
		neutral(map, Fluids.XENON);

		tinted(map, Fluids.POTASSIUMPERMANGANATE, 53, 32, 74, SunsetStyle.EVE);
		tinted(map, Fluids.CARBONDIOXIDE, 212, 112, 78, SunsetStyle.MARS);
		tinted(map, Fluids.MERCURY, 0.6F, 0.6F, 0.66F, SunsetStyle.NONE);
		tinted(map, Fluids.AMMONIA, 0.55F, 0.65F, 0.95F, SunsetStyle.NONE);
		reddeningTint(map, Fluids.CHLORINE, 186, 181, 114, SunsetStyle.MAGENTA);

		profiles = map;
	}

	private static void neutral(Map<FluidType, GasProfile> map, FluidType fluid) {
		map.put(fluid, new GasProfile(null, true, SunsetStyle.NONE, false));
	}

	private static void tinted(Map<FluidType, GasProfile> map, FluidType fluid, int red, int green, int blue, SunsetStyle style) {
		tinted(map, fluid, red / 255.0F, green / 255.0F, blue / 255.0F, style);
	}

	private static void tinted(Map<FluidType, GasProfile> map, FluidType fluid, float red, float green, float blue, SunsetStyle style) {
		map.put(fluid, new GasProfile(new float[] { red, green, blue }, false, style, false));
	}

	private static void reddeningTint(Map<FluidType, GasProfile> map, FluidType fluid, int red, int green, int blue, SunsetStyle style) {
		map.put(fluid, new GasProfile(new float[] { red / 255.0F, green / 255.0F, blue / 255.0F }, false, style, true));
	}

	private static GasProfile getProfile(FluidType fluid) {
		ensureInit();

		GasProfile profile = profiles.get(fluid);
		if(profile != null) return profile;

		profile = new GasProfile(fallbackTint(fluid), false, SunsetStyle.NONE, false);
		profiles.put(fluid, profile);
		return profile;
	}

	private static float[] fallbackTint(FluidType fluid) {
		int color = fluid.getColor();
		return new float[] {
			((color >> 16) & 0xFF) / 255.0F,
			((color >> 8) & 0xFF) / 255.0F,
			(color & 0xFF) / 255.0F
		};
	}

	/** Base tint for a single fluid. The returned array is shared and must not be mutated. */
	public static float[] getTint(FluidType fluid) {
		if(fluid == null) return WHITE;

		GasProfile profile = getProfile(fluid);
		if(profile.tint != null) return profile.tint;

		return fallbackTint(fluid);
	}

	/**
	 * Tint contribution of the tinting gases: the pressure-weighted average colour already scaled by the tinting
	 * share of the total pressure. It is NOT a full brightness colour, a mostly neutral atmosphere gives a near black
	 * result, so callers must add the vanilla colour times {@link #getNeutralShare} (sky, fog) or use
	 * {@link #getGlowColor} (body rendering). A per-body override is returned unscaled.
	 * The returned array is freshly allocated and safe to modify.
	 */
	public static float[] getAtmosphereTint(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body != null && body.atmosphereTint != null) {
			return new float[] { body.atmosphereTint[0], body.atmosphereTint[1], body.atmosphereTint[2] };
		}

		float[] color = new float[] { 0.0F, 0.0F, 0.0F };
		if(atmosphere == null) return color;

		double totalPressure = atmosphere.getPressure();
		if(totalPressure <= 0) return color;

		for(FluidEntry entry : atmosphere.fluids) {
			if(entry.fluid == null || entry.pressure <= 0 || isNeutral(entry.fluid)) continue;

			float[] tint = getTint(entry.fluid);
			float fraction = (float)(entry.pressure / totalPressure);

			color[0] += tint[0] * fraction;
			color[1] += tint[1] * fraction;
			color[2] += tint[2] * fraction;
		}

		return color;
	}

	/**
	 * Share of the total pressure made up by neutral gases, i.e. how much of the vanilla colour shows through.
	 * Zero for a body with a tint override. Zero for no atmosphere.
	 */
	public static float getNeutralShare(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(atmosphere == null || (body != null && body.atmosphereTint != null)) return 0.0F;

		double totalPressure = atmosphere.getPressure();
		if(totalPressure <= 0) return 0.0F;

		double neutralPressure = 0;
		for(FluidEntry entry : atmosphere.fluids) {
			if(entry.fluid == null || entry.pressure <= 0) continue;
			if(isNeutral(entry.fluid)) neutralPressure += entry.pressure;
		}

		return (float)(neutralPressure / totalPressure);
	}

	/**
	 * Full brightness colour of a body's atmosphere as seen from outside: tinting gases' average colour blended
	 * with a generic sky blue by the neutral share. A per-body override wins. Freshly allocated.
	 */
	public static float[] getGlowColor(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body != null && body.atmosphereTint != null) return getAtmosphereTint(body, atmosphere);
		if(atmosphere == null || atmosphere.getPressure() <= 0) return new float[] { WHITE[0], WHITE[1], WHITE[2] };

		float neutralShare = getNeutralShare(body, atmosphere);
		float[] color = getAtmosphereTint(body, atmosphere); // already scaled by the tinting share

		for(int i = 0; i < 3; i++) {
			color[i] = Math.min(1.0F, color[i] + NEUTRAL_SKY[i] * neutralShare);
		}

		return color;
	}

	/**
	 * An atmosphere has a style when the gases of that style make up the largest share among its tinting gases
	 * (and at least {@link #MIN_STYLE_SHARE} of the total pressure). Precedence is MARS, then EVE, then MAGENTA.
	 */
	public static SunsetStyle getSunsetStyle(CBT_Atmosphere atmosphere) {
		if(atmosphere == null || atmosphere.isEmpty()) return SunsetStyle.NONE;

		if(hasStyle(atmosphere, SunsetStyle.MARS)) return SunsetStyle.MARS;
		if(hasStyle(atmosphere, SunsetStyle.EVE)) return SunsetStyle.EVE;
		if(hasStyle(atmosphere, SunsetStyle.MAGENTA)) return SunsetStyle.MAGENTA;
		return SunsetStyle.NONE;
	}

	private static boolean hasStyle(CBT_Atmosphere atmosphere, SunsetStyle style) {
		double totalPressure = atmosphere.getPressure();
		if(totalPressure <= 0) return false;

		double stylePressure = 0;
		double otherPressure = 0;
		for(FluidEntry entry : atmosphere.fluids) {
			if(entry.fluid == null || entry.pressure <= 0) continue;

			GasProfile profile = getProfile(entry.fluid);
			if(profile.neutral) continue;

			if(profile.sunsetStyle == style) stylePressure += entry.pressure;
			else if(entry.pressure > otherPressure) otherPressure = entry.pressure;
		}

		return stylePressure >= totalPressure * MIN_STYLE_SHARE && stylePressure >= otherPressure;
	}

	public static boolean reddensSun(FluidType fluid) {
		if(fluid == null) return false;
		return getProfile(fluid).reddensSun;
	}

	public static boolean isNeutral(FluidType fluid) {
		if(fluid == null) return false;
		return getProfile(fluid).neutral;
	}
}
