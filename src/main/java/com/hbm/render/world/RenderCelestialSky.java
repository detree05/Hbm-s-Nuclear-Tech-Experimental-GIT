package com.hbm.render.world;

import java.nio.FloatBuffer;
import java.util.List;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialState;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.SkyFrameState;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.dim.state.StarRingsClient;
import com.hbm.dim.OrbitalMechanics.AstroMetric;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Lights;
import com.hbm.dim.trait.CBT_Weather;
import com.hbm.handler.CelestialNukeShockHandler;
import com.hbm.handler.CelestialNukeShockHandler.ShockStatus;
import com.hbm.lib.Library;
import com.hbm.lib.RefStrings;
import com.hbm.main.ModEventHandlerClient;
import com.hbm.main.ModEventHandlerRenderer;
import com.hbm.render.shader.Shader;
import com.hbm.render.shader.ShaderPackProfiler;
import com.hbm.render.util.AtmosphereRenderUtil;
import com.hbm.render.util.HubHoopRenderer;
import com.hbm.render.util.MunTerraformOverlay;
import com.hbm.render.world.sky.AuroraRenderer;
import com.hbm.render.world.sky.MeteorRenderer;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.render.world.sky.SkyView;
import com.hbm.render.world.sky.StarFieldRenderer;
import com.hbm.saveddata.GroundLaserSavedData;
import com.hbm.saveddata.SatelliteConstellationIndex;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteOrbit;

import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.IRenderHandler;

/**
 * Celestial sky renderer for the overworld.
 *
 * Draws the sky dome, sunset, star sphere, lode star, the Kerr black hole and the sun. Celestial bodies
 * (planets, moons, rings and their atmospheres) are drawn by the planet pass in the same frame
 * state.
 */
@SideOnly(Side.CLIENT)
public class RenderCelestialSky extends IRenderHandler {

	private static final ResourceLocation SUNSPIKE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/sunspike.png");
	public static final ResourceLocation STAR_TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/star.png");

	private static final ResourceLocation LODE_STAR = new ResourceLocation(RefStrings.MODID, "textures/misc/star_lode.png");

	public static final ResourceLocation RING_TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/rings.png");
	// Yellow the grey star texture gets while no fuel colours it
	private static final float[] DEFAULT_SUN_TINT = { 1.0F, 0.95F, 0.7F };
	private static final float[] WHITE_LIGHT = { 1.0F, 1.0F, 1.0F };
	// How strongly the star texture's shading shows on a fuelled core
	public static final float FUELLED_CORE_SHADING = 0.4F;
	private static final FloatBuffer MODELVIEW_BUFFER = BufferUtils.createFloatBuffer(16);

	private static final ResourceLocation[] CITYLIGHTS = new ResourceLocation[] {
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/citylights_0.png"),
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/citylights_1.png"),
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/citylights_2.png"),
		new ResourceLocation(RefStrings.MODID, "textures/misc/space/citylights_3.png")
	};
	private static final ResourceLocation DEFAULT_CITY_MASK = new ResourceLocation(RefStrings.MODID, "textures/misc/space/default_mask.png");

	// Angular radius of a star-like point; bodies below this resolve into a point
	private static final double POINT_RADIUS_DEG = 0.1D;
	// Altitude band above the horizon over which bodies fade into the horizon colour
	private static final double HORIZON_HAZE_DEGREES = 15.0D;
	// The sun stays visible through rain, fog and horizon haze, so they only dim its rings, at most by this much
	private static final float RING_WEATHER_FADE = 0.5F;
	// Distance haze: under a full atmosphere the rings always blend this far into the sky colour, like far mountains
	private static final float RING_DISTANCE_HAZE = 0.35F;

	private static final Shader CRESCENT_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/crescent.frag"));
	private static final Shader BODY_VEIL_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/body_veil.frag"));
	private static final Shader ATMOSPHERE_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/atmosphere.frag"));
	private static final Shader ATMOSPHERE_EMISSIVE_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/atmosphere_emissive.frag"));
	private static final Shader NIGHT_LIGHTS_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/nightlights.frag"));
	private static final Shader LIGHTNING_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/lightning.frag"));
	private static final Shader BLACK_HOLE_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/blackhole.frag"));
	private static final Shader UNIVERSE_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/theall.frag"));
	private static final Shader NUKE_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/nuke.frag"));
	private static final Shader SWARM_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/swarm.vert"), new ResourceLocation(RefStrings.MODID, "shaders/swarm.frag"));
	// Tilt of the relay rings away from face-on
	private static final float SWARM_TILT = 80.0F;
	private static final double SWARM_PERIOD_TICKS = SatelliteOrbit.getPeriodTicks(SatelliteOrbit.DEFAULT_ORBIT_SPEED);
	private static final ResourceLocation BLACK_HOLE_NOISE = new ResourceLocation(RefStrings.MODID, "shaders/iChannel1.png");
	protected static final double BLACK_HOLE_SCALE = 2.0D; // the shader draws the hole small inside its quad
	// Eye elevation above the disk at zero inclination; keeps the coplanar look, turns face-on at +-90
	private static final double BLACK_HOLE_BASE_ELEVATION = Math.toRadians(10.8D);
	// Share of the black hole that a fully fogged sky hides (the sun flare loses the same 75% to thick air)
	private static final float BLACK_HOLE_FOG_EXTINCTION = 0.75F;

	private static final String[] GL_SKY_LIST = new String[] { "glSkyList", "field_72771_w", "G" };
	private static final String[] GL_SKY_LIST2 = new String[] { "glSkyList2", "field_72781_x", "H" };

	private final SkyLighting skyLighting = new SkyLighting();
	private final float[] lightDirection = new float[2];

	private static boolean displayListsInitialized = false;
	private static int glSkyList;
	private static int glSkyList2;

	public RenderCelestialSky() {
		if(!displayListsInitialized) initializeDisplayLists();
	}

	private static void initializeDisplayLists() {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc == null || mc.renderGlobal == null) return;

		glSkyList = ReflectionHelper.getPrivateValue(RenderGlobal.class, mc.renderGlobal, GL_SKY_LIST);
		glSkyList2 = ReflectionHelper.getPrivateValue(RenderGlobal.class, mc.renderGlobal, GL_SKY_LIST2);
		displayListsInitialized = true;
	}

	/**
	 * Pushes the modelview with its translation stripped, so sky geometry is centred on the camera
	 * even when the third-person camera is pulled far back from the player. Every caller must pop.
	 */
	protected static void pushCameraCenteredMatrix() {
		GL11.glPushMatrix();
		MODELVIEW_BUFFER.clear();
		GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW_BUFFER);
		MODELVIEW_BUFFER.put(12, 0.0F);
		MODELVIEW_BUFFER.put(13, 0.0F);
		MODELVIEW_BUFFER.put(14, 0.0F);
		MODELVIEW_BUFFER.position(0);
		GL11.glLoadMatrix(MODELVIEW_BUFFER);
	}

	@Override
	public void render(float partialTicks, WorldClient world, Minecraft mc) {
		ShaderPackProfiler.INSTANCE.skyBegin();
		try {
			renderSky(partialTicks, world, mc);
		} finally {
			ShaderPackProfiler.INSTANCE.skyEnd();
		}
	}

	private void renderSky(float partialTicks, WorldClient world, Minecraft mc) {
		if(!(world.provider instanceof WorldProviderCelestial)) return;
		pushCameraCenteredMatrix();
		SkyTargets.beginFrame();
		if(!displayListsInitialized) initializeDisplayLists();

		WorldProviderCelestial provider = (WorldProviderCelestial) world.provider;
		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		if(body == null) {
			GL11.glPopMatrix();
			return;
		}

		SkyView.update(partialTicks);

		CelestialBody sun = body.getStar();
		CBT_Atmosphere atmosphere = frame.getAtmosphere();
		float pressure = atmosphere != null ? (float) atmosphere.getPressure() : 0.0F;
		float hazeStrength = MathHelper.clamp_float(pressure, 0.0F, 1.0F);
		float visibility = atmosphere != null ? MathHelper.clamp_float(2.0F - pressure, 0.1F, 1.0F) : 1.0F;

		double posY = mc.thePlayer.prevPosY + (mc.thePlayer.posY - mc.thePlayer.prevPosY) * partialTicks;

		// Same falloff as the sky colour curvature: the atmosphere thins out with altitude
		float skyPressure = 0.0F;
		if(atmosphere != null && !atmosphere.isEmpty()) {
			double falloff = MathHelper.clamp_double((800.0D - posY) / 500.0D, 0.0D, 1.0D);
			skyPressure = (float) (atmosphere.getPressure() * falloff);
		}

		Tessellator tessellator = Tessellator.instance;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		Vec3 skyColor = world.getSkyColor(mc.renderViewEntity, partialTicks);

		float skyR = (float) skyColor.xCoord;
		float skyG = (float) skyColor.yCoord;
		float skyB = (float) skyColor.zCoord;

		// Diminish sky colour when leaving the atmosphere
		if(mc.renderViewEntity.posY > 300) {
			float curvature = MathHelper.clamp_float((800.0F - (float) mc.renderViewEntity.posY) / 500.0F, 0.0F, 1.0F);
			skyR *= curvature;
			skyG *= curvature;
			skyB *= curvature;
		}

		if(mc.gameSettings.anaglyph) {
			float[] anaglyphColor = applyAnaglyph(skyR, skyG, skyB);
			skyR = anaglyphColor[0];
			skyG = anaglyphColor[1];
			skyB = anaglyphColor[2];
		}

		float planetR = skyR;
		float planetG = skyG;
		float planetB = skyB;

		float fogIntensity = ModEventHandlerRenderer.lastFogDensity * 30.0F;
		float fogBlend = fogIntensity > 0.01F ? MathHelper.clamp_float(fogIntensity, 0.0F, 1.0F) : 0.0F;
		if(fogBlend > 0.0F) {
			Vec3 fogColor = world.getFogColor(partialTicks);
			planetR = (float) lerp(skyR, fogColor.xCoord, fogBlend);
			planetG = (float) lerp(skyG, fogColor.yCoord, fogBlend);
			planetB = (float) lerp(skyB, fogColor.zCoord, fogBlend);
		}

		Vec3 planetTint = Vec3.createVectorHelper(planetR, planetG, planetB);

		GL11.glDepthMask(false);
		GL11.glEnable(GL11.GL_FOG);
		GL11.glColor3f(skyR, skyG, skyB);

		// Set maximum sky fog distance to 12 chunks, works nicely with Celeritas/Distant Horizons
		// and makes for a more consistent sky in vanilla too
		GL11.glPushAttrib(GL11.GL_FOG_BIT);
		{
			GL11.glFogf(GL11.GL_FOG_START, 0.0F);
			GL11.glFogf(GL11.GL_FOG_END, Math.min(12.0F, mc.gameSettings.renderDistanceChunks) * 16.0F);
			GL11.glCallList(glSkyList);
		}
		GL11.glPopAttrib();

		GL11.glDisable(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		RenderHelper.disableStandardItemLighting();

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

		float solarAngle = frame.getSolarAngle();
		float siderealAngle = (float) OrbitalMechanics.calculateSiderealAngle(world, partialTicks, body);

		double sunAngle = solarAngle * 360.0D;
		double sunAltitude = getAltitude(body.axialTilt, sunAngle, null);
		float rain = world.getRainStrength(partialTicks);
		skyLighting.reset(skyPressure, rain);
		skyLighting.addLight(OrbitalMechanics.getStarMagnitude(frame.getStarDistanceKm()), sunAltitude);

		for(AstroMetric metric : frame.getMetrics()) {
			if(metric.distance == 0.0D || metric.body == null) continue;
			if(metric.magnitude < -4.0D) skyLighting.addLight(metric.magnitude, getAltitude(body.axialTilt, sunAngle, metric));
		}

		float starVisibility = (float) skyLighting.getStarVisibility();
		float diskVisibility = (float) skyLighting.getDiskVisibility();
		float starBrightness = starVisibility * visibility;
		float deepskyVisibility = (float) (skyLighting.getDeepskyVisibility() * visibility);

		// A black hole star fades into the sky like the sun and the planets do: its disk light with
		// the atmosphere like the sun's texture, its shadow and haze also with the daylight sky like a
		// planet's disk; rain and fog take both
		float fogFade = 1.0F - BLACK_HOLE_FOG_EXTINCTION * fogBlend;
		float holeEmission = (float) Math.min(1.0D, visibility * (1.0F - rain) * fogFade * SkyView.getExposureGain());
		float holeOcclusion = visibility * diskVisibility * fogFade;
		float ringHaze = horizonHaze(hazeStrength, sunAltitude);
		float ringVisibility = visibility * (1.0F - RING_DISTANCE_HAZE * hazeStrength) * (1.0F - RING_WEATHER_FADE * (1.0F - fogFade * (1.0F - rain) * (1.0F - ringHaze)));
		Vec3 ringTint = hazeTint(planetTint, ringHaze);

		renderSunset(partialTicks, world, mc, provider, solarAngle);
		renderStars(partialTicks, world, mc, starBrightness, deepskyVisibility, solarAngle + siderealAngle, (float) body.axialTilt, sun);

		GL11.glPushMatrix();
		{
			GL11.glRotatef((float) body.axialTilt, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);

			// COMPAT(Angelica): the empty rotation has to execute when there is no tilt
			if(body.axialTilt == 0) {
				GL11.glRotatef(0.0F, 0.0F, 1.0F, 0.0F);
			}

			GL11.glRotatef(solarAngle * 360.0F, 1.0F, 0.0F, 0.0F);

			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

			// Scale sun size for rendering (texture is 4 times larger than actual, for glow)
			double sunSize = frame.getSunSize() * SolarSystem.SUN_RENDER_SCALE * StarRingsClient.getRingShrink(sun);
			double coronaSize = sunSize * (3 - hazeStrength);

			renderStarRings(partialTicks, world, sun, provider, sunSize, ringTint, ringVisibility, -1);
			renderSun(partialTicks, world, mc, sun, provider, sunSize, coronaSize, visibility, holeEmission, holeOcclusion, pressure, 0.0D, 0.0D);
			renderStarRings(partialTicks, world, sun, provider, sunSize, ringTint, ringVisibility, 1);

			renderCelestials(world, mc, frame, partialTicks, planetTint, visibility, diskVisibility, starVisibility * (1.0F - rain), hazeStrength);

			if(visibility > 0.2F) {
				SatelliteSkyRenderer.renderSatellites(partialTicks, world, mc, solarAngle, visibility, diskVisibility);
			}
		}
		GL11.glPopMatrix();

		AuroraRenderer.render(world, mc, body, starBrightness, partialTicks);

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_FOG);

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glColor3f(0.0F, 0.0F, 0.0F);

		double posX = mc.thePlayer.prevPosX + (mc.thePlayer.posX - mc.thePlayer.prevPosX) * partialTicks;
		double heightAboveHorizon = posY - world.getHorizon();

		if(heightAboveHorizon < 0.0D) {
			GL11.glPushMatrix();
			{
				GL11.glTranslatef(0.0F, 12.0F, 0.0F);
				GL11.glCallList(glSkyList2);
			}
			GL11.glPopMatrix();

			float f8 = 1.0F;
			float f9 = -((float) (heightAboveHorizon + 65.0D));
			float opposite = -f8;

			tessellator.startDrawingQuads();
			tessellator.setColorRGBA_I(0, 255);
			tessellator.addVertex(-f8, f9, f8);
			tessellator.addVertex(f8, f9, f8);
			tessellator.addVertex(f8, opposite, f8);
			tessellator.addVertex(-f8, opposite, f8);
			tessellator.addVertex(-f8, opposite, -f8);
			tessellator.addVertex(f8, opposite, -f8);
			tessellator.addVertex(f8, f9, -f8);
			tessellator.addVertex(-f8, f9, -f8);
			tessellator.addVertex(f8, opposite, -f8);
			tessellator.addVertex(f8, opposite, f8);
			tessellator.addVertex(f8, f9, f8);
			tessellator.addVertex(f8, f9, -f8);
			tessellator.addVertex(-f8, f9, -f8);
			tessellator.addVertex(-f8, f9, f8);
			tessellator.addVertex(-f8, opposite, f8);
			tessellator.addVertex(-f8, opposite, -f8);
			tessellator.addVertex(-f8, opposite, -f8);
			tessellator.addVertex(-f8, opposite, f8);
			tessellator.addVertex(f8, opposite, f8);
			tessellator.addVertex(f8, opposite, -f8);
			tessellator.draw();
		}

		if(world.provider.isSkyColored()) {
			GL11.glColor3f(skyR * 0.2F + 0.04F, skyG * 0.2F + 0.04F, skyB * 0.6F + 0.1F);
		} else {
			GL11.glColor3f(skyR, skyG, skyB);
		}

		GL11.glPushMatrix();
		{
			GL11.glTranslatef(0.0F, -((float) (heightAboveHorizon - 16.0D)), 0.0F);
			GL11.glCallList(glSkyList2);
		}
		GL11.glPopMatrix();

		// The planet surface quad seen from high altitude. Guarded against a zero-height divide.
		if(posY > 0.0D) {
			double sc = 1 / (posY / 1000);
			double uvOffset = (posX / 1024) % 1;

			GL11.glPushMatrix();
			{
				GL11.glEnable(GL11.GL_TEXTURE_2D);
				GL11.glDisable(GL11.GL_ALPHA_TEST);
				GL11.glDisable(GL11.GL_FOG);
				GL11.glEnable(GL11.GL_BLEND);

				GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

				float sunBrightness = world.getSunBrightness(partialTicks);

				GL11.glColor4f(sunBrightness, sunBrightness, sunBrightness, ((float) posY - 200.0F) / 300.0F);
				mc.renderEngine.bindTexture(body.texture);
				GL11.glRotated(180, 1, 0, 0);

				drawPlanetQuad(tessellator, 115 * sc, uvOffset);

				if(MunTerraformOverlay.begin(body)) {
					drawPlanetQuad(tessellator, 115 * sc, uvOffset);
					MunTerraformOverlay.end(body);
				}

				GL11.glDisable(GL11.GL_TEXTURE_2D);
				GL11.glEnable(GL11.GL_ALPHA_TEST);
				GL11.glEnable(GL11.GL_FOG);
				GL11.glDisable(GL11.GL_BLEND);

				OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
			}
			GL11.glPopMatrix();
		}

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glDepthMask(true);
		GL11.glPopMatrix();
	}

	/** Largest apparent size a body may be drawn at; the orbit sky overrides this. */
	protected double getMaxApparentSize() {
		return SolarSystem.MAX_APPARENT_SIZE_SURFACE;
	}

	/** The body an orbital station is orbiting, whose texture scrolls; null for surface skies. */
	protected CelestialBody getOrbitedBody(SkyFrameState frame) {
		return null;
	}

	/** Inclination of the drawn sun about Z after the solar angle rotation; 0 for surface skies. */
	protected double getSunInclination(SkyFrameState frame) {
		return 0.0D;
	}

	/**
	 * Draws every body except the one the camera is standing on, far to near: rings, atmosphere
	 * glow, surface, atmosphere and crescent shaders, impact effects and tint. A body whose real
	 * disk is smaller than a point is drawn as a star-like additive point, sized with the screen via
	 * {@link SkyView#getScale()}; the textured disk fades in once the real disk is larger than that
	 * point. Sky lighting controls how visible they are: by day points fade out like the stars, while
	 * disks stay faintly visible.
	 */
	protected void renderCelestials(WorldClient world, Minecraft mc, SkyFrameState frame, float partialTicks, Vec3 planetTint, float visibility, float diskVisibility, float pointVisibility, float hazeStrength) {
		Tessellator tessellator = Tessellator.instance;

		double maxSize = getMaxApparentSize();
		double totalWorldTicks = SkyFrameState.getTotalWorldTicks(world, partialTicks);
		float atmosphereTime = (float) (totalWorldTicks / 20.0D);
		double celestialTime = SkyFrameState.getWorldTicks(world, partialTicks);
		CelestialBody orbiting = getOrbitedBody(frame);
		double sunInclination = getSunInclination(frame);

		double scale = SkyView.getScale();
		double gain = SkyView.getMagnitudeGain();
		double exposureMagnitudes = SkyView.getExposureMagnitudeGain();
		double exposureBrightness = SkyView.getExposureGain();
		double floor = POINT_RADIUS_DEG * scale;
		double observerAxialTilt = frame.getBody().axialTilt;
		double observerSolarAngle = frame.getSolarAngle() * 360.0D;
		float[] starTint = StarRingsClient.getSystemTint(frame.getBody());

		for(AstroMetric metric : frame.getMetrics()) {
			// Ignore the observer itself, impossible magnitudes and anything far too faint
			if(metric.distance == 0 || metric.body == null) continue;
			if(!Double.isFinite(metric.magnitude) || metric.magnitude - gain - exposureMagnitudes > 20.0D) continue;

			CelestialBody body = metric.body;
			float reportedVisibility = 0F;
			boolean orbitingThis = body == orbiting;
			double uvOffset = orbitingThis && !body.universe && !body.asteroid && !"thehub".equals(body.id) ? 1 - (((celestialTime) / 1024) % 1) : 0.0D;
			// Asteroids spin like their animated GUI icon (CelestialBodyIconRenderer) instead of scrolling
			double spinDegrees = orbitingThis && body.asteroid ? OrbitalMechanics.getAsteroidSpinDegrees(celestialTime) : 0.0D;
			double patternOffset = orbitingThis ? -(((celestialTime) / 1024.0D)) : 0.0D;
			float axialTilt = orbitingThis ? 0.0F : (float) body.axialTilt;
			double size = MathHelper.clamp_double(metric.apparentSize, 0, maxSize);
			double radiusDeg = Math.toDegrees(Math.atan(size / SolarSystem.SKY_DISTANCE));

			// 0 at half the point radius, 1 once the real disk has reached the point radius
			double resolve = MathHelper.clamp_double((radiusDeg / floor - 0.5D) / 0.5D, 0.0D, 1.0D);

			double lightRadiusDeg = lightRadius(metric.magnitude - exposureMagnitudes);
			double x = 0.5D * Math.cbrt(lightRadiusDeg / Math.max(radiusDeg, POINT_RADIUS_DEG));
			double diskBright = Math.min(1.0D, 2.0D * x / (x + 1.0D) * exposureBrightness);
			float bodyVisibility = (float) Math.min(1.0D, visibility * diskVisibility * diskBright * resolve);
			double haze = 0.0D;
			if(hazeStrength > 0.0F) {
				double altitude = getAltitude(observerAxialTilt, observerSolarAngle, metric);
				haze = horizonHaze(hazeStrength, altitude);
			}
			Vec3 bodyTint = haze > 0 ? hazeTint(planetTint, haze) : planetTint;
			bodyVisibility *= 1.0D - haze;

			GL11.glPushMatrix();
			{
				GL11.glRotated(metric.angle, 1.0, 0.0, 0.0);
				GL11.glRotated(metric.inclination, 0.0, 0.0, 1.0);
				GL11.glRotatef(axialTilt + 90.0F, 0.0F, 1.0F, 0.0F);

				if(resolve > 0.0D) {
					// A body becomes lockable as soon as its textured disk is drawn; only sky brightness (diskVisibility) and atmosphere (visibility) can still hide it
					reportedVisibility = visibility * diskVisibility;
					calculateLightDirection(metric.angle, metric.inclination, axialTilt + 90.0F, sunInclination, lightDirection);
					// 3D phase angle, 0 full .. 1 new; the drawn sun only gives the orientation of the lit limb
					float phase = (float) metric.phaseObscure;

					// A body's traits are fetched once and reused by every pass for this body
					CBT_Atmosphere atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
					CBT_Lights light = CelestialState.getTrait(world, body, CBT_Lights.class);
					CBT_Weather weather = CelestialState.getTrait(world, body, CBT_Weather.class);
					List<ShockStatus> nukeShocks = CelestialNukeShockHandler.getClientShocks(body);

					double drawSize = SolarSystem.SKY_DISTANCE * Math.tan(Math.toRadians(radiusDeg));

					double shadow = metric.inShadow;
					float[] starLight = starTint != null && !body.universe ? starTint : WHITE_LIGHT;
					// Back half of the ring, obscured by the body
					if(body.hasRings) renderRings(tessellator, mc, body, metric, drawSize, true, bodyVisibility, starLight);

					renderAtmosphereGlow(tessellator, body, atmosphere, drawSize, bodyVisibility);

					// Always blend so the texture's transparent pixels stay transparent
					GL11.glEnable(GL11.GL_BLEND);
					OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
					GL11.glColor4f((float) ((1.0D - 0.5D * shadow) * resolve) * starLight[0], (float) ((1.0D - 0.75D * shadow) * resolve) * starLight[1], (float) ((1.0D - 0.875D * shadow) * resolve) * starLight[2], 1.0F);
					if(body.universe) {
						if(UNIVERSE_SHADER.isLoaded()) {
							UNIVERSE_SHADER.use();
							// Wrapped every hour: the shader's noise loses float precision at large times
							UNIVERSE_SHADER.setUniform1f("iTime", (float) ((totalWorldTicks % 72000D) / 20D));
							drawPlanetQuad(tessellator, drawSize, uvOffset);
							UNIVERSE_SHADER.stop();
						}
					} else {
						mc.renderEngine.bindTexture(body.texture);
						GL11.glPushMatrix();
						GL11.glRotated(spinDegrees, 0, 1, 0);
						drawPlanetQuad(tessellator, drawSize, uvOffset);
						if(MunTerraformOverlay.begin(body)) {
							drawPlanetQuad(tessellator, drawSize, uvOffset);
							MunTerraformOverlay.end(body);
						}
						GL11.glPopMatrix();
					}

					float stormDarkness = AtmosphereRenderUtil.getCloudStormDarkness(weather, totalWorldTicks);
					renderAtmosphereSurface(tessellator, body, atmosphere, uvOffset, patternOffset, drawSize, atmosphereTime, stormDarkness, nukeShocks, totalWorldTicks, starLight);
					if(!body.universe) {
						// The shadow is masked by the body texture, so it turns with the asteroid while the light turns back to stay on the sun's side
						double spinRadians = Math.toRadians(spinDegrees);
						double spinSin = Math.sin(spinRadians);
						double spinCos = Math.cos(spinRadians);
						float shadowLightX = (float) (spinCos * lightDirection[0] - spinSin * lightDirection[1]);
						float shadowLightY = (float) (spinSin * lightDirection[0] + spinCos * lightDirection[1]);
						GL11.glPushMatrix();
						GL11.glRotated(spinDegrees, 0, 1, 0);
						renderCrescentShadow(tessellator, phase, shadowLightX, shadowLightY, uvOffset, drawSize);
						GL11.glPopMatrix();
					}

					// Additive city lights must fade with the daytime sky like the disk does
					float lightsVisibility = (float) (visibility * diskVisibility * resolve);
					int lightIntensity = light != null ? MathHelper.clamp_int(light.getIntensity(), 0, CITYLIGHTS.length - 1) : 0;

					renderAtmosphereEmissive(tessellator, mc, body, atmosphere, phase, lightDirection[0], lightDirection[1], uvOffset, patternOffset, drawSize, atmosphereTime, lightIntensity, nukeShocks, totalWorldTicks, lightsVisibility);
					renderNightLights(tessellator, mc, body, atmosphere, phase, lightDirection[0], lightDirection[1], uvOffset, patternOffset, drawSize, atmosphereTime, lightIntensity, nukeShocks, totalWorldTicks, lightsVisibility);

					float lightningStrength = AtmosphereRenderUtil.getCloudLightningStrength(body, atmosphere, weather, totalWorldTicks);
					renderLightning(tessellator, mc, body, atmosphere, phase, lightDirection[0], lightDirection[1], uvOffset, patternOffset, drawSize, atmosphereTime, lightningStrength, nukeShocks, totalWorldTicks, lightsVisibility);
					renderGroundLaserDots(tessellator, body, drawSize, uvOffset, lightsVisibility);

					OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

					// Blend the body with the sky/atmosphere on top; RGB from the tint, alpha masked by the body texture
					GL11.glColor4d(bodyTint.xCoord, bodyTint.yCoord, bodyTint.zCoord, 1.0D - bodyVisibility);
					if(body.universe) {
						if(UNIVERSE_SHADER.isLoaded()) {
							GL11.glDisable(GL11.GL_TEXTURE_2D);
							drawPlanetQuad(tessellator, drawSize, uvOffset);
							GL11.glEnable(GL11.GL_TEXTURE_2D);
						}
					} else {
						// COMPAT(Angelica): texenv is fixed-function and a shader pack's sky program ignores it, so the veil uses its own GLSL program
						if(BODY_VEIL_SHADER.isLoaded()) {
							GL11.glEnable(GL11.GL_TEXTURE_2D);
							mc.renderEngine.bindTexture(body.texture);
							BODY_VEIL_SHADER.use();
							BODY_VEIL_SHADER.setUniform1i("bodyTex", 0);
							GL11.glPushMatrix();
							GL11.glRotated(spinDegrees, 0, 1, 0);
							drawPlanetQuad(tessellator, drawSize, uvOffset);
							GL11.glPopMatrix();
							BODY_VEIL_SHADER.stop();
						}
					}

					// Front half of the ring, unobscured
					if(body.hasRings) renderRings(tessellator, mc, body, metric, drawSize, false, bodyVisibility, starLight);
					if("thehub".equals(body.id)) renderHubHoops(drawSize, celestialTime, phase, shadow, resolve, bodyVisibility, bodyTint, orbitingThis);

					renderNukeShockOverlay(tessellator, drawSize, phase, lightDirection[0], lightDirection[1], nukeShocks, totalWorldTicks);

					if(body != orbiting) renderRelaySwarm(world, mc, body, drawSize, partialTicks, visibility * diskVisibility);
				}

				// An unresolved body is just a star-like point at its sky position; drawn after the
				// body's disk passes so the now-opaque disk cannot cover it
				if(resolve < 1.0D) {
					StarFieldRenderer.renderPoint(metric.magnitude - gain, body.color[0], body.color[1], body.color[2], (float) (Math.min(1.0D, (1.0D - resolve) * visibility * pointVisibility * exposureBrightness) * (1.0D - haze)), scale);
					// The remaining passes expect the additive blend function
					OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
				}
			}
			GL11.glPopMatrix();

			SkyTargets.report(SkyTargets.bodyId(body), reportedVisibility);
		}

		// Leave a sane blend function for the lower void pass
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
	}

	/**
	 * Draws the relay constellation swarms around a body: KerboNet points in bright green and Data
	 * Relay points in blinking red, on three nearly edge-on rings. A depth-only square at the body
	 * plane hides the points that orbit behind the body itself.
	 */
	private static void renderRelaySwarm(WorldClient world, Minecraft mc, CelestialBody body, double bodySize, float partialTicks, float daylight) {
		SatelliteConstellationIndex.ConstellationCounts counts = SatelliteConstellationIndex.getClientDrawn(body.dimensionId);
		double totalTicks = SkyFrameState.getTotalWorldTicks(world, partialTicks);

		boolean drawKerboNet = counts.kerboNetCount > 0;
		boolean drawDataRelay = counts.dataRelayCount > 0 && (long) totalTicks % 20L < 10L;
		if(!drawKerboNet && !drawDataRelay) return;

		double swarmRadius = bodySize * 2.0D;

		float fov = Math.max(1.0F, (float) Math.toDegrees(2.0D * Math.atan(Math.tan(Math.toRadians(mc.gameSettings.fovSetting / 2.0D)) * SkyView.getScale())));
		float screenSize = (float) ((mc.displayHeight / fov) * swarmRadius * 0.002D);
		float alpha = MathHelper.clamp_float(screenSize, 0.0F, 1.0F) * daylight;
		if(alpha <= 0.001F) return;

		float time = (float) (totalTicks % SWARM_PERIOD_TICKS / SWARM_PERIOD_TICKS * 2.0D * Math.PI);

		Tessellator tessellator = Tessellator.instance;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
		{
			GL11.glEnable(GL11.GL_DEPTH_TEST);
			GL11.glDepthFunc(GL11.GL_LEQUAL);
			GL11.glDepthMask(true);
			GL11.glColorMask(false, false, false, false);

			// Depth-only square matching the body's rendered quad, so points behind it are culled
			tessellator.startDrawingQuads();
			tessellator.addVertex(-bodySize, 100.0D, -bodySize);
			tessellator.addVertex(bodySize, 100.0D, -bodySize);
			tessellator.addVertex(bodySize, 100.0D, bodySize);
			tessellator.addVertex(-bodySize, 100.0D, bodySize);
			tessellator.draw();

			GL11.glColorMask(true, true, true, true);
			GL11.glDepthMask(false);

			// separate index ranges so points never coincide
			if(drawKerboNet) renderSwarm(swarmRadius, 0, counts.kerboNetCount, SatelliteSavedData.COLOR_KERBONET, alpha, time);
			if(drawDataRelay) renderSwarm(swarmRadius, counts.kerboNetCount, counts.dataRelayCount, SatelliteSavedData.COLOR_DATA_RELAY, alpha, time);

			// The depth writes only exist to occlude the swarm; clear them so the world pass is unaffected
			GL11.glDepthMask(true);
			GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
		}
		GL11.glPopAttrib();

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static void renderSwarm(double swarmRadius, int startIndex, int swarmCount, int color, float alpha, float time) {
		float red = ((color >> 16) & 0xFF) / 255F;
		float green = ((color >> 8) & 0xFF) / 255F;
		float blue = (color & 0xFF) / 255F;

		SWARM_SHADER.use();
		SWARM_SHADER.setUniform1f("iTime", time);

		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glColor4f(red, green, blue, alpha);

		Tessellator tessellator = Tessellator.instance;

		GL11.glPushMatrix();
		{
			GL11.glTranslatef(0.0F, 100.0F, 0.0F);
			GL11.glScaled(swarmRadius, swarmRadius, swarmRadius);

			for(int ring = 0; ring < SatelliteSavedData.SLOT_INCLINATIONS.length; ring++) {
				GL11.glPushMatrix();
				{
					GL11.glRotatef(SatelliteSavedData.SLOT_INCLINATIONS[ring], 0.0F, 1.0F, 0.0F);
					GL11.glRotatef(SWARM_TILT, 1.0F, 0.0F, 0.0F);

					tessellator.startDrawing(GL11.GL_POINTS);
					for(int i = startIndex + ring; i < startIndex + swarmCount; i += 3) {
						float t = i + time;
						tessellator.addVertexWithUV(Math.cos(t), 0.0D, Math.sin(t), i, 0.0D);
					}
					tessellator.draw();
				}
				GL11.glPopMatrix();
			}
		}
		GL11.glPopMatrix();

		SWARM_SHADER.stop();
	}

	// Start from the sun at (0,1,0) rotated about Z by sunInclination, then undo the body's GL
	// rotations in reverse order. U runs along local X and V along local Z.
	private static void calculateLightDirection(double angle, double inclination, double rotation, double sunInclination, float[] out) {
		double sun = Math.toRadians(sunInclination);
		double x = -Math.sin(sun);
		double y = Math.cos(sun);
		double z = 0.0D;

		double cos = Math.cos(Math.toRadians(-angle));
		double sin = Math.sin(Math.toRadians(-angle));
		double rotatedY = y * cos - z * sin;
		double rotatedZ = y * sin + z * cos;
		y = rotatedY;
		z = rotatedZ;

		cos = Math.cos(Math.toRadians(-inclination));
		sin = Math.sin(Math.toRadians(-inclination));
		double rotatedX = x * cos - y * sin;
		rotatedY = x * sin + y * cos;
		x = rotatedX;
		y = rotatedY;

		cos = Math.cos(Math.toRadians(-rotation));
		sin = Math.sin(Math.toRadians(-rotation));
		rotatedX = x * cos + z * sin;
		rotatedZ = -x * sin + z * cos;
		x = rotatedX;
		z = rotatedZ;

		double length = Math.sqrt(x * x + z * z);
		if(length < 1.0E-6D) {
			out[0] = 1.0F;
			out[1] = 0.0F;
		} else {
			out[0] = (float) (x / length);
			out[1] = (float) (z / length);
		}
	}

	// Apparent light radius of a body at the given magnitude, as seen by the naked eye
	private static double lightRadius(double magnitude) {
		double mPrime = magnitude < 0.0D ? -Math.log1p(-magnitude) : magnitude;
		return 0.3D * Math.sqrt(Math.pow(3.0D, -mPrime));
	}

	protected static double lerp(double from, double to, double t) {
		return from + (to - from) * t;
	}

	private static float horizonHaze(float strength, double altitudeDegrees) {
		return (float) (strength * (1.0D - Library.smoothstep(altitudeDegrees, 0.0D, HORIZON_HAZE_DEGREES)));
	}

	private static Vec3 hazeTint(Vec3 planetTint, double haze) {
		return Vec3.createVectorHelper(
			lerp(planetTint.xCoord, ModEventHandlerRenderer.lastFogRed, haze),
			lerp(planetTint.yCoord, ModEventHandlerRenderer.lastFogGreen, haze),
			lerp(planetTint.zCoord, ModEventHandlerRenderer.lastFogBlue, haze));
	}

	// The eye elevation the black hole disk is viewed from at the given sun inclination
	protected static float getBlackHoleElevation(double sunInclination) {
		double incl = Math.toRadians(sunInclination);
		return (float) (incl + BLACK_HOLE_BASE_ELEVATION * Math.cos(incl));
	}

	private static double getAltitude(double axialTilt, double solarAngle, AstroMetric metric) {
		double x = 0.0D;
		double y = 1.0D;
		double z = 0.0D;

		if(metric != null) {
			double inclination = Math.toRadians(metric.inclination);
			double cos = Math.cos(inclination);
			double sin = Math.sin(inclination);
			double rotatedX = x * cos - y * sin;
			double rotatedY = x * sin + y * cos;
			x = rotatedX;
			y = rotatedY;

			double angle = Math.toRadians(metric.angle);
			cos = Math.cos(angle);
			sin = Math.sin(angle);
			double rotatedY2 = y * cos - z * sin;
			double rotatedZ2 = y * sin + z * cos;
			y = rotatedY2;
			z = rotatedZ2;
		}

		double cos = Math.cos(Math.toRadians(solarAngle));
		double sin = Math.sin(Math.toRadians(solarAngle));
		double rotatedY = y * cos - z * sin;
		double rotatedZ = y * sin + z * cos;
		y = rotatedY;
		z = rotatedZ;

		// Ry(-90): x' = -z, z' = x
		double rotatedX = -z;
		double rotatedZ2 = x;
		x = rotatedX;
		z = rotatedZ2;

		cos = Math.cos(Math.toRadians(axialTilt));
		sin = Math.sin(Math.toRadians(axialTilt));
		rotatedY = y * cos - z * sin;
		y = rotatedY;

		return Math.toDegrees(Math.asin(MathHelper.clamp_double(y, -1.0D, 1.0D)));
	}

	private void renderRings(Tessellator tessellator, Minecraft mc, CelestialBody body, AstroMetric metric, double size, boolean back, float visibility, float[] light) {
		GL11.glPushMatrix();
		{
			GL11.glColor4f(body.ringColor[0] * light[0], body.ringColor[1] * light[1], body.ringColor[2] * light[2], visibility);
			mc.renderEngine.bindTexture(RING_TEXTURE);

			GL11.glDisable(GL11.GL_CULL_FACE);

			double ringSize = size * body.ringSize;

			GL11.glTranslatef(0.0F, 100.0F, 0.0F);
			GL11.glRotated(-metric.angle, 0, 0, 1);
			GL11.glRotatef((float) (90.0D - body.ringTilt), 1, 0, 0);
			GL11.glRotated(metric.angle, 0, 1, 0);

			tessellator.startDrawingQuads();
			if(back) {
				tessellator.addVertexWithUV(-ringSize, 0, -ringSize, 0.0D, 0.0D);
				tessellator.addVertexWithUV(ringSize, 0, -ringSize, 1.0D, 0.0D);
				tessellator.addVertexWithUV(ringSize, 0, 0, 1.0D, 0.5D);
				tessellator.addVertexWithUV(-ringSize, 0, 0, 0.0D, 0.5D);
			} else {
				tessellator.addVertexWithUV(-ringSize, 0, 0, 0.0D, 0.5D);
				tessellator.addVertexWithUV(ringSize, 0, 0, 1.0D, 0.5D);
				tessellator.addVertexWithUV(ringSize, 0, ringSize, 1.0D, 1.0D);
				tessellator.addVertexWithUV(-ringSize, 0, ringSize, 0.0D, 1.0D);
			}
			tessellator.draw();

			GL11.glEnable(GL11.GL_CULL_FACE);
		}
		GL11.glPopMatrix();
	}

	private static double diskRadius(double d) {
		return 100.0D * d / Math.sqrt(100.0D * 100.0D + d * d);
	}

	private void renderHubHoops(double drawSize, double ticks, float phase, double shadow, double resolve, float visibility, Vec3 planetTint, boolean orbit) {
		// The disk quad is at distance 100 with half-size drawSize, so its silhouette is the body's apparent radius
		double half = diskRadius(drawSize);

		boolean depth = beginDiskSpace(half);

		// A depth-only quad at the disk plane hides the hoop parts behind the body per pixel
		Tessellator tessellator = Tessellator.instance;
		GL11.glColorMask(false, false, false, false);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		tessellator.startDrawingQuads();
		tessellator.addVertex(-drawSize, -drawSize, 0.0D);
		tessellator.addVertex(drawSize, -drawSize, 0.0D);
		tessellator.addVertex(drawSize, drawSize, 0.0D);
		tessellator.addVertex(-drawSize, drawSize, 0.0D);
		tessellator.draw();
		GL11.glColorMask(true, true, true, true);
		GL11.glEnable(GL11.GL_TEXTURE_2D);

		// The same light as in the crescent shader
		double side = Math.sin(phase * Math.PI);
		Vec3 light = Vec3.createVectorHelper(lightDirection[0] * side, lightDirection[1] * side, Math.cos(phase * Math.PI));

		// Same colour and sky veil as the disk
		Vec3 color = Vec3.createVectorHelper((1.0D - 0.5D * shadow) * resolve, (1.0D - 0.75D * shadow) * resolve, (1.0D - 0.875D * shadow) * resolve);
		HubHoopRenderer.renderLit(half, ticks, orbit, light, color, planetTint, 1F - visibility);

		endDiskSpace(depth);
	}

	protected void renderStarRings(float partialTicks, WorldClient world, CelestialBody sun, WorldProviderCelestial provider, double sunSize, Vec3 planetTint, float visibility, int side) {
		int sections = StarRingsClient.getSections(sun);
		if(sections <= 0) return;

		long[] appeared = StarRingsClient.getAppeared(sun);

		double disc = sunSize / SolarSystem.SUN_RENDER_SCALE;
		// The inner hoop at 2.37 x 1.6 = 3.8 disc radii stays outside the brightest glow of the most fuelled sun, 1.6 x 2.23 = 3.6
		double half = diskRadius(disc * 1.6D);

		float[] sunColor = getSunDrawColor(provider, StarRingsClient.getFuelTint(sun));

		boolean depth = beginDiskSpace(half);

		double ticks = OrbitalMechanics.getCelestialTicks(world, partialTicks);
		// Opaque rings; the veil dims both halves alike, so the near half stays solid in front of the sun
		HubHoopRenderer.render(HubHoopRenderer.TEXTURE, half, ticks, sections, appeared, 0.15F, 1F, 0.45F, sunColor[0], sunColor[1], sunColor[2], 1F, side);

		float veil = 1F - visibility;
		if(veil > 0) {
			HubHoopRenderer.renderVeil(half, ticks, sections, appeared, (float) planetTint.xCoord, (float) planetTint.yCoord, (float) planetTint.zCoord, veil, side);
		}

		endDiskSpace(depth);
	}

	private boolean beginDiskSpace(double half) {
		GL11.glPushMatrix();
		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		// Uniform scale about the camera keeps the far side of the hoops inside the far plane. Small hoops, seen through
		// a telescope, go close to the near plane: further out both walls of a band round to the same depth and z-fight
		double scale = half > 2.0D ? 0.25D : 0.0025D;
		GL11.glScaled(scale, scale, scale);
		// Turns the helper's +Z (toward the viewer) into the sky's -Y
		GL11.glTranslatef(0.0F, 100.0F, 0.0F);
		GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);

		boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glDepthFunc(GL11.GL_LEQUAL);
		GL11.glDepthMask(true);
		GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
		return depth;
	}

	private void endDiskSpace(boolean depth) {
		GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
		GL11.glDepthMask(false);
		if(!depth) GL11.glDisable(GL11.GL_DEPTH_TEST);

		// The passes that follow expect the additive blend function
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glPopMatrix();
	}

	private void renderAtmosphereGlow(Tessellator tessellator, CelestialBody body, CBT_Atmosphere atmosphere, double size, float visibility) {
		if(AtmosphereRenderUtil.getAtmosphereGlowAlpha(body, atmosphere) * visibility <= 0.001F) return;

		// The glow helper draws in the XY plane, so lay it flat at the body's depth
		GL11.glPushMatrix();
		{
			GL11.glTranslatef(0.0F, 100.0F, 0.0F);
			GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
			AtmosphereRenderUtil.renderAtmosphereGlow2D(tessellator, body, atmosphere, 0.0D, 0.0D, size * 2.0D, visibility);
		}
		GL11.glPopMatrix();
	}

	private void renderAtmosphereSurface(Tessellator tessellator, CelestialBody body, CBT_Atmosphere atmosphere, double uvOffset, double patternOffset, double size, float atmosphereTime, float stormDarkness, List<ShockStatus> nukeShocks, double shockTime, float[] light) {
		if(!ATMOSPHERE_SHADER.isLoaded()) return;
		if(AtmosphereRenderUtil.getAtmosphereSurfaceAlpha(body, atmosphere) <= 0.001F) return;

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glColor4f(light[0], light[1], light[2], 1.0F);

		ATMOSPHERE_SHADER.use();
		AtmosphereRenderUtil.applyAtmosphereUniforms(ATMOSPHERE_SHADER, body, atmosphere, (float) uvOffset, (float) patternOffset, atmosphereTime, stormDarkness);
		AtmosphereRenderUtil.applyNukeShockUniforms(ATMOSPHERE_SHADER, nukeShocks, shockTime);
		drawPlanetQuad(tessellator, size);
		ATMOSPHERE_SHADER.stop();
	}

	private void renderCrescentShadow(Tessellator tessellator, float phase, float lightX, float lightY, double uvOffset, double size) {
		if(!CRESCENT_SHADER.isLoaded()) return;

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		CRESCENT_SHADER.use();
		AtmosphereRenderUtil.applyCrescentUniforms(CRESCENT_SHADER, phase, lightX, lightY, (float) uvOffset);
		drawPlanetQuad(tessellator, size);
		CRESCENT_SHADER.stop();
	}

	private void renderAtmosphereEmissive(Tessellator tessellator, Minecraft mc, CelestialBody body, CBT_Atmosphere atmosphere, float phase, float lightX, float lightY, double uvOffset, double patternOffset, double size, float atmosphereTime, int lightIntensity, List<ShockStatus> nukeShocks, double shockTime, float visibility) {
		if(!ATMOSPHERE_EMISSIVE_SHADER.isLoaded()) return;

		float atmosphereDensity = AtmosphereRenderUtil.getAtmosphereDensity(body, atmosphere);
		int atmosphereStyle = AtmosphereRenderUtil.getAtmosphereStyle(body, atmosphere);

		if(lightIntensity <= 0 || atmosphereDensity <= 0.001F || (atmosphereStyle != AtmosphereRenderUtil.ATMOSPHERE_STYLE_CLOUDS && atmosphereStyle != AtmosphereRenderUtil.ATMOSPHERE_STYLE_HAZE)) return;

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		ATMOSPHERE_EMISSIVE_SHADER.use();
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1f("phase", phase);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform2f("lightDir", lightX, lightY);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1f("offset", (float) uvOffset);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1f("atmosphereDensity", atmosphereDensity);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1f("patternOffset", (float) patternOffset);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1f("atmosphereTime", atmosphereTime);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1i("atmosphereStyle", atmosphereStyle);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1f("visibility", visibility);
		AtmosphereRenderUtil.applyNukeShockUniforms(ATMOSPHERE_EMISSIVE_SHADER, nukeShocks, shockTime);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1i("bodyTex", 2);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1i("lights", 0);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1i("cityMask", 1);
		ATMOSPHERE_EMISSIVE_SHADER.setUniform1i("useBodyAlphaMask", 1);

		mc.renderEngine.bindTexture(CITYLIGHTS[lightIntensity]);
		OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
		mc.renderEngine.bindTexture(body.cityMask != null ? body.cityMask : DEFAULT_CITY_MASK);
		OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE2);
		mc.renderEngine.bindTexture(body.texture);
		OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);

		drawPlanetQuad(tessellator, size);
		ATMOSPHERE_EMISSIVE_SHADER.stop();
	}

	private void renderNightLights(Tessellator tessellator, Minecraft mc, CelestialBody body, CBT_Atmosphere atmosphere, float phase, float lightX, float lightY, double uvOffset, double patternOffset, double size, float atmosphereTime, int lightIntensity, List<ShockStatus> nukeShocks, double shockTime, float visibility) {
		if(!NIGHT_LIGHTS_SHADER.isLoaded()) return;
		if(lightIntensity <= 0) return;

		float atmosphereDensity = AtmosphereRenderUtil.getAtmosphereDensity(body, atmosphere);
		int atmosphereStyle = AtmosphereRenderUtil.getAtmosphereStyle(body, atmosphere);

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		NIGHT_LIGHTS_SHADER.use();
		NIGHT_LIGHTS_SHADER.setUniform1f("phase", phase);
		NIGHT_LIGHTS_SHADER.setUniform2f("lightDir", lightX, lightY);
		NIGHT_LIGHTS_SHADER.setUniform1f("offset", (float) uvOffset);
		NIGHT_LIGHTS_SHADER.setUniform1f("atmosphereDensity", atmosphereDensity);
		NIGHT_LIGHTS_SHADER.setUniform1f("patternOffset", (float) patternOffset);
		NIGHT_LIGHTS_SHADER.setUniform1f("atmosphereTime", atmosphereTime);
		NIGHT_LIGHTS_SHADER.setUniform1i("atmosphereStyle", atmosphereStyle);
		NIGHT_LIGHTS_SHADER.setUniform1f("visibility", visibility);
		AtmosphereRenderUtil.applyNukeShockUniforms(NIGHT_LIGHTS_SHADER, nukeShocks, shockTime);
		NIGHT_LIGHTS_SHADER.setUniform1i("bodyTex", 2);
		NIGHT_LIGHTS_SHADER.setUniform1i("lights", 0);
		NIGHT_LIGHTS_SHADER.setUniform1i("cityMask", 1);
		NIGHT_LIGHTS_SHADER.setUniform1i("useBodyAlphaMask", 1);

		mc.renderEngine.bindTexture(CITYLIGHTS[lightIntensity]);
		OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
		mc.renderEngine.bindTexture(body.cityMask != null ? body.cityMask : DEFAULT_CITY_MASK);
		OpenGlHelper.setActiveTexture(GL13.GL_TEXTURE2);
		mc.renderEngine.bindTexture(body.texture);
		OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);

		drawPlanetQuad(tessellator, size);
		NIGHT_LIGHTS_SHADER.stop();
	}

	// Lightning flashing in the clouds of a body with a storm, only over land like the city lights
	private void renderLightning(Tessellator tessellator, Minecraft mc, CelestialBody body, CBT_Atmosphere atmosphere, float phase, float lightX, float lightY, double uvOffset, double patternOffset, double size, float atmosphereTime, float lightningStrength, List<ShockStatus> nukeShocks, double shockTime, float visibility) {
		if(!LIGHTNING_SHADER.isLoaded()) return;
		if(lightningStrength <= 0.001F || visibility <= 0.001F) return;

		float atmosphereAlpha = AtmosphereRenderUtil.getAtmosphereSurfaceAlpha(body, atmosphere);
		int atmosphereStyle = AtmosphereRenderUtil.getAtmosphereStyle(body, atmosphere);

		if(atmosphereAlpha <= 0.001F || (atmosphereStyle != AtmosphereRenderUtil.ATMOSPHERE_STYLE_CLOUDS && atmosphereStyle != AtmosphereRenderUtil.ATMOSPHERE_STYLE_HAZE)) return;

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		LIGHTNING_SHADER.use();
		LIGHTNING_SHADER.setUniform1f("phase", phase);
		LIGHTNING_SHADER.setUniform2f("lightDir", lightX, lightY);
		LIGHTNING_SHADER.setUniform1f("offset", (float) uvOffset);
		LIGHTNING_SHADER.setUniform1f("patternOffset", (float) patternOffset);
		LIGHTNING_SHADER.setUniform1i("bodyTex", 0);
		LIGHTNING_SHADER.setUniform1i("cityMask", 1);
		LIGHTNING_SHADER.setUniform1i("useBodyAlphaMask", 1);
		LIGHTNING_SHADER.setUniform1f("cloudTintStrength", AtmosphereRenderUtil.getBodyCloudTintStrength(body, atmosphere));
		LIGHTNING_SHADER.setUniform1f(AtmosphereRenderUtil.UNIFORM_CLOUD_LIGHTNING_STRENGTH, lightningStrength);
		LIGHTNING_SHADER.setUniform1f("atmosphereAlpha", atmosphereAlpha);
		LIGHTNING_SHADER.setUniform1f("atmosphereTime", atmosphereTime);
		LIGHTNING_SHADER.setUniform1f(AtmosphereRenderUtil.UNIFORM_EVE_FLASH_STRENGTH, AtmosphereRenderUtil.getEveFlashStrength(body, atmosphereTime));
		LIGHTNING_SHADER.setUniform1i("atmosphereStyle", atmosphereStyle);
		LIGHTNING_SHADER.setUniform1i(AtmosphereRenderUtil.UNIFORM_LIGHTNING_MODE, AtmosphereRenderUtil.getLightningMode(body));
		LIGHTNING_SHADER.setUniform1f("visibility", visibility);
		AtmosphereRenderUtil.applyNukeShockUniforms(LIGHTNING_SHADER, nukeShocks, shockTime);

		mc.renderEngine.bindTexture(body.texture);
		OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
		mc.renderEngine.bindTexture(body.cityMask != null ? body.cityMask : DEFAULT_CITY_MASK);
		OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);

		drawPlanetQuad(tessellator, size);
		LIGHTNING_SHADER.stop();
	}

	private void renderGroundLaserDots(Tessellator tessellator, CelestialBody body, double size, double uvOffset, float visibility) {
		List<int[]> dots = GroundLaserSavedData.getClientDots(body);
		if(dots.isEmpty() || visibility <= 0.001F) return;

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1.0F, 0.0F, 0.0F, visibility);

		double cellSize = size / 16.0D;
		double cellOffset = size / 32.0D;
		tessellator.startDrawingQuads();
		for(int[] dot : dots) {
			double u = dot[0] / 16.0D - uvOffset;
			u -= Math.floor(u);
			double x = -size + 2.0D * size * u + cellOffset;
			double z = -size + 2.0D * size * dot[1] / 16.0D + cellOffset;

			tessellator.addVertex(x, 100.0D, z);
			tessellator.addVertex(x + cellSize, 100.0D, z);
			tessellator.addVertex(x + cellSize, 100.0D, z + cellSize);
			tessellator.addVertex(x, 100.0D, z + cellSize);
		}
		tessellator.draw();

		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	private void renderNukeShockOverlay(Tessellator tessellator, double size, float phase, float lightX, float lightY, List<ShockStatus> nukeShocks, double shockTime) {
		if(!NUKE_SHADER.isLoaded() || nukeShocks.isEmpty()) return;

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		NUKE_SHADER.use();
		NUKE_SHADER.setUniform1f("phase", phase);
		NUKE_SHADER.setUniform2f("lightDir", lightX, lightY);
		AtmosphereRenderUtil.applyNukeShockUniforms(NUKE_SHADER, nukeShocks, shockTime);
		drawPlanetQuad(tessellator, size);
		NUKE_SHADER.stop();
	}

	private void drawPlanetQuad(Tessellator tessellator, double size) {
		drawPlanetQuad(tessellator, size, 0.0D);
	}

	private void drawPlanetQuad(Tessellator tessellator, double size, double uOffset) {
		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(-size, 100.0D, -size, 0.0D + uOffset, 0.0D);
		tessellator.addVertexWithUV(size, 100.0D, -size, 1.0D + uOffset, 0.0D);
		tessellator.addVertexWithUV(size, 100.0D, size, 1.0D + uOffset, 1.0D);
		tessellator.addVertexWithUV(-size, 100.0D, size, 0.0D + uOffset, 1.0D);
		tessellator.draw();
	}

	protected void renderSunset(float partialTicks, WorldClient world, Minecraft mc, WorldProviderCelestial provider, float solarAngle) {
		Tessellator tessellator = Tessellator.instance;

		float[] sunsetColor = provider.calcSunriseSunsetColors(solarAngle, partialTicks);

		if(sunsetColor == null) return;

		float[] anaglyphColor = mc.gameSettings.anaglyph ? applyAnaglyph(sunsetColor) : sunsetColor;
		float sunsetDirection = MathHelper.sin(world.getCelestialAngleRadians(partialTicks)) < 0.0F ? 180.0F : 0.0F;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		GL11.glPushMatrix();
		{
			GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(sunsetDirection, 0.0F, 0.0F, 1.0F);
			GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);

			tessellator.startDrawing(6);
			tessellator.setColorRGBA_F(anaglyphColor[0], anaglyphColor[1], anaglyphColor[2], sunsetColor[3]);
			tessellator.addVertex(0.0, 100.0, 0.0);
			tessellator.setColorRGBA_F(sunsetColor[0], sunsetColor[1], sunsetColor[2], 0.0F);
			byte segments = 16;

			for(int j = 0; j <= segments; ++j) {
				float angle = (float) j * 3.1415927F * 2.0F / (float) segments;
				float sinAngle = MathHelper.sin(angle);
				float cosAngle = MathHelper.cos(angle);
				tessellator.addVertex(sinAngle * 120.0F, cosAngle * 120.0F, -cosAngle * 40.0F * sunsetColor[3]);
			}

			tessellator.draw();
		}
		GL11.glPopMatrix();
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	protected void renderStars(float partialTicks, WorldClient world, Minecraft mc, float starBrightness, float deepskyVisibility, float siderealAngle, float axialTilt, CelestialBody star) {
		Tessellator tessellator = Tessellator.instance;

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

		if(ModEventHandlerClient.renderLodeStar) {
			float lodeSize = 0.5F + world.rand.nextFloat() * 0.25F;
			double lodeDist = 100D;

			GL11.glPushMatrix();
			{
				GL11.glRotatef(-75.0F, 1.0F, 0.0F, 0.0F);
				GL11.glRotatef(10.0F, 0.0F, 1.0F, 0.0F);
				GL11.glColor4f(1F, 1F, 1F, 1.0F);
				mc.renderEngine.bindTexture(LODE_STAR);

				tessellator.startDrawingQuads();
				tessellator.addVertexWithUV(-lodeSize, lodeDist, -lodeSize, 0.0D, 0.0D);
				tessellator.addVertexWithUV(lodeSize, lodeDist, -lodeSize, 0.0D, 1.0D);
				tessellator.addVertexWithUV(lodeSize, lodeDist, lodeSize, 1.0D, 1.0D);
				tessellator.addVertexWithUV(-lodeSize, lodeDist, lodeSize, 1.0D, 0.0D);
				tessellator.draw();
			}
			GL11.glPopMatrix();
		}

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

		GL11.glPushMatrix();
		{
			GL11.glRotatef(axialTilt, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
			GL11.glRotatef(siderealAngle * 360.0F, 1.0F, 0.0F, 0.0F);

			StarFieldRenderer.render(starBrightness, deepskyVisibility);
			MeteorRenderer.render(starBrightness, world, partialTicks);

			// The other star system is drawn as a tinted, star-like point
			SolarSystem.DistantStar distantStar = SolarSystem.getDistantStar(star);
			if(distantStar != null) {
				GL11.glPushMatrix();
				{
					GL11.glRotatef((float) distantStar.pitch, 1.0F, 0.0F, 0.0F);
					GL11.glRotatef((float) distantStar.roll, 0.0F, 0.0F, 1.0F);

					renderDistantStar(partialTicks, world, star, distantStar, starBrightness);

					// Restore the blend function the rest of the star frame expects
					OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
				}
				GL11.glPopMatrix();
			}

			renderArtificialSuns(starBrightness, star);
		}
		GL11.glPopMatrix();
	}

	/** Draws the artificial suns of the given system as tinted points at the places their frequencies give them. */
	private static void renderArtificialSuns(float starBrightness, CelestialBody star) {
		double gain = SkyView.getMagnitudeGain();
		double scale = SkyView.getScale();
		float brightness = (float) Math.min(1.0D, starBrightness * SkyView.getExposureGain());

		List<StarRingsClient.ArtificialSun> suns = StarRingsClient.getArtificialSuns(star);
		for(int i = 0; i < suns.size(); i++) {
			StarRingsClient.ArtificialSun sun = suns.get(i);

			GL11.glPushMatrix();
			GL11.glRotatef((float) sun.distant.pitch, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef((float) sun.distant.roll, 0.0F, 0.0F, 1.0F);
			StarFieldRenderer.renderTintedPoint(sun.magnitude - gain, sun.color[0], sun.color[1], sun.color[2], brightness, scale);
			GL11.glPopMatrix();
		}
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
	}

	/**
	 * Draws the other star system in the current transform. The default is a tinted, star-like
	 * point; a telescope view may replace it with a resolved, blurred image.
	 */
	protected void renderDistantStar(float partialTicks, WorldClient world, CelestialBody star, SolarSystem.DistantStar distantStar, float starBrightness) {
		renderDistantStarPoint(distantStar, starBrightness, 1.0F);
	}

	/** Draws the catalog point with its brightness scaled, such as when crossfading into a resolved image. */
	protected void renderDistantStarPoint(SolarSystem.DistantStar distantStar, float starBrightness, float brightnessScale) {
		double scale = SkyView.getScale();
		double gain = SkyView.getMagnitudeGain();
		float brightness = (float) Math.min(1.0D, starBrightness * SkyView.getExposureGain()) * brightnessScale;
		StarFieldRenderer.renderTintedPoint(distantStar.magnitude - gain, distantStar.color[0], distantStar.color[1], distantStar.color[2], brightness, scale);
	}

	/**
	 * Draws the accretion disk shader on the local x/z plane at depth 100 with the given size.
	 * emission scales the disk light, occlusion how much of the sky behind the hole and its haze is
	 * hidden; equal values are a plain fade. Leaves the premultiplied blend function set.
	 */
	protected void renderBlackHole(WorldClient world, Minecraft mc, float partialTicks, float viewElevation, float diskAzimuth, float emission, float occlusion, double shaderSize) {
		if(emission <= 0.001F && occlusion <= 0.001F) return;

		Tessellator tessellator = Tessellator.instance;

		// The shader outputs premultiplied colour so light and occlusion can fade separately
		OpenGlHelper.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		BLACK_HOLE_SHADER.use();
		BLACK_HOLE_SHADER.setUniform1f("viewElevation", viewElevation);
		BLACK_HOLE_SHADER.setUniform1f("diskAzimuth", diskAzimuth);
		BLACK_HOLE_SHADER.setUniform1f("emission", emission);
		BLACK_HOLE_SHADER.setUniform1f("occlusion", occlusion);

		mc.renderEngine.bindTexture(BLACK_HOLE_NOISE);
		// The stretched disk noise shows texel edges under Minecraft's default nearest filtering
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
		GL11.glPushMatrix();

		// Fix the orbital plane
		GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
		BLACK_HOLE_SHADER.setUniform1f("iTime", (float) SkyFrameState.getWorldTicks(world, partialTicks) / 20.0F);
		BLACK_HOLE_SHADER.setUniform1i("iChannel1", 0);

		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(-shaderSize, 100.0D, -shaderSize, 0.0D, 0.0D);
		tessellator.addVertexWithUV(shaderSize, 100.0D, -shaderSize, 1.0D, 0.0D);
		tessellator.addVertexWithUV(shaderSize, 100.0D, shaderSize, 1.0D, 1.0D);
		tessellator.addVertexWithUV(-shaderSize, 100.0D, shaderSize, 0.0D, 1.0D);
		tessellator.draw();

		BLACK_HOLE_SHADER.stop();
		GL11.glPopMatrix();
	}

	private static float[] getSunDrawColor(WorldProviderCelestial provider, float[] fuelTint) {
		float[] color = provider != null ? provider.getSunColor() : new float[] { 1.0F, 1.0F, 1.0F };
		if(fuelTint == null) fuelTint = DEFAULT_SUN_TINT;
		return new float[] { color[0] * fuelTint[0], color[1] * fuelTint[1], color[2] * fuelTint[2] };
	}

	protected void renderSun(float partialTicks, WorldClient world, Minecraft mc, CelestialBody sun, WorldProviderCelestial provider, double sunSize, double coronaSize, float visibility, float holeEmission, float holeOcclusion, float pressure, double sunInclination, double starAzimuth) {
		Tessellator tessellator = Tessellator.instance;

		// Kerr black holes use the accretion disk shader instead of a star texture
		if(sun.blackHole) {
			float elevation = getBlackHoleElevation(sunInclination);

			renderBlackHole(world, mc, partialTicks, elevation, (float) Math.toRadians(starAzimuth), holeEmission, holeOcclusion, sunSize * BLACK_HOLE_SCALE);

			SkyTargets.report(SkyTargets.starId(sun), visibility);

			// Restore the blend state the caller set up
			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
			return;
		}

		double starScale = StarRingsClient.getSizeScale(sun);
		sunSize *= starScale;
		coronaSize *= starScale;

		// Some blanking to conceal the stars
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(0.0F, 0.0F, 0.0F, 1.0F);

		tessellator.startDrawingQuads();
		tessellator.addVertex(-sunSize, 99.9D, -sunSize);
		tessellator.addVertex(sunSize, 99.9D, -sunSize);
		tessellator.addVertex(sunSize, 99.9D, sunSize);
		tessellator.addVertex(-sunSize, 99.9D, sunSize);
		tessellator.draw();

		GL11.glEnable(GL11.GL_TEXTURE_2D);

		float[] fuelTint = StarRingsClient.getFuelTint(sun);
		float[] sunColor = getSunDrawColor(provider, fuelTint);

		GL11.glColor4f(sunColor[0], sunColor[1], sunColor[2], visibility);
		mc.renderEngine.bindTexture(STAR_TEXTURE);

		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(-sunSize, 100.0D, -sunSize, 0.0D, 0.0D);
		tessellator.addVertexWithUV(sunSize, 100.0D, -sunSize, 1.0D, 0.0D);
		tessellator.addVertexWithUV(sunSize, 100.0D, sunSize, 1.0D, 1.0D);
		tessellator.addVertexWithUV(-sunSize, 100.0D, sunSize, 0.0D, 1.0D);
		tessellator.draw();

		SkyTargets.report(SkyTargets.starId(sun), visibility);

		// Draw a big ol' spiky flare! Less so when there is an atmosphere
		GL11.glColor4f(sunColor[0], sunColor[1], sunColor[2], 1 - MathHelper.clamp_float(pressure, 0.0F, 1.0F) * 0.75F);
		mc.renderEngine.bindTexture(SUNSPIKE);

		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(-coronaSize, 99.9D, -coronaSize, 0.0D, 0.0D);
		tessellator.addVertexWithUV(coronaSize, 99.9D, -coronaSize, 1.0D, 0.0D);
		tessellator.addVertexWithUV(coronaSize, 99.9D, coronaSize, 1.0D, 1.0D);
		tessellator.addVertexWithUV(-coronaSize, 99.9D, coronaSize, 0.0D, 1.0D);
		tessellator.draw();

		if(fuelTint != null) {
			// A flat core in the fuel colour, drawn last so neither the additive core nor the corona
			// washes it to white, with the star texture's shading laid lightly over it
			double coreSize = sunSize / SolarSystem.SUN_RENDER_SCALE;

			GL11.glDisable(GL11.GL_TEXTURE_2D);
			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
			GL11.glColor4f(sunColor[0], sunColor[1], sunColor[2], visibility);

			tessellator.startDrawingQuads();
			tessellator.addVertex(-coreSize, 100.0D, -coreSize);
			tessellator.addVertex(coreSize, 100.0D, -coreSize);
			tessellator.addVertex(coreSize, 100.0D, coreSize);
			tessellator.addVertex(-coreSize, 100.0D, coreSize);
			tessellator.draw();

			GL11.glEnable(GL11.GL_TEXTURE_2D);
			mc.renderEngine.bindTexture(STAR_TEXTURE);
			GL11.glColor4f(sunColor[0], sunColor[1], sunColor[2], visibility * FUELLED_CORE_SHADING);

			tessellator.startDrawingQuads();
			tessellator.addVertexWithUV(-coreSize, 100.0D, -coreSize, 0.375D, 0.375D);
			tessellator.addVertexWithUV(coreSize, 100.0D, -coreSize, 0.625D, 0.375D);
			tessellator.addVertexWithUV(coreSize, 100.0D, coreSize, 0.625D, 0.625D);
			tessellator.addVertexWithUV(-coreSize, 100.0D, coreSize, 0.375D, 0.625D);
			tessellator.draw();

			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
		}
	}

	// Does anyone even play with 3D glasses anymore?
	protected float[] applyAnaglyph(float... colors) {
		float r = (colors[0] * 30.0F + colors[1] * 59.0F + colors[2] * 11.0F) / 100.0F;
		float g = (colors[0] * 30.0F + colors[1] * 70.0F) / 100.0F;
		float b = (colors[0] * 30.0F + colors[2] * 70.0F) / 100.0F;

		return new float[] { r, g, b };
	}

}
