package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.deco.TileEntityObservatory;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderObservatory extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);

		TileEntityObservatory observatory = (TileEntityObservatory) tile;

		// the model faces +Z, so the front has to point towards the player who placed it
		GL11.glRotatef(observatory.getFacingAngle(), 0F, 1F, 0F);

		bindTexture(ResourceManager.observatory_tex);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		ResourceManager.observatory.renderPart("Base");

		// increasing azimuth turns the view to the right as seen from the lens, i.e. clockwise seen from above
		GL11.glRotatef(-observatory.getInterpAzimuth(interp), 0F, 1F, 0F);
		ResourceManager.observatory.renderPart("Dome");

		GL11.glTranslatef(0F, 7F, 0F);
		GL11.glRotatef(90F - observatory.getInterpElevation(interp), 1F, 0F, 0F);
		GL11.glTranslatef(0F, -7F, 0F);
		ResourceManager.observatory.renderPart("Telescope");

		GL11.glShadeModel(GL11.GL_FLAT);

		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.observatory);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -3.1, 0);
				GL11.glScaled(2.7, 2.7, 2.7);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(0.9, 0.9, 0.9);
			}
			public void renderCommon() {
				GL11.glScaled(0.5, 0.5, 0.5);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.observatory_tex);
				ResourceManager.observatory.renderPart("Base");
				ResourceManager.observatory.renderPart("Dome");
				ResourceManager.observatory.renderPart("Telescope");
				GL11.glShadeModel(GL11.GL_FLAT);
			}};
	}
}
