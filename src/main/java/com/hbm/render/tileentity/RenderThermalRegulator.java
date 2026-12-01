package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityMachineThermalRegulator;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderThermalRegulator extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tileEntity, double x, double y, double z, float f) {
		TileEntityMachineThermalRegulator regulator = (TileEntityMachineThermalRegulator) tileEntity;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_ALPHA_TEST);

		switch(tileEntity.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(270, 0F, 1F, 0F); break;
		case 3: GL11.glRotatef(0, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(90, 0F, 1F, 0F); break;
		}

		GL11.glTranslated(-0.5, 0, -0.5);

		GL11.glShadeModel(GL11.GL_FLAT);
		bindTexture(ResourceManager.thermal_regulator_tex);
		ResourceManager.thermal_regulator.renderPart("Base");

		GL11.glPushMatrix();
		GL11.glRotatef(regulator.prevFan + (regulator.fan - regulator.prevFan) * f, 0F, 1F, 0F);
		ResourceManager.thermal_regulator.renderPart("Fan");
		GL11.glPopMatrix();

		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_thermal_regulator);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase( ) {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -2.7, 0);
				GL11.glScaled(5, 5, 5);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommon() {
				GL11.glEnable(GL11.GL_ALPHA_TEST);
				GL11.glShadeModel(GL11.GL_FLAT);
				bindTexture(ResourceManager.thermal_regulator_tex);
				ResourceManager.thermal_regulator.renderPart("Base");
				ResourceManager.thermal_regulator.renderPart("Fan");
			}
		};
	}
}
