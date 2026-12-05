package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.util.BeamPronter;
import com.hbm.render.util.BeamPronter.EnumBeamType;
import com.hbm.render.util.BeamPronter.EnumWaveType;
import com.hbm.tileentity.machine.TileEntityFtlWarpThruster;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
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
		}

		RenderArcFurnace.fullbright(false);

		GL11.glPopMatrix();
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
