package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityPlanetaryDish;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderPlanetaryDish extends TileEntitySpecialRenderer implements IItemRendererProvider {

	private static final float PIVOT_Y = 9.75F;

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		TileEntityPlanetaryDish dish = (TileEntityPlanetaryDish) tile;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);

		float yaw = dish.prevYaw + (dish.yaw - dish.prevYaw) * interp;
		float elevation = dish.prevPitch + (dish.pitch - dish.prevPitch) * interp;

		bindTexture(ResourceManager.planetary_dish_tex);

		ResourceManager.planetary_dish.renderPart("Base");

		GL11.glRotated(yaw, 0, 1, 0);
		ResourceManager.planetary_dish.renderPart("Rotation");

		GL11.glTranslated(0, PIVOT_Y, 0);
		GL11.glRotated(90 - elevation, 1, 0, 0);
		GL11.glTranslated(0, -PIVOT_Y, 0);
		ResourceManager.planetary_dish.renderPart("Dish");

		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_planetary_dish);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -4.5, 0);
				GL11.glScaled(0.5, 0.5, 0.5);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(0.11, 0.11, 0.11);
			}
			public void renderCommon() {
				bindTexture(ResourceManager.planetary_dish_tex);
				ResourceManager.planetary_dish.renderPart("Base");
				ResourceManager.planetary_dish.renderPart("Rotation");
				ResourceManager.planetary_dish.renderPart("Dish");
			}
		};
	}
}
