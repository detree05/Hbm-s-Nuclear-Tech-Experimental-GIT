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
	protected double getFlareScale() {
		return 2D;
	}

	@Override
	protected double getFlareY(Entity entity, float partialTicks) {
		// Flares are centred on their origin, so shift them down most of the bright core's half-size so the glow sits just under the nozzles; clamp so it never rises above the exits early on
		return Math.min(0, -Math.min(5D, (entity.ticksExisted + partialTicks - 2D) * 0.5D) * 0.35D * getFlareScale());
	}
}
