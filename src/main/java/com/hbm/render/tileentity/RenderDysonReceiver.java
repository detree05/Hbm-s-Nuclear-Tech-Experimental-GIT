package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.dim.state.StarRingsClient;
import com.hbm.main.MainRegistry;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.shader.ShaderPackCompat;
import com.hbm.render.util.BeamPronter;
import com.hbm.render.util.BeamPronter.EnumBeamType;
import com.hbm.render.util.BeamPronter.EnumWaveType;
import com.hbm.saveddata.StarRingsSavedData;
import com.hbm.tileentity.machine.TileEntityDysonReceiver;
import com.hbm.util.Clock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.IItemRenderer;

public class RenderDysonReceiver extends TileEntitySpecialRenderer implements IItemRendererProvider {

	private static final float[] FALLBACK_TINT = { 1F, 0.55F, 0.1F };
	private static final double[][] SHAFT_SIDES = { { 1, 1 }, { -1, 1 }, { -1, -1 }, { 1, -1 } };
	private static final double[] SHAFT_VERTICES = buildShaftVertices();
	private static final Vec3 LASER = Vec3.createVectorHelper(0, -11.19, 0);

	@Override
	public void renderTileEntityAt(TileEntity tileEntity, double x, double y, double z, float f) {
		TileEntityDysonReceiver receiver = (TileEntityDysonReceiver) tileEntity;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);

		float rotation = 0F;
		switch(tileEntity.getBlockMetadata() - BlockDummyable.offset) {
		case 2: rotation = 0F; break;
		case 4: rotation = 90F; break;
		case 3: rotation = 180F; break;
		case 5: rotation = 270F; break;
		}
		GL11.glRotatef(rotation, 0F, 1F, 0F);

		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(ResourceManager.dyson_receiver_tex);

		ResourceManager.dyson_receiver.renderPart("Base");

		float[] tint = StarRingsClient.getFuelTint(receiver.artificial ? StarRingsSavedData.artificialKey(receiver.trackedFreq) : StarRingsSavedData.KERBOL);
		if(tint == null) tint = FALLBACK_TINT;

		float yaw = receiver.prevYaw + (receiver.yaw - receiver.prevYaw) * f;
		float tilt = 90F - (receiver.prevPitch + (receiver.pitch - receiver.prevPitch) * f);

		GL11.glPushMatrix();
		GL11.glRotatef(yaw - rotation, 0F, 1F, 0F);
		ResourceManager.dyson_receiver.renderPart("Yaw");
		// Pinion rolls on the sector gear (ratio 26/12)
		GL11.glPushMatrix();
		GL11.glTranslatef(0F, 10.476F, 0F);
		GL11.glRotatef(-tilt * 26F / 12F, 1F, 0F, 0F);
		GL11.glTranslatef(0F, -10.476F, 0F);
		ResourceManager.dyson_receiver.renderPart("Pinion");
		GL11.glPopMatrix();
		GL11.glTranslatef(0F, 13.5F, 0F);
		GL11.glRotatef(tilt, 1F, 0F, 0F);
		GL11.glTranslatef(0F, -13.5F, 0F);
		ResourceManager.dyson_receiver.renderPart("Dish");

		GL11.glPushMatrix();
		GL11.glRotatef(receiver.prevFan + (receiver.fan - receiver.prevFan) * f, 0F, 1F, 0F);
		ResourceManager.dyson_receiver.renderPart("Fan");
		GL11.glPopMatrix();

		boolean receiving = receiver.status == 0;
		renderTinted("Glow", receiving, tint);
		// the secondary mirror faces down, where the standard lighting gives only ambient: unlit while idle
		if(receiving) {
			renderTinted("Mirror", true, tint);
			// COMPAT(Angelica): the reflected light is not drawn in the shadow pass (BeamPronter skips it on its own)
			if(Minecraft.getMinecraft().gameSettings.fancyGraphics && !ShaderPackCompat.isShadowPass()) drawReflections(tint);
			drawLaser(receiver, tint);
		} else {
			GL11.glDisable(GL11.GL_LIGHTING);
			ResourceManager.dyson_receiver.renderPart("Mirror");
			GL11.glEnable(GL11.GL_LIGHTING);
		}
		GL11.glPopMatrix();

		// COMPAT(Angelica): the plasma is not drawn in the shadow pass
		if(receiving && !ShaderPackCompat.isShadowPass()) {
			RenderFusionTorus.drawPlasma(ResourceManager.dyson_receiver, Clock.get_ms(), tint[0], tint[1], tint[2], MainRegistry.proxy.me().getDistanceSq(receiver.xCoord + 0.5, receiver.yCoord + 2.5, receiver.zCoord + 0.5) < 100 * 100);
		}

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	/** The starlight the mirror wall throws into the secondary, like the solar boiler's heliostat beams: one faint
	 * additive shaft from the middle of each 4 x 4 panel to the secondary's face (numbers: docs/agents/11). */
	private static void drawReflections(float[] tint) {
		float lastX = OpenGlHelper.lastBrightnessX;
		float lastY = OpenGlHelper.lastBrightnessY;
		ShaderPackCompat.setGlowLightmap();
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0F);
		GL11.glDepthMask(false);

		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		for(int v = 0; v < SHAFT_VERTICES.length; v += 12) {
			tess.setColorRGBA_F(tint[0], tint[1], tint[2], 0.03F);
			tess.addVertex(SHAFT_VERTICES[v], SHAFT_VERTICES[v + 1], SHAFT_VERTICES[v + 2]);
			tess.addVertex(SHAFT_VERTICES[v + 3], SHAFT_VERTICES[v + 4], SHAFT_VERTICES[v + 5]);
			tess.setColorRGBA_F(tint[0], tint[1], tint[2], 0.08F);
			tess.addVertex(SHAFT_VERTICES[v + 6], SHAFT_VERTICES[v + 7], SHAFT_VERTICES[v + 8]);
			tess.addVertex(SHAFT_VERTICES[v + 9], SHAFT_VERTICES[v + 10], SHAFT_VERTICES[v + 11]);
		}
		tess.draw();

		GL11.glDepthMask(true);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
	}

	/** Builds the 24 reflection shafts' four sides once; drawReflections emits them with the tint. */
	private static double[] buildShaftVertices() {
		double[] vertices = new double[24 * 4 * 4 * 3];
		int v = 0;
		for(int i = 0; i < 4; i++) {
			for(int k = 0; k < 6; k++) {
				double px = 4 * i - 6, pz = 4 * k - 10;
				double x0 = px, y0 = 18 + (px * px + pz * pz) / 36, z0 = pz;
				double x1 = px * 0.08, y1 = 26.2, z1 = pz * 0.08;
				double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
				double len = Math.sqrt(dx * dx + dy * dy + dz * dz), flat = Math.sqrt(dx * dx + dz * dz);
				double ax = -dz / flat, az = dx / flat;   // across the shaft, level
				double bx = (dy * az) / len, by = (dz * ax - dx * az) / len, bz = (-dy * ax) / len;   // d x a
				for(int s = 0; s < 4; s++) {
					double[] p = SHAFT_SIDES[s], q = SHAFT_SIDES[(s + 1) % 4];
					vertices[v++] = x0 + (ax * p[0] + bx * p[1]) * 0.75;
					vertices[v++] = y0 + by * p[1] * 0.75;
					vertices[v++] = z0 + (az * p[0] + bz * p[1]) * 0.75;
					vertices[v++] = x0 + (ax * q[0] + bx * q[1]) * 0.75;
					vertices[v++] = y0 + by * q[1] * 0.75;
					vertices[v++] = z0 + (az * q[0] + bz * q[1]) * 0.75;
					vertices[v++] = x1 + (ax * q[0] + bx * q[1]) * 0.15;
					vertices[v++] = y1 + by * q[1] * 0.15;
					vertices[v++] = z1 + (az * q[0] + bz * q[1]) * 0.15;
					vertices[v++] = x1 + (ax * p[0] + bx * p[1]) * 0.15;
					vertices[v++] = y1 + by * p[1] * 0.15;
					vertices[v++] = z1 + (az * p[0] + bz * p[1]) * 0.15;
				}
			}
		}
		return vertices;
	}

	/** The laser the secondary throws down through the mirror wall's 1 x 1 hole onto the baffle tube's floor, drawn like
	 * the original NTM receiver's beam (a straight and a jittering one) in the star's colour (numbers: docs/agents/11). */
	private static void drawLaser(TileEntityDysonReceiver receiver, float[] tint) {
		int color = (int) (tint[0] * 255) << 16 | (int) (tint[1] * 255) << 8 | (int) (tint[2] * 255);   // the tint is scaled to its largest channel 1
		GL11.glPushMatrix();
		GL11.glTranslatef(0F, 26.1F, 0F);
		BeamPronter.prontBeamwithDepth(LASER, EnumWaveType.SPIRAL, EnumBeamType.SOLID, color, color, 0, 1, 0F, 2, 0.4F);
		BeamPronter.prontBeamwithDepth(LASER, EnumWaveType.RANDOM, EnumBeamType.SOLID, color, color, (int) (receiver.getWorldObj().getTotalWorldTime() % 1000), 5, 0.0625F, 2, 0.4F);
		GL11.glPopMatrix();
		GL11.glEnable(GL11.GL_CULL_FACE);   // BeamPronter leaves it off
	}

	private static void renderTinted(String part, boolean lit, float[] tint) {
		float lastBrightnessX = 0F, lastBrightnessY = 0F;
		if(lit) {
			lastBrightnessX = OpenGlHelper.lastBrightnessX;
			lastBrightnessY = OpenGlHelper.lastBrightnessY;
			GL11.glPushAttrib(GL11.GL_LIGHTING_BIT);
			GL11.glDisable(GL11.GL_LIGHTING);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
		}
		GL11.glColor3f(lit ? tint[0] : 0.35F, lit ? tint[1] : 0.35F, lit ? tint[2] : 0.35F);
		ResourceManager.dyson_receiver.renderPart(part);
		GL11.glColor3f(1F, 1F, 1F);
		if(lit) {
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
			GL11.glPopAttrib();
		}
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.dyson_receiver);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -5.57, -3.01);
				GL11.glScaled(0.46, 0.46, 0.46);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(0.15, 0.15, 0.15);
			}
			public void renderCommon() {
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.dyson_receiver_tex);
				ResourceManager.dyson_receiver.renderPart("Base");
				ResourceManager.dyson_receiver.renderPart("Yaw");
				GL11.glPushMatrix();
				GL11.glTranslatef(0F, 10.476F, 0F);
				GL11.glRotatef(-45F * 26F / 12F, 1F, 0F, 0F);
				GL11.glTranslatef(0F, -10.476F, 0F);
				ResourceManager.dyson_receiver.renderPart("Pinion");
				GL11.glPopMatrix();
				GL11.glPushMatrix();
				GL11.glTranslatef(0F, 13.5F, 0F);
				GL11.glRotatef(45F, 1F, 0F, 0F);
				GL11.glTranslatef(0F, -13.5F, 0F);
				ResourceManager.dyson_receiver.renderPart("Dish");
				ResourceManager.dyson_receiver.renderPart("Fan");
				ResourceManager.dyson_receiver.renderPart("Glow");
				ResourceManager.dyson_receiver.renderPart("Mirror");
				GL11.glPopMatrix();
				GL11.glShadeModel(GL11.GL_FLAT);
			}
		};
	}
}
