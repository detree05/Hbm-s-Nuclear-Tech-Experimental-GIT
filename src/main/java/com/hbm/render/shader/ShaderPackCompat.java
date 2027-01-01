package com.hbm.render.shader;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;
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

	// cos 1 degree: Angelica's light must point within a degree of the pack's sun, or its opposite at night.
	private static final double SHADOW_CULLING_COS = 0.99985D;

	private static boolean resolved;
	private static MethodHandle shaderPackInUse;
	private static MethodHandle renderingShadowPass;
	private static Field shadowTileEntityMaxDistance;
	private static boolean shadowDistanceRaised;

	private static boolean shadowCullingResolved;
	private static boolean shadowCullingDisabled;
	private static Method getPipelineManager;
	private static Method getPipelineNullable;
	private static Class<?> deferredPipeline;
	private static Field shadowRendererField;
	private static Field shadowCelestialUniforms;
	private static Field celestialSunPathRotation;
	private static Method getShadowLightPositionInWorldSpace;
	private static Field shadowPackCullingState;
	private static Object advancedCullingState;
	private static Field lightX;
	private static Field lightY;
	private static Field lightZ;
	private static Method celeritasGetInstance;
	private static Method celeritasGetRenderSectionManager;
	private static Method markShadowGraphDirty;

	private static Object lastShadowRenderer;
	private static Object originalCullingState;
	private static float originalSunPathRotation;
	private static boolean shadowCullingAligned;

	// colortex7 of the mod's pack, see final.fsh
	private static final int CLOUD_TARGET = 7;

	private static boolean cloudTargetFailed;
	private static Object cloudPipeline;
	private static Object cloudRenderTarget;
	private static Method getFlippedAfterTranslucent;
	private static Method getMainTexture;
	private static Method getAltTexture;

	private ShaderPackCompat() { }

	private static void resolve() {
		if(resolved) return;
		resolved = true;
		if(!Compat.isModLoaded(Compat.MOD_ANG)) return;

		try {
			// COMPAT(Angelica): look up the Iris API once through reflection, no compile dependency
			Class<?> cls = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object api = cls.getMethod("getInstance").invoke(null);
			MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			shaderPackInUse = lookup.unreflect(cls.getMethod("isShaderPackInUse")).bindTo(api);
			renderingShadowPass = lookup.unreflect(cls.getMethod("isRenderingShadowPass")).bindTo(api);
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

	private static void resolveShadowCulling() {
		if(shadowCullingResolved) return;
		shadowCullingResolved = true;

		try {
			// COMPAT(Angelica): reach Angelica's shadow culling and light only through reflection, no compile dependency
			getPipelineManager = Class.forName("net.coderbot.iris.Iris").getMethod("getPipelineManager");
			getPipelineNullable = Class.forName("net.coderbot.iris.pipeline.PipelineManager").getMethod("getPipelineNullable");
			deferredPipeline = Class.forName("net.coderbot.iris.pipeline.DeferredWorldRenderingPipeline");
			// COMPAT(Angelica): read the private field directly, the getter for it only exists in 2.2.51 and the field is in both 2.1.60 and 2.2.51
			shadowRendererField = deferredPipeline.getDeclaredField("shadowRenderer");
			shadowRendererField.setAccessible(true);
			Class<?> shadowRenderer = Class.forName("net.coderbot.iris.pipeline.ShadowRenderer");
			shadowCelestialUniforms = shadowRenderer.getDeclaredField("celestialUniforms");
			shadowCelestialUniforms.setAccessible(true);
			shadowPackCullingState = shadowRenderer.getDeclaredField("packCullingState");
			shadowPackCullingState.setAccessible(true);
			Class<?> celestialUniforms = Class.forName("net.coderbot.iris.uniforms.CelestialUniforms");
			celestialSunPathRotation = celestialUniforms.getDeclaredField("sunPathRotation");
			celestialSunPathRotation.setAccessible(true);
			getShadowLightPositionInWorldSpace = celestialUniforms.getMethod("getShadowLightPositionInWorldSpace");
			advancedCullingState = Class.forName("net.coderbot.iris.shaderpack.ShadowCullState").getField("ADVANCED").get(null);
			Class<?> light = Class.forName("org.joml.Vector4f");
			lightX = light.getField("x");
			lightY = light.getField("y");
			lightZ = light.getField("z");
			Class<?> celeritas = Class.forName("com.gtnewhorizons.angelica.rendering.celeritas.CeleritasWorldRenderer");
			celeritasGetInstance = celeritas.getMethod("getInstanceOrNull");
			celeritasGetRenderSectionManager = celeritas.getMethod("getRenderSectionManager");
			markShadowGraphDirty = Class.forName("com.gtnewhorizons.angelica.rendering.celeritas.AngelicaRenderSectionManager").getMethod("markShadowGraphDirty");
		} catch(Throwable t) {
			shadowCullingDisabled = true;
			MainRegistry.logger.warn("Failed to access Angelica's advanced shadow culling, shadow culling stays distance-only", t);
		}
	}

	/**
	 * COMPAT(DistantHorizons): called by the Distant Horizons fork (NtmFarEffectRenderer, by reflection) for what it
	 * draws after the pack. Returns the GL id of the texture with the soft clouds of this frame, R alpha and G mean
	 * distance in blocks, or 0 when the mod's own pack is not in use.
	 */
	public static int getSoftCloudTexture() {
		if(cloudTargetFailed || !isShaderPackInUse()) return 0;
		resolveShadowCulling();

		try {
			// COMPAT(Angelica): render targets are private to the pipeline, which is rebuilt on every pack or option change
			Object pipeline = getPipelineNullable.invoke(getPipelineManager.invoke(null));
			if(pipeline != cloudPipeline) {
				cloudPipeline = pipeline;
				cloudRenderTarget = findCloudRenderTarget(pipeline);
			}
			if(cloudRenderTarget == null) return 0;

			boolean flipped = ((Set<?>) getFlippedAfterTranslucent.invoke(pipeline)).contains(CLOUD_TARGET);
			return (int) (flipped ? getAltTexture : getMainTexture).invoke(cloudRenderTarget);
		} catch(Throwable t) {
			cloudTargetFailed = true;
			MainRegistry.logger.error("Failed to access the shaderpack's cloud texture, far effects are drawn over its clouds", t);
			return 0;
		}
	}

	/** Returns null unless the pack is the mod's: other packs keep something else in this target. */
	private static Object findCloudRenderTarget(Object pipeline) throws Exception {
		Optional<?> pack = (Optional<?>) getPipelineManager.getDeclaringClass().getMethod("getCurrentPack").invoke(null);
		if(pipeline == null || !pack.isPresent()) return null;
		Object options = pack.get().getClass().getMethod("getShaderPackOptions").invoke(pack.get());
		Object optionSet = options.getClass().getMethod("getOptionSet").invoke(options);
		if(!(boolean) optionSet.getClass().getMethod("isBooleanOption", String.class).invoke(optionSet, "SOFT_CLOUDS")) return null;

		Field renderTargets = pipeline.getClass().getDeclaredField("renderTargets");
		renderTargets.setAccessible(true);
		Object targets = renderTargets.get(pipeline);
		Object target = targets.getClass().getMethod("get", int.class).invoke(targets, CLOUD_TARGET);
		getFlippedAfterTranslucent = pipeline.getClass().getMethod("getFlippedAfterTranslucent");
		getMainTexture = target.getClass().getMethod("getMainTexture");
		getAltTexture = target.getClass().getMethod("getAltTexture");
		return target;
	}

	private static boolean invoke(MethodHandle handle) {
		if(handle == null) return false;

		try {
			return (boolean) handle.invokeExact();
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

	/**
	 * Turns on Angelica's advanced shadow culling while her light points along the pack's sun.
	 *
	 * COMPAT(Angelica): the pack aims the shadow map along this mod's sun (SkyTargets.getStarDirection),
	 * so Angelica may only cull casters by distance unless her light is made to match. The pack keeps
	 * shadow.culling=false as the fallback, which is also what happens when these members are missing.
	 */
	public static void alignShadowCulling(double[] sun, double tilt) {
		resolveShadowCulling();
		if(shadowCullingDisabled) return;

		try {
			Object pipelineManager = getPipelineManager.invoke(null);
			Object pipeline = getPipelineNullable.invoke(pipelineManager);
			if(!deferredPipeline.isInstance(pipeline)) return;
			Object renderer = shadowRendererField.get(pipeline);
			if(renderer == null) return;

			Object uniforms = shadowCelestialUniforms.get(renderer);
			if(renderer != lastShadowRenderer) {
				lastShadowRenderer = renderer;
				originalCullingState = shadowPackCullingState.get(renderer);
				originalSunPathRotation = celestialSunPathRotation.getFloat(uniforms);
				shadowCullingAligned = false;
			}

			boolean matched = tryShadowTilt(uniforms, (float)tilt, sun);
			if(!matched && tilt != 0.0D) matched = tryShadowTilt(uniforms, (float)-tilt, sun);

			if(matched) {
				if(!shadowCullingAligned) {
					setShadowCulling(renderer, advancedCullingState);
					shadowCullingAligned = true;
				}
			} else {
				celestialSunPathRotation.setFloat(uniforms, originalSunPathRotation);
				if(shadowCullingAligned) {
					setShadowCulling(renderer, originalCullingState);
					shadowCullingAligned = false;
				}
			}
		} catch(Throwable t) {
			shadowCullingDisabled = true;
			shadowCullingAligned = false;
			MainRegistry.logger.error("Failed to align Angelica's shadow light, shadow culling stays distance-only", t);
		}
	}

	/** Returns true while Angelica's advanced shadow culling is on for the current renderer. */
	public static boolean isShadowCullingAligned() {
		return shadowCullingAligned;
	}

	private static boolean tryShadowTilt(Object uniforms, float tilt, double[] sun) throws Exception {
		celestialSunPathRotation.setFloat(uniforms, tilt);
		Object light = getShadowLightPositionInWorldSpace.invoke(uniforms);
		double x = lightX.getFloat(light);
		double y = lightY.getFloat(light);
		double z = lightZ.getFloat(light);
		double length = Math.sqrt(x * x + y * y + z * z);
		if(length == 0.0D) return false;
		double dot = (x * sun[0] + y * sun[1] + z * sun[2]) / length;
		return Math.abs(dot) >= SHADOW_CULLING_COS;
	}

	private static void setShadowCulling(Object renderer, Object state) throws Exception {
		shadowPackCullingState.set(renderer, state);
		Object celeritas = celeritasGetInstance.invoke(null);
		if(celeritas == null) return;
		Object sectionManager = celeritasGetRenderSectionManager.invoke(celeritas);
		if(sectionManager == null) return;
		markShadowGraphDirty.invoke(sectionManager);
	}
}
