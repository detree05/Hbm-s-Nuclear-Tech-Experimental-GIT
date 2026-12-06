package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityMachineTerraformer;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderTerraformer extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tileEntity, double x, double y, double z, float f) {

		TileEntityMachineTerraformer terraformer = (TileEntityMachineTerraformer) tileEntity;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_ALPHA_TEST);

		switch(tileEntity.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(0, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(90, 0F, 1F, 0F); break;
		case 3: GL11.glRotatef(180, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(270, 0F, 1F, 0F); break;
		}

		GL11.glShadeModel(GL11.GL_SMOOTH);
		bindTexture(ResourceManager.terraformer_tex);
		ResourceManager.terraformer.renderPart("Anatmogenesis");

		GL11.glPushMatrix();
		GL11.glTranslated(0, 1.5, 0);
		GL11.glRotatef(terraformer.prevFan + (terraformer.fan - terraformer.prevFan) * f, 1F, 0F, 0F);
		GL11.glTranslated(0, -1.5, 0);
		ResourceManager.terraformer.renderPart("Fan");
		GL11.glPopMatrix();

		if(terraformer.working) {
			float t = tileEntity.getWorldObj().getTotalWorldTime() + f;
			GL11.glTranslated(0, Math.sin(t * 0.1) * 0.025 + tileEntity.getWorldObj().rand.nextFloat() * 0.02, 0);
		}

		ResourceManager.terraformer.renderPart("Coils");

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_terraformer);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glTranslated(0, -2, 0);
				GL11.glScaled(2.5D, 2.5D, 2.5D);
			}
			public void renderCommon() {
				GL11.glScaled(0.55, 0.55, 0.55);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.terraformer_tex);
				ResourceManager.terraformer.renderAll();
				GL11.glShadeModel(GL11.GL_FLAT);
			}
		};
	}
}
