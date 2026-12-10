package com.hbm.render.shader;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/**
 * Collects the cloud layers the mod's CloudProviderCelestial and the Distant Horizons fork draw each frame
 * and hands them to the shaderpack, which casts cloud shadows itself.
 *
 * The layer parameters go into texels 11-20 of ShaderPackParams' texture, and the cloud map itself becomes
 * the texture hbm:shaderpack/clouds: red coverage, green 255 on every texel so the pack can tell a real map
 * from Angelica's missing texture. Reporters run during cloud rendering and store only plain values; update
 * runs once per frame outside world rendering and does all the texture work.
 *
 * A layer stays active for the frame after it was last reported, so a layer that stops being drawn stops
 * casting shadows immediately. Client only. Does nothing while no shaderpack is in use.
 */
@SideOnly(Side.CLIENT)
public final class ShaderPackClouds {

	// Number of cloud layers the parameter texture can carry.
	private static final int LAYERS = 3;

	// The mod's cloud map texture.
	private static final ResourceLocation NTM_CLOUDS = new ResourceLocation("textures/environment/clouds.png");
	// The pack-facing copy of the cloud map, red coverage and green 255 on every texel.
	private static final ResourceLocation LOCATION = new ResourceLocation(RefStrings.MODID, "shaderpack/clouds");

	private static final double[] originX = new double[LAYERS];
	private static final double[] originZ = new double[LAYERS];
	private static final double[] bottomY = new double[LAYERS];
	private static final float[] opacity = new float[LAYERS];
	private static final int[] layerFrame = new int[LAYERS];

	private static int frame;
	private static Object map;
	private static Object uploadedMap;
	private static boolean mapFailed;
	private static DynamicTexture texture;
	private static int mapWidth;
	private static double cell;
	private static double thickness;

	private ShaderPackClouds() { }

	/**
	 * COMPAT(DistantHorizons): called by the Distant Horizons fork (ClientLevelWrapper.reportCloudLayer, by
	 * reflection on this exact signature) every frame for every cloud layer it draws; map is DH's
	 * cloudLocations[x][z]. Changing the signature breaks the fork.
	 */
	public static void reportDhCloudLayer(boolean[][] map, int layer, double originX, double originZ, double bottomY, int thickness, int cellBlocks) {
		report(map, layer, originX, originZ, bottomY, thickness, cellBlocks, 1.0F);
	}

	/**
	 * Reports a layer drawn by the mod's cloud renderer. originX and originZ are the world X/Z of map
	 * texel (0, 0); the map repeats every cellBlocks * map width.
	 */
	public static void reportNtmCloudLayer(int layer, double originX, double originZ, double bottomY, double thickness, double cellBlocks, float opacity) {
		report(NTM_CLOUDS, layer, originX, originZ, bottomY, thickness, cellBlocks, opacity);
	}

	private static void report(Object map, int layer, double originX, double originZ, double bottomY, double thickness, double cellBlocks, float opacity) {
		if(layer < 0 || layer >= LAYERS || !ShaderPackCompat.isShaderPackInUse()) return;

		ShaderPackClouds.map = map;
		cell = cellBlocks;
		ShaderPackClouds.thickness = thickness;
		ShaderPackClouds.originX[layer] = originX;
		ShaderPackClouds.originZ[layer] = originZ;
		ShaderPackClouds.bottomY[layer] = bottomY;
		ShaderPackClouds.opacity[layer] = opacity;
		layerFrame[layer] = frame;
	}

	static void update(Minecraft mc) {
		frame++;
		if(map == null || map == uploadedMap) return;

		int width;
		BufferedImage image = null;
		boolean[][] dhMap = null;

		if(map == NTM_CLOUDS) {
			if(mapFailed) return;

			try(InputStream stream = mc.getResourceManager().getResource(NTM_CLOUDS).getInputStream()) {
				image = ImageIO.read(stream);
			} catch(IOException e) {
				mapFailed = true;
				MainRegistry.logger.warn("Failed to read the cloud map texture, cloud shadows are disabled", e);
				return;
			}

			if(image == null) {
				mapFailed = true;
				MainRegistry.logger.warn("Failed to read the cloud map texture, cloud shadows are disabled");
				return;
			}

			width = Math.min(image.getWidth(), image.getHeight());
		} else {
			dhMap = (boolean[][]) map;
			width = dhMap.length;
		}

		if(texture == null || mapWidth != width) {
			if(texture != null) texture.deleteGlTexture();
			texture = new DynamicTexture(width, width);
			mc.getTextureManager().loadTexture(LOCATION, texture);
		}

		int[] data = texture.getTextureData();
		if(image != null) {
			for(int z = 0; z < width; z++) {
				for(int x = 0; x < width; x++) {
					data[z * width + x] = 0xFF00FF00 | ((image.getRGB(x, z) >>> 24) << 16);
				}
			}
		} else {
			for(int z = 0; z < width; z++) {
				for(int x = 0; x < width; x++) {
					data[z * width + x] = 0xFF00FF00 | (dhMap[x][z] ? 0xFF0000 : 0);
				}
			}
		}

		texture.updateDynamicTexture();
		uploadedMap = map;
		mapWidth = width;
	}

	static void fill(int[] data) {
		boolean active = false;
		if(uploadedMap == map) {
			for(int i = 0; i < LAYERS; i++) {
				if(layerActive(i)) {
					active = true;
					break;
				}
			}
		}

		if(!active) {
			for(int i = 11; i <= 20; i++) data[i] = 0;
			return;
		}

		int cellFixed = MathHelper.clamp_int((int)Math.round(cell * 16.0D), 0, 65535);
		int layerThickness = MathHelper.clamp_int((int)Math.round(thickness), 0, 255);
		data[11] = (((cellFixed >> 8) & 0xFF) << 16) | ((cellFixed & 0xFF) << 8) | layerThickness;

		for(int i = 0; i < LAYERS; i++) {
			if(!layerActive(i)) {
				data[12 + 3 * i] = 0;
				data[13 + 3 * i] = 0;
				data[14 + 3 * i] = 0;
				continue;
			}

			double period = cell * mapWidth;
			int a8 = Math.max(1, Math.round(MathHelper.clamp_float(opacity[i], 0.0F, 1.0F) * 255.0F));
			data[12 + 3 * i] = (a8 << 24) | fraction24(originX[i], period);
			data[13 + 3 * i] = fraction24(originZ[i], period);

			int y16 = MathHelper.clamp_int((int)Math.round(bottomY[i] * 16.0D), 0, 65535);
			data[14 + 3 * i] = (((y16 >> 8) & 0xFF) << 16) | ((y16 & 0xFF) << 8);
		}
	}

	private static boolean layerActive(int i) {
		return layerFrame[i] >= frame - 1 && opacity[i] > 0.0F;
	}

	private static int fraction24(double origin, double period) {
		double fraction = origin / period - Math.floor(origin / period);
		return Math.min((int)Math.round(fraction * 16777216.0D), 16777215);
	}
}
