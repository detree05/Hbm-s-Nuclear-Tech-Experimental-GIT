package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.render.util.SoyuzPronter;
import com.hbm.tileentity.machine.storage.TileEntityApolloLanded;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

public class RenderApolloLanded extends TileEntitySpecialRenderer {

	@Override
	public void renderTileEntityAt(TileEntity te, double x, double y, double z, float i) {

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5, y, z + 0.5);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		GL11.glRotatef(getAngle(te.getBlockMetadata()), 0, 1, 0);

		if(((TileEntityApolloLanded) te).isLunar()) {
			SoyuzPronter.prontApolloLander();
		} else {
			// on a body the module rests tilted on its heat shield
			GL11.glTranslatef(0.0F, 0.36F, 0.0F); // the rolled shield bottoms out at -0.41
			GL11.glRotatef(15, 0, 0, 1);
			SoyuzPronter.prontApolloCommandModule();
		}

		GL11.glShadeModel(GL11.GL_FLAT);

		GL11.glPopMatrix();
	}

	/** Core metadata is the facing the module was put down with (the same quarter turns as the landing module's rotation). */
	private static float getAngle(int meta) {
		switch(meta - BlockDummyable.offset) {
		case 5: return 90F;
		case 2: return 180F;
		case 4: return 270F;
		default: return 0F;
		}
	}
}
