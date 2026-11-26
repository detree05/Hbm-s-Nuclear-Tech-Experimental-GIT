package com.hbm.render.util;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.util.Clock;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;

/**
 * Draws the animated icon of a celestial body, shared by the QMAW and NEI screens.
 */
@SideOnly(Side.CLIENT)
public final class CelestialBodyIconRenderer {

	private static final long ANIMATION_PERIOD_MS = 4000L;

	private CelestialBodyIconRenderer() { }

	public static void drawBodyIcon(CelestialBody body, double x, double y, double size) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(body.texture);

		boolean wasBlend = GL11.glIsEnabled(GL11.GL_BLEND);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

		double phase = (double) (Clock.get_ms() % ANIMATION_PERIOD_MS) / ANIMATION_PERIOD_MS;

		if(body.asteroid) {
			double centerX = x + size / 2D;
			double centerY = y + size / 2D;

			GL11.glPushMatrix();
			GL11.glTranslated(centerX, centerY, 0D);
			GL11.glRotatef((float) (phase * 360D), 0, 0, 1);
			GL11.glTranslated(-centerX, -centerY, 0D);
			drawQuad(x, y, size, 0D);
			GL11.glPopMatrix();
		} else {
			drawQuad(x, y, size, phase);
		}

		if(!wasBlend) GL11.glDisable(GL11.GL_BLEND);
	}

	private static void drawQuad(double x, double y, double size, double uOffset) {
		double maxX = x + size;
		double maxY = y + size;

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();
		tessellator.addVertexWithUV(x, maxY, 0, uOffset, 1);
		tessellator.addVertexWithUV(maxX, maxY, 0, uOffset + 1, 1);
		tessellator.addVertexWithUV(maxX, y, 0, uOffset + 1, 0);
		tessellator.addVertexWithUV(x, y, 0, uOffset, 0);
		tessellator.draw();
	}
}
