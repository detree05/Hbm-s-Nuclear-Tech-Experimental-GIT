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

	private static double scale = 1.0D;
	private static double magnitudeGain = 0.0D;

	private SkyView() {
	}

	/**
	 * Uses the game's own FOV, so the point sprite floor follows the FOV/zoom of the screen. The scale
	 * is relative to the player's configured FOV: 1 at normal view and below 1 only when zoomed in.
	 */
	public static void update(float partialTicks) {
		double fov = getFov(partialTicks);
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
}
