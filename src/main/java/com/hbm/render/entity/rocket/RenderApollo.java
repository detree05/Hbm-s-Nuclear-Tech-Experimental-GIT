package com.hbm.render.entity.rocket;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.missile.EntityRocketApollo;
import com.hbm.render.util.SoyuzPronter;

import net.minecraft.entity.Entity;

public class RenderApollo extends RenderSoyuz {

	@Override
	protected void renderStack(Entity entity) {
		GL11.glPushMatrix();
		GL11.glRotatef(((EntityRocketApollo) entity).getPadRotation(), 0F, 1F, 0F);
		SoyuzPronter.prontApollo();
		GL11.glPopMatrix();
	}

	@Override
	protected double[][] getFlares() {
		return new double[][] { {0, 0}, {1.41, 1.41}, {1.41, -1.41}, {-1.41, 1.41}, {-1.41, -1.41} };
	}

	@Override
	protected double getFlareSize() {
		return 4.5D;
	}

	@Override
	protected double getFlareY() {
		// flares are centred on their origin, so the core sits just under the nozzles
		return -1D;
	}
}
