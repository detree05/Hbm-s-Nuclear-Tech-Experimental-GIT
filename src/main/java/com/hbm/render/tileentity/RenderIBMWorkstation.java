package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemDrive.EnumDriveType;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityIBMWorkstation;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderIBMWorkstation extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		TileEntityIBMWorkstation workstation = (TileEntityIBMWorkstation) tile;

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

		bindTexture(ResourceManager.ibm_workstation_tex);

		ResourceManager.ibm_workstation.renderPart("Computer");

		for(int i = 0; i < workstation.dock.length; i++) {
			ItemStack stack = workstation.dock[i];
			if(stack == null) continue;

			if(PlanetaryData.isDisk(stack)) {
				ResourceManager.ibm_workstation.renderPart("Disk" + i);
			} else if(stack.getItem() == ModItems.drive) {
				CelestialBody body = PlanetaryData.isPlanetFlash(stack) ? PlanetaryData.getBody(stack) : null;
				if(body != null) {
					GL11.glColor3f(body.color[0], body.color[1], body.color[2]);
				} else {
					float[] color = getFlashColor(stack);
					GL11.glColor3f(color[0], color[1], color[2]);
				}
				ResourceManager.ibm_workstation.renderPart("Flash" + i);
				GL11.glColor3f(1F, 1F, 1F);
			}
		}

		float lastFlashBrightnessX = OpenGlHelper.lastBrightnessX;
		float lastFlashBrightnessY = OpenGlHelper.lastBrightnessY;
		GL11.glDisable(GL11.GL_LIGHTING);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
		GL11.glColor3f(1F, 1F, 1F);

		for(int i = 0; i < workstation.dock.length; i++) {
			ItemStack stack = workstation.dock[i];
			if(PlanetaryData.isPlanetFlash(stack) && PlanetaryData.getStage(stack) == PlanetaryData.STAGE_TRIANGULATION) {
				ResourceManager.ibm_workstation.renderPart("FlashLed" + i);
			}
		}

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastFlashBrightnessX, lastFlashBrightnessY);
		GL11.glEnable(GL11.GL_LIGHTING);

		boolean lit = workstation.powered;

		if(!lit) {
			ResourceManager.ibm_workstation.renderPart("ScreenOff");
		} else {
			float lastBrightnessX = OpenGlHelper.lastBrightnessX;
			float lastBrightnessY = OpenGlHelper.lastBrightnessY;
			GL11.glDisable(GL11.GL_LIGHTING);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
			ResourceManager.ibm_workstation.renderPart(workstation.op != 0 ? "ScreenBusy" : "ScreenOn");
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
			GL11.glEnable(GL11.GL_LIGHTING);
		}

		GL11.glPopMatrix();
	}

	private static float[] getFlashColor(ItemStack stack) {
		int meta = stack.getItemDamage();
		if(meta < 0 || meta >= EnumDriveType.values().length) return flashTint(59F, 59F, 59F);

		switch(EnumDriveType.values()[meta]) {
		case FLASH_FLIGHTSIM: return flashTint(59F, 129F, 152F);
		case FLASH_PARTICLESIM: return flashTint(118F, 64F, 93F);
		case DISK_FLIGHTDATA:
		case DISK_FLIGHTDATA_PROCESSED: return flashTint(0F, 118F, 118F);
		default: return flashTint(59F, 59F, 59F);
		}
	}

	public static float[] getEmptyFlashColor() {
		return flashTint(59F, 59F, 59F);
	}

	private static float[] flashTint(float r, float g, float b) {
		return new float[] { Math.min(1F, r / 220F), Math.min(1F, g / 222F), Math.min(1F, b / 226F) };
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.ibm_workstation);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(11, 11, 11);
				GL11.glTranslated(0, -0.2, 0);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommon() {
				bindTexture(ResourceManager.ibm_workstation_tex);
				ResourceManager.ibm_workstation.renderPart("Computer");
				ResourceManager.ibm_workstation.renderPart("ScreenOff");
			}};
	}
}
