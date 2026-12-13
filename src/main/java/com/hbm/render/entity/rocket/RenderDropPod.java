package com.hbm.render.entity.rocket;

import org.lwjgl.opengl.GL11;

import com.hbm.config.SpaceConfig;
import com.hbm.entity.missile.EntityDropPod;
import com.hbm.main.ResourceManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

public class RenderDropPod extends Render {

	@Override
	public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
		EntityDropPod pod = (EntityDropPod) entity;

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.drop_pod_tex);

		if(SpaceConfig.inOrbit(pod.worldObj)) {
			ResourceManager.drop_pod.renderAll();
			GL11.glShadeModel(GL11.GL_FLAT);
			GL11.glPopMatrix();
			return;
		}

		double ext = pod.getLegExtension();

		GL11.glRotated(pod.getTipAngle(partialTicks), 0D, 0D, 1D);
		GL11.glTranslated(0D, pod.getPodLift(), 0D); // the feet, not the shield, touch the ground

		ResourceManager.drop_pod.renderPart("DropPod");
		ResourceManager.drop_pod.renderPart("HeatShield");
		ResourceManager.drop_pod.renderPart("Engines");

		renderAirbrakes(pod);

		GL11.glPushMatrix();
		GL11.glTranslated(0D, -EntityDropPod.LEGS_DROP * ext, 0D);
		ResourceManager.drop_pod.renderPart("Legs");
		GL11.glPopMatrix();

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	private void renderAirbrakes(EntityDropPod pod) {
		double brakeAngle = pod.getBrakeAngle();

		for(int i = 0; i < 4; i++) {
			GL11.glPushMatrix();
			GL11.glRotated(i * 90D - 45D, 0D, 1D, 0D);
			GL11.glTranslated(0.46194D, 3.5D, 0D);
			GL11.glRotated(brakeAngle, 0D, 0D, 1D);
			GL11.glTranslated(-0.46194D, -3.5D, 0D);
			GL11.glRotated(45D, 0D, 1D, 0D);
			ResourceManager.drop_pod.renderPart("Airbrake0");
			GL11.glPopMatrix();
		}
	}

	@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return ResourceManager.drop_pod_tex;
	}
}
