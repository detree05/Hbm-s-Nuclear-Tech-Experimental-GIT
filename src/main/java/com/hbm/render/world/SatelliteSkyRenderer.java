package com.hbm.render.world;

import java.util.Map;

import org.lwjgl.opengl.GL11;

import com.hbm.items.ISatChip;
import com.hbm.items.special.ItemSatellite;
import com.hbm.lib.RefStrings;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.render.world.sky.SkyView;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteOrbit;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.util.AstronomyUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class SatelliteSkyRenderer {

	private static final ResourceLocation SATELLITE_TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/satellite.png");
	private static final int ORBIT_SEGMENTS = 72;
	private static final float ORBIT_LINE_ALPHA = 0.35F;
	private static final float QUAD_SIZE = 0.5F;
	private static final float ICON_SIZE = QUAD_SIZE * 0.5F;
	private static final float DETAIL_START_FACTOR = 6F;
	private static final float DETAIL_FULL_FACTOR = 12F;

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
				float blinkAlpha = orbit.getBlinkAlpha(worldTicks);
				float orbitAngle = orbit.getAngle(worldTicks, entry.getKey());
				ItemStack icon = XSatelliteRegistry.getItemForId(orbit.typeId);

				renderSatellite(mc, solarAngle, orbit, orbitAngle, blinkAlpha, visibility, icon, entry.getKey());
			}

			renderHeldSatellitePreview(mc, solarAngle, visibility, worldTicks);
		}
		GL11.glPopAttrib();

		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	private static float getDetail(SatelliteOrbit orbit) {
		// How many times larger the sprite looks than a default-altitude satellite at the configured FOV.
		return smoothstep(DETAIL_START_FACTOR, DETAIL_FULL_FACTOR, (float) (AstronomyUtil.DEFAULT_ALTITUDE_KM / (orbit.getRadius() * SkyView.getScale())));
	}

	private static float smoothstep(float edge0, float edge1, float x) {
		float t = Math.max(0F, Math.min(1F, (x - edge0) / (edge1 - edge0)));
		return t * t * (3F - 2F * t);
	}

	private static void renderHeldSatellitePreview(Minecraft mc, float solarAngle, float visibility, double worldTicks) {
		if(mc.thePlayer == null) return;

		ItemStack held = mc.thePlayer.getHeldItem();
		if(!ItemSatellite.isRegisteredSatellite(held)) return;

		SatelliteOrbit orbit = SatelliteOrbit.fromStack(held);
		float blinkAlpha = orbit.getBlinkAlpha(worldTicks);

		renderOrbitLine(solarAngle, orbit, blinkAlpha * visibility);
		float orbitAngle = orbit.getAngle(worldTicks, ISatChip.getFreqS(held));
		renderSatellite(mc, solarAngle, orbit, orbitAngle, blinkAlpha, visibility, held, -1);
	}

	private static void renderSatellite(Minecraft mc, float solarAngle, SatelliteOrbit orbit, float orbitAngle, float blinkAlpha, float visibility, ItemStack iconStack, int frequency) {
		Tessellator tessellator = Tessellator.instance;
		float renderAltitude = orbit.getRadius();
		float r = ((orbit.color >> 16) & 0xFF) / 255F;
		float g = ((orbit.color >> 8) & 0xFF) / 255F;
		float b = (orbit.color & 0xFF) / 255F;
		float detail = getDetail(orbit);
		float crossAlpha = blinkAlpha * visibility * (1F - detail);
		float iconAlpha = visibility * detail;

		if(frequency >= 0) SkyTargets.report(SkyTargets.satelliteId(frequency), Math.max(visibility * (1F - detail), iconAlpha));

		IIcon icon = iconStack == null ? null : iconStack.getIconIndex();
		boolean drawCross = crossAlpha > 0.001F;
		boolean drawIcon = iconAlpha > 0.001F && icon != null;
		if(!drawCross && !drawIcon) return;

		GL11.glPushMatrix();
		{
			GL11.glRotatef(solarAngle * -360F, 1F, 0F, 0F);
			GL11.glRotatef(orbit.inclination, 0F, 0F, 1F);
			GL11.glRotatef(orbitAngle, 1F, 0F, 0F);

			GL11.glEnable(GL11.GL_TEXTURE_2D);

			if(drawCross) {
				OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
				GL11.glColor4f(r, g, b, crossAlpha);
				mc.renderEngine.bindTexture(SATELLITE_TEXTURE);

				tessellator.startDrawingQuads();
				tessellator.addVertexWithUV(-QUAD_SIZE, renderAltitude, -QUAD_SIZE, 0.0D, 0.0D);
				tessellator.addVertexWithUV(QUAD_SIZE, renderAltitude, -QUAD_SIZE, 0.0D, 1.0D);
				tessellator.addVertexWithUV(QUAD_SIZE, renderAltitude, QUAD_SIZE, 1.0D, 1.0D);
				tessellator.addVertexWithUV(-QUAD_SIZE, renderAltitude, QUAD_SIZE, 1.0D, 0.0D);
				tessellator.draw();
			}

			if(drawIcon) {
				OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
				GL11.glColor4f(1F, 1F, 1F, iconAlpha);
				mc.renderEngine.bindTexture(TextureMap.locationItemsTexture);

				float minU = icon.getMinU();
				float maxU = icon.getMaxU();
				float minV = icon.getMinV();
				float maxV = icon.getMaxV();

				tessellator.startDrawingQuads();
				tessellator.addVertexWithUV(-ICON_SIZE, renderAltitude, -ICON_SIZE, minU, maxV);
				tessellator.addVertexWithUV(ICON_SIZE, renderAltitude, -ICON_SIZE, maxU, maxV);
				tessellator.addVertexWithUV(ICON_SIZE, renderAltitude, ICON_SIZE, maxU, minV);
				tessellator.addVertexWithUV(-ICON_SIZE, renderAltitude, ICON_SIZE, minU, minV);
				tessellator.draw();
			}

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
