package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityDishController;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderDishController extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		TileEntityDishController controller = (TileEntityDishController) tile;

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

		bindTexture(ResourceManager.dish_controller_tex);
		ResourceManager.dish_controller.renderPart("Console");
		if(controller.hasFlash()) {
			CelestialBody body = CelestialRegistry.byId(controller.flashBody);
			if(body != null) GL11.glColor3f(body.color[0], body.color[1], body.color[2]);
			ResourceManager.dish_controller.renderPart("Flash");
			if(body != null) GL11.glColor3f(1F, 1F, 1F);
		}

		if(controller.hasChip) ResourceManager.dish_controller.renderPart("Chip");

		if(controller.jobState != 1) ResourceManager.dish_controller.renderPart("ScreenOff");

		float lastBrightnessX = OpenGlHelper.lastBrightnessX;
		float lastBrightnessY = OpenGlHelper.lastBrightnessY;

		GL11.glDisable(GL11.GL_LIGHTING);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		if(controller.jobState == 1) {
			int frame = (int) (tile.getWorldObj().getTotalWorldTime() / 10 % 3);
			ResourceManager.dish_controller.renderPart("ScreenTri" + frame);
		}

		if(controller.hasFlash() && controller.flashTriangulated) {
			GL11.glColor3f(1F, 1F, 1F);
			ResourceManager.dish_controller.renderPart("FlashLed");
		}

		boolean blink = controller.jobState == 2 && (tile.getWorldObj().getTotalWorldTime() / 10 % 2 == 0);

		for(int i = 0; i < TileEntityDishController.MAX_DISHES; i++) {
			int status = controller.dishStatus[i];
			float r = 0.4F;
			float g = 0.4F;
			float b = 0.4F;

			if(blink) {
				r = 1F; g = 1F; b = 0F;
			} else {
				switch(status) {
				case 1: r = 0F; g = 1F; b = 0F; break;
				case 2:
				case 3: r = 1F; g = 0F; b = 0F; break;
				case 4: r = 0.55F; g = 0F; b = 0F; break;
				default: break;
				}
			}

			GL11.glColor3f(r, g, b);
			ResourceManager.dish_controller.renderPart("Lamp" + i);
		}

		GL11.glColor3f(1F, 1F, 1F);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
		GL11.glEnable(GL11.GL_LIGHTING);

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(770, 771, 1, 0);
		GL11.glDepthMask(false);
		ResourceManager.dish_controller.renderPart("Cover");
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);

		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_dish_controller);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -3.25, 0);
				GL11.glScaled(3.5, 3.5, 3.5);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommon() {
				bindTexture(ResourceManager.dish_controller_tex);
				ResourceManager.dish_controller.renderPart("Console");
				ResourceManager.dish_controller.renderPart("ScreenOff");
				GL11.glEnable(GL11.GL_BLEND);
				OpenGlHelper.glBlendFunc(770, 771, 1, 0);
				GL11.glDepthMask(false);
				ResourceManager.dish_controller.renderPart("Cover");
				GL11.glDepthMask(true);
				GL11.glDisable(GL11.GL_BLEND);
			}
		};
	}
}
