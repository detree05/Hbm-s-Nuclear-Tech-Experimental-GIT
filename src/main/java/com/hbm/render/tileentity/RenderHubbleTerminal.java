package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityHubbleTerminal;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderHubbleTerminal extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		TileEntityHubbleTerminal terminal = (TileEntityHubbleTerminal) tile;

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

		bindTexture(ResourceManager.hubble_terminal_tex);
		ResourceManager.hubble_terminal.renderPart("Console");

		if(terminal.flashState != 0) {
			CelestialBody body = CelestialRegistry.byId(terminal.flashBody);
			if(body != null) GL11.glColor3f(body.color[0], body.color[1], body.color[2]);
			ResourceManager.hubble_terminal.renderPart("Flash");
			if(body != null) GL11.glColor3f(1F, 1F, 1F);
		}

		if(terminal.hasChip) ResourceManager.hubble_terminal.renderPart("Chip");

		if(!terminal.viewing) ResourceManager.hubble_terminal.renderPart("ScreenOff");

		float lastBrightnessX = OpenGlHelper.lastBrightnessX;
		float lastBrightnessY = OpenGlHelper.lastBrightnessY;

		GL11.glDisable(GL11.GL_LIGHTING);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		if(terminal.viewing) {
			ResourceManager.hubble_terminal.renderPart(terminal.signal ? "ScreenOn" : "ScreenNoSignal");
		}

		if(terminal.flashState == 2) {
			GL11.glColor3f(1F, 1F, 1F);
			ResourceManager.hubble_terminal.renderPart("FlashLed");
		}

		float r = 0.4F;
		float g = 0.4F;
		float b = 0.4F;

		if(terminal.signal) {
			r = 0F; g = 1F; b = 0F;
		} else if(terminal.viewing) {
			r = 1F; g = 0F; b = 0F;
		}

		GL11.glColor3f(r, g, b);
		ResourceManager.hubble_terminal.renderPart("Lamp");

		GL11.glColor3f(1F, 1F, 1F);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
		GL11.glEnable(GL11.GL_LIGHTING);

		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_hubble_terminal);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -3, 0);
				GL11.glScaled(5, 5, 5);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommon() {
				GL11.glTranslated(-0.5, 0, 0);
				bindTexture(ResourceManager.hubble_terminal_tex);
				ResourceManager.hubble_terminal.renderPart("Console");
				ResourceManager.hubble_terminal.renderPart("ScreenOff");
			}
		};
	}
}
