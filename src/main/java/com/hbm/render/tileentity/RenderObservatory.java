package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.deco.TileEntityObservatory;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderObservatory extends TileEntitySpecialRenderer implements IItemRendererProvider {

	public static final float PIVOT_Y = 5.55F;
	public static final float TUBE_PITCH_OFFSET = 40F;
	/** dark grey tint for the flash part when the docked flash holds no body yet */
	private static final float[] EMPTY_FLASH_COLOR = { 59F / 220F, 59F / 222F, 59F / 226F };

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

		if(observatory.flashState != 0) {
			CelestialBody body = CelestialRegistry.byId(observatory.flashBody);
			if(body != null) {
				GL11.glColor3f(body.color[0], body.color[1], body.color[2]);
			} else {
				GL11.glColor3f(EMPTY_FLASH_COLOR[0], EMPTY_FLASH_COLOR[1], EMPTY_FLASH_COLOR[2]);
			}
			ResourceManager.observatory.renderPart("Flash");
			GL11.glColor3f(1F, 1F, 1F);
		}

		GL11.glPushMatrix();
		// increasing azimuth turns the view to the right as seen from the lens, i.e. clockwise seen from above
		GL11.glRotatef(-observatory.getInterpAzimuth(interp), 0F, 1F, 0F);
		ResourceManager.observatory.renderPart("Dome");
		ResourceManager.observatory.renderPart("Mount");

		GL11.glPushMatrix();
		GL11.glTranslatef(0F, PIVOT_Y, 0F);
		GL11.glRotatef((90F - observatory.getInterpElevation(interp)) - TUBE_PITCH_OFFSET, 1F, 0F, 0F);
		GL11.glTranslatef(0F, -PIVOT_Y, 0F);
		ResourceManager.observatory.renderPart("Tube");
		ResourceManager.observatory.renderPart("Lens");
		GL11.glPopMatrix();

		GL11.glPopMatrix();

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
				GL11.glTranslated(0, -2.5, 0);
				GL11.glScaled(2.5, 2.5, 2.5);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommon() {
				GL11.glScaled(0.5, 0.5, 0.5);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.observatory_tex);
				ResourceManager.observatory.renderPart("Base");
				ResourceManager.observatory.renderPart("Dome");
				ResourceManager.observatory.renderPart("Mount");
				ResourceManager.observatory.renderPart("Tube");
				ResourceManager.observatory.renderPart("Lens");
				GL11.glShadeModel(GL11.GL_FLAT);
			}};
	}
}
