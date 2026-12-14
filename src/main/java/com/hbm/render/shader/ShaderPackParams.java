package com.hbm.render.shader;

import com.hbm.dim.AtmosphereColors;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.SkyFrameState;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.dim.state.StarRingsClient;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.lib.RefStrings;
import com.hbm.main.ModEventHandlerRenderer;
import com.hbm.render.world.sky.SkyTargets;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.WorldProviderHell;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Pushes the current celestial body's sky parameters to an Angelica (Iris) shaderpack through a small dynamic texture.
 *
 * The texture is 32 by 1 RGBA texels in a single row. The shaderpack reads it with
 * customTexture.hbmParams=hbm:shaderpack/params and texelFetch. Any layout change must bump the version texel.
 *
 * Layout v11, texel index x, RGB | A:
 * 0: magic 'H','B','M' (72, 66, 77) | layout version 11
 * 1: star colour | sun brightness
 * 2: atmosphere sun colour | star brightness
 * 3: atmosphere tint | neutral share
 * 4: sunrise and sunset colour | its alpha
 * 5: weather colour | 1
 * 6: atmosphere pressure as 16-bit fixed point, high byte in R, low byte in G, B 0 | flags: bit0 body, bit1 orbit provider, bit2 black hole, bit3 no sky, bit4 nether, bit5 the end
 * 7: sun direction, high bytes of x, y, z | direct sunlight factor (1 - eclipse, times thick-atmosphere dimming)
 * 8: sun direction, low bytes of x, y, z | 0
 * 9: profiling mask, bits 0-7 in R, bits 8-15 in G, B 0 (bits in lib/hbm_params.glsl, zero outside a profiling run) | 0
 * 10: lamp light window min X / 16 as 24-bit two's complement, high byte in R | min Y / 16 + 128 (zero while the window is not valid)
 * 11: cloud map cell size in blocks times 16 as 16-bit fixed point, high byte in R, low in G; B layer thickness in blocks | 0
 * 12 + 3i (layer i = 0..2): X of the cloud map origin as a 24-bit fraction of the map period (cell size times map width), high byte in R | layer opacity, 0 = no layer
 * 13 + 3i: Z of the origin, same encoding | 0
 * 14 + 3i: layer bottom height times 16 as 16-bit fixed point in R, G; B 0 | 0
 * 21: water colour multiplier of the biome under the camera | 0
 * 22: star irradiance relative to Kerbin's, 16-bit fixed point times 4096, high byte in R, low in G, B 0 | 0
 * 23: cloud colour, World.getCloudColour (time of day, rain, atmosphere tint) | 0
 * 24: density of the mod's GL fog (ModEventHandlerRenderer.lastFogDensity, 0 while the mod sets none) times 16384 as 16-bit fixed point, high byte in R, low in G, B 0 | 0
 * 25: lamp light window min Z / 16, same encoding | 255 while the window is valid, else 0
 * 26: colour code of the lamp in the player's hand in R (ShaderPackLights: 1 white, 2 green, 3 blue, 0 none), G and B 0 | 0
 * 27-31: reserved, zero
 *
 * The sun direction is a world-space unit vector as the sky draws it (axial tilt and orbit included). Each
 * component c is stored as round((c + 1) / 2 * 65535), split into a high and a low byte.
 *
 * The cloud map itself is the texture hbm:shaderpack/clouds (R coverage, G 255); texel (x, z) covers
 * origin + x * cell along X and origin + z * cell along Z, and it repeats.
 *
 * The lamp light window is the texture hbm:shaderpack/lights, with the layout described in ShaderPackLights.
 *
 * Client only. Does nothing while no shaderpack is in use.
 */
@SideOnly(Side.CLIENT)
public class ShaderPackParams {

	public static final ShaderPackParams INSTANCE = new ShaderPackParams();

	private static final float[] WHITE = { 1.0F, 1.0F, 1.0F };

	// Bits of the pack effects to switch off while measuring, listed in lib/hbm_params.glsl.
	// Set by the /ntmshaderprofile debug command, 0 otherwise. Render thread only.
	public static int profileMask;

	private DynamicTexture texture;

	private ShaderPackParams() { }

	@SubscribeEvent
	public void onRenderTick(TickEvent.RenderTickEvent event) {
		if(event.phase != TickEvent.Phase.START) return;
		if(!ShaderPackCompat.isShaderPackInUse()) return;
		// COMPAT(Angelica): re-check every frame, saving Angelica's config may reset the cap
		ShaderPackCompat.raiseShadowTileEntityDistance();

		Minecraft mc = Minecraft.getMinecraft();
		World world = mc.theWorld;
		if(world == null) return;

		if(texture == null) {
			texture = new DynamicTexture(32, 1);
			mc.getTextureManager().loadTexture(new ResourceLocation(RefStrings.MODID, "shaderpack/params"), texture);
		}

		ShaderPackClouds.update(mc);
		ShaderPackLights.INSTANCE.update(mc);
		fill(texture.getTextureData(), world, event.renderTickTime);
		texture.updateDynamicTexture();
	}

	private static void fill(int[] data, World world, float partialTicks) {
		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		CBT_Atmosphere atmosphere = frame.getAtmosphere();
		WorldProvider provider = world.provider;
		WorldProviderCelestial celestial = provider instanceof WorldProviderCelestial ? (WorldProviderCelestial) provider : null;

		data[0] = (11 << 24) | (72 << 16) | (66 << 8) | 77;

		CelestialBody star = body != null && !body.isStandalone() ? body.getStar() : null;
		float[] fuelTint = StarRingsClient.getFuelTint(star);
		float[] starColor = fuelTint != null ? fuelTint : (star != null ? star.color : WHITE);
		data[1] = argb(starColor[0], starColor[1], starColor[2], world.getSunBrightness(partialTicks));

		float[] sunColor = celestial != null ? celestial.getSunColor() : WHITE;
		data[2] = argb(sunColor[0], sunColor[1], sunColor[2], world.getStarBrightness(partialTicks));

		float[] tint = body != null ? AtmosphereColors.getAtmosphereTint(body, atmosphere) : WHITE;
		float neutralShare = AtmosphereColors.getNeutralShare(body, atmosphere);
		data[3] = argb(tint[0], tint[1], tint[2], neutralShare);

		float[] sunset = provider.calcSunriseSunsetColors(world.getCelestialAngle(partialTicks), partialTicks);
		data[4] = sunset != null ? argb(sunset[0], sunset[1], sunset[2], sunset[3]) : 0;

		Vec3 weather = celestial != null ? celestial.getWeatherColor() : null;
		data[5] = celestial != null ? argb((float)weather.xCoord, (float)weather.yCoord, (float)weather.zCoord, 1.0F) : 0xFFFFFFFF;

		double pressure = atmosphere != null ? MathHelper.clamp_double(atmosphere.getPressure(), 0.0D, 15.99D) : 0.0D;
		int fixed = (int)Math.round(pressure * 4096.0D);
		int flags = (body != null ? 1 : 0)
			| (provider instanceof WorldProviderOrbit ? 2 : 0)
			| (star != null && star.blackHole ? 4 : 0)
			| (provider.hasNoSky ? 8 : 0)
			| (provider instanceof WorldProviderHell ? 16 : 0)
			| (provider instanceof WorldProviderEnd ? 32 : 0);
		data[6] = (flags << 24) | (((fixed >> 8) & 0xFF) << 16) | ((fixed & 0xFF) << 8);

		double[] sun = SkyTargets.getStarDirection(world, partialTicks);
		double tilt = celestial != null && !(provider instanceof WorldProviderOrbit) && body != null ? body.axialTilt : 0.0D;
		ShaderPackCompat.alignShadowCulling(sun, tilt);
		float direct = (float)(1.0D - frame.getEclipseAmount()) * WorldProviderCelestial.getAtmosphereDimming(atmosphere);
		putSunDirection(data, sun, direct);
		data[9] = packArgb(profileMask, profileMask >> 8, 0, 0);

		Entity view = Minecraft.getMinecraft().renderViewEntity;
		int waterColor = 0xFFFFFF;
		if(view != null) {
			BiomeGenBase biome = world.getBiomeGenForCoords(MathHelper.floor_double(view.posX), MathHelper.floor_double(view.posZ));
			waterColor = biome.getWaterColorMultiplier() & 0xFFFFFF;
		}
		data[21] = waterColor;

		// Light falls with the square of the distance and grows with the star's apparent size,
		// relative to Kerbin's light.
		double distance = frame.getStarDistanceKm();
		double irradiance = 1.0D;
		if(star != null && !star.blackHole && distance > 0.0D) {
			CelestialBody kerbin = CelestialRegistry.kerbin();
			CelestialBody home = kerbin.getStar();
			double apparent = star.radiusKm / distance;
			double reference = home.radiusKm / kerbin.semiMajorAxisKm;
			irradiance = apparent * apparent / reference;
		}
		int irrFixed = (int)Math.round(MathHelper.clamp_double(irradiance, 0.0D, 15.99D) * 4096.0D);
		data[22] = (((irrFixed >> 8) & 0xFF) << 16) | ((irrFixed & 0xFF) << 8);

		Vec3 cloud = world.getCloudColour(partialTicks);
		data[23] = argb((float)cloud.xCoord, (float)cloud.yCoord, (float)cloud.zCoord, 0.0F);
		int fogFixed = MathHelper.clamp_int(Math.round(ModEventHandlerRenderer.lastFogDensity * 16384.0F), 0, 65535);
		data[24] = (((fogFixed >> 8) & 0xFF) << 16) | ((fogFixed & 0xFF) << 8);

		ShaderPackClouds.fill(data);
		ShaderPackLights.INSTANCE.fill(data);
	}

	private static void putSunDirection(int[] data, double[] direction, float alpha) {
		int x = directionValue(direction[0]);
		int y = directionValue(direction[1]);
		int z = directionValue(direction[2]);

		data[7] = packArgb(x >> 8, y >> 8, z >> 8, Math.round(MathHelper.clamp_float(alpha, 0.0F, 1.0F) * 255.0F));
		data[8] = packArgb(x & 0xFF, y & 0xFF, z & 0xFF, 0);
	}

	private static int directionValue(double c) {
		return (int)Math.round((MathHelper.clamp_double(c, -1.0D, 1.0D) + 1.0D) * 0.5D * 65535.0D);
	}

	private static int packArgb(int r, int g, int b, int a) {
		return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
	}

	private static int argb(float r, float g, float b, float a) {
		int red = Math.round(MathHelper.clamp_float(r, 0.0F, 1.0F) * 255.0F);
		int green = Math.round(MathHelper.clamp_float(g, 0.0F, 1.0F) * 255.0F);
		int blue = Math.round(MathHelper.clamp_float(b, 0.0F, 1.0F) * 255.0F);
		int alpha = Math.round(MathHelper.clamp_float(a, 0.0F, 1.0F) * 255.0F);
		return packArgb(red, green, blue, alpha);
	}
}
