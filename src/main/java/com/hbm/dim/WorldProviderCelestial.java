package com.hbm.dim;

import com.hbm.config.ClientConfig;
import com.hbm.dim.state.StarRingsClient;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Atmosphere.FluidEntry;
import com.hbm.dim.trait.CBT_Liquid;
import com.hbm.dim.trait.CBT_Weather;
import com.hbm.inventory.FluidStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.render.util.AtmosphereRenderUtil;
import com.hbm.render.world.RenderCelestialSky;
import com.hbm.render.world.weather.WeatherParticles;
import com.hbm.util.AstronomyUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldProviderSurface;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.client.event.EntityViewRenderEvent.FogDensity;

/**
 * Base world provider for celestial bodies.
 *
 * Holds the client-side sky logic and the trait-driven weather cycle. Worlds with no registered body fall back to the
 * vanilla overworld sky.
 */
public abstract class WorldProviderCelestial extends WorldProviderSurface {

	private static final float SKY_STAR_TINT = 0.35F;
	private static final float SKY_STAR_BRIGHTEN = 0.1F;
	private static final float FOG_STAR_TINT = 0.35F;
	private static final float CLOUD_STAR_TINT = 0.5F;
	private static final float SUNSET_STAR_TINT = 0.5F;

	@SideOnly(Side.CLIENT)
	private IRenderHandler celestialRenderer;

	@SideOnly(Side.CLIENT)
	private IRenderHandler weatherRenderer;

	@SideOnly(Side.CLIENT)
	private IRenderHandler cloudRenderer;

	/** Whether the celestial sky replaces the vanilla one in this world. */
	protected boolean isCelestialSky() {
		return CelestialRegistry.getBody(worldObj) != null;
	}

	// What fluid is required to extract new bedrock ores
	public FluidStack getBedrockAcid() {
		return null;
	}

	/**
	 * Rain and thunder come from the body's {@link CBT_Weather} trait instead of the world info, on
	 * both sides: the strengths are a pure function of the synced trait and the shared world time.
	 * A body without a weather cycle never rains.
	 */
	@Override
	public void updateWeather() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null) {
			super.updateWeather();
			return;
		}

		CBT_Weather weather = CelestialState.getTrait(worldObj, body, CBT_Weather.class);
		if(weather == null) {
			worldObj.prevRainingStrength = 0.0F;
			worldObj.rainingStrength = 0.0F;
			worldObj.prevThunderingStrength = 0.0F;
			worldObj.thunderingStrength = 0.0F;
			return;
		}

		long time = worldObj.getTotalWorldTime();
		worldObj.prevRainingStrength = weather.getRainStrength(time - 1);
		worldObj.rainingStrength = weather.getRainStrength(time);
		worldObj.prevThunderingStrength = weather.getThunderStrength(time - 1);
		worldObj.thunderingStrength = weather.getThunderStrength(time);
	}

	/** Called once everyone has slept through the night. */
	@Override
	public void resetRainAndThunder() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null || worldObj.isRemote || !CelestialState.hasTrait(worldObj, body, CBT_Weather.class)) {
			super.resetRainAndThunder();
			return;
		}

		long time = worldObj.getTotalWorldTime();
		int duration = worldObj.rand.nextInt(168000) + 12000;
		CelestialState.edit(worldObj, body, CBT_Weather.class, weather -> weather.forceClear(time, worldObj.rand, duration));
	}

	/**
	 * Atmospheric fog density for high-pressure atmospheres. Subclasses may override this, for
	 * example to add dust storm fog on top of the base atmosphere.
	 */
	@SideOnly(Side.CLIENT)
	public float fogDensity(FogDensity event) {
		if(!isCelestialSky()) return 0;

		CelestialBody body = CelestialRegistry.getBody(worldObj);
		CBT_Atmosphere atmosphere = CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class);
		if(atmosphere == null || atmosphere.isEmpty()) return 0;

		float pressure = (float) atmosphere.getPressure();
		if(pressure <= 2.0F) return 0;

		return pressure * pressure * 0.002F;
	}

	@SideOnly(Side.CLIENT)
	public Vec3 getWeatherColor() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null) return Vec3.createVectorHelper(1.0D, 1.0D, 1.0D);

		CBT_Liquid liquid = CelestialState.getTrait(worldObj, body, CBT_Liquid.class);
		if(liquid == null || liquid.fluid == null) return Vec3.createVectorHelper(1.0D, 1.0D, 1.0D);

		Vec3 base = getColorFromHex(liquid.fluid.getColor());
		double luminance = base.xCoord * 0.299D + base.yCoord * 0.587D + base.zCoord * 0.114D;
		double saturation = 0.35D;

		double desaturatedR = luminance + (base.xCoord - luminance) * saturation;
		double desaturatedG = luminance + (base.yCoord - luminance) * saturation;
		double desaturatedB = luminance + (base.zCoord - luminance) * saturation;

		return Vec3.createVectorHelper(
			MathHelper.clamp_double(desaturatedR, 0.0D, 1.0D),
			MathHelper.clamp_double(desaturatedG, 0.0D, 1.0D),
			MathHelper.clamp_double(desaturatedB, 0.0D, 1.0D)
		);
	}

	@SideOnly(Side.CLIENT)
	public boolean hasForeignRainLiquid() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null) return false;

		CBT_Liquid liquid = CelestialState.getTrait(worldObj, body, CBT_Liquid.class);
		return liquid != null && liquid.fluid != null && liquid.fluid != Fluids.WATER;
	}

	@SideOnly(Side.CLIENT)
	public Vec3 getSnowColor() {
		if(!hasForeignRainLiquid()) return Vec3.createVectorHelper(1.0D, 1.0D, 1.0D);

		return getWeatherColor();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IRenderHandler getWeatherRenderer() {
		if(ClientConfig.WEATHER_PARTICLES.get()) return WeatherParticles.RENDER_HANDLER;
		if(!hasForeignRainLiquid()) return null;

		if(weatherRenderer == null) weatherRenderer = new WeatherProviderCelestial();
		return weatherRenderer;
	}

	protected static Vec3 getColorFromHex(int hexColor) {
		float red = ((hexColor >> 16) & 0xFF) / 255.0F;
		float green = ((hexColor >> 8) & 0xFF) / 255.0F;
		float blue = (hexColor & 0xFF) / 255.0F;
		return Vec3.createVectorHelper(red, green, blue);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float calculateCelestialAngle(long worldTime, float partialTicks) {
		if(worldObj != null && worldObj.isRemote && AstronomyUtil.TIME_MULTIPLIER > 1 && OrbitalMechanics.clientDayTicks >= 0) {
			return super.calculateCelestialAngle(OrbitalMechanics.clientDayTicks, partialTicks * AstronomyUtil.TIME_MULTIPLIER);
		}

		return super.calculateCelestialAngle(worldTime, partialTicks);
	}

	/** Plain factor used by the sky colour, not a subclass override that already applies dust. */
	@SideOnly(Side.CLIENT)
	protected float getSkySunFactor(float partialTicks) {
		return super.getSunBrightnessFactor(partialTicks);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Vec3 getSkyColor(Entity camera, float partialTicks) {
		if(!isCelestialSky()) return super.getSkyColor(camera, partialTicks);

		SkyFrameState frame = SkyFrameState.get(worldObj, partialTicks);
		CBT_Atmosphere atmosphere = frame.getAtmosphere();

		// The cold hard vacuum of space
		if(atmosphere == null || atmosphere.isEmpty()) return Vec3.createVectorHelper(0, 0, 0);

		float sun = getSkySunFactor(1.0F);
		float pressureFactor = MathHelper.clamp_float((float)atmosphere.getPressure(), 0.0F, 1.0F);
		// Neutral gases keep the vanilla sky (biome blend, rain and thunder darkening)
		float neutralShare = AtmosphereColors.getNeutralShare(frame.getBody(), atmosphere);
		float[] tint = AtmosphereColors.getAtmosphereTint(frame.getBody(), atmosphere);

		Vec3 color = Vec3.createVectorHelper(tint[0] * sun, tint[1] * sun, tint[2] * sun);

		if(neutralShare > 0.0F) {
			Vec3 vanilla = super.getSkyColor(camera, partialTicks);
			color.xCoord += vanilla.xCoord * neutralShare;
			color.yCoord += vanilla.yCoord * neutralShare;
			color.zCoord += vanilla.zCoord * neutralShare;
		}

		color.xCoord *= pressureFactor;
		color.yCoord *= pressureFactor;
		color.zCoord *= pressureFactor;

		double eclipseAmount = frame.getEclipseAmount();
		if(eclipseAmount > 0) {
			color.xCoord *= 1 - eclipseAmount * 0.6D;
			color.yCoord *= 1 - eclipseAmount * 0.6D;
			color.zCoord *= 1 - eclipseAmount * 0.5D;
		}

		float[] starTint = StarRingsClient.getSystemTint(frame.getBody());
		if(starTint != null) {
			StarRingsClient.mixStarLight(color, starTint, SKY_STAR_TINT);

			CelestialBody star = frame.getBody().getStar();
			double brighten = 1.0D + SKY_STAR_BRIGHTEN * (StarRingsClient.getSizeScale(star) - 1.0D);
			color.xCoord *= brighten;
			color.yCoord *= brighten;
			color.zCoord *= brighten;
		}

		// snowfall and dust storms wash the sky out to the colour of their fog
		return WeatherParticles.INSTANCE.fog.tint(worldObj, partialTicks, color.xCoord, color.yCoord, color.zCoord);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Vec3 getFogColor(float solarAngle, float partialTicks) {
		if(!isCelestialSky()) return super.getFogColor(solarAngle, partialTicks);

		SkyFrameState frame = SkyFrameState.get(worldObj, partialTicks);
		CBT_Atmosphere atmosphere = frame.getAtmosphere();

		// The cold hard vacuum of space
		if(atmosphere == null || atmosphere.isEmpty()) return Vec3.createVectorHelper(0, 0, 0);

		float sun = MathHelper.clamp_float(MathHelper.cos(solarAngle * (float)Math.PI * 2.0F) * 2.0F + 0.5F, 0.0F, 1.0F);
		double totalPressure = atmosphere.getPressure();
		float neutralShare = AtmosphereColors.getNeutralShare(frame.getBody(), atmosphere);
		float[] tint = AtmosphereColors.getAtmosphereTint(frame.getBody(), atmosphere);

		Vec3 color = Vec3.createVectorHelper(tint[0] * sun, tint[1] * sun, tint[2] * sun);

		// Neutral gases keep the vanilla fog, the tinting gases only replace their own share of it
		if(neutralShare > 0.0F) {
			Vec3 vanilla = super.getFogColor(solarAngle, partialTicks);
			color.xCoord += vanilla.xCoord * neutralShare;
			color.yCoord += vanilla.yCoord * neutralShare;
			color.zCoord += vanilla.zCoord * neutralShare;
		}

		float[] starTint = StarRingsClient.getSystemTint(frame.getBody());
		if(starTint != null) StarRingsClient.mixStarLight(color, starTint, FOG_STAR_TINT);

		// Add minimum fog colour, for night-time glow. The vanilla fog the neutral gases bring already has its own night floor
		float nightDensity = MathHelper.clamp_float((float)totalPressure, 0.0F, 1.0F) * (1.0F - neutralShare);
		color.xCoord += 0.06F * nightDensity;
		color.yCoord += 0.06F * nightDensity;
		color.zCoord += 0.09F * nightDensity;

		// Fog intensity remains high to simulate a thin looking atmosphere on low pressure planets
		float pressureFactor = MathHelper.clamp_float((float)totalPressure * 10.0F, 0.0F, 1.0F);
		color.xCoord *= pressureFactor;
		color.yCoord *= pressureFactor;
		color.zCoord *= pressureFactor;

		Entity view = Minecraft.getMinecraft().renderViewEntity;
		if(view != null && view.posY > 600) {
			double curvature = MathHelper.clamp_float((1000.0F - (float)view.posY) / 400.0F, 0.0F, 1.0F);
			color.xCoord *= curvature;
			color.yCoord *= curvature;
			color.zCoord *= curvature;
		}

		double eclipseAmount = frame.getEclipseAmount();
		if(eclipseAmount > 0) {
			color.xCoord *= 1 - eclipseAmount * 0.3D;
			color.yCoord *= 1 - eclipseAmount * 0.3D;
			color.zCoord *= 1 - eclipseAmount * 0.3D;

			float[] sunsetFog = calcSunriseSunsetColors(0.25F, 0.0F);
			if(sunsetFog != null) {
				double sunsetAmount = MathHelper.clamp_double(eclipseAmount * 0.5D - (1 - sun), 0.0D, 1.0D);
				color.xCoord = color.xCoord * (1.0F - sunsetAmount) + sunsetFog[0] * sunsetAmount;
				color.yCoord = color.yCoord * (1.0F - sunsetAmount) + sunsetFog[1] * sunsetAmount;
				color.zCoord = color.zCoord * (1.0F - sunsetAmount) + sunsetFog[2] * sunsetAmount;
			}
		}

		return color;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float[] calcSunriseSunsetColors(float solarAngle, float partialTicks) {
		if(!isCelestialSky()) return super.calcSunriseSunsetColors(solarAngle, partialTicks);

		CelestialBody body = CelestialRegistry.getBody(worldObj);
		CBT_Atmosphere atmosphere = CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class);
		if(atmosphere == null || atmosphere.getPressure() < 0.05F) return null;

		float[] colors = super.calcSunriseSunsetColors(solarAngle, partialTicks);
		if(colors == null) return null;

		AtmosphereColors.SunsetStyle sunsetStyle = AtmosphereColors.getSunsetStyle(atmosphere);

		switch(sunsetStyle) {
		case MARS:
			// Mars IRL has inverted blue sunsets, which look cool as
			float redBlue = colors[0];
			colors[0] = colors[2];
			colors[2] = redBlue;
			break;
		case EVE:
			float f2 = 0.4F;
			float f3 = MathHelper.cos(solarAngle * (float)Math.PI * 2.0F) - 0.0F;
			float f4 = -0.0F;

			if(f3 >= f4 - f2 && f3 <= f4 + f2) {
				float f5 = (f3 - f4) / f2 * 0.5F + 0.5F;
				float f6 = 1.0F - (1.0F - MathHelper.sin(f5 * (float)Math.PI)) * 0.99F;
				f6 *= f6;
				colors[0] = f5 * 0.01F;
				colors[1] = f5 * f5 * 0.9F + 0.3F;
				colors[2] = f5 * f5;
				colors[3] = f6;
			}
			break;
		case MAGENTA:
			float greenBlue = colors[1];
			colors[1] = colors[2];
			colors[2] = greenBlue;
			break;
		default:
			break;
		}

		float[] starTint = StarRingsClient.getSystemTint(body);
		if(starTint != null) {
			for(int i = 0; i < 3; i++) {
				colors[i] = StarRingsClient.mixStarLight(colors[i], starTint[i], SUNSET_STAR_TINT);
			}
		}

		return colors;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getStarBrightness(float partialTicks) {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null) return super.getStarBrightness(partialTicks);

		// Stars become visible during the day beyond the orbit of Duna
		// and are fully visible during the day beyond the orbit of Jool
		float distanceStart = 20_000_000.0F;
		float distanceEnd = 80_000_000.0F;

		SkyFrameState frame = SkyFrameState.get(worldObj, partialTicks);
		float distanceKm = (float)frame.getStarDistanceKm();
		float distanceFactor = MathHelper.clamp_float((distanceKm - distanceStart) / (distanceEnd - distanceStart), 0.0F, 1.0F);

		float starBrightness = super.getStarBrightness(partialTicks);

		return MathHelper.clamp_float(starBrightness, distanceFactor, 1.0F);
	}

	/** Plain sun brightness, before this class's eclipse and atmosphere dimming. */
	@SideOnly(Side.CLIENT)
	protected float getBaseSunBrightness(float partialTicks) {
		return super.getSunBrightness(partialTicks);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getSunBrightness(float partialTicks) {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null) return super.getSunBrightness(partialTicks);

		SkyFrameState frame = SkyFrameState.get(worldObj, partialTicks);
		CBT_Atmosphere atmosphere = frame.getAtmosphere();

		float sunBrightness = getBaseSunBrightness(partialTicks);
		sunBrightness *= 1 - frame.getEclipseAmount() * 0.6D;

		return sunBrightness * getAtmosphereDimming(atmosphere);
	}

	/** Share of light a thick atmosphere lets through, 1 without an atmosphere. */
	public static float getAtmosphereDimming(CBT_Atmosphere atmosphere) {
		if(atmosphere == null) return 1.0F;

		return MathHelper.clamp_float(1.0F - ((float)atmosphere.getPressure() - 1.5F) * 0.2F, 0.25F, 1.0F);
	}

	@SideOnly(Side.CLIENT)
	public float[] getSunColor() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null) return new float[] { 1.0F, 1.0F, 1.0F };

		CBT_Atmosphere atmosphere = CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class);
		if(atmosphere == null) return new float[] { 1.0F, 1.0F, 1.0F };

		float[] sunColor = { 1.0F, 1.0F, 1.0F };

		// Chlorines and similar gases all redden the sun by absorbing blue and green
		for(FluidEntry entry : atmosphere.fluids) {
			if(AtmosphereColors.reddensSun(entry.fluid)) {
				float absorption = MathHelper.clamp_float(1.0F - (float)entry.pressure * 0.5F, 0.0F, 1.0F);
				sunColor[1] *= absorption;
				sunColor[2] *= absorption;
			}
		}

		return sunColor;
	}

	public static int getCloudLayerCount(CBT_Atmosphere atmosphere) {
		if(atmosphere == null || atmosphere.getPressure() < 0.5D) {
			return 0;
		}

		if(atmosphere.getPressure() >= 5.0D) {
			return 3;
		}

		if(atmosphere.getPressure() >= 2.5D) {
			return 2;
		}

		return 1;
	}

	@SideOnly(Side.CLIENT)
	public int getCloudLayerCount() {
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		if(body == null) return 0;
		return getCloudLayerCount(CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class));
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Vec3 drawClouds(float partialTicks) {
		// World.getCloudColour goes through here, so the atmosphere tint and star light also reach Angelica, DH LOD clouds and shader packs
		CelestialBody body = CelestialRegistry.getBody(worldObj);
		Vec3 color = AtmosphereRenderUtil.getTintedCloudColor(
			CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class),
			super.drawClouds(partialTicks)
		);

		float[] starTint = StarRingsClient.getSystemTint(body);
		if(starTint != null) StarRingsClient.mixStarLight(color, starTint, CLOUD_STAR_TINT);

		return color;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getCloudHeight() {
		if(isCelestialSky() && getCloudLayerCount() <= 0) return -99999.0F;
		return super.getCloudHeight();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IRenderHandler getCloudRenderer() {
		if(!isCelestialSky()) return super.getCloudRenderer();

		// A renderer installed through setCloudRenderer temporarily takes priority over the cached one
		IRenderHandler installed = super.getCloudRenderer();
		if(installed != null) return installed;

		if(cloudRenderer == null) cloudRenderer = new CloudProviderCelestial();
		return cloudRenderer;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IRenderHandler getSkyRenderer() {
		if(!isCelestialSky()) return super.getSkyRenderer();

		// A renderer installed through setSkyRenderer takes priority over the cached celestial renderer
		IRenderHandler installed = super.getSkyRenderer();
		if(installed != null) return installed;

		if(celestialRenderer == null) celestialRenderer = new RenderCelestialSky();
		return celestialRenderer;
	}
}
