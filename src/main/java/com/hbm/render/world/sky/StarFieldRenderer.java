/**
 * Adapted from Astrocraft by lwhrvw (https://modrinth.com/mod/astrocraft)
 *
 * MIT License
 *
 * Copyright (c) 2021 lwhrvw
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.hbm.render.world.sky;

import java.util.Random;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class StarFieldRenderer {

	private static final int GL_CONSTANT_ALPHA = 0x8003;
	private static final float STAR_OPACITY = 0.8F;
	private static final float BASE_RADIUS = 0.3F;
	private static final float MINIMUM_RADIUS = 0.1F;
	private static final float BRIGHTNESS_POWER = 3.0F;
	private static final float SATURATION = 0.894F;
	private static final float BASE_R = 0.624F;
	private static final float BASE_G = 0.686F;
	private static final float BASE_B = 0.812F;

	private static final double SKY_DISTANCE = 100.0D;
	private static final double OBLIQUITY = Math.toRadians(23.4393D);
	private static final double POLE_X = Math.cos(OBLIQUITY);
	private static final double POLE_Z = Math.sin(OBLIQUITY);

	private static final float DEEPSKY_BRIGHTNESS = 0.02F * 50.0F * (float)SkyCatalog.MAGNITUDE_LIMIT / 10.0F;
	private static final double GLOBULAR_POPULATE_FROM = 12.0D;
	private static final float SKYBOX_AREA = 64800.0F;
	private static final double REBUILD_SCALE_RATIO = 1.2D;

	private static int starDisplayList = -1;
	private static double builtScale = 1.0D;
	private static double builtGain = 0.0D;

	public static void render(float starVisibility, float deepskyVisibility) {
		if(starVisibility <= 0.0001F && deepskyVisibility <= 0.0001F) return;

		// A virtual exposure darkens the background; the system bodies keep their own boost
		float backgroundExposure = (float) SkyView.getBackgroundExposure();

		Minecraft mc = Minecraft.getMinecraft();
		boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);

		if(deepskyVisibility * backgroundExposure > 0.0001F) {
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
			renderDeepSky(mc, deepskyVisibility * backgroundExposure);
		}

		if(starVisibility * backgroundExposure > 0.0001F) {
			double scale = SkyView.getScale();
			double gain = SkyView.getMagnitudeGain() - SkyView.getExposureMagnitudeGain();
			double scaleRatio = scale / builtScale;
			if(starDisplayList < 0 || scaleRatio < 1.0D / REBUILD_SCALE_RATIO || scaleRatio > REBUILD_SCALE_RATIO || Math.abs(gain - builtGain) > 0.05D) {
				if(starDisplayList >= 0) GLAllocation.deleteDisplayLists(starDisplayList);
				buildStarDisplayList(scale, gain);
			}

			GL11.glDisable(GL11.GL_TEXTURE_2D);
			GL14.glBlendColor(0.0F, 0.0F, 0.0F, starVisibility * STAR_OPACITY * backgroundExposure);
			GL11.glBlendFunc(GL_CONSTANT_ALPHA, GL11.GL_ONE);
			GL11.glCallList(starDisplayList);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
			GL14.glBlendColor(0.0F, 0.0F, 0.0F, 0.0F);
			GL11.glEnable(GL11.GL_TEXTURE_2D);
		}

		if(cull) GL11.glEnable(GL11.GL_CULL_FACE);
	}

	private static void buildStarDisplayList(double buildScale, double buildGain) {
		starDisplayList = GLAllocation.generateDisplayLists(1);
		GL11.glPushMatrix();
		GL11.glNewList(starDisplayList, GL11.GL_COMPILE);

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();

		for(CatalogStar star : SkyCatalog.get().getStars()) {
			addStar(tessellator, star.x, star.y, star.z, star.magnitude, star.r, star.g, star.b, buildScale, buildGain);
		}

		for(DeepSkyObject object : SkyCatalog.get().getDeepSkyObjects()) {
			if(!DeepSkyObject.TYPE_GLOBULAR.equals(object.type)) continue;

			float[] color = StarColors.fromIndex(object.bvindex);
			addStar(tessellator, object.x, object.y, object.z, object.magnitude, color[0], color[1], color[2], buildScale, buildGain);
			addGlobularMembers(tessellator, object, buildScale, buildGain);
		}

		tessellator.draw();
		GL11.glEndList();
		GL11.glPopMatrix();

		builtScale = buildScale;
		builtGain = buildGain;
	}

	private static void addStar(Tessellator tessellator, float px, float py, float pz, float magnitude, float red, float green, float blue, double buildScale, double buildGain) {
		double dx = px;
		double dy = py;
		double dz = pz;
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if(length <= 0.0D) return;

		dx /= length;
		dy /= length;
		dz /= length;

		double magn = magnitude < 0.0D ? -Math.log1p(-magnitude) : magnitude;

		StarAppearance appearance = starAppearance(magnitude - buildGain, red, green, blue);
		if(appearance == null) return;

		double[] basis = basis(dx, dy, dz);
		double westX = basis[3];
		double westY = basis[4];
		double westZ = basis[5];
		double southX = basis[6];
		double southY = basis[7];
		double southZ = basis[8];

		double ra = Math.atan2(-dz, dy);
		double rotation = -magn * 2.0D * Math.PI - ra;
		double cos = Math.cos(rotation);
		double sin = Math.sin(rotation);

		double ux = cos * westX - sin * southX;
		double uy = cos * westY - sin * southY;
		double uz = cos * westZ - sin * southZ;
		double vx = sin * westX + cos * southX;
		double vy = sin * westY + cos * southY;
		double vz = sin * westZ + cos * southZ;

		double extent = getPointExtent(buildScale);
		double cx = dx * SKY_DISTANCE;
		double cy = dy * SKY_DISTANCE;
		double cz = dz * SKY_DISTANCE;

		for(int pass = 0; pass < appearance.passes; pass++) {
			tessellator.setColorOpaque_F(appearance.red, appearance.green, appearance.blue);
			tessellator.addVertex(cx + ux * extent - vx * extent, cy + uy * extent - vy * extent, cz + uz * extent - vz * extent);
			tessellator.addVertex(cx + ux * extent + vx * extent, cy + uy * extent + vy * extent, cz + uz * extent + vz * extent);
			tessellator.addVertex(cx - ux * extent + vx * extent, cy - uy * extent + vy * extent, cz - uz * extent + vz * extent);
			tessellator.addVertex(cx - ux * extent - vx * extent, cy - uy * extent - vy * extent, cz - uz * extent - vz * extent);
		}
	}

	/**
	 * Draws a single star-sized point at (0, SKY_DISTANCE, 0) in the current transform, so a body
	 * that is too small to resolve can fade into the catalog stars. The quad is laid in the x/z
	 * plane like the planet disk, and uses the same colours and passes a catalog star of the given
	 * magnitude gets. The caller owns the additive blend function afterwards.
	 */
	public static void renderPoint(double magnitude, float red, float green, float blue, float alpha, double scale) {
		StarAppearance appearance = starAppearance(magnitude, red, green, blue);
		if(appearance == null) return;

		for(int pass = 0; pass < appearance.passes; pass++) {
			drawPoint(appearance.red, appearance.green, appearance.blue, alpha, scale);
		}
	}

	/**
	 * Draws one star-sized point at (0, SKY_DISTANCE, 0) in exactly the given colour, never lerped
	 * towards the star base colour. Its brightness scales the colour so faint points dim while
	 * coloured ones stay saturated. The caller owns the additive blend function afterwards.
	 */
	public static void renderTintedPoint(double magnitude, float red, float green, float blue, float alpha, double scale) {
		float intensity = Math.min(1.0F, brightness(magnitude));

		if(red * intensity + green * intensity + blue * intensity <= 0.0001F) return;

		drawPoint(red * intensity, green * intensity, blue * intensity, alpha, scale);
	}

	/** Half-extent of the quad that renderPoint and renderTintedPoint draw at the given sky scale. */
	public static double getPointExtent(double scale) {
		return SKY_DISTANCE * MINIMUM_RADIUS / 90.0D * Math.PI / 2.0D * scale;
	}

	private static void drawPoint(float red, float green, float blue, float alpha, double scale) {
		double extent = getPointExtent(scale);
		float vertexAlpha = alpha * STAR_OPACITY;

		Tessellator tessellator = Tessellator.instance;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);

		tessellator.startDrawingQuads();
		tessellator.setColorRGBA_F(red, green, blue, vertexAlpha);
		tessellator.addVertex(-extent, SKY_DISTANCE, -extent);
		tessellator.addVertex(extent, SKY_DISTANCE, -extent);
		tessellator.addVertex(extent, SKY_DISTANCE, extent);
		tessellator.addVertex(-extent, SKY_DISTANCE, extent);
		tessellator.draw();

		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	private static float brightness(double magnitude) {
		double effectiveMagnitude = magnitude;
		if(effectiveMagnitude < 0.0D) effectiveMagnitude = -Math.log1p(-effectiveMagnitude);

		float total = (float)Math.pow(BRIGHTNESS_POWER, -effectiveMagnitude);
		float lightRadius = BASE_RADIUS * (float)Math.sqrt(total);
		return lightRadius / MINIMUM_RADIUS;
	}

	private static StarAppearance starAppearance(double magnitude, float red, float green, float blue) {
		float brightness = brightness(magnitude);
		float capped = Math.min(brightness, 1.0F);
		float purkinje = capped / (capped + 1.0F);

		float baseR = lerp(BASE_R, red * (BASE_R + (1.0F - BASE_R) * purkinje), SATURATION);
		float baseG = lerp(BASE_G, green * (BASE_G + (1.0F - BASE_G) * purkinje), SATURATION);
		float baseB = lerp(BASE_B, blue * (BASE_B + (1.0F - BASE_B) * purkinje), SATURATION);

		if(baseR * capped + baseG * capped + baseB * capped <= 0.0001F) return null;

		int passes = brightness > 1.0F ? Math.min(3, (int)Math.ceil(brightness)) : 1;
		float passMultiplier = Math.min(1.0F, brightness / passes);

		return new StarAppearance(baseR * passMultiplier, baseG * passMultiplier, baseB * passMultiplier, passes);
	}

	private static final class StarAppearance {
		private final float red;
		private final float green;
		private final float blue;
		private final int passes;

		private StarAppearance(float red, float green, float blue, int passes) {
			this.red = red;
			this.green = green;
			this.blue = blue;
			this.passes = passes;
		}
	}

	private static void addGlobularMembers(Tessellator tessellator, DeepSkyObject object, double buildScale, double buildGain) {
		double dx = object.x;
		double dy = object.y;
		double dz = object.z;
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if(length <= 0.0D) return;

		dx /= length;
		dy /= length;
		dz /= length;

		long seed = 1125899906842597L;
		seed = seed * 31L + Float.floatToIntBits(object.x);
		seed = seed * 31L + Float.floatToIntBits(object.y);
		seed = seed * 31L + Float.floatToIntBits(object.z);
		seed = seed * 31L + Float.floatToIntBits(object.magnitude);

		Random rand = new Random(seed);
		double[] eastNorth = eastNorth(dx, dy, dz);
		int starIndex = (int)Math.pow(10.0D, 0.4D * (GLOBULAR_POPULATE_FROM - object.magnitude - 4.0D));

		while(starIndex < 10000) {
			double u = rand.nextDouble();
			double angle = Math.PI * 2.0D * rand.nextDouble();
			double offset = Math.toRadians(object.hmradius * Math.sqrt(u / (1.0D - u)));
			double sinOffset = Math.sin(offset);
			double cosOffset = Math.cos(offset);
			double dirX = eastNorth[0] * Math.sin(angle) + eastNorth[3] * Math.cos(angle);
			double dirY = eastNorth[1] * Math.sin(angle) + eastNorth[4] * Math.cos(angle);
			double dirZ = eastNorth[2] * Math.sin(angle) + eastNorth[5] * Math.cos(angle);

			double mx = dx * cosOffset + dirX * sinOffset;
			double my = dy * cosOffset + dirY * sinOffset;
			double mz = dz * cosOffset + dirZ * sinOffset;

			double magn = object.magnitude + 2.5D * Math.log10(starIndex + 1.0D) + 4.0D;
			if(magn > SkyCatalog.MAGNITUDE_LIMIT) break;

			float[] color = StarColors.fromIndex(object.bvindex + Math.abs(rand.nextGaussian() * 0.75D));
			addStar(tessellator, (float)mx, (float)my, (float)mz, (float)magn, color[0], color[1], color[2], buildScale, buildGain);
			starIndex++;
		}
	}

	private static void renderDeepSky(Minecraft mc, float deepskyVisibility) {
		Tessellator tessellator = Tessellator.instance;

		GL11.glPushMatrix();
		GL11.glRotatef(180.0F - 23.4393F, 0.0F, 1.0F, 0.0F);

		for(DeepSkyObject object : SkyCatalog.get().getDeepSkyObjects()) {
			if(DeepSkyObject.TYPE_SKYBOX.equals(object.type)) {
				renderSkybox(mc, tessellator, object, deepskyVisibility);
				continue;
			}

			float area = DeepSkyObject.TYPE_GLOBULAR.equals(object.type) ? 4.0F * object.hmradius * object.hmradius : object.width * object.height;
			if(area < 0.01F) continue;

			float brightness = textureBrightness(object.magnitude, area) * deepskyVisibility;
			if(brightness <= 0.0001F) continue;

			float[] color = DeepSkyObject.TYPE_GLOBULAR.equals(object.type) ? StarColors.fromIndex(object.bvindex) : new float[] { 1.0F, 1.0F, 1.0F };
			setColor(color, brightness);

			if(object.texture != null) {
				float halfX = DeepSkyObject.TYPE_GLOBULAR.equals(object.type) ? (float)Math.toRadians(4.0D * object.hmradius) : (float)Math.toRadians(object.height / 2.0D);
				float halfZ = DeepSkyObject.TYPE_GLOBULAR.equals(object.type) ? (float)Math.toRadians(4.0D * object.hmradius) : (float)Math.toRadians(object.width / 2.0D);

				GL11.glPushMatrix();
				GL11.glRotatef(180.0F - object.rightAscension, 1.0F, 0.0F, 0.0F);
				GL11.glRotatef(object.declination, 0.0F, 0.0F, -1.0F);
				GL11.glRotatef(object.orientation, 0.0F, -1.0F, 0.0F);
				drawTexturedQuad(mc, tessellator, object.texture, halfX, halfZ);
				GL11.glPopMatrix();
			}
		}

		GL11.glPopMatrix();
	}

	private static void renderSkybox(Minecraft mc, Tessellator tessellator, DeepSkyObject object, float deepskyVisibility) {
		if(object.skybox == null) return;

		float brightness = textureBrightness(object.magnitude, SKYBOX_AREA) * deepskyVisibility;
		if(brightness <= 0.0001F) return;

		setColor(new float[] { 1.0F, 1.0F, 1.0F }, brightness);

		GL11.glPushMatrix();
		GL11.glRotatef(180.0F - object.rightAscension, 1.0F, 0.0F, 0.0F);
		GL11.glRotatef(object.declination, 0.0F, 0.0F, -1.0F);
		GL11.glRotatef(object.orientation, 0.0F, -1.0F, 0.0F);
		// Keep the cube corners well inside the far plane at low render distances
		GL11.glScalef(0.5F, 0.5F, 0.5F);

		drawSkyboxFace(mc, tessellator, object.skybox[DeepSkyObject.PZ], 0.0F, 0.0F, 0.0F, 0.0F);
		drawSkyboxFace(mc, tessellator, object.skybox[DeepSkyObject.PY], 90.0F, 0.0F, 0.0F, -1.0F);
		drawSkyboxFace(mc, tessellator, object.skybox[DeepSkyObject.PX], 90.0F, 1.0F, 0.0F, 0.0F);
		drawSkyboxFace(mc, tessellator, object.skybox[DeepSkyObject.NZ], 180.0F, 1.0F, 0.0F, 0.0F);
		drawSkyboxFace(mc, tessellator, object.skybox[DeepSkyObject.NY], 90.0F, 0.0F, 0.0F, 1.0F);
		drawSkyboxFace(mc, tessellator, object.skybox[DeepSkyObject.NX], 90.0F, -1.0F, 0.0F, 0.0F);

		GL11.glPopMatrix();
	}

	private static void drawSkyboxFace(Minecraft mc, Tessellator tessellator, ResourceLocation texture, float angle, float axisX, float axisY, float axisZ) {
		if(texture == null) return;

		GL11.glPushMatrix();
		if(angle != 0.0F) GL11.glRotatef(angle, axisX, axisY, axisZ);
		drawTexturedQuad(mc, tessellator, texture, 1.0F, 1.0F);
		GL11.glPopMatrix();
	}

	private static void drawTexturedQuad(Minecraft mc, Tessellator tessellator, ResourceLocation texture, float halfX, float halfZ) {
		if(texture == null) return;

		mc.renderEngine.bindTexture(texture);

		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(-halfX * 100.0F, -100.0F, halfZ * 100.0F, 0.0D, 0.0D);
		tessellator.addVertexWithUV(halfX * 100.0F, -100.0F, halfZ * 100.0F, 0.0D, 1.0D);
		tessellator.addVertexWithUV(halfX * 100.0F, -100.0F, -halfZ * 100.0F, 1.0D, 1.0D);
		tessellator.addVertexWithUV(-halfX * 100.0F, -100.0F, -halfZ * 100.0F, 1.0D, 0.0D);
		tessellator.draw();
	}

	private static void setColor(float[] color, float brightness) {
		float r = color[0] * BASE_R * brightness;
		float g = color[1] * BASE_G * brightness;
		float b = color[2] * BASE_B * brightness;
		GL11.glColor4f(r, g, b, 1.0F);
	}

	private static float textureBrightness(float magnitude, float area) {
		double surfaceFlux = area > 0.0F ? Math.pow(10.0D, -0.4D * magnitude) / area : 0.0D;
		return DEEPSKY_BRIGHTNESS * (float)Math.cbrt(surfaceFlux);
	}

	private static double[] basis(double dx, double dy, double dz) {
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if(length <= 0.0D) {
			return new double[] { 0.0D, 1.0D, 0.0D, -1.0D, 0.0D, 0.0D, 0.0D, 0.0D, 1.0D };
		}

		dx /= length;
		dy /= length;
		dz /= length;

		double eastX = -POLE_Z * dy;
		double eastY = POLE_Z * dx - POLE_X * dz;
		double eastZ = POLE_X * dy;
		double eastLength = Math.sqrt(eastX * eastX + eastY * eastY + eastZ * eastZ);
		if(eastLength <= 0.000001D) {
			eastX = 1.0D;
			eastY = 0.0D;
			eastZ = 0.0D;
			eastLength = 1.0D;
		}
		eastX /= eastLength;
		eastY /= eastLength;
		eastZ /= eastLength;

		double northX = dy * eastZ - dz * eastY;
		double northY = dz * eastX - dx * eastZ;
		double northZ = dx * eastY - dy * eastX;

		double westX = -eastX;
		double westY = -eastY;
		double westZ = -eastZ;
		double southX = -northX;
		double southY = -northY;
		double southZ = -northZ;

		return new double[] { dx, dy, dz, westX, westY, westZ, southX, southY, southZ };
	}

	private static double[] eastNorth(double dx, double dy, double dz) {
		double eastX = -POLE_Z * dy;
		double eastY = POLE_Z * dx - POLE_X * dz;
		double eastZ = POLE_X * dy;
		double eastLength = Math.sqrt(eastX * eastX + eastY * eastY + eastZ * eastZ);
		if(eastLength <= 0.000001D) {
			eastX = 1.0D;
			eastY = 0.0D;
			eastZ = 0.0D;
			eastLength = 1.0D;
		}
		eastX /= eastLength;
		eastY /= eastLength;
		eastZ /= eastLength;

		double northX = dy * eastZ - dz * eastY;
		double northY = dz * eastX - dx * eastZ;
		double northZ = dx * eastY - dy * eastX;

		return new double[] { eastX, eastY, eastZ, northX, northY, northZ };
	}

	private static float lerp(float from, float to, float t) {
		return from + (to - from) * t;
	}
}
