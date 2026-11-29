package com.hbm.render.entity.rocket;

import org.lwjgl.opengl.GL11;

import com.hbm.items.weapon.sedna.factory.LegoClient;
import com.hbm.main.ResourceManager;
import com.hbm.render.util.SoyuzPronter;
import com.hbm.util.Vec3NT;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

public class RenderSoyuz extends Render {
	
	protected static Vec3NT vec = new Vec3NT(0, 0, 0);
	
	/** Engine flares, x/z from the rocket's axis. */
	private static final double[][] FLARES = {{0, 0}, {2.5, 0}, {-2.5, 0}, {0, 2.5}, {0, -2.5}};

	@Override
	public void doRender(Entity entity, double x, double y, double z, float i, float j) {

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glEnable(GL11.GL_CULL_FACE);

		renderStack(entity);
		
		vec.setComponents(x, y, z).normalizeSelf().multiply(-1.5);
		GL11.glTranslated(vec.xCoord, vec.yCoord, vec.zCoord);
		
		GL11.glTranslated(0, getFlareY(entity, j), 0);
		renderFlares(entity, j, getFlareScale(), getFlares());

		GL11.glPopMatrix();
	}
	
	protected static void renderFlares(Entity entity, float partialTicks, double scale, double[][] flares) {
		for(double[] flare : flares) {
			GL11.glPushMatrix();
			GL11.glTranslated(flare[0], 0, flare[1]);
			GL11.glScaled(scale, scale, scale);
			LegoClient.renderFlare(entity, partialTicks, 1F, 0.75F, 0.5F);
			GL11.glPopMatrix();
		}
	}
	
	protected void renderStack(Entity entity) {
		SoyuzPronter.prontSoyuz(entity.getDataWatcher().getWatchableObjectInt(8));
	}
	
	protected double[][] getFlares() {
		return FLARES;
	}
	
	protected double getFlareScale() {
		return 1.5D;
	}
	
	/**
	 * Vertical offset for the engine flares, where 0 is the nozzle exit plane.
	 */
	protected double getFlareY(Entity entity, float partialTicks) {
		return 0;
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		//just so if there's a mod that is trying to pull a funny
		return ResourceManager.soyuz_payload;
	}
}
