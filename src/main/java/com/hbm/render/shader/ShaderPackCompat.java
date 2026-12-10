package com.hbm.render.shader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Predicate;

import com.hbm.main.MainRegistry;
import com.hbm.render.util.ObservatoryCamera;
import com.hbm.util.Compat;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.OpenGlHelper;

/**
 * COMPAT(Angelica): shared client helper for running renderers under an Iris shaderpack.
 *
 * The Iris API is reached through reflection only, so there is no compile dependency on Angelica
 * and no Angelica class is referenced by name anywhere else. Without Angelica every call is just a
 * field read that returns false.
 */
@SideOnly(Side.CLIENT)
public final class ShaderPackCompat {

	// Angelica's 32 block default cuts TESR shadows too close, 64 is a compromise: the pack's terrain shadows reach 128, but every machine in range is drawn again in the shadow pass.
	private static final int SHADOW_TILE_ENTITY_DISTANCE = 64;

	private static boolean resolved;
	private static Object irisApi;
	private static Method shaderPackInUse;
	private static Method renderingShadowPass;
	private static Field shadowTileEntityMaxDistance;
	private static boolean shadowDistanceRaised;

	private ShaderPackCompat() { }

	private static void resolve() {
		if(resolved) return;
		resolved = true;
		if(!Compat.isModLoaded(Compat.MOD_ANG)) return;

		try {
			// COMPAT(Angelica): look up the Iris API once through reflection, no compile dependency
			Class<?> cls = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			irisApi = cls.getMethod("getInstance").invoke(null);
			shaderPackInUse = cls.getMethod("isShaderPackInUse");
			renderingShadowPass = cls.getMethod("isRenderingShadowPass");
		} catch(Throwable t) {
			shaderPackInUse = null;
			renderingShadowPass = null;
			MainRegistry.logger.error("Failed to access the Angelica shaderpack API, shaderpack fixes are disabled", t);
		}

		try {
			// COMPAT(Angelica): cache the shadow-pass tile entity distance cap field once
			shadowTileEntityMaxDistance = Class.forName("com.gtnewhorizons.angelica.config.AngelicaConfig").getField("shadowTileEntityMaxDistance");
		} catch(Throwable t) {
			shadowTileEntityMaxDistance = null;
			MainRegistry.logger.error("Failed to access the Angelica shadow tile entity distance config, the shadow distance fix is disabled", t);
		}

		try {
			// COMPAT(Angelica): under a shaderpack the hand is drawn in Angelica's own pass, so register a listener on its bus that cancels the hand while the observatory is active
			Class<?> eventClass = Class.forName("com.gtnewhorizons.angelica.event.RenderHandEvent");
			Object bus = eventClass.getField("BUS").get(null);
			Class<?> busClass = Class.forName("com.gtnewhorizons.angelica.shadow.net.minecraftforge.eventbus.api.bus.CancellableEventBus");
			Predicate<Object> cancelHand = event -> ObservatoryCamera.isActive();
			busClass.getMethod("addListener", Predicate.class).invoke(bus, cancelHand);
		} catch(Throwable t) {
			MainRegistry.logger.error("Failed to register the Angelica render hand listener, the observatory hand fix is disabled", t);
		}
	}

	private static boolean invoke(Method method) {
		if(method == null) return false;

		try {
			return (Boolean) method.invoke(irisApi);
		} catch(Throwable t) {
			shaderPackInUse = null;
			renderingShadowPass = null;
			MainRegistry.logger.error("Failed to query the Angelica shaderpack state, shaderpack fixes are disabled", t);
			return false;
		}
	}

	/** Returns true while an Iris shaderpack is in use. */
	public static boolean isShaderPackInUse() {
		resolve();
		return invoke(shaderPackInUse);
	}

	/** Returns true while Angelica draws the shadow map. */
	public static boolean isShadowPass() {
		resolve();
		return invoke(renderingShadowPass);
	}

	/** Sets the lightmap to 240, 240 so the draw is treated as glowing, only while a shaderpack is in use. */
	public static void setGlowLightmap() {
		// COMPAT(Angelica): the pack draws lightmap 240, 240 unlit, so glowing parts stay bright
		if(isShaderPackInUse()) OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
	}

	/**
	 * Raises Angelica's shadow-pass tile entity distance cap to 64 blocks.
	 *
	 * COMPAT(Angelica): the 32 block default cuts TESR shadows too close. 64 is a compromise: the
	 * pack's terrain shadows reach 128, but every machine in range is drawn again in the shadow pass.
	 */
	public static void raiseShadowTileEntityDistance() {
		resolve();
		if(shadowTileEntityMaxDistance == null) return;

		try {
			int distance = shadowTileEntityMaxDistance.getInt(null);
			if(distance < SHADOW_TILE_ENTITY_DISTANCE) {
				shadowTileEntityMaxDistance.setInt(null, SHADOW_TILE_ENTITY_DISTANCE);
				if(!shadowDistanceRaised) {
					shadowDistanceRaised = true;
					MainRegistry.logger.info("Raised Angelica's shadow tile entity distance from {} to {} while a shaderpack is in use", distance, SHADOW_TILE_ENTITY_DISTANCE);
				}
			}
		} catch(Throwable t) {
			shadowTileEntityMaxDistance = null;
			MainRegistry.logger.error("Failed to raise the Angelica shadow tile entity distance, the shadow distance fix is disabled", t);
		}
	}
}
