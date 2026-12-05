package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityAtmosphericCompressor;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderAtmosphericCompressor extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tileEntity, double x, double y, double z, float f) {

		TileEntityAtmosphericCompressor atmo = (TileEntityAtmosphericCompressor) tileEntity;

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);

		// the model is centred on the middle of its 2x2 footprint, which is a different corner of the core block per facing
		switch(tileEntity.getBlockMetadata() - BlockDummyable.offset) {
		case 2:
			GL11.glTranslated(0, 0, 1);
			GL11.glRotatef(180F, 0F, 1F, 0F);
			break;
		case 3:
			GL11.glTranslated(1, 0, 0);
			break;
		case 4:
			GL11.glTranslated(1, 0, 1);
			GL11.glRotatef(270F, 0F, 1F, 0F);
			break;
		case 5:
			GL11.glRotatef(90F, 0F, 1F, 0F);
			break;
		}

		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(ResourceManager.atmo_vent_tex);
		ResourceManager.atmo_vent.renderPart("Body_Cylinder");

		// the fan sits off-centre in the model, its axis is at x -0.19, z 0.19
		float rot = atmo.prevRot + (atmo.rot - atmo.prevRot) * f;
		GL11.glTranslated(-0.19, 0, 0.19);
		GL11.glRotated(rot, 0, -1, 0);
		GL11.glTranslated(0.19, 0, -0.19);
		ResourceManager.atmo_vent.renderPart("Fan_Cylinder.001");

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_atmo_vent);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -4.1, 0);
				GL11.glScaled(2.7, 2.7, 2.7);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommon() {
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.atmo_vent_tex);
				ResourceManager.atmo_vent.renderAll();
				GL11.glShadeModel(GL11.GL_FLAT);
			}
		};
	}
}
