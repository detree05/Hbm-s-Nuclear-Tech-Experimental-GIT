package com.hbm.render.entity.rocket;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.hbm.entity.missile.EntityApolloModule;
import com.hbm.entity.missile.EntityApolloModule.Part;
import com.hbm.entity.missile.EntityApolloModule.Phase;
import com.hbm.main.ResourceManager;
import com.hbm.render.util.SoyuzPronter;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

/**
 * Draws the Apollo module: the whole Saturn V shedding its stages in transit, the command module alone under
 * its parachute during the descent.
 */
public class RenderApolloModule extends RenderSoyuzCapsule {

	/** A separated part is gone once it has fallen this far behind the stack. */
	private static final double DRIFT_LIMIT = 150D;
	/** The parachute starts above the command module's apex. */
	private static final double CHUTE_LIFT = -0.5D;

	@Override
	public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
		EntityApolloModule module = (EntityApolloModule) entity;

		if(module.getPhase() == Phase.TRANSIT) {
			renderTransit(module, x, y, z, partialTicks);
		} else {
			super.doRender(entity, x, y, z, yaw, partialTicks);

			if(module.isLander() && module.getPhase() == Phase.BURN) renderLanderFlare(module, x, y, z, partialTicks);
		}
	}

	private void renderLanderFlare(EntityApolloModule module, double x, double y, double z, float partialTicks) {
		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glRotatef(module.getStackRotation(), 0F, 1F, 0F);
		GL11.glTranslated(0D, EntityApolloModule.LM_ENGINE_EXIT_Y, 0D);
		RenderSoyuz.renderFlares(module, partialTicks, 1.5D, EntityApolloModule.SINGLE_ENGINE);
		GL11.glPopMatrix();
	}

	private void renderTransit(EntityApolloModule module, double x, double y, double z, float partialTicks) {
		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		GL11.glEnable(GL11.GL_CULL_FACE);

		double scale = module.getTimelineScale();
		double elapsed = module.getTransitElapsed(partialTicks);

		// the stack flies nose first: it starts upright and tips over onto its heading
		GL11.glPushMatrix();
		pointAlong(module.getNose(elapsed));
		GL11.glRotatef(module.getStackRotation(), 0F, 1F, 0F);

		List<String> attached = new ArrayList<String>();
		attached.add("SM");
		attached.add("CM");

		for(Part part : Part.values()) {
			if(elapsed < part.separationTime(scale)) Collections.addAll(attached, part.groups);
		}

		SoyuzPronter.prontApollo(attached.toArray(new String[0]));

		int burning = EntityApolloModule.burningStage(elapsed, scale);

		if(burning >= 0) {
			GL11.glTranslated(0D, EntityApolloModule.engineY(burning), 0D);
			RenderSoyuz.renderFlares(module, partialTicks, burning == 0 ? 2D : 1.5D, EntityApolloModule.engines(burning));
		}

		GL11.glPopMatrix();

		// a separated part keeps the heading it had when it let go, falls back along it and tumbles
		for(Part part : Part.values()) {
			double sinceSeparation = elapsed - part.separationTime(scale);
			double gap = EntityApolloModule.separationGap(part, elapsed, scale);
			if(sinceSeparation < 0D || gap > DRIFT_LIMIT) continue;

			GL11.glPushMatrix();
			pointAlong(module.getSeparationNose(part));
			GL11.glRotatef(module.getStackRotation(), 0F, 1F, 0F);
			renderDrifting(sinceSeparation, gap, part);
			GL11.glPopMatrix();
		}

		GL11.glPopMatrix();
	}

	/** Turns the upright stack onto the nose by the shortest rotation. */
	private static void pointAlong(double[] nose) {
		double angle = Math.toDegrees(Math.acos(MathHelper.clamp_double(nose[1], -1D, 1D)));

		if(angle > 1.0E-4D) GL11.glRotated(angle, nose[2], 0D, -nose[0]);
	}

	private void renderDrifting(double sinceSeparation, double gap, Part part) {
		GL11.glTranslated(0D, -gap, 0D);
		GL11.glTranslated(0D, part.middle, 0D);
		GL11.glRotated((sinceSeparation * part.spin) % 360D, 1D, 0D, 0D);
		GL11.glTranslated(0D, -part.middle, 0D);
		SoyuzPronter.prontApollo(part.groups);
	}

	@Override
	protected boolean swings(Entity entity) {
		return ((EntityApolloModule) entity).getPhase() == Phase.CHUTE;
	}

	@Override
	protected void renderBody(Entity entity) {
		EntityApolloModule module = (EntityApolloModule) entity;

		if(module.isLander()) {
			GL11.glPushMatrix();
			GL11.glRotatef(module.getStackRotation(), 0F, 1F, 0F);
			SoyuzPronter.prontApolloLander();
			GL11.glPopMatrix();
			return;
		}

		GL11.glPushMatrix();
		GL11.glRotatef(module.getStackRotation(), 0F, 1F, 0F);
		SoyuzPronter.prontApolloCommandModule();
		GL11.glPopMatrix();

		if(module.getPhase() == Phase.CHUTE) {
			GL11.glTranslated(0D, CHUTE_LIFT, 0D);
			GL11.glShadeModel(GL11.GL_SMOOTH);
			bindTexture(ResourceManager.soyuz_chute_tex);
			ResourceManager.soyuz_lander.renderPart("Chute");
		}
	}
}
