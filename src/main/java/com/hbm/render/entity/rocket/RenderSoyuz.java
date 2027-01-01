package com.hbm.render.entity.rocket;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.route.TransitFlight;
import com.hbm.entity.missile.EntityRocketBase;
import com.hbm.main.ResourceManager;
import com.hbm.particle.FarRocketEffects;
import com.hbm.render.util.SoyuzPronter;
import com.hbm.util.Vec3NT;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

public class RenderSoyuz extends Render {
	
	protected static Vec3NT vec = new Vec3NT(0, 0, 0);
	
	@Override
	public void doRender(Entity entity, double x, double y, double z, float i, float j) {

		if(FarRocketEffects.isDrawnByDh(x, y, z)) return;

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glEnable(GL11.GL_CULL_FACE);

		double[] nose = ((EntityRocketBase) entity).getNose(j);

		GL11.glPushMatrix();
		leanStack(nose);
		renderStack(entity);
		GL11.glPopMatrix();
		
		vec.setComponents(x, y, z).normalizeSelf().multiply(-1.5);
		GL11.glTranslated(vec.xCoord, vec.yCoord, vec.zCoord);
		
		renderFlares((EntityRocketBase) entity, j, nose);

		GL11.glPopMatrix();
	}
	
	/** Leans an upright stack onto its nose, see EntityRocketBase.getNose. */
	static void leanStack(double[] nose) {
		GL11.glRotated(Math.toDegrees(Math.atan2(nose[0], nose[1])), 0, 0, -1);
	}

	private void renderFlares(EntityRocketBase rocket, float partialTicks, double[] nose) {
		float fade = rocket.getFade();
		for(double[] flare : getFlares()) {
			double[] pos = TransitFlight.turnFromUp(new double[] { flare[0], getFlareY(), flare[1] }, nose);
			GL11.glPushMatrix();
			GL11.glTranslated(pos[0], pos[1], pos[2]);
			FarRocketEffects.renderFlare(rocket, partialTicks, getFlareSize() * fade, false, fade);
			GL11.glPopMatrix();
		}
	}
	
	protected void renderStack(Entity entity) {
		SoyuzPronter.prontSoyuz(entity.getDataWatcher().getWatchableObjectInt(8));
	}
	
	protected double[][] getFlares() {
		return new double[][] {{0, 0}, {2.5, 0}, {-2.5, 0}, {0, 2.5}, {0, -2.5}};
	}
	
	protected double getFlareSize() {
		return 4D;
	}
	
	/**
	 * Vertical offset for the engine flares, where 0 is the nozzle exit plane.
	 */
	protected double getFlareY() {
		return 0;
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		//just so if there's a mod that is trying to pull a funny
		return ResourceManager.soyuz_payload;
	}
}
