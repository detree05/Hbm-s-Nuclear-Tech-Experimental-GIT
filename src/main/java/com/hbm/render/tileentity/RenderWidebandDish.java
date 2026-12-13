package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityWidebandDish;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderWidebandDish extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		TileEntityWidebandDish dish = (TileEntityWidebandDish) tile;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		float yaw = dish.prevYaw + (dish.yaw - dish.prevYaw) * interp;
		float elevation = dish.prevPitch + (dish.pitch - dish.prevPitch) * interp;

		bindTexture(ResourceManager.wideband_dish_tex);

		ResourceManager.wideband_dish.renderPart("Base");

		GL11.glRotated(yaw, 0, 1, 0);
		ResourceManager.wideband_dish.renderPart("Rotation");

		GL11.glTranslated(0, 9.75F, 0);
		GL11.glRotated(90 - elevation, 1, 0, 0);
		GL11.glTranslated(0, -9.75F, 0);
		ResourceManager.wideband_dish.renderPart("Dish");

		float lastBrightnessX = OpenGlHelper.lastBrightnessX;
		float lastBrightnessY = OpenGlHelper.lastBrightnessY;

		GL11.glDisable(GL11.GL_LIGHTING);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		ResourceManager.wideband_dish.renderPart("Beacon");

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
		GL11.glEnable(GL11.GL_LIGHTING);

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_wideband_dish);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(2, -2.75, 0);
				GL11.glScaled(1.3, 1.3, 1.3);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommonWithStack(ItemStack item) {
				GL11.glScaled(0.5, 0.5, 0.5);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.wideband_dish_tex);
				ResourceManager.wideband_dish.renderPart("Base");
				GL11.glRotated(15, 0, 1, 0);
				ResourceManager.wideband_dish.renderPart("Rotation");
				GL11.glTranslated(0, 9.75F, 0);
				GL11.glRotated(45, 1, 0, 0);
				GL11.glTranslated(0, -9.75F, 0);
				ResourceManager.wideband_dish.renderPart("Dish");
				ResourceManager.wideband_dish.renderPart("Beacon");
				GL11.glShadeModel(GL11.GL_FLAT);
			}
		};
	}
}
