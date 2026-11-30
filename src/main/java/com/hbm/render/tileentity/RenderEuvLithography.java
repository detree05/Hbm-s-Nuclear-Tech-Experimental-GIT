package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityMachineEuvLithography;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderEuvLithography extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		TileEntityMachineEuvLithography litho = (TileEntityMachineEuvLithography) tile;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180F, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(90F, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(270F, 0F, 1F, 0F); break;
		default: break;
		}

		bindTexture(ResourceManager.euv_lithography_tex);
		ResourceManager.euv_lithography.renderPart("Body");

		double stageOffset = litho.didProcess ? Math.sin((tile.getWorldObj().getTotalWorldTime() + interp) * 0.05D) * 0.75D : 0D;

		GL11.glPushMatrix();
		GL11.glTranslated(stageOffset, 0, 0);
		ResourceManager.euv_lithography.renderPart("Stage");
		GL11.glPopMatrix();

		if(litho.didProcess) {
			float lastBrightnessX = OpenGlHelper.lastBrightnessX;
			float lastBrightnessY = OpenGlHelper.lastBrightnessY;

			GL11.glDisable(GL11.GL_LIGHTING);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

			ResourceManager.euv_lithography.renderPart("Lamp");

			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
			GL11.glEnable(GL11.GL_LIGHTING);
		}

		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_euv_lithography);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(2.25, 2.25, 2.25);
			}
			public void renderCommon() {
				bindTexture(ResourceManager.euv_lithography_tex);
				ResourceManager.euv_lithography.renderPart("Body");
				ResourceManager.euv_lithography.renderPart("Stage");
				ResourceManager.euv_lithography.renderPart("Lamp");
			}
		};
	}
}
