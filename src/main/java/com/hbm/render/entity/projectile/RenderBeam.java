package com.hbm.render.entity.projectile;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.main.ResourceManager;
import com.hbm.render.shader.ShaderPackCompat;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

public class RenderBeam extends Render {

	@Override
	public void doRender(Entity entity, double x, double y, double z, float f0, float interp) {
		// COMPAT(Angelica): beams are not drawn in the shadow pass
		if(ShaderPackCompat.isShadowPass()) return;
		EntityBulletBeamBase bullet = (EntityBulletBeamBase) entity;
		if(bullet.config == null) bullet.config = bullet.getBulletConfig();
		if(bullet.config == null) return;
		
		GL11.glPushMatrix();
		GL11.glTranslatef((float) x, (float) y, (float) z);
		
		boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_FOG);
		
		// COMPAT(Angelica): glowing beam gets full lightmap brightness
		float lastX = OpenGlHelper.lastBrightnessX;
		float lastY = OpenGlHelper.lastBrightnessY;
		ShaderPackCompat.setGlowLightmap();
		
		if(bullet.config.renderRotations) {
			GL11.glRotatef(bullet.prevRotationYaw + (bullet.rotationYaw - bullet.prevRotationYaw) * interp - 90.0F, 0.0F, 1.0F, 0.0F);
			GL11.glRotatef(bullet.prevRotationPitch + (bullet.rotationPitch - bullet.prevRotationPitch) * interp + 180, 0.0F, 0.0F, 1.0F);
		}
		
		if(bullet.config.rendererBeam != null) {
			bullet.config.rendererBeam.accept(bullet, interp);
		}
		
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
		
		if(fog) GL11.glEnable(GL11.GL_FOG);
		
		GL11.glPopMatrix();
	}

	@Override protected ResourceLocation getEntityTexture(Entity entity) { return ResourceManager.universal; }
}
