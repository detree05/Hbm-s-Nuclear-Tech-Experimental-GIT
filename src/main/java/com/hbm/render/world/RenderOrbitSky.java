package com.hbm.render.world;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.OrbitalMechanics.AstroMetric;
import com.hbm.dim.SkyFrameState;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.state.StarRingsClient;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.lib.Library;
import com.hbm.lib.RefStrings;
import com.hbm.main.ResourceManager;
import com.hbm.render.shader.Shader;
import com.hbm.render.shader.ShaderManager;
import com.hbm.render.util.RenderUtil;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.render.world.sky.SkyView;
import com.hbm.render.world.sky.StarFieldRenderer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

/**
 * Sky of the orbit dimension: stars, the sun with its corona and the celestial bodies as seen from a
 * station, drawn with the shared celestial sky passes. There is no sky dome, sunset, ground or void.
 *
 * All data comes from {@link SkyFrameState}, which fills the frame from the client's station.
 */
@SideOnly(Side.CLIENT)
public class RenderOrbitSky extends RenderCelestialSky {

	// Fraction of the real destination size the tunnel hole ends the FTL leg at
	private static final double DESTINATION_HOLE_END_SCALE = 0.1D;

	private static final ResourceLocation starfield = new ResourceLocation(RefStrings.MODID, "textures/misc/space/starfield.png");
	private static final ResourceLocation ittyfield = new ResourceLocation(RefStrings.MODID, "textures/misc/space/ittyfield.png");
	private static final ResourceLocation flare = new ResourceLocation(RefStrings.MODID, "textures/misc/space/flare.png");
	private static final ResourceLocation nightTexture = new ResourceLocation(RefStrings.MODID, "textures/misc/space/night.png");

	// Each must fade to zero alpha before the edge or the quad shows. Not parallel to the palette.
	private static final ResourceLocation[] nebulae = new ResourceLocation[] {
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/nebula.png"),
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/nebula2.png"),
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/nebula3.png"),
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/nebula4.png"),
	};

	// A white texture takes its colour from here; tint a pre-coloured one with white instead.
	private static final float[][] NEBULA_PALETTE = new float[][] {
		{0.42F, 0.50F, 0.95F}, // blue
		{0.62F, 0.38F, 0.92F}, // violet
		{0.85F, 0.35F, 0.80F}, // magenta
		{0.30F, 0.65F, 0.88F}, // cyan
		{0.90F, 0.42F, 0.45F}, // rose
		{0.45F, 0.72F, 0.70F}, // teal
	};

	// bubble.obj is a spindle down X, so +X is forward and everything closes in along it.
	// Sky zFar is renderDistanceChunks * 32, only 256 at RD 8 - distances here must stay inside that.
	private static final double NEBULA_CYCLE = 9000.0D;
	private static final int NEBULA_BANKS = 4;
	private static final double NEBULA_FAR = 220.0D;
	private static final double NEBULA_NEAR = -60.0D;
	private static final double NEBULA_SIZE = 130.0D;
	private static final double NEBULA_SPREAD = 45.0D;
	private static final double NEBULA_TWOTONE = 0.5D;

	private static final float[][] STAR_PALETTE = new float[][] {
		{0.55F, 0.70F, 1.00F}, // blue
		{0.72F, 0.83F, 1.00F}, // blue-white
		{1.00F, 1.00F, 1.00F}, // white
		{1.00F, 0.95F, 0.80F}, // yellow-white
		{1.00F, 0.80F, 0.55F}, // orange
		{1.00F, 0.58F, 0.40F}, // red
	};

	private static final int PASSING_STARS = 5;
	private static final double PASSING_CYCLE = 7000.0D;
	private static final double PASSING_FAR = 230.0D;
	private static final double PASSING_NEAR = -60.0D; // carries on past us, so they genuinely sweep by
	private static final double PASSING_SPREAD = 190.0D; // wide, so they clear out sideways instead of looming

	private static final double STAR_DISTANCE = 200.0D;

	// The Hubble crossfades Kerr from the ordinary catalog point into a seeing-limited smudge
	// across this zoom range, so neither its brightness nor its size pops at any point
	private static final double KERR_SMUDGE_FADE_START_ZOOM = 30.0D;
	private static final double KERR_SMUDGE_FADE_END_ZOOM = 90.0D;

	// Zoom at which the settled smudge reaches this base size; it grows from the point's
	// apparent size at the start of the fade to this law by the end
	private static final double KERR_SMUDGE_MIN_ZOOM = 50.0D;
	private static final double KERR_SMUDGE_BASE_EXTENT = 1.3D;

	private static final Shader KERR_SMUDGE_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/kerr_smudge.frag"));

	private static final FloatBuffer fogColor = BufferUtils.createFloatBuffer(16);
	private static final List<AstroMetric> destinationMetrics = new ArrayList<AstroMetric>();

	@Override
	protected double getMaxApparentSize() {
		return SolarSystem.MAX_APPARENT_SIZE_ORBIT;
	}

	@Override
	protected CelestialBody getOrbitedBody(SkyFrameState frame) {
		return frame.getBody();
	}

	@Override
	protected double getSunInclination(SkyFrameState frame) {
		return frame.getSunInclination();
	}

	@Override
	public void render(float partialTicks, WorldClient world, Minecraft mc) {
		if(!(world.provider instanceof WorldProviderOrbit)) return;
		pushCameraCenteredMatrix();
		SkyTargets.beginFrame();

		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		OrbitalStation station = OrbitalStation.clientStation;
		if(body == null || station == null || station.orbiting == null) {
			GL11.glPopMatrix();
			return;
		}

		// A crew capsule in transit drives the sky from its own route, not from the station
		boolean transit = frame.isTransitOverride();

		SkyView.update(partialTicks);

		boolean cullWasOn = GL11.glIsEnabled(GL11.GL_CULL_FACE);

		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_TEXTURE_2D);

		GL11.glEnable(GL11.GL_BLEND);
		RenderHelper.disableStandardItemLighting();

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

		// The body we left, kept through ARRIVING so the tear can close onto the new system
		CelestialBody lastBody = frame.getLastBody();

		if(!transit && station.state == StationState.FTL) {
			renderStarfield(partialTicks, world, mc);
		} else if(!transit && station.isWarping()) {
			double unscaled = station.getUnscaledProgress(partialTicks);
			double slicePosition = unscaled * 400 - 200;
			renderSliced(partialTicks, world, mc, 1, slicePosition, unscaled, true, 1.0D);
		} else if(!transit && lastBody != null && station.state == StationState.ARRIVING) {
			// The tear has to be gone well before the sky finishes swinging round
			double unscaled = station.getUnscaledProgress(partialTicks);
			double closing = Math.min(1.0D, unscaled / 0.3D);
			if(closing >= 1.0D) {
				renderOrbit(partialTicks, world, mc);
			} else {
				double slicePosition = closing * 400 - 200;
				// The stretched orbit view cannot show the sun on the tunnel axis, so draw it
				// after the tunnel at the size the destination hole ends the jump with
				double sunScale = lerp(DESTINATION_HOLE_END_SCALE, 1.0D, Library.smoothstep(closing, 0.0D, 1.0D));
				renderSliced(partialTicks, world, mc, -1, -slicePosition, 1 - closing, false, sunScale);
			}
		} else {
			renderOrbit(partialTicks, world, mc);
		}

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_FOG);

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glDepthMask(true);

		// the warp passes leave the cull face and the additive blend func behind
		if(cullWasOn) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glPopMatrix();
	}

	/**
	 * Draws the orbit sky for a virtual observer, such as the Hubble telescope, with no physical
	 * station. The caller must have set {@link SkyFrameState#setVirtualOrbit(CelestialBody, SkyFrameState.FrozenTime)}.
	 */
	public void renderVirtual(float partialTicks, WorldClient world, Minecraft mc) {
		SkyTargets.beginFrame();
		SkyView.update(partialTicks);

		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_TEXTURE_2D);

		GL11.glEnable(GL11.GL_BLEND);
		RenderHelper.disableStandardItemLighting();

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

		renderOrbit(partialTicks, world, mc);
	}

	@Override
	protected void renderDistantStar(float partialTicks, WorldClient world, CelestialBody star, SolarSystem.DistantStar distantStar, float starBrightness) {
		if(SkyFrameState.isVirtualOrbit()) {
			// The distant star is drawn by the star pass but not reported there, so the Hubble reticle can aim at it
			CelestialBody other = SolarSystem.getOtherStar(star);
			if(other != null) {
				SkyTargets.report(SkyTargets.starId(other), 1.0F);
			}

			// Only Kerr, and only through the telescope with the shader available, is resolved into a blurred image
			if(star == SolarSystem.kerbol && KERR_SMUDGE_SHADER.isLoaded() && ShaderManager.enableShaders) {
				double zoom = 1.0D / SkyView.getScale();
				float crossfade = (float)Library.smoothstep(zoom, KERR_SMUDGE_FADE_START_ZOOM, KERR_SMUDGE_FADE_END_ZOOM);

				if(crossfade > 0.0F) {
					if(crossfade < 1.0F) renderDistantStarPoint(distantStar, starBrightness, 1.0F - crossfade);
					renderKerrSmudge(world, partialTicks, distantStar, starBrightness, zoom, crossfade);
					return;
				}
			}
		}

		super.renderDistantStar(partialTicks, world, star, distantStar, starBrightness);
	}

	// A camera-facing quad in the star pass transform, so it sits exactly where the point would
	private void renderKerrSmudge(WorldClient world, float partialTicks, SolarSystem.DistantStar distantStar, float starBrightness, double zoom, float crossfade) {
		Tessellator tessellator = Tessellator.instance;

		double growth = Math.sqrt(zoom / KERR_SMUDGE_MIN_ZOOM);
		double settledExtent = KERR_SMUDGE_BASE_EXTENT * growth / zoom;
		double pointExtent = StarFieldRenderer.getPointExtent(SkyView.getScale());
		double extent = pointExtent + (settledExtent - pointExtent) * crossfade;

		double baseIntensity = Math.max(0.65F, starBrightness);
		float intensity = (float) Math.min(1.0D, baseIntensity * SkyView.getExposureGain() * crossfade);

		boolean cullWasOn = GL11.glIsEnabled(GL11.GL_CULL_FACE);

		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

		KERR_SMUDGE_SHADER.use();
		KERR_SMUDGE_SHADER.setUniform1f("intensity", intensity);
		KERR_SMUDGE_SHADER.setUniform1f("iTime", (float) SkyFrameState.getWorldTicks(world, partialTicks) / 20.0F);
		KERR_SMUDGE_SHADER.setUniform3f("tint", distantStar.color[0], distantStar.color[1], distantStar.color[2]);

		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(-extent, SolarSystem.SKY_DISTANCE, -extent, 0.0D, 0.0D);
		tessellator.addVertexWithUV(extent, SolarSystem.SKY_DISTANCE, -extent, 1.0D, 0.0D);
		tessellator.addVertexWithUV(extent, SolarSystem.SKY_DISTANCE, extent, 1.0D, 1.0D);
		tessellator.addVertexWithUV(-extent, SolarSystem.SKY_DISTANCE, extent, 0.0D, 1.0D);
		tessellator.draw();

		KERR_SMUDGE_SHADER.stop();

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		if(cullWasOn) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
	}

	private void renderOrbit(float partialTicks, WorldClient world, Minecraft mc) {
		renderOrbit(partialTicks, world, mc, true);
	}

	private void renderOrbit(float partialTicks, WorldClient world, Minecraft mc, boolean drawBodies) {
		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		if(body == null) return;

		float starBrightness = getStarBrightness(partialTicks, world, frame);

		renderStars(partialTicks, world, mc, starBrightness, 1.0F, frame.getStarFieldAngle(), OrbitalMechanics.ORBITAL_TILT, body.getStar());

		if(drawBodies) {
			renderOrbitBodies(partialTicks, world, mc, frame, true, true, 1.0D);
		}
	}

	// A virtual observer or a capsule in transit uses the orbit rules, not the surface
	// world's day/night star brightness
	private float getStarBrightness(float partialTicks, WorldClient world, SkyFrameState frame) {
		if(frame.getVirtualOrbitBody() == null && !frame.isTransitOverride()) return world.getStarBrightness(partialTicks);

		return WorldProviderOrbit.getStarBrightness((float) frame.getStarDistanceKm(), frame.getEclipseAmount());
	}

	// Draws the frame's sun and/or celestial bodies with renderOrbit's transform. Shared so the
	// separate tunnel handoff cannot drift away from the plain orbit pass.
	private void renderOrbitBodies(float partialTicks, WorldClient world, Minecraft mc, SkyFrameState frame, boolean drawSun, boolean drawCelestials, double sunSizeScale) {
		CelestialBody body = frame.getBody();
		if(body == null) return;

		float solarAngle = frame.getTravelSolarAngle();

		GL11.glPushMatrix();
		{
			GL11.glRotatef(OrbitalMechanics.ORBITAL_TILT, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
			GL11.glRotatef(solarAngle * 360.0F, 1.0F, 0.0F, 0.0F);
			// Hold the arrival sun on the tunnel axis as a whole-sky roll, so the planets and
			// their lit limbs keep their real positions relative to it
			GL11.glRotated(frame.getArrivalHoldRoll(), 0.0, 0.0, 1.0);

			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

			if(drawSun) {
				float celestialPhase = (1 - (solarAngle + 0.5F) % 1) * 2 - 1;

				// Sun size is already lerped between both orbits by the frame
				double sunSize = frame.getSunSize() * SolarSystem.SUN_RENDER_SCALE * sunSizeScale * StarRingsClient.getRingShrink(body.getStar());
				double coronaSize = sunSize * (3 - Library.smoothstep(Math.abs(celestialPhase), 0.7, 0.8));

				GL11.glPushMatrix();
				{
					GL11.glRotated(getSunInclination(frame), 0.0, 0.0, 1.0);
					renderStarRings(partialTicks, world, body.getStar(), null, sunSize, null, 1.0F, -1);
					renderSun(partialTicks, world, mc, body.getStar(), null, sunSize, coronaSize, 1.0F, 1.0F, 1.0F, 0.0F, getSunInclination(frame), frame.getStarAzimuth());
					renderStarRings(partialTicks, world, body.getStar(), null, sunSize, null, 1.0F, 1);
				}
				GL11.glPopMatrix();
			}

			if(drawCelestials) {
				// No atmosphere and therefore no daylight: stars and disks are always fully visible
				renderCelestials(world, mc, frame, partialTicks, Vec3.createVectorHelper(0, 0, 0), 1.0F, 1.0F, 1.0F, 0.0F);
			}
		}
		GL11.glPopMatrix();
	}

	private void renderSliced(float partialTicks, WorldClient world, Minecraft mc, double normal, double slicePosition, double stretch, boolean drawSunInside, double separateSunScale) {
		// Inner orbits draw no starfield, which left the warp tearing open against pure black
		float starBrightness = world.getStarBrightness(partialTicks);
		if(starBrightness < 0.5F) renderNightBackdrop(mc, 0.75F * (1.0F - starBrightness * 2.0F) * (float) stretch);

		GL11.glPushMatrix();
		{
			GL11.glScaled(stretch * 4 + 1, 1, 1);
			renderOrbit(partialTicks, world, mc, drawSunInside);
		}
		GL11.glPopMatrix();

		RenderUtil.setClip(normal, 0, 0, slicePosition);

		renderStarfield(partialTicks, world, mc);

		RenderUtil.clearClip();

		// The tear closing onto the destination: the sun sits on +X past the sky far plane when
		// stretched, so draw it plainly on top of the finished tunnel at the hole's end size
		if(!drawSunInside) {
			SkyFrameState frame = SkyFrameState.get(world, partialTicks);

			renderOrbitBodies(partialTicks, world, mc, frame, true, false, separateSunScale);

			// The planets belong on the orbit side of the tear only, so the destination sun stays
			// visible through the tunnel half that is not drawn
			RenderUtil.setClip(-normal, 0, 0, -slicePosition);
			renderOrbitBodies(partialTicks, world, mc, frame, false, true, 1.0D);
			RenderUtil.clearClip();
		}
	}

	private void renderStarfield(float partialTicks, WorldClient world, Minecraft mc) {
		float backgroundExposure = (float) SkyView.getBackgroundExposure();

		GL11.glPushMatrix();
		{
			GL11.glColor3f(0, 0, 0);
			GL11.glDisable(GL11.GL_TEXTURE_2D);
			GL11.glDisable(GL11.GL_BLEND);

			ResourceManager.bubble.renderAll();

			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glEnable(GL11.GL_BLEND);

			renderNightBackdrop(mc, 0.75F);

			// Unfogged deliberately - the tunnel fog is tuned for the spindle at ~40 units and
			// wipes out anything standing off at 100+. These carry their own distance fade.
			renderNebula(mc);
			renderPassingStars(mc);
			renderDestinationStar(partialTicks, world, mc);

			GL11.glEnable(GL11.GL_FOG);
			GL11.glPushAttrib(GL11.GL_FOG_BIT);
			{
				GL11.glFogf(GL11.GL_FOG_START, 50.0F);
				GL11.glFogf(GL11.GL_FOG_END, 200.0F);

				fogColor.clear();
				fogColor.put(0.02F).put(0.02F).put(0.05F).put(1.0F);
				fogColor.flip();
				GL11.glFog(GL11.GL_FOG_COLOR, fogColor);

				OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

				GL11.glMatrixMode(GL11.GL_TEXTURE);

				GL11.glPushMatrix();
				{
					GL11.glTranslated(((double)System.currentTimeMillis() * 0.0001) % 1, ((double)System.currentTimeMillis() * 0.0014) % 1, 0);
					GL11.glScalef(8.0F, 4.0F, 1.0F);

					mc.renderEngine.bindTexture(starfield);

					GL11.glColor3f(0.85F * backgroundExposure, 0.92F * backgroundExposure, 1.0F * backgroundExposure);
					ResourceManager.bubble.renderAll();

					GL11.glTranslated(Math.sin(System.currentTimeMillis() * 0.001) * 0.004, 0.005, 0);

					GL11.glColor3f(0.35F * backgroundExposure, 0.55F * backgroundExposure, 0.95F * backgroundExposure);
					ResourceManager.bubble.renderAll();
				}
				GL11.glPopMatrix();

				GL11.glMatrixMode(GL11.GL_MODELVIEW);

				GL11.glScaled(1.25, 0.75, 1.5);

				GL11.glMatrixMode(GL11.GL_TEXTURE);

				GL11.glPushMatrix();
				{
					mc.renderEngine.bindTexture(ittyfield);

					GL11.glTranslated(Math.sin(System.currentTimeMillis() * 0.0001) * 3, ((double)System.currentTimeMillis() * 0.0004) % 1, 0);
					GL11.glScalef(8.0F, 4.0F, 1.0F);

					GL11.glColor3f(0.7F * backgroundExposure, 0.85F * backgroundExposure, 1.0F * backgroundExposure);
					ResourceManager.bubble.renderAll();

					GL11.glTranslated(Math.sin(System.currentTimeMillis() * 0.001) * 0.002, 0.001, 0);

					GL11.glColor3f(0.3F * backgroundExposure, 0.5F * backgroundExposure, 0.9F * backgroundExposure);
					ResourceManager.bubble.renderAll();
				}
				GL11.glPopMatrix();

				GL11.glMatrixMode(GL11.GL_MODELVIEW);
			}
			GL11.glPopAttrib();
			GL11.glDisable(GL11.GL_FOG);
		}
		GL11.glPopMatrix();
	}

	// Salts let one seed drive every property of a bank without them correlating
	private static double hash01(long seed, int salt) {
		long h = seed * 6364136223846793005L + salt * 1442695040888963407L;
		h ^= h >>> 33;
		h *= 0xff51afd7ed558ccdL;
		h ^= h >>> 33;
		return (double)(h >>> 11) / (double)(1L << 53);
	}

	private static int pick(long seed, int salt, int length) {
		int i = (int)(hash01(seed, salt) * length);
		return i >= length ? length - 1 : i;
	}

	private void renderPassingStars(Minecraft mc) {
		Tessellator tessellator = Tessellator.instance;
		float backgroundExposure = (float) SkyView.getBackgroundExposure();
		double now = (double)System.currentTimeMillis() / PASSING_CYCLE;

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glDisable(GL11.GL_CULL_FACE);

		// pass 0 is the flare glow, pass 1 the disc inside it; batched so each texture binds once
		for(int pass = 0; pass < 2; pass++) {
			mc.renderEngine.bindTexture(pass == 0 ? flare : STAR_TEXTURE);

			for(int i = 0; i < PASSING_STARS; i++) {
				double cycle = now + (double)i / PASSING_STARS;
				int index = (int)Math.floor(cycle);
				double u = cycle - index;

				// holds most of the way past, only dropping once it is off to the side and behind
				float alpha = (float)(Library.smoothstep(u, 0.0D, 0.22D) * (1.0D - Library.smoothstep(u, 0.70D, 0.94D))) * backgroundExposure;
				if(alpha < 0.01F) continue;

				long seed = (long)index * 6364136223846793005L + i * 2654435761L;

				double x = PASSING_FAR + (PASSING_NEAR - PASSING_FAR) * u;
				double angle = hash01(seed, 1) * Math.PI * 2.0D;

				double radius = hash01(seed, 2);
				radius = (0.12D + 0.88D * radius * radius) * PASSING_SPREAD;

				double oy = Math.sin(angle) * radius;
				double oz = Math.cos(angle) * radius;
				double size = 1.2D + hash01(seed, 3) * 1.8D; // small, so they read as distant suns rather than nearby lamps

				float[] c = STAR_PALETTE[pick(seed, 4, STAR_PALETTE.length)];

				if(pass == 0) {
					GL11.glColor4f(c[0], c[1], c[2], alpha * 0.8F);
				} else {
					GL11.glColor4f(c[0] * 0.35F + 0.65F, c[1] * 0.35F + 0.65F, c[2] * 0.35F + 0.65F, alpha);
				}

				double s = pass == 0 ? size : size * 0.4D; // disc sits well inside the flare

				GL11.glPushMatrix();
				{
					GL11.glTranslated(x, oy, oz);
					faceCamera(x, oy, oz);

					renderFacingQuad(tessellator, 0.0D, s);
				}
				GL11.glPopMatrix();
			}
		}

		GL11.glEnable(GL11.GL_CULL_FACE);
	}

	// Swing the quad round so its face is square to the camera. Without this you catch them edge-on
	// on the way past and the illusion collapses into what it actually is, a flat sheet.
	// Rotates (1,0,0) onto the direction of the quad's own position, about the axis perpendicular to both.
	private void faceCamera(double x, double y, double z) {
		double length = Math.sqrt(x * x + y * y + z * z);
		if(length < 1.0E-4D) return;

		// cross((1,0,0), position) - vanishes when the quad is already dead ahead, where it needs no turn
		double axisY = -z;
		double axisZ = y;
		if(axisY * axisY + axisZ * axisZ < 1.0E-8D) return;

		double cos = x / length;
		cos = cos < -1.0D ? -1.0D : (cos > 1.0D ? 1.0D : cos);

		GL11.glRotated(Math.toDegrees(Math.acos(cos)), 0.0D, axisY, axisZ);
	}

	// Lies in the local YZ plane, so it faces down -X until faceCamera turns it; also used for
	// un-turned billboards at an x offset, such as the destination star
	private void renderFacingQuad(Tessellator tessellator, double x, double size) {
		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(x, -size, -size, 0.0D, 0.0D);
		tessellator.addVertexWithUV(x, -size, size, 1.0D, 0.0D);
		tessellator.addVertexWithUV(x, size, size, 1.0D, 1.0D);
		tessellator.addVertexWithUV(x, size, -size, 0.0D, 1.0D);
		tessellator.draw();
	}

	// Quads rather than the spindle mesh: no model UVs, so nothing can seam
	private void renderNebula(Minecraft mc) {
		Tessellator tessellator = Tessellator.instance;
		float backgroundExposure = (float) SkyView.getBackgroundExposure();
		double now = (double)System.currentTimeMillis() / NEBULA_CYCLE;

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glDisable(GL11.GL_CULL_FACE);

		for(int bank = 0; bank < NEBULA_BANKS; bank++) {
			double cycle = now + (double)bank / NEBULA_BANKS;
			int index = (int)Math.floor(cycle);
			double u = cycle - index;

			float alpha = (float)(Library.smoothstep(u, 0.0D, 0.28D) * (1.0D - Library.smoothstep(u, 0.65D, 0.92D)) * 0.55D) * backgroundExposure;
			if(alpha < 0.01F) continue;

			long seed = (long)index * 2654435761L + bank * 40503L;

			int tex = pick(seed, 1, nebulae.length);

			double x = NEBULA_FAR + (NEBULA_NEAR - NEBULA_FAR) * u;
			double angle = hash01(seed, 2) * Math.PI * 2.0D;
			double oy = Math.sin(angle) * NEBULA_SPREAD;
			double oz = Math.cos(angle) * NEBULA_SPREAD;

			GL11.glPushMatrix();
			{
				mc.renderEngine.bindTexture(nebulae[tex]);

				GL11.glTranslated(x, oy, oz);
				faceCamera(x, oy, oz);

				// after faceCamera local X is the quad's own normal, so this spins it in its own plane
				GL11.glRotated(hash01(seed, 3) * 360.0D, 1.0D, 0.0D, 0.0D);

				float[] primary = NEBULA_PALETTE[pick(seed, 4, NEBULA_PALETTE.length)];
				GL11.glColor4f(primary[0], primary[1], primary[2], alpha);
				renderFacingQuad(tessellator, 0.0D, NEBULA_SIZE);

				if(hash01(seed, 5) < NEBULA_TWOTONE) {
					float[] secondary = NEBULA_PALETTE[pick(seed, 6, NEBULA_PALETTE.length)];

					// offset within the quad's plane, so the lobe stays square to the camera too
					GL11.glTranslated(0, (hash01(seed, 7) - 0.5D) * NEBULA_SIZE * 0.7D, (hash01(seed, 8) - 0.5D) * NEBULA_SIZE * 0.7D);
					GL11.glRotated(hash01(seed, 9) * 360.0D, 1.0D, 0.0D, 0.0D);

					GL11.glColor4f(secondary[0], secondary[1], secondary[2], alpha * 0.8F);
					renderFacingQuad(tessellator, 0.0D, NEBULA_SIZE * 0.8D);
				}
			}
			GL11.glPopMatrix();
		}

		GL11.glEnable(GL11.GL_CULL_FACE);
	}

	private void renderNightBackdrop(Minecraft mc, float alpha) {
		Tessellator tessellator = Tessellator.instance;

		alpha *= (float) SkyView.getBackgroundExposure();

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

		GL11.glPushMatrix();
		{
			mc.renderEngine.bindTexture(nightTexture);
			GL11.glColor4f(1.0F, 1.0F, 1.0F, alpha);

			GL11.glRotated(((double)System.currentTimeMillis() * 0.0002D) % 360, 0.2D, 1.0D, 0.1D);

			GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(-90.0F, 0.0F, 0.0F, 1.0F);
			renderSkyboxSide(tessellator, 4);

			GL11.glPushMatrix();
			GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
			renderSkyboxSide(tessellator, 1);
			GL11.glPopMatrix();

			GL11.glPushMatrix();
			GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
			renderSkyboxSide(tessellator, 0);
			GL11.glPopMatrix();

			GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
			renderSkyboxSide(tessellator, 5);

			GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
			renderSkyboxSide(tessellator, 2);

			GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
			renderSkyboxSide(tessellator, 3);
		}
		GL11.glPopMatrix();
	}

	// is just drawing a big cube with UVs prepared to draw a gradient
	private void renderSkyboxSide(Tessellator tessellator, int side) {
		double u = side % 3 / 3.0D;
		double v = side / 3 / 2.0D;
		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(-100.0D, -100.0D, -100.0D, u, v);
		tessellator.addVertexWithUV(-100.0D, -100.0D, 100.0D, u, v + 0.5D);
		tessellator.addVertexWithUV(100.0D, -100.0D, 100.0D, u + 0.3333333333333333D, v + 0.5D);
		tessellator.addVertexWithUV(100.0D, -100.0D, -100.0D, u + 0.3333333333333333D, v);
		tessellator.draw();
	}

	private void renderDestinationStar(float partialTicks, WorldClient world, Minecraft mc) {
		OrbitalStation station = OrbitalStation.clientStation;
		if(station.state == StationState.ARRIVING) return; // on arrival the real destination shows through the closing tear

		CelestialBody destination = station.target;
		CelestialBody destinationStar = destination.getStar();
		float[] color = destinationStar.color;

		if(destinationStar.blackHole) {
			renderDestinationBlackHole(partialTicks, world, mc, station, destination);
			return;
		}

		float[] core = { color[0] * 0.75F + 0.25F, color[1] * 0.75F + 0.25F, color[2] * 0.75F + 0.25F };

		double progress = getJourneyProgress(partialTicks, station);

		float size = (float)lerp(1.4D, 5.2D, (progress * 0.85D) * (progress * 0.85D)); // scales with STAR_DISTANCE
		float alpha = (float)lerp(0.35D, 1.0D, Library.smoothstep(progress, 0.0D, 1.0D));

		Tessellator tessellator = Tessellator.instance;

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glDisable(GL11.GL_CULL_FACE);

		mc.renderEngine.bindTexture(flare);

		GL11.glColor4f(color[0], color[1], color[2], alpha * 0.55F);
		renderFacingQuad(tessellator, STAR_DISTANCE, size * 2.4F);

		mc.renderEngine.bindTexture(STAR_TEXTURE);

		GL11.glColor4f(core[0], core[1], core[2], alpha);
		renderFacingQuad(tessellator, STAR_DISTANCE, size * 0.8F);

		GL11.glEnable(GL11.GL_CULL_FACE);
	}

	// The destination black hole seen down the tunnel: the real accretion disk shader plus a blue
	// warp glow, sized to match the orbit sky at the moment the tear closes.
	private void renderDestinationBlackHole(float partialTicks, WorldClient world, Minecraft mc, OrbitalStation station, CelestialBody destination) {
		double journey = getJourneyProgress(partialTicks, station);
		double grow = lerp(0.2D, 1.0D, journey * journey);

		// The size the orbit sky would draw at arrival, moved out to STAR_DISTANCE
		double targetSunSize = OrbitalMechanics.calculateSunSize(destination, OrbitalMechanics.calculateDistanceFromStar(world, destination));
		double orbitHoleSize = targetSunSize * SolarSystem.SUN_RENDER_SCALE * BLACK_HOLE_SCALE;
		double holeSize = orbitHoleSize * grow * DESTINATION_HOLE_END_SCALE; // a tiny pinpoint far down the tunnel, not the arrival size
		double billboardSize = holeSize * (STAR_DISTANCE / SolarSystem.SKY_DISTANCE);

		float alpha = (float)lerp(0.35D, 1.0D, Library.smoothstep(journey, 0.0D, 1.0D));
		float glowAlpha = alpha * (float)(1.0D - 0.45D * journey);

		OrbitalMechanics.AstroPosition observer = getDestinationObserver(world, partialTicks, destination);
		double azimuth = Math.toDegrees(Math.atan2(-observer.y, -observer.x));
		float viewElevation = getBlackHoleElevation(OrbitalMechanics.getApparentInclinationDegrees(observer, new OrbitalMechanics.AstroPosition()));

		Tessellator tessellator = Tessellator.instance;

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

		// Soft glow from the flare texture in the shader palette; blue all the way, never white
		mc.renderEngine.bindTexture(flare);
		GL11.glColor4f(0.20F, 0.47F, 0.81F, glowAlpha * 0.45F);
		renderFacingQuad(tessellator, STAR_DISTANCE, billboardSize * 0.85D);
		GL11.glColor4f(0.49F, 0.73F, 0.97F, glowAlpha * 0.65F);
		renderFacingQuad(tessellator, STAR_DISTANCE, billboardSize * 0.5D);

		// Same transform the orbit sky uses for a sun sitting on +X (solar angle 270), scaled
		// from its sky distance of 100 out to STAR_DISTANCE so the first arrival frame lines up
		GL11.glPushMatrix();
		{
			GL11.glRotatef(OrbitalMechanics.ORBITAL_TILT, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
			GL11.glRotatef(270.0F, 1.0F, 0.0F, 0.0F);
			GL11.glScaled(STAR_DISTANCE / SolarSystem.SKY_DISTANCE, STAR_DISTANCE / SolarSystem.SKY_DISTANCE, STAR_DISTANCE / SolarSystem.SKY_DISTANCE);

			renderBlackHole(world, mc, partialTicks, viewElevation, (float) Math.toRadians(azimuth), alpha, alpha, holeSize);
		}
		GL11.glPopMatrix();
	}

	// The observer position the orbit sky will show on the first arrival frame, computed for the destination
	private static OrbitalMechanics.AstroPosition getDestinationObserver(WorldClient world, float partialTicks, CelestialBody body) {
		OrbitalMechanics.AstroPosition observer = new OrbitalMechanics.AstroPosition();
		OrbitalMechanics.calculateMetricsFromSatellite(world, partialTicks, body, OrbitalMechanics.getOrbitalAltitude(body), destinationMetrics, observer);
		return observer;
	}

	// getUnscaledProgress restarts on every state, so stitch the leaving and FTL legs into one 0-1 run
	private double getJourneyProgress(float partialTicks, OrbitalStation station) {
		double leg = station.getUnscaledProgress(partialTicks);
		double progress = station.state == StationState.LEAVING ? leg * 0.25D : 0.25D + leg * 0.6D;
		return progress / 0.85D;
	}
}
