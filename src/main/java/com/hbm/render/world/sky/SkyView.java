package com.hbm.render.world.sky;

import java.lang.reflect.Method;

import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;

/**
 * Screen-space view scale for the sky: the projected FOV-derived zoom and the magnitude gain that
 * a telescope-style zoom would reach. The FOV comes from the game's own FOV modifier, so zoom mods
 * that change it are followed. The scale is 1 at the player's configured FOV and drops below 1 only
 * when the view is zoomed in past that setting.
 */
@SideOnly(Side.CLIENT)
public final class SkyView {

	private static final Method fovModifierMethod;

	static {
		Method method = null;
		try {
			method = ReflectionHelper.findMethod(EntityRenderer.class, null, new String[] { "getFOVModifier", "func_78481_a" }, float.class, boolean.class);
		} catch(Throwable t) {
			method = null;
		}
		fovModifierMethod = method;
	}

	private static final double EXPOSURE_MAGNITUDES_PER_EV = 2.5D * Math.log10(2.0D);

	private static double scale = 1.0D;
	private static double magnitudeGain = 0.0D;
	private static double virtualFov = 0.0D;
	private static double virtualExposure = 0.0D;

	private SkyView() {
	}

	/** Uses this FOV instead of the game's own while a virtual orbit view is being drawn. */
	public static void setVirtualFov(double fov) {
		virtualFov = fov > 0.0D ? fov : 0.0D;
	}

	/** Exposure in EV applied to the system bodies while a virtual orbit view is being drawn. */
	public static void setVirtualExposure(double ev) {
		virtualExposure = ev;
	}

	/**
	 * Uses the game's own FOV, so the point sprite floor follows the FOV/zoom of the screen. The scale
	 * is relative to the player's configured FOV: 1 at normal view and below 1 only when zoomed in.
	 */
	public static void update(float partialTicks) {
		double fov = virtualFov > 0.0D ? virtualFov : getFov(partialTicks);
		double configuredFov = Minecraft.getMinecraft().gameSettings.fovSetting;

		scale = Math.tan(Math.toRadians(fov / 2.0D)) / Math.tan(Math.toRadians(configuredFov / 2.0D));
		if(!Double.isFinite(scale)) {
			scale = 1.0D;
		}
		scale = Math.max(1.0E-4D, Math.min(1.0D, scale));

		magnitudeGain = scale < 1.0D ? 5.0D * Math.log10(1.0D / scale) : 0.0D;
	}

	private static double getFov(float partialTicks) {
		Minecraft mc = Minecraft.getMinecraft();

		if(fovModifierMethod != null) {
			try {
				return ((Float) fovModifierMethod.invoke(mc.entityRenderer, partialTicks, true)).doubleValue();
			} catch(Throwable t) {
				// fall through to the FOV setting
			}
		}

		return mc.gameSettings.fovSetting;
	}

	public static double getScale() {
		return scale;
	}

	public static double getMagnitudeGain() {
		return magnitudeGain;
	}

	public static double getExposureGain() {
		return Math.pow(2.0D, virtualExposure);
	}

	/**
	 * Magnitudes an exposure adds to the system bodies. The background catalog loses the same
	 * amount from its limit, so fainter stars drop out first.
	 */
	public static double getExposureMagnitudeGain() {
		return virtualExposure * EXPOSURE_MAGNITUDES_PER_EV;
	}

	/**
	 * Brightness factor for the background while a virtual exposure is set: 2^(-EV). The game
	 * deliberately darkens the sky as the exposure rises so the system bodies stand out.
	 */
	public static double getBackgroundExposure() {
		return Math.pow(2.0D, -virtualExposure);
	}
}
