package com.hbm.render.util;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.SolarSystem;
import com.hbm.lib.RefStrings;
import com.hbm.render.tileentity.RenderSpaceTerminal;
import com.hbm.render.world.RenderCelestialSky;
import com.hbm.util.Clock;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

/**
 * Draws the icon of a celestial body, shared by the QMAW and NEI screens. Planets and moons are animated, stars are static, Kerr shows the unknown icon, and The All is a tesseract (the Space Terminal GUI draws it and The Hub as the unknown icon instead).
 */
@SideOnly(Side.CLIENT)
public final class CelestialBodyIconRenderer {

	private static final long ANIMATION_PERIOD_MS = 4000L;
	private static final ResourceLocation KERR_ICON = new ResourceLocation(RefStrings.MODID, "textures/misc/space/icon_unknown.png");

	private CelestialBodyIconRenderer() { }

	public static void drawBodyIcon(CelestialBody body, double x, double y, double size) {
		drawBodyIcon(body, x, y, size, 1F, 1F, 1F, 1F);
	}

	/** Draws the icon tinted by (red, green, blue, alpha); a dark opaque tint gives the body's silhouette. */
	public static void drawBodyIcon(CelestialBody body, double x, double y, double size, float red, float green, float blue, float alpha) {
		boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
		GL11.glColor4f(red, green, blue, alpha);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

		if(body == SolarSystem.kerr) {
			Minecraft.getMinecraft().getTextureManager().bindTexture(KERR_ICON);
			drawQuad(x, y, size, 0D, 0D, 1D, 1D);
		} else if(body.universe) {
			boolean wasDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
			// the 3D wireframe has negative z and would fail the depth test against the GUI background
			GL11.glDisable(GL11.GL_DEPTH_TEST);

			GL11.glPushMatrix();
			GL11.glTranslated(x + size / 2D, y + size / 2D, 0D);
			GL11.glScaled(size / 2D, size / 2D, size / 2D);
			GL11.glRotatef(20F, 1F, 0F, 0F);
			GL11.glRotatef((float) ((Clock.get_ms() % 12000L) / 12000D * 360D), 0F, 1F, 0F);
			RenderSpaceTerminal.drawTesseractWireframe(0.9D, 0.75F * red, 0.9F * green, 1F * blue, alpha);
			GL11.glPopMatrix();

			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glLineWidth(1F);
			if(wasDepth) GL11.glEnable(GL11.GL_DEPTH_TEST);
		} else {
			Minecraft.getMinecraft().getTextureManager().bindTexture(body.texture);

			double phase = (double) (Clock.get_ms() % ANIMATION_PERIOD_MS) / ANIMATION_PERIOD_MS;

			if(body.asteroid) {
				double centerX = x + size / 2D;
				double centerY = y + size / 2D;

				GL11.glPushMatrix();
				GL11.glTranslated(centerX, centerY, 0D);
				GL11.glRotatef((float) (phase * 360D), 0, 0, 1);
				GL11.glTranslated(-centerX, -centerY, 0D);
				drawQuad(x, y, size, 0D, 0D, 1D, 1D);
				GL11.glPopMatrix();
			} else if(body.parent == null) {
				// Star textures are 32x32 with an opaque 8x8 sun in the center (texels 12..19) and a faint glow around it.
				// Only the sun is sampled: the translucent glow showed as a dim square box around the icon.
				drawQuad(x, y, size, 0.375D, 0.375D, 0.625D, 0.625D);
			} else {
				drawQuad(x, y, size, phase, 0D, phase + 1D, 1D);
				if(MunTerraformOverlay.begin(body)) {
					drawQuad(x, y, size, phase, 0D, phase + 1D, 1D);
					MunTerraformOverlay.end(body);
				}
			}
		}

		if(!wasBlend) GL11.glDisable(GL11.GL_BLEND);
	}

	/** Space Terminal GUI icon: The All and The Hub are unknown there and show Kerr's question mark. */
	public static void drawTerminalBodyIcon(CelestialBody body, double x, double y, double size, float red, float green, float blue, float alpha) {
		boolean unknown = body.universe || "thehub".equals(body.id);
		drawBodyIcon(unknown ? SolarSystem.kerr : body, x, y, size, red, green, blue, alpha);
	}

	/** Artificial star icon: a flat fuel-coloured core with the star texture's shading over it, like the sky's fuelled sun. */
	public static void drawTintedStarIcon(double x, double y, double size, float red, float green, float blue) {
		boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(red, green, blue, 1F);
		drawQuad(x, y, size, 0D, 0D, 0D, 0D);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		Minecraft.getMinecraft().getTextureManager().bindTexture(RenderCelestialSky.STAR_TEXTURE);
		GL11.glColor4f(red, green, blue, RenderCelestialSky.FUELLED_CORE_SHADING);
		drawQuad(x, y, size, 0.375D, 0.375D, 0.625D, 0.625D);

		GL11.glColor4f(1F, 1F, 1F, 1F);
		if(!wasBlend) GL11.glDisable(GL11.GL_BLEND);
	}

	private static void drawQuad(double x, double y, double size, double u0, double v0, double u1, double v1) {
		double maxX = x + size;
		double maxY = y + size;

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(x, maxY, 0, u0, v1);
		tessellator.addVertexWithUV(maxX, maxY, 0, u1, v1);
		tessellator.addVertexWithUV(maxX, y, 0, u1, v0);
		tessellator.addVertexWithUV(x, y, 0, u0, v0);
		tessellator.draw();
	}
}
