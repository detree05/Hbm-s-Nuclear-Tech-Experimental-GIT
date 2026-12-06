package com.hbm.render.util;

import java.util.List;

import com.hbm.dim.AtmosphereColors;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Atmosphere.FluidEntry;
import com.hbm.dim.trait.CBT_Weather;
import com.hbm.handler.CelestialNukeShockHandler;
import com.hbm.handler.CelestialNukeShockHandler.ShockStatus;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.render.shader.Shader;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/**
 * Atmosphere rendering helpers shared by the celestial sky renderer.
 *
 * <p>Every function that needs an atmosphere receives the already fetched {@link CBT_Atmosphere}
 * (possibly {@code null}) so a body's trait is only looked up once per frame. Tint colours are
 * resolved through {@link AtmosphereColors}, gas giants use their {@link CelestialBody#gasGiant} flag.</p>
 */
@SideOnly(Side.CLIENT)
public final class AtmosphereRenderUtil {

	private static final float OPAQUE_ATMOSPHERE_PRESSURE = 5.0F;
	private static final float CLOUDY_ATMOSPHERE_PRESSURE = 0.5F;
	private static final float DENSE_HAZE_PRESSURE = 3.0F;
	private static final float MAX_CLOUD_TINT_STRENGTH = 0.65F;

	// Full rain darkens the cloud layer by this much, a full thunderstorm by twice as much
	private static final float RAIN_STORM_DARKNESS = 0.35F;
	private static final float THUNDER_STORM_DARKNESS = 0.35F;

	// Eve's clouds flash all the time, in sparse strikes instead of storm bursts
	private static final String EVE_BODY_ID = "eve";
	private static final float EVE_STRIKE_WINDOW = 8.0F;
	private static final float EVE_STRIKE_FADE_TIME = 5.0F;
	private static final float EVE_STRIKE_DELAY_RANGE = 2.4F;
	private static final float EVE_STRIKE_GATE_THRESHOLD = 0.82F;
	private static final double EVE_HASH_MULTIPLIER = 43758.5453123D;

	public static final int ATMOSPHERE_STYLE_CLEAR = 0;
	public static final int ATMOSPHERE_STYLE_CLOUDS = 1;
	public static final int ATMOSPHERE_STYLE_HAZE = 2;
	public static final int ATMOSPHERE_STYLE_GAS_BANDS = 3;

	public static final int LIGHTNING_MODE_STANDARD = 0;
	public static final int LIGHTNING_MODE_EVE = 1;

	// atmosphere.frag uniforms
	public static final String UNIFORM_OFFSET = "offset";
	public static final String UNIFORM_PATTERN_OFFSET = "patternOffset";
	public static final String UNIFORM_BODY_TEX = "bodyTex";
	public static final String UNIFORM_USE_BODY_ALPHA_MASK = "useBodyAlphaMask";
	public static final String UNIFORM_ATMOSPHERE_COLOR_R = "atmosphereColorR";
	public static final String UNIFORM_ATMOSPHERE_COLOR_G = "atmosphereColorG";
	public static final String UNIFORM_ATMOSPHERE_COLOR_B = "atmosphereColorB";
	public static final String UNIFORM_CLOUD_COLOR_R = "cloudColorR";
	public static final String UNIFORM_CLOUD_COLOR_G = "cloudColorG";
	public static final String UNIFORM_CLOUD_COLOR_B = "cloudColorB";
	public static final String UNIFORM_CLOUD_TINT_STRENGTH = "cloudTintStrength";
	public static final String UNIFORM_CLOUD_STORM_DARKNESS = "cloudStormDarkness";
	public static final String UNIFORM_ATMOSPHERE_ALPHA = "atmosphereAlpha";
	public static final String UNIFORM_ATMOSPHERE_TIME = "atmosphereTime";
	public static final String UNIFORM_ATMOSPHERE_STYLE = "atmosphereStyle";

	// lightning.frag uniforms (shares phase/offset/bodyTex/cityMask/atmosphere uniforms with the others)
	public static final String UNIFORM_CLOUD_LIGHTNING_STRENGTH = "cloudLightningStrength";
	public static final String UNIFORM_EVE_FLASH_STRENGTH = "eveFlashStrength";
	public static final String UNIFORM_LIGHTNING_MODE = "lightningMode";

	// crescent.frag uniforms (phase shares offset/bodyTex/useBodyAlphaMask with atmosphere.frag)
	public static final String UNIFORM_PHASE = "phase";
	public static final String UNIFORM_LIGHT_DIR = "lightDir";

	private static final String[] NUKE_SHOCK_TIME_UNIFORMS = new String[CelestialNukeShockHandler.MAX_ACTIVE_SHOCKS];
	private static final String[] NUKE_SHOCK_CENTER_X_UNIFORMS = new String[CelestialNukeShockHandler.MAX_ACTIVE_SHOCKS];
	private static final String[] NUKE_SHOCK_CENTER_Y_UNIFORMS = new String[CelestialNukeShockHandler.MAX_ACTIVE_SHOCKS];
	private static final String[] NUKE_SHOCK_STRENGTH_UNIFORMS = new String[CelestialNukeShockHandler.MAX_ACTIVE_SHOCKS];

	static {
		for(int i = 0; i < CelestialNukeShockHandler.MAX_ACTIVE_SHOCKS; i++) {
			NUKE_SHOCK_TIME_UNIFORMS[i] = "nukeShockTime[" + i + "]";
			NUKE_SHOCK_CENTER_X_UNIFORMS[i] = "nukeShockCenterX[" + i + "]";
			NUKE_SHOCK_CENTER_Y_UNIFORMS[i] = "nukeShockCenterY[" + i + "]";
			NUKE_SHOCK_STRENGTH_UNIFORMS[i] = "nukeShockStrength[" + i + "]";
		}
	}

	private AtmosphereRenderUtil() { }

	public static float getAtmosphereGlowAlpha(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body == null) {
			return 0.0F;
		}

		if(body.universe) {
			return 0.5F;
		}

		if(body.gasGiant) {
			return 0.35F;
		}

		if(atmosphere == null) {
			return 0.0F;
		}

		float pressure = MathHelper.clamp_float((float) atmosphere.getPressure(), 0.0F, 3.0F);
		if(pressure <= 0.02F) {
			return 0.0F;
		}

		return MathHelper.clamp_float(0.08F + pressure * 0.16F, 0.08F, 0.5F);
	}

	public static float getAtmosphereSurfaceAlpha(CelestialBody body, CBT_Atmosphere atmosphere) {
		return getAtmosphereDensity(body, atmosphere);
	}

	public static float getAtmospherePressure(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body == null) {
			return 0.0F;
		}

		if(body.gasGiant) {
			return OPAQUE_ATMOSPHERE_PRESSURE;
		}

		if(atmosphere == null) {
			return 0.0F;
		}

		return Math.max(0.0F, (float) atmosphere.getPressure());
	}

	public static float getAtmosphereDensity(CelestialBody body, CBT_Atmosphere atmosphere) {
		return MathHelper.clamp_float(getAtmospherePressure(body, atmosphere) / OPAQUE_ATMOSPHERE_PRESSURE, 0.0F, 1.0F);
	}

	public static int getAtmosphereStyle(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body == null) {
			return ATMOSPHERE_STYLE_CLEAR;
		}

		if(body.gasGiant) {
			return ATMOSPHERE_STYLE_GAS_BANDS;
		}

		float pressure = getAtmospherePressure(body, atmosphere);
		if(pressure > DENSE_HAZE_PRESSURE) {
			return ATMOSPHERE_STYLE_HAZE;
		}
		if(pressure >= CLOUDY_ATMOSPHERE_PRESSURE) {
			return ATMOSPHERE_STYLE_CLOUDS;
		}

		return ATMOSPHERE_STYLE_CLEAR;
	}

	/** Full brightness atmosphere colour: tinting gases blended with a sky blue by the neutral share. Freshly allocated. */
	public static float[] getBodyAtmosphereColor(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body != null && body.universe) {
			// The All shines by itself
			return new float[] { 0.42F, 0.72F, 0.80F };
		}

		if(atmosphere == null) {
			return new float[] { 1.0F, 1.0F, 1.0F };
		}

		return AtmosphereColors.getGlowColor(body, atmosphere);
	}

	/** Cloud tint, normalised to full brightness for gas giants. Freshly allocated. */
	public static float[] getBodyCloudColor(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body != null && body.gasGiant) {
			float[] gasColor = getBodyAtmosphereColor(body, atmosphere);
			float peak = Math.max(gasColor[0], Math.max(gasColor[1], gasColor[2]));
			if(peak <= 0.0F) {
				return new float[] { 1.0F, 1.0F, 1.0F };
			}

			return new float[] {
				MathHelper.clamp_float(gasColor[0] / peak, 0.0F, 1.0F),
				MathHelper.clamp_float(gasColor[1] / peak, 0.0F, 1.0F),
				MathHelper.clamp_float(gasColor[2] / peak, 0.0F, 1.0F)
			};
		}

		double[] tint = getCloudTintData(atmosphere);
		if(tint == null) {
			return new float[] { 1.0F, 1.0F, 1.0F };
		}

		// Clouds are white, so their luma is 1 and the tinted brightness is 0.9
		float brightness = 0.9F;
		float tintStrength = (float) tint[0];
		float red = MathHelper.clamp_float((float) (tint[1] * brightness), 0.0F, 1.0F);
		float green = MathHelper.clamp_float((float) (tint[2] * brightness), 0.0F, 1.0F);
		float blue = MathHelper.clamp_float((float) (tint[3] * brightness), 0.0F, 1.0F);

		return new float[] {
			MathHelper.clamp_float(1.0F + (red - 1.0F) * tintStrength, 0.0F, 1.0F),
			MathHelper.clamp_float(1.0F + (green - 1.0F) * tintStrength, 0.0F, 1.0F),
			MathHelper.clamp_float(1.0F + (blue - 1.0F) * tintStrength, 0.0F, 1.0F)
		};
	}

	public static float getBodyCloudTintStrength(CelestialBody body, CBT_Atmosphere atmosphere) {
		if(body != null && body.gasGiant) {
			return 1.0F;
		}

		double[] tint = getCloudTintData(atmosphere);
		return tint != null ? (float) tint[0] : 0.0F;
	}

	/** Applies the atmosphere's cloud tint over the given base colour. */
	public static Vec3 getTintedCloudColor(CBT_Atmosphere atmosphere, Vec3 baseClouds) {
		if(baseClouds == null) {
			baseClouds = Vec3.createVectorHelper(1.0D, 1.0D, 1.0D);
		}

		double[] tint = getCloudTintData(atmosphere);
		if(tint == null) {
			return baseClouds;
		}

		double cloudLuma = baseClouds.xCoord * 0.299D + baseClouds.yCoord * 0.587D + baseClouds.zCoord * 0.114D;
		double cloudBrightness = MathHelper.clamp_double(cloudLuma * 0.9D, 0.0D, 1.0D);
		double tintStrength = tint[0];
		double red = MathHelper.clamp_double(tint[1] * cloudBrightness, 0.0D, 1.0D);
		double green = MathHelper.clamp_double(tint[2] * cloudBrightness, 0.0D, 1.0D);
		double blue = MathHelper.clamp_double(tint[3] * cloudBrightness, 0.0D, 1.0D);

		return Vec3.createVectorHelper(
			MathHelper.clamp_double(baseClouds.xCoord + (red - baseClouds.xCoord) * tintStrength, 0.0D, 1.0D),
			MathHelper.clamp_double(baseClouds.yCoord + (green - baseClouds.yCoord) * tintStrength, 0.0D, 1.0D),
			MathHelper.clamp_double(baseClouds.zCoord + (blue - baseClouds.zCoord) * tintStrength, 0.0D, 1.0D)
		);
	}

	private static double[] getCloudTintData(CBT_Atmosphere atmosphere) {
		if(atmosphere == null || atmosphere.fluids.isEmpty()) {
			return null;
		}

		double totalPressure = 0.0D;
		double tintPressure = 0.0D;
		double red = 0.0D;
		double green = 0.0D;
		double blue = 0.0D;

		for(FluidEntry entry : atmosphere.fluids) {
			if(entry == null || entry.fluid == null || entry.pressure <= 0.0D) {
				continue;
			}

			totalPressure += entry.pressure;
			if(isNeutralCloudFluid(entry.fluid)) {
				continue;
			}

			float[] color = AtmosphereColors.getTint(entry.fluid);
			tintPressure += entry.pressure;
			red += color[0] * entry.pressure;
			green += color[1] * entry.pressure;
			blue += color[2] * entry.pressure;
		}

		if(totalPressure <= 0.0D || tintPressure <= 0.0D) {
			return null;
		}

		red /= tintPressure;
		green /= tintPressure;
		blue /= tintPressure;

		double peak = Math.max(red, Math.max(green, blue));
		if(peak <= 0.0D) {
			return null;
		}

		double strength = MathHelper.clamp_double(tintPressure / totalPressure, 0.0D, MAX_CLOUD_TINT_STRENGTH);
		return new double[] {
			strength,
			MathHelper.clamp_double(red / peak, 0.0D, 1.0D),
			MathHelper.clamp_double(green / peak, 0.0D, 1.0D),
			MathHelper.clamp_double(blue / peak, 0.0D, 1.0D)
		};
	}

	private static boolean isNeutralCloudFluid(FluidType fluid) {
		return AtmosphereColors.isNeutral(fluid);
	}

	/**
	 * How much rain and storms darken a body's clouds, 0 to 0.7. Follows the ramped weather
	 * strengths, so it fades in and out with the weather instead of jumping when it flips.
	 *
	 * @param time total world time including partial ticks
	 */
	public static float getCloudStormDarkness(CBT_Weather weather, double time) {
		if(weather == null) {
			return 0.0F;
		}

		float darkness = weather.getRainStrength(time) * RAIN_STORM_DARKNESS + weather.getWeightedThunderStrength(time) * THUNDER_STORM_DARKNESS;
		return MathHelper.clamp_float(darkness, 0.0F, 1.0F);
	}

	/**
	 * How strongly lightning flashes in a body's clouds, 0 to 1.
	 *
	 * @param time total world time including partial ticks
	 */
	public static float getCloudLightningStrength(CelestialBody body, CBT_Atmosphere atmosphere, CBT_Weather weather, double time) {
		if(weather == null || !weather.canSpawnLightning) {
			return 0.0F;
		}

		float activity = CBT_Weather.getLightningActivityFactor(atmosphere);
		if(isEveLightningBody(body)) {
			return MathHelper.clamp_float(activity, 0.0F, 1.0F);
		}

		return MathHelper.clamp_float(weather.getWeightedThunderStrength(time) * activity, 0.0F, 1.0F);
	}

	public static int getLightningMode(CelestialBody body) {
		return isEveLightningBody(body) ? LIGHTNING_MODE_EVE : LIGHTNING_MODE_STANDARD;
	}

	public static float getEveFlashStrength(CelestialBody body, float atmosphereTime) {
		if(!isEveLightningBody(body)) {
			return 0.0F;
		}

		float eventIndex = MathHelper.floor_float(atmosphereTime / EVE_STRIKE_WINDOW);
		float eventTime = atmosphereTime - eventIndex * EVE_STRIKE_WINDOW;
		float strikeDelay = eveHash(eventIndex, 41.9F) * EVE_STRIKE_DELAY_RANGE;
		if(eventTime < strikeDelay || eveHash(eventIndex, 313.7F) < EVE_STRIKE_GATE_THRESHOLD) {
			return 0.0F;
		}

		float strikeTime = eventTime - strikeDelay;
		float strikeIntro = smoothstep(0.0F, 0.14F, strikeTime);
		float strikeFade = 1.0F - smoothstep(0.16F, EVE_STRIKE_FADE_TIME, strikeTime);
		return MathHelper.clamp_float(strikeIntro * strikeFade, 0.0F, 1.0F);
	}

	private static boolean isEveLightningBody(CelestialBody body) {
		return body != null && EVE_BODY_ID.equals(body.id);
	}

	private static float eveHash(float x, float y) {
		double value = Math.sin(x * 127.1D + y * 311.7D) * EVE_HASH_MULTIPLIER;
		return (float) (value - Math.floor(value));
	}

	private static float smoothstep(float edge0, float edge1, float value) {
		float t = MathHelper.clamp_float((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}

	/** Applies every non-texture uniform used by {@code atmosphere.frag}. */
	public static void applyAtmosphereUniforms(Shader shader, CelestialBody body, CBT_Atmosphere atmosphere, float offset, float patternOffset, float atmosphereTime, float cloudStormDarkness) {
		if(shader == null) {
			return;
		}

		float[] atmosphereColor = getBodyAtmosphereColor(body, atmosphere);
		float[] cloudColor = getBodyCloudColor(body, atmosphere);

		shader.setUniform1f(UNIFORM_OFFSET, offset);
		shader.setUniform1f(UNIFORM_PATTERN_OFFSET, patternOffset);
		shader.setUniform1i(UNIFORM_BODY_TEX, 0);
		shader.setUniform1i(UNIFORM_USE_BODY_ALPHA_MASK, 1);
		shader.setUniform1f(UNIFORM_ATMOSPHERE_COLOR_R, atmosphereColor[0]);
		shader.setUniform1f(UNIFORM_ATMOSPHERE_COLOR_G, atmosphereColor[1]);
		shader.setUniform1f(UNIFORM_ATMOSPHERE_COLOR_B, atmosphereColor[2]);
		shader.setUniform1f(UNIFORM_CLOUD_COLOR_R, cloudColor[0]);
		shader.setUniform1f(UNIFORM_CLOUD_COLOR_G, cloudColor[1]);
		shader.setUniform1f(UNIFORM_CLOUD_COLOR_B, cloudColor[2]);
		shader.setUniform1f(UNIFORM_CLOUD_TINT_STRENGTH, getBodyCloudTintStrength(body, atmosphere));
		shader.setUniform1f(UNIFORM_CLOUD_STORM_DARKNESS, cloudStormDarkness);
		shader.setUniform1f(UNIFORM_ATMOSPHERE_ALPHA, getAtmosphereSurfaceAlpha(body, atmosphere));
		shader.setUniform1f(UNIFORM_ATMOSPHERE_TIME, atmosphereTime);
		shader.setUniform1i(UNIFORM_ATMOSPHERE_STYLE, getAtmosphereStyle(body, atmosphere));
	}

	/** Applies every non-texture uniform used by {@code crescent.frag}, including the lit-limb direction. */
	public static void applyCrescentUniforms(Shader shader, float phase, float lightX, float lightY, float offset) {
		if(shader == null) {
			return;
		}

		shader.setUniform1f(UNIFORM_PHASE, phase);
		shader.setUniform2f(UNIFORM_LIGHT_DIR, lightX, lightY);
		shader.setUniform1f(UNIFORM_OFFSET, offset);
		shader.setUniform1i(UNIFORM_BODY_TEX, 0);
		shader.setUniform1i(UNIFORM_USE_BODY_ALPHA_MASK, 1);
	}

	public static void applyNukeShockUniforms(Shader shader, List<ShockStatus> shocks, double currentTime) {
		int shockCount = Math.min(shocks != null ? shocks.size() : 0, CelestialNukeShockHandler.MAX_ACTIVE_SHOCKS);
		shader.setUniform1i("nukeShockCount", shockCount);

		if(shockCount == 0) {
			return;
		}

		for(int i = 0; i < shockCount; i++) {
			ShockStatus shock = shocks.get(i);
			shader.setUniform1f(NUKE_SHOCK_TIME_UNIFORMS[i], (float) (currentTime - shock.time));
			shader.setUniform1f(NUKE_SHOCK_CENTER_X_UNIFORMS[i], shock.centerX);
			shader.setUniform1f(NUKE_SHOCK_CENTER_Y_UNIFORMS[i], shock.centerY);
			shader.setUniform1f(NUKE_SHOCK_STRENGTH_UNIFORMS[i], shock.strength);
		}
	}

	/**
	 * Draws the soft glow quads around a body with an atmosphere.
	 *
	 * @param size the body's rendered diameter
	 */
	public static void renderAtmosphereGlow2D(Tessellator tessellator, CelestialBody body, CBT_Atmosphere atmosphere, double centerX, double centerY, double size, float visibility) {
		float glowAlpha = getAtmosphereGlowAlpha(body, atmosphere) * visibility;
		if(glowAlpha <= 0.001F) {
			return;
		}

		float[] atmo = getBodyAtmosphereColor(body, atmosphere);
		float red = MathHelper.clamp_float(atmo[0] * 1.15F, 0.0F, 1.0F);
		float green = MathHelper.clamp_float(atmo[1] * 1.15F, 0.0F, 1.0F);
		float blue = MathHelper.clamp_float(atmo[2] * 1.15F, 0.0F, 1.0F);

		double radius = size * 0.5D;
		float leadingGlow = glowAlpha;
		float trailingGlow = glowAlpha;
		double innerSize = radius * 0.98D;
		double middleSize = radius * 1.075D;
		double outerSize = radius * 1.15D * (1.0D + glowAlpha * 0.25D);

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		tessellator.startDrawingQuads();

		// Top band
		tessellator.setColorRGBA_F(red, green, blue, 0.0F);
		tessellator.addVertex(centerX - outerSize, centerY - outerSize, 0.0D);
		tessellator.addVertex(centerX + outerSize, centerY - outerSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, leadingGlow / 2.0F);
		tessellator.addVertex(centerX + middleSize, centerY - middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, trailingGlow / 2.0F);
		tessellator.addVertex(centerX - middleSize, centerY - middleSize, 0.0D);

		tessellator.addVertex(centerX - middleSize, centerY - middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, leadingGlow / 2.0F);
		tessellator.addVertex(centerX + middleSize, centerY - middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, leadingGlow);
		tessellator.addVertex(centerX + innerSize, centerY - innerSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, trailingGlow);
		tessellator.addVertex(centerX - innerSize, centerY - innerSize, 0.0D);

		// Left band
		tessellator.setColorRGBA_F(red, green, blue, 0.0F);
		tessellator.addVertex(centerX + outerSize, centerY - outerSize, 0.0D);
		tessellator.addVertex(centerX + outerSize, centerY + outerSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, leadingGlow / 2.0F);
		tessellator.addVertex(centerX + middleSize, centerY + middleSize, 0.0D);
		tessellator.addVertex(centerX + middleSize, centerY - middleSize, 0.0D);

		tessellator.addVertex(centerX + middleSize, centerY - middleSize, 0.0D);
		tessellator.addVertex(centerX + middleSize, centerY + middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, leadingGlow);
		tessellator.addVertex(centerX + innerSize, centerY + innerSize, 0.0D);
		tessellator.addVertex(centerX + innerSize, centerY - innerSize, 0.0D);

		// Bottom band
		tessellator.setColorRGBA_F(red, green, blue, 0.0F);
		tessellator.addVertex(centerX + outerSize, centerY + outerSize, 0.0D);
		tessellator.addVertex(centerX - outerSize, centerY + outerSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, trailingGlow / 2.0F);
		tessellator.addVertex(centerX - middleSize, centerY + middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, leadingGlow / 2.0F);
		tessellator.addVertex(centerX + middleSize, centerY + middleSize, 0.0D);

		tessellator.addVertex(centerX + middleSize, centerY + middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, trailingGlow / 2.0F);
		tessellator.addVertex(centerX - middleSize, centerY + middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, trailingGlow);
		tessellator.addVertex(centerX - innerSize, centerY + innerSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, leadingGlow);
		tessellator.addVertex(centerX + innerSize, centerY + innerSize, 0.0D);

		// Right band
		tessellator.setColorRGBA_F(red, green, blue, 0.0F);
		tessellator.addVertex(centerX - outerSize, centerY + outerSize, 0.0D);
		tessellator.addVertex(centerX - outerSize, centerY - outerSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, trailingGlow / 2.0F);
		tessellator.addVertex(centerX - middleSize, centerY - middleSize, 0.0D);
		tessellator.addVertex(centerX - middleSize, centerY + middleSize, 0.0D);

		tessellator.addVertex(centerX - middleSize, centerY + middleSize, 0.0D);
		tessellator.addVertex(centerX - middleSize, centerY - middleSize, 0.0D);
		tessellator.setColorRGBA_F(red, green, blue, trailingGlow);
		tessellator.addVertex(centerX - innerSize, centerY - innerSize, 0.0D);
		tessellator.addVertex(centerX - innerSize, centerY + innerSize, 0.0D);

		tessellator.draw();

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
	}
}
