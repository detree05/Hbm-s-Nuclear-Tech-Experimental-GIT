package com.hbm.render.world.weather;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import com.hbm.main.MainRegistry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public class WeatherAtlas implements IResourceManagerReloadListener {

	public static final WeatherAtlas INSTANCE = new WeatherAtlas();

	public static final int RAIN = 0;
	public static final int SNOW = 16;
	public static final int HEAVY_RAIN = 32;
	public static final int HEAVY_SNOW = 36;
	public static final int DUST = 40;
	public static final int CLOUD = 43;
	public static final int ASH = 44;
	public static final int SPRITE_COUNT = 60;

	private static final int CELLS_PER_ROW = 8;

	private final float[] minU = new float[SPRITE_COUNT];
	private final float[] maxU = new float[SPRITE_COUNT];
	private final float[] minV = new float[SPRITE_COUNT];
	private final float[] maxV = new float[SPRITE_COUNT];

	private ResourceLocation location;

	private float rainR = 1F;
	private float rainG = 1F;
	private float rainB = 1F;

	private WeatherAtlas() { }

	private static void mergeSprites(BufferedImage atlas, int heavyFirst, int sourceFirst, int s) {
		for(int k = 0; k < 4; k++) {
			int cell = heavyFirst + k;
			int cellX = cell % CELLS_PER_ROW;
			int cellY = cell / CELLS_PER_ROW;
			int source = sourceFirst + k * 4;

			for(int y = 0; y < s; y++) {
				for(int x = 0; x < s; x++) {
					int best = 0;
					int bestAlpha = -1;

					for(int j = 0; j < 4; j++) {
						int sourceCell = source + j;
						int sourceCellX = sourceCell % CELLS_PER_ROW;
						int sourceCellY = sourceCell / CELLS_PER_ROW;
						int argb = atlas.getRGB(sourceCellX * s + x, sourceCellY * s + y);
						int alpha = (argb >>> 24) & 0xFF;

						if(alpha > bestAlpha) {
							bestAlpha = alpha;
							best = argb;
						}
					}

					atlas.setRGB(cellX * s + x, cellY * s + y, best);
				}
			}
		}
	}

	private static void copyTiles(BufferedImage sheet, BufferedImage atlas, int firstCell, int s, boolean gray) {
		int ss = sheet.getWidth() / 2;
		if(ss <= 0) return;

		int rows = sheet.getHeight() / ss;
		if(rows <= 0) return;

		int highest = 0;

		for(int y = 0; y < sheet.getHeight(); y++) {
			for(int x = 0; x < sheet.getWidth(); x++) {
				int alpha = (sheet.getRGB(x, y) >>> 24) & 0xFF;
				if(alpha > highest) highest = alpha;
			}
		}

		int alphaBoost = highest > 0 ? 255 / highest : 1;
		int squares = rows * 2;

		for(int i = 0; i < 16; i++) {
			int source = squares < 16 ? i % squares : i;
			int sourceX = source / rows * ss;
			int sourceY = source % rows * ss;
			int cell = firstCell + i;
			int cellX = cell % CELLS_PER_ROW;
			int cellY = cell / CELLS_PER_ROW;

			for(int y = 0; y < s; y++) {
				for(int x = 0; x < s; x++) {
					int argb = sheet.getRGB(sourceX + x * ss / s, sourceY + y * ss / s);
					int alpha = (argb >>> 24) & 0xFF;
					alpha *= alphaBoost;
					if(alpha > 255) alpha = 255;

					int red = (argb >> 16) & 0xFF;
					int green = (argb >> 8) & 0xFF;
					int blue = argb & 0xFF;

					if(gray) {
						red = green = blue = Math.max(red, Math.max(green, blue));
					}

					atlas.setRGB(cellX * s + x, cellY * s + y, (alpha << 24) | (red << 16) | (green << 8) | blue);
				}
			}
		}
	}

	// scales a source rectangle into one s x s atlas cell, nearest neighbour
	private static void copyCell(BufferedImage source, int sourceX, int sourceY, int sourceWidth, int sourceHeight, BufferedImage atlas, int cell, int s) {
		int cellX = cell % CELLS_PER_ROW;
		int cellY = cell / CELLS_PER_ROW;

		for(int y = 0; y < s; y++) {
			for(int x = 0; x < s; x++) {
				atlas.setRGB(cellX * s + x, cellY * s + y, source.getRGB(sourceX + x * sourceWidth / s, sourceY + y * sourceHeight / s));
			}
		}
	}

	private static BufferedImage read(IResourceManager rm, ResourceLocation location) throws IOException {
		try(InputStream stream = rm.getResource(location).getInputStream()) {
			return ImageIO.read(stream);
		}
	}

	@Override
	public void onResourceManagerReload(IResourceManager rm) {
		try {
			BufferedImage sheet = read(rm, new ResourceLocation("textures/environment/rain.png"));

			if(sheet == null) return;

			int width = sheet.getWidth();
			int s = width / 2;
			if(s <= 0) return;

			double sumR = 0D;
			double sumG = 0D;
			double sumB = 0D;
			double sumAlpha = 0D;

			for(int y = 0; y < sheet.getHeight(); y++) {
				for(int x = 0; x < width; x++) {
					int argb = sheet.getRGB(x, y);
					int alpha = (argb >>> 24) & 0xFF;
					if(alpha <= 0) continue;

					sumR += ((argb >> 16) & 0xFF) / 255D * alpha;
					sumG += ((argb >> 8) & 0xFF) / 255D * alpha;
					sumB += (argb & 0xFF) / 255D * alpha;
					sumAlpha += alpha;
				}
			}

			if(sumAlpha > 0D) {
				rainR = 0.4F + 0.6F * (float) (sumR / sumAlpha);
				rainG = 0.4F + 0.6F * (float) (sumG / sumAlpha);
				rainB = 0.4F + 0.6F * (float) (sumB / sumAlpha);
			} else {
				rainR = 1F;
				rainG = 1F;
				rainB = 1F;
			}

			int rowsUsed = (SPRITE_COUNT + CELLS_PER_ROW - 1) / CELLS_PER_ROW;
			int atlasWidth = CELLS_PER_ROW * s;
			int atlasHeight = MathHelper.roundUpToPowerOfTwo(rowsUsed * s);
			BufferedImage atlas = new BufferedImage(atlasWidth, atlasHeight, BufferedImage.TYPE_INT_ARGB);

			copyTiles(sheet, atlas, RAIN, s, true);

			BufferedImage snowSheet = read(rm, new ResourceLocation("textures/environment/snow.png"));

			if(snowSheet != null) {
				copyTiles(snowSheet, atlas, SNOW, s, false);
			}

			BufferedImage falloutSheet = read(rm, new ResourceLocation("hbm", "textures/entity/fallout.png"));

			if(falloutSheet != null) {
				copyTiles(falloutSheet, atlas, ASH, s, false);
			}

			BufferedImage dustSheet = read(rm, new ResourceLocation("textures/particle/particles.png"));

			if(dustSheet != null) {
				int ts = dustSheet.getWidth() / 16;

				if(ts > 0) {
					for(int k = 0; k < 3; k++) {
						copyCell(dustSheet, k * ts, 0, ts, ts, atlas, DUST + k, s);
					}
				}
			}

			BufferedImage cloudSheet = read(rm, new ResourceLocation("hbm", "textures/particle/particle_base.png"));

			if(cloudSheet != null) {
				copyCell(cloudSheet, 0, 0, cloudSheet.getWidth(), cloudSheet.getHeight(), atlas, CLOUD, s);
			}

			mergeSprites(atlas, HEAVY_RAIN, RAIN, s);
			mergeSprites(atlas, HEAVY_SNOW, SNOW, s);

			for(int i = 0; i < SPRITE_COUNT; i++) {
				int cellX = i % CELLS_PER_ROW;
				int cellY = i / CELLS_PER_ROW;

				minU[i] = (float) (cellX * s) / atlasWidth;
				maxU[i] = (float) ((cellX + 1) * s) / atlasWidth;
				minV[i] = (float) (cellY * s) / atlasHeight;
				maxV[i] = (float) ((cellY + 1) * s) / atlasHeight;
			}

			TextureManager textureManager = Minecraft.getMinecraft().getTextureManager();

			if(location != null) {
				textureManager.deleteTexture(location);
			}

			location = textureManager.getDynamicTextureLocation("hbm_weather", new DynamicTexture(atlas));
		} catch(IOException | RuntimeException ex) {
			MainRegistry.logger.warn("Could not build the weather sprite atlas", ex);
			location = null;
		}
	}

	ResourceLocation getTexture() {
		return location;
	}

	float getMinU(int sprite) {
		return minU[sprite];
	}

	float getMaxU(int sprite) {
		return maxU[sprite];
	}

	float getMinV(int sprite) {
		return minV[sprite];
	}

	float getMaxV(int sprite) {
		return maxV[sprite];
	}

	public Vec3 getWaterRainColor(World world, int x, int z) {
		int waterColor = world.getBiomeGenForCoords(x, z).getWaterColorMultiplier();
		float red = rainR * (((waterColor >> 16) & 0xFF) / 255F);
		float green = rainG * (((waterColor >> 8) & 0xFF) / 255F);
		float blue = rainB * ((waterColor & 0xFF) / 255F);
		return Vec3.createVectorHelper(red, green, blue);
	}
}
