package com.hbm.render.util;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.SolarSystem;
import com.hbm.lib.RefStrings;
import com.hbm.util.Clock;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

/**
 * Draws the icon of a celestial body, shared by the QMAW and NEI screens. Planets and moons are animated, stars are static, and Kerr shows the unknown icon.
 */
@SideOnly(Side.CLIENT)
public final class CelestialBodyIconRenderer {

	private static final long ANIMATION_PERIOD_MS = 4000L;
	private static final ResourceLocation KERR_ICON = new ResourceLocation(RefStrings.MODID, "textures/misc/space/icon_unknown.png");

	private CelestialBodyIconRenderer() { }

	public static void drawBodyIcon(CelestialBody body, double x, double y, double size) {
		boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

		if(body == SolarSystem.kerr) {
			Minecraft.getMinecraft().getTextureManager().bindTexture(KERR_ICON);
			drawQuad(x, y, size, 0D, 0D, 1D, 1D);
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
				// Star textures are 32x32 with an 8x8 sun in the center and a faint glow around it.
				// Sampling only the central half maps those 16x16 texels 1:1 onto the 16 px icon, making the sun bigger while keeping the glow.
				drawQuad(x, y, size, 0.25D, 0.25D, 0.75D, 0.75D);
			} else {
				drawQuad(x, y, size, phase, 0D, phase + 1D, 1D);
			}
		}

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
