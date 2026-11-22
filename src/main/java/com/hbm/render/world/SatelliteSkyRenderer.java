package com.hbm.render.world;

import java.util.Map;

import org.lwjgl.opengl.GL11;

import com.hbm.items.ISatChip;
import com.hbm.items.special.ItemSatellite;
import com.hbm.lib.RefStrings;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteOrbit;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class SatelliteSkyRenderer {

	private static final ResourceLocation SATELLITE_TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/satellite.png");
	private static final int ORBIT_SEGMENTS = 72;
	private static final float ORBIT_LINE_ALPHA = 0.35F;
	private static final float QUAD_SIZE = 0.5F;

	public static void renderSatellites(float partialTicks, WorldClient world, Minecraft mc, float solarAngle, float visibility) {
		if(visibility <= 0F) return;

		double worldTicks = world.getTotalWorldTime() + partialTicks;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
		{
			GL11.glEnable(GL11.GL_BLEND);
			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
			GL11.glColor4f(1F, 1F, 1F, 1F);

			Map<Integer, SatelliteOrbit> orbits = SatelliteSavedData.clientOrbits;
			for(Map.Entry<Integer, SatelliteOrbit> entry : orbits.entrySet()) {
				SatelliteOrbit orbit = entry.getValue();
				float alpha = orbit.getBlinkAlpha(worldTicks) * visibility;
				float orbitAngle = orbit.getAngle(worldTicks, entry.getKey());

				renderSatellite(mc, solarAngle, orbit, orbitAngle, alpha);
			}

			renderHeldSatellitePreview(mc, solarAngle, visibility, worldTicks);
		}
		GL11.glPopAttrib();

		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	private static void renderHeldSatellitePreview(Minecraft mc, float solarAngle, float visibility, double worldTicks) {
		if(mc.thePlayer == null) return;

		ItemStack held = mc.thePlayer.getHeldItem();
		if(!ItemSatellite.isRegisteredSatellite(held)) return;

		SatelliteOrbit orbit = SatelliteOrbit.fromStack(held);
		float alpha = orbit.getBlinkAlpha(worldTicks) * visibility;

		renderOrbitLine(solarAngle, orbit, alpha);
		float orbitAngle = orbit.getAngle(worldTicks, ISatChip.getFreqS(held));
		renderSatellite(mc, solarAngle, orbit, orbitAngle, alpha);
	}

	private static void renderSatellite(Minecraft mc, float solarAngle, SatelliteOrbit orbit, float orbitAngle, float alpha) {
		Tessellator tessellator = Tessellator.instance;
		float renderAltitude = orbit.getRadius();
		float r = ((orbit.color >> 16) & 0xFF) / 255F;
		float g = ((orbit.color >> 8) & 0xFF) / 255F;
		float b = (orbit.color & 0xFF) / 255F;

		GL11.glPushMatrix();
		{
			GL11.glRotatef(solarAngle * -360F, 1F, 0F, 0F);
			GL11.glRotatef(orbit.inclination, 0F, 0F, 1F);
			GL11.glRotatef(orbitAngle, 1F, 0F, 0F);

			GL11.glEnable(GL11.GL_TEXTURE_2D);
			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
			GL11.glColor4f(r, g, b, alpha);
			mc.renderEngine.bindTexture(SATELLITE_TEXTURE);

			tessellator.startDrawingQuads();
			tessellator.addVertexWithUV(-QUAD_SIZE, renderAltitude, -QUAD_SIZE, 0.0D, 0.0D);
			tessellator.addVertexWithUV(QUAD_SIZE, renderAltitude, -QUAD_SIZE, 0.0D, 1.0D);
			tessellator.addVertexWithUV(QUAD_SIZE, renderAltitude, QUAD_SIZE, 1.0D, 1.0D);
			tessellator.addVertexWithUV(-QUAD_SIZE, renderAltitude, QUAD_SIZE, 1.0D, 0.0D);
			tessellator.draw();
			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		}
		GL11.glPopMatrix();

		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	private static void renderOrbitLine(float solarAngle, SatelliteOrbit orbit, float alpha) {
		Tessellator tessellator = Tessellator.instance;
		float renderAltitude = orbit.getRadius();
		float r = ((orbit.color >> 16) & 0xFF) / 255F;
		float g = ((orbit.color >> 8) & 0xFF) / 255F;
		float b = (orbit.color & 0xFF) / 255F;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glLineWidth(1F);
		GL11.glColor4f(r, g, b, ORBIT_LINE_ALPHA * alpha);

		GL11.glPushMatrix();
		{
			GL11.glRotatef(solarAngle * -360F, 1F, 0F, 0F);
			GL11.glRotatef(orbit.inclination, 0F, 0F, 1F);

			tessellator.startDrawing(GL11.GL_LINE_LOOP);
			for(int i = 0; i < ORBIT_SEGMENTS; i++) {
				double angle = Math.PI * 2.0D * i / ORBIT_SEGMENTS;
				tessellator.addVertex(0.0D, renderAltitude * Math.cos(angle), renderAltitude * Math.sin(angle));
			}
			tessellator.draw();
		}
		GL11.glPopMatrix();

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}
}
