package com.hbm.render.entity.rocket;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.missile.EntityRocketLambda;
import com.hbm.main.ResourceManager;
import com.hbm.particle.FarRocketEffects;
import com.hbm.util.Vec3NT;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

public class RenderLambdaRocket extends Render {
	
	protected static Vec3NT vec = new Vec3NT(0, 0, 0);
	private final ResourceLocation texture;

	public RenderLambdaRocket(ResourceLocation texture) {
		this.texture = texture;
	}

	@Override
	public void doRender(Entity entity, double x, double y, double z, float i, float j) {

		if(FarRocketEffects.isDrawnByDh(x, y, z)) return;

		EntityRocketLambda rocket = (EntityRocketLambda) entity;

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		
		this.bindTexture(this.texture);
		GL11.glPushMatrix();
		RenderSoyuz.leanStack(rocket.getNose(j));
		ResourceManager.lambda_rocket.renderAll();
		GL11.glPopMatrix();
		
		// move the flare one block towards the player so it doesn't clip into the model
		vec.setComponents(x, y, z).normalizeSelf().multiply(-1);
		GL11.glTranslated(vec.xCoord, vec.yCoord, vec.zCoord);
		
		FarRocketEffects.renderFlare(rocket, j, 5D * rocket.getFade(), rocket.balefireFlame(), rocket.getFade());
		
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return this.texture;
	}
}
