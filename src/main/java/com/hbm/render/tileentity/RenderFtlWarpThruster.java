package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.shader.ShaderPackCompat;
import com.hbm.render.util.BeamPronter;
import com.hbm.render.util.BeamPronter.EnumBeamType;
import com.hbm.render.util.BeamPronter.EnumWaveType;
import com.hbm.tileentity.machine.TileEntityFtlWarpThruster;
import com.hbm.util.Clock;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.IItemRenderer;

public class RenderFtlWarpThruster extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float f) {
		TileEntityFtlWarpThruster thruster = (TileEntityFtlWarpThruster) tile;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y - 2, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		// The nozzle is the model's +Z end, and it points opposite to the core meta
		// (see MachineFtlWarpThruster): NORTH -> SOUTH, SOUTH -> NORTH, WEST -> EAST, EAST -> WEST.
		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(0F, 0F, 1F, 0F); break;
		case 3: GL11.glRotatef(180F, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(90F, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(270F, 0F, 1F, 0F); break;
		default: break;
		}

		float spin = thruster.lastSpin + (thruster.spin - thruster.lastSpin) * f;
		float ringSpin = thruster.lastRingSpin + (thruster.ringSpin - thruster.lastRingSpin) * f;

		bindTexture(ResourceManager.ftl_warp_thruster_tex);
		drawModel(spin, ringSpin);

		// COMPAT(Angelica): the glow pass, beams and exhaust are not drawn in the shadow pass
		if(!ShaderPackCompat.isShadowPass()) {
			RenderArcFurnace.fullbright(true);
			GL11.glEnable(GL11.GL_CULL_FACE);
			GL11.glEnable(GL11.GL_ALPHA_TEST);
			bindTexture(ResourceManager.ftl_warp_thruster_glow_tex);
			drawModel(spin, ringSpin);

			if(thruster.isOn()) {
				GL11.glPushMatrix();
				GL11.glTranslated(0, 4.5D, -7.75D);
				int color = 0x3070FF;
				BeamPronter.prontBeamwithDepth(Vec3.createVectorHelper(0, 0, 16.75), EnumWaveType.SPIRAL, EnumBeamType.SOLID, color, color, 0, 1, 0F, 2, 0.15F);
				BeamPronter.prontBeamwithDepth(Vec3.createVectorHelper(0, 0, 16.75), EnumWaveType.RANDOM, EnumBeamType.SOLID, color, color, (int)(tile.getWorldObj().getTotalWorldTime() % 1000), 8, 0.03F, 2, 0.15F);
				GL11.glPopMatrix();

				drawExhaust(thruster);
			}

			RenderArcFurnace.fullbright(false);
		}

		GL11.glPopMatrix();
	}

	/** The plasma exhaust behind the nozzle: the fusion torus' three plasma layers in the colour of the stellar flux. */
	private void drawExhaust(TileEntityFtlWarpThruster thruster) {
		long time = Clock.get_ms();
		float alpha = 0.35F + (float) (Math.sin(time / 1000D) * 0.25F);
		int color = Fluids.STELLAR_FLUX.getColor();
		float r = ((color >> 16) & 0xFF) / 255F;
		float g = ((color >> 8) & 0xFF) / 255F;
		float b = (color & 0xFF) / 255F;
		float lastX = OpenGlHelper.lastBrightnessX;
		float lastY = OpenGlHelper.lastBrightnessY;

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDepthMask(false);

		GL11.glPushMatrix();
		float rnd = thruster.getWorldObj().rand.nextFloat();
		float stretch = 1.2F - rnd * rnd * 0.1F;
		GL11.glTranslated(0, 0, 9D);
		GL11.glScalef(1F, 1F, stretch);
		GL11.glTranslated(0, 0, -9D);

		drawPlasmaLayer(ResourceManager.fusion_plasma_tex, time / 4000D % 1D, r, g, b, alpha);
		drawPlasmaLayer(ResourceManager.fusion_plasma_glow_tex, time / 2500D % 1D, r * 2, g * 2, b * 2, alpha * 2);
		drawPlasmaLayer(ResourceManager.fusion_plasma_sparkle_tex, time / 1500D % 1D, r * 2, g * 2, b * 2, 0.75F);

		GL11.glPopMatrix();

		GL11.glDepthMask(true);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
	}

	/** Scrolls the layer away from the nozzle: U runs down the flame, so a falling U offset moves the texture towards the tip. */
	private void drawPlasmaLayer(ResourceLocation tex, double u, float r, float g, float b, float a) {
		bindTexture(tex);
		GL11.glMatrixMode(GL11.GL_TEXTURE);
		GL11.glLoadIdentity();
		GL11.glTranslated(-u, 0, 0);
		GL11.glMatrixMode(GL11.GL_MODELVIEW);

		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		drawShell(tess, new double[] {0, 1.5, 3, 6, 9, 11.5}, new double[] {1.0, 1.15, 1.75, 1.2, 0.55, 0.05}, r, g, b, a);
		drawShell(tess, new double[] {0, 4, 6.5, 8}, new double[] {0.8, 0.6, 0.35, 0.02}, r, g, b, a);
		tess.draw();

		GL11.glMatrixMode(GL11.GL_TEXTURE);
		GL11.glLoadIdentity();
		GL11.glMatrixMode(GL11.GL_MODELVIEW);
	}

	private void drawShell(Tessellator tess, double[] dz, double[] rad, float r, float g, float b, float a) {
		int sides = 16;
		double max = dz[dz.length - 1];

		for(int j = 0; j < dz.length - 1; j++) {
			double z0 = 9D + dz[j];
			double z1 = 9D + dz[j + 1];
			double u0 = dz[j] / max * 2D;
			double u1 = dz[j + 1] / max * 2D;
			float a0 = a * (float) (1D - dz[j] / max);
			float a1 = a * (float) (1D - dz[j + 1] / max);

			for(int i = 0; i < sides; i++) {
				double ang0 = i * Math.PI * 2D / sides;
				double ang1 = (i + 1) * Math.PI * 2D / sides;
				double cos0 = Math.cos(ang0);
				double sin0 = Math.sin(ang0);
				double cos1 = Math.cos(ang1);
				double sin1 = Math.sin(ang1);
				float v0 = (float) i / sides;
				float v1 = (float) (i + 1) / sides;

				tess.setColorRGBA_F(r, g, b, a0);
				tess.addVertexWithUV(cos0 * rad[j], 4.5D + sin0 * rad[j], z0, u0, v0);
				tess.addVertexWithUV(cos1 * rad[j], 4.5D + sin1 * rad[j], z0, u0, v1);
				tess.setColorRGBA_F(r, g, b, a1);
				tess.addVertexWithUV(cos1 * rad[j + 1], 4.5D + sin1 * rad[j + 1], z1, u1, v1);
				tess.addVertexWithUV(cos0 * rad[j + 1], 4.5D + sin0 * rad[j + 1], z1, u1, v0);
			}
		}
	}

	private void drawModel(float spin, float ringSpin) {
		ResourceManager.ftl_warp_thruster.renderPart("Coil");
		ResourceManager.ftl_warp_thruster.renderPart("Engine");
		ResourceManager.ftl_warp_thruster.renderPart("Frame");

		GL11.glPushMatrix();
		GL11.glTranslated(0, 4.5D, 0);
		GL11.glRotatef(ringSpin, 0F, 0F, 1F);
		GL11.glTranslated(0, -4.5D, 0);
		ResourceManager.ftl_warp_thruster.renderPart("Ring");
		GL11.glPopMatrix();

		GL11.glPushMatrix();
		GL11.glTranslated(0, 4.5D, 0);
		GL11.glRotatef(spin, 0F, 0F, 1F);
		GL11.glTranslated(0, -4.5D, 0);
		ResourceManager.ftl_warp_thruster.renderPart("Rotor");
		GL11.glPopMatrix();

		GL11.glPushMatrix();
		GL11.glTranslated(0, 4.5D, 0);
		GL11.glRotatef(-spin, 0F, 0F, 1F);
		GL11.glTranslated(0, -4.5D, 0);
		ResourceManager.ftl_warp_thruster.renderPart("Turbine");
		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_ftl_warp_thruster);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -1.29, 0);
				GL11.glScaled(0.8, 0.8, 0.8);
				GL11.glTranslated(0, 0, -0.725);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(0.3, 0.3, 0.3);
				GL11.glTranslated(0, -2, -0.725);
			}
			public void renderCommon() {
				bindTexture(ResourceManager.ftl_warp_thruster_tex);
				drawModel(0F, 0F);
			}
		};
	}
}
