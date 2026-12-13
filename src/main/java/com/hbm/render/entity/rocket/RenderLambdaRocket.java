package com.hbm.render.entity.rocket;

import org.lwjgl.opengl.GL11;

import com.hbm.items.weapon.sedna.factory.LegoClient;
import com.hbm.main.ResourceManager;
import com.hbm.util.Vec3NT;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

public class RenderLambdaRocket extends Render {
	
	protected static Vec3NT vec = new Vec3NT(0, 0, 0);
	private final ResourceLocation texture;
	private final float flareRed;
	private final float flareGreen;
	private final float flareBlue;

	public RenderLambdaRocket(ResourceLocation texture, float flareRed, float flareGreen, float flareBlue) {
		this.texture = texture;
		this.flareRed = flareRed;
		this.flareGreen = flareGreen;
		this.flareBlue = flareBlue;
	}

	@Override
	public void doRender(Entity entity, double x, double y, double z, float i, float j) {

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		
		this.bindTexture(this.texture);
		ResourceManager.lambda_rocket.renderAll();
		
		// move the flare one block towards the player so it doesn't clip into the model
		vec.setComponents(x, y, z).normalizeSelf().multiply(-1);
		GL11.glTranslated(vec.xCoord, vec.yCoord, vec.zCoord);
		
		GL11.glScaled(2, 2, 2);
		LegoClient.renderFlare(entity, j, this.flareRed, this.flareGreen, this.flareBlue);
		
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return this.texture;
	}
}
