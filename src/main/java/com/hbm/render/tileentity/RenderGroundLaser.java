package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.shader.ShaderPackCompat;
import com.hbm.tileentity.machine.TileEntityMachineGroundLaser;
import com.hbm.util.Clock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

import static com.hbm.tileentity.machine.TileEntityMachineGroundLaser.BEAM_X;
import static com.hbm.tileentity.machine.TileEntityMachineGroundLaser.BEAM_Z;

public class RenderGroundLaser extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float f) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_ALPHA_TEST);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(270, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(90, 0F, 1F, 0F); break;
		}

		GL11.glShadeModel(GL11.GL_SMOOTH);
		GL11.glDisable(GL11.GL_CULL_FACE);

		TileEntityMachineGroundLaser laser = (TileEntityMachineGroundLaser) tile;
		float spin = laser.lastRingSpin + (laser.ringSpin - laser.lastRingSpin) * f;
		drawModel(spin, laser.isRunning());

		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_FLAT);

		// COMPAT(Angelica): the plasma and beam are not drawn in the shadow pass
		if(laser.isRunning() && !ShaderPackCompat.isShadowPass()) {
			drawPlasma(laser);
			drawBeam();
		}

		GL11.glPopMatrix();
	}

	private void drawModel(float spin, boolean running) {
		bindTexture(ResourceManager.ground_laser_tex);
		ResourceManager.ground_laser.renderPart("Base");
		ResourceManager.ground_laser.renderPart("Lens");
		bindTexture(ResourceManager.ground_laser_ring_tex);
		drawRings(spin);

		if(running) {
			drawGlowPass(ResourceManager.ground_laser_glow_tex, () -> ResourceManager.ground_laser.renderPart("Base"));
			drawGlowPass(ResourceManager.ftl_warp_thruster_glow_tex, () -> drawRings(spin));
			drawGlowPass(ResourceManager.ground_laser_glow_tex, () -> ResourceManager.ground_laser.renderPart("Lens"));
		}

		bindTexture(ResourceManager.ground_laser_tex);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDepthMask(false);
		ResourceManager.ground_laser.renderPart("Glass");
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
	}

	private void drawRings(float spin) {
		drawRing("Ring1", 35.90625D, -spin);
		drawRing("Ring2", 39D, spin);
		drawRing("Ring3", 42.09375D, -spin);
	}

	private void drawRing(String part, double y, float angle) {
		GL11.glPushMatrix();
		GL11.glTranslated(4.0D, y, -0.5D);
		GL11.glRotatef(angle, 0F, 1F, 0F);
		GL11.glTranslated(-4.0D, -y, 0.5D);
		ResourceManager.ground_laser.renderPart(part);
		GL11.glPopMatrix();
	}

	static void drawGlowPass(ResourceLocation tex, Runnable draw) {
		// COMPAT(Angelica): glow passes are not drawn in the shadow pass
		if(ShaderPackCompat.isShadowPass()) return;

		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0F);
		GL11.glDepthMask(false);
		GL11.glDepthFunc(GL11.GL_LEQUAL);

		RenderArcFurnace.fullbright(true);
		Minecraft.getMinecraft().getTextureManager().bindTexture(tex);
		draw.run();
		RenderArcFurnace.fullbright(false);

		GL11.glDepthMask(true);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDisable(GL11.GL_BLEND);
	}

	/** The plasma column behind the front windows: the fusion torus' three plasma layers in the colour of the plasma fed in. */
	private void drawPlasma(TileEntityMachineGroundLaser laser) {
		long time = Clock.get_ms();
		float alpha = 0.35F + (float) (Math.sin(time / 1000D) * 0.25F);
		float r = laser.plasmaRed, g = laser.plasmaGreen, b = laser.plasmaBlue;
		float lastX = OpenGlHelper.lastBrightnessX;
		float lastY = OpenGlHelper.lastBrightnessY;

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDepthMask(false);

		GL11.glColor4f(r, g, b, alpha);
		drawPlasmaLayer(ResourceManager.fusion_plasma_tex, time / 4000D % 1D);
		GL11.glColor4f(r * 2, g * 2, b * 2, alpha * 2);
		drawPlasmaLayer(ResourceManager.fusion_plasma_glow_tex, time / 2500D % 1D);
		GL11.glColor4f(r * 2, g * 2, b * 2, 0.75F);
		drawPlasmaLayer(ResourceManager.fusion_plasma_sparkle_tex, time / 1500D % 1D);

		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glDepthMask(true);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
	}

	/** Scrolls the layer upwards: U runs up the window (the torus' textures flow along U), so a falling U offset moves the texture up. */
	private void drawPlasmaLayer(ResourceLocation tex, double u) {
		bindTexture(tex);
		GL11.glMatrixMode(GL11.GL_TEXTURE);
		GL11.glLoadIdentity();
		GL11.glTranslated(-u, 0, 0);
		ResourceManager.ground_laser.renderPart("Plasma");
		GL11.glLoadIdentity();
		GL11.glMatrixMode(GL11.GL_MODELVIEW);
	}

	private void drawBeam() {
		float lastX = OpenGlHelper.lastBrightnessX;
		float lastY = OpenGlHelper.lastBrightnessY;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0F);
		GL11.glDepthMask(false);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		drawColumn(0.70D, 0.8784F, 0.1255F, 0.1255F, 0.35F);
		drawColumn(0.24D, 1F, 0.6902F, 0.6902F, 0.8F);

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
		GL11.glDepthMask(true);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	private void drawColumn(double xz, float r, float g, float b, float a) {
		Tessellator tess = Tessellator.instance;
		double y0 = 48.5D;
		double y1 = 48.5D + 256D;

		tess.startDrawingQuads();
		tess.setColorRGBA_F(r, g, b, a);

		tess.addVertex(BEAM_X - xz, y0, BEAM_Z + xz);
		tess.addVertex(BEAM_X + xz, y0, BEAM_Z + xz);
		tess.addVertex(BEAM_X + xz, y1, BEAM_Z + xz);
		tess.addVertex(BEAM_X - xz, y1, BEAM_Z + xz);

		tess.addVertex(BEAM_X + xz, y0, BEAM_Z - xz);
		tess.addVertex(BEAM_X - xz, y0, BEAM_Z - xz);
		tess.addVertex(BEAM_X - xz, y1, BEAM_Z - xz);
		tess.addVertex(BEAM_X + xz, y1, BEAM_Z - xz);

		tess.addVertex(BEAM_X + xz, y0, BEAM_Z + xz);
		tess.addVertex(BEAM_X + xz, y0, BEAM_Z - xz);
		tess.addVertex(BEAM_X + xz, y1, BEAM_Z - xz);
		tess.addVertex(BEAM_X + xz, y1, BEAM_Z + xz);

		tess.addVertex(BEAM_X - xz, y0, BEAM_Z - xz);
		tess.addVertex(BEAM_X - xz, y0, BEAM_Z + xz);
		tess.addVertex(BEAM_X - xz, y1, BEAM_Z + xz);
		tess.addVertex(BEAM_X - xz, y1, BEAM_Z - xz);

		tess.draw();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_ground_laser);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -4.94, 0);
				GL11.glScaled(0.29, 0.29, 0.29);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(0.09, 0.09, 0.09);
			}
			public void renderCommon() {
				GL11.glEnable(GL11.GL_ALPHA_TEST);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				GL11.glDisable(GL11.GL_CULL_FACE);
				drawModel(0F, false);

				GL11.glEnable(GL11.GL_CULL_FACE);
				GL11.glShadeModel(GL11.GL_FLAT);
			}
		};
	}
}
