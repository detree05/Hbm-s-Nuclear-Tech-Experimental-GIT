package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.util.SoyuzPronter;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket.RocketStatus;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.IItemRenderer;

public class RenderLaunchpadRocket extends TileEntitySpecialRenderer implements IItemRendererProvider {

	//must match the launchpad model
	private static final double ROPE_TOP = 54.125;
	private static final double ROPE_Y0 = 6.3125;
	private static final double DRUM_Y = 54.5;
	private static final double DRUM_Z = 9.25;
	private static final double DRUM_R = 0.25;
	//MountArm1..5 slide back into their clamp blocks to stop on the Saturn V skin, must match the apollo model
	private static final float[] APOLLO_ARM_STOP = {1.125F, 1.125F, 1.328125F, 0.453125F, 0.453125F};

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5, y, z + 0.5);
		GL11.glEnable(GL11.GL_LIGHTING);
		
		float rotation = ((TileEntityLaunchpadRocket) tile).getPadRotation();
		
		GL11.glRotatef(rotation, 0F, 1F, 0F);
		
		GL11.glTranslated(-4, 0, -4);
		
		TileEntityLaunchpadRocket launchpad = (TileEntityLaunchpadRocket) tile;
		
		float rotor = MathHelper.clamp_float(launchpad.getInterpPos(launchpad.INDEX_ROTOR, interp) * -180F + 180F, 0F, 180F);
		float carriage = MathHelper.clamp_float(launchpad.getInterpPos(launchpad.INDEX_CARRIAGE, interp) * -19.5F + 19.5F, 0F, 19.5F);
		float wheels = (float) (carriage * 360D / Math.PI);
		float tilt = launchpad.getInterpPos(launchpad.INDEX_TILT, interp) * 1;
		float gangway = launchpad.getInterpPos(launchpad.INDEX_GANGWAY, interp);
		float cageFront = launchpad.getInterpPos(launchpad.INDEX_CAGE_FRONT, interp);
		float cageBack = launchpad.getInterpPos(launchpad.INDEX_CAGE_BACK, interp);
		float liftGate = launchpad.getInterpPos(launchpad.INDEX_LIFT_GATE, interp);
		
		boolean renderRocket = launchpad.loadedType >= 0 && launchpad.rocketStatus != RocketStatus.ABSENT;
		boolean lockRocket = launchpad.rocketStatus == RocketStatus.LAUNCHING;
		
		if(renderRocket && lockRocket) {
			GL11.glPushMatrix();
			GL11.glTranslated(0, 4, 0);
			if(launchpad.loadedApollo) {
				SoyuzPronter.prontApollo();
			} else {
				GL11.glRotatef(rotation, 0F, -1F, 0F);
				SoyuzPronter.prontSoyuz(launchpad.loadedType);
			}
			GL11.glPopMatrix();
		}
		
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		
		bindTexture(ResourceManager.launchpad_rocket_tex);

		ResourceManager.launchpad_rocket.renderPart("Launchpad");
		
		for(int i = 1; i <= 5; i++) {
			GL11.glPushMatrix();
			float ext = TileEntityLaunchpadRocket.strutExtension(i - 1);
			float strut = MathHelper.clamp_float(launchpad.getInterpPos(i - 1, interp) * -ext + ext, 0F, ext);
			GL11.glTranslated(0, 0, strut);
			ResourceManager.launchpad_rocket.renderPart("Strut" + i);
			GL11.glPopMatrix();
		}
		
		boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		bindTexture(ResourceManager.launchpad_rocket_bridge_tex);
		ResourceManager.launchpad_rocket_bridge.renderPart("Platform");
		ResourceManager.launchpad_rocket_bridge.renderPart("Supports");
		GL11.glPushMatrix();
		//hinge at the walkway deck edge (model z = pad v + 4), upright when raised, sloping down to the hatch when lowered, must match the launchpad bridge model
		double hingeZ = TileEntityLaunchpadRocket.GANGWAY_HINGE_V + 4D;
		GL11.glTranslated(0, TileEntityLaunchpadRocket.WALKWAY_Y, hingeZ);
		GL11.glRotated(90D - (90D + TileEntityLaunchpadRocket.GANGWAY_TILT_DEG) * gangway, 1, 0, 0);
		GL11.glTranslated(0, -TileEntityLaunchpadRocket.WALKWAY_Y, -hingeZ);
		ResourceManager.launchpad_rocket_bridge.renderPart("Gangway");
		GL11.glPopMatrix();
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftFrame");
		float lift = launchpad.getInterpPos(TileEntityLaunchpadRocket.INDEX_LIFT, interp);
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftMachine");
		GL11.glPushMatrix();
		double ropeScale = 1D - TileEntityLaunchpadRocket.LIFT_TRAVEL * lift / (ROPE_TOP - ROPE_Y0);
		GL11.glTranslated(0, ROPE_TOP, 0);
		GL11.glScaled(1, ropeScale, 1);
		GL11.glTranslated(0, -ROPE_TOP, 0);
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftRopes");
		GL11.glPopMatrix();
		GL11.glPushMatrix();
		GL11.glTranslated(0, DRUM_Y, DRUM_Z);
		GL11.glRotated(Math.toDegrees(TileEntityLaunchpadRocket.LIFT_TRAVEL * lift / DRUM_R), 1, 0, 0);
		GL11.glTranslated(0, -DRUM_Y, -DRUM_Z);
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftDrum");
		GL11.glPopMatrix();
		GL11.glPushMatrix();
		GL11.glTranslated(0, TileEntityLaunchpadRocket.LIFT_TRAVEL * lift, 0);
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftCage");
		renderGate("LiftCageFrontL", -0.6875F, 8.03125F, -90F, cageFront);
		renderGate("LiftCageFrontR", 0.6875F, 8.03125F, 90F, cageFront);
		renderGate("LiftCageBackL", -0.6875F, 9.96875F, 90F, cageBack);
		renderGate("LiftCageBackR", 0.6875F, 9.96875F, -90F, cageBack);
		GL11.glPopMatrix();
		renderGate("LiftGateL", -0.71875F, 8.0F, 90F, liftGate);
		renderGate("LiftGateR", 0.71875F, 8.0F, -90F, liftGate);
		if(!alphaTest) GL11.glDisable(GL11.GL_ALPHA_TEST);
		bindTexture(ResourceManager.launchpad_rocket_tex);
		
		GL11.glTranslated(0, 0, -carriage);
		
		GL11.glTranslated(0, 1.5, -32);
		GL11.glRotated(-tilt, 1, 0, 0);
		GL11.glTranslated(0, -1.5, 32);
		
		ResourceManager.launchpad_rocket.renderPart("Carriage");

		double[] wheelsForward = new double[] {17D, 19D, 29D, 31D};
		double[] wheelsSide = new double[] {6.75D, 5.25D, -5.25D, -6.75D};
		
		for(int i = 1; i <= 4; i++) for(int j = 1; j <= 4; j++) {
			GL11.glPushMatrix();
			double v0 = wheelsForward[i - 1];
			double v1 = wheelsSide[j - 1];
			
			GL11.glTranslated(v1, 0, -v0);
			GL11.glRotated(wheels * (j % 2 == 0 ? -1 : 1), 0, 1, 0);
			GL11.glTranslated(-v1, 0, v0);
			
			ResourceManager.launchpad_rocket.renderPart("Wheel_" + i + "_" + j);
			GL11.glPopMatrix();
		}

		GL11.glTranslated(0, 24.5, -18);
		GL11.glRotated(-rotor, 1, 0, 0);
		GL11.glTranslated(0, -24.5, 18);
		
		ResourceManager.launchpad_rocket.renderPart("Rotor");

		GL11.glTranslated(0, 24.5, -6);
		GL11.glRotated(rotor, 1, 0, 0);
		GL11.glTranslated(0, -24.5, 6);
		
		ResourceManager.launchpad_rocket.renderPart("Mount");
		
		for(int i = 1; i <= 5; i++) {
			GL11.glPushMatrix();
			if(launchpad.loadedApollo) GL11.glTranslated(0, 0, -APOLLO_ARM_STOP[i - 1]);
			ResourceManager.launchpad_rocket.renderPart("MountArm" + i);
			GL11.glPopMatrix();
		}
		
		if(renderRocket && !lockRocket) {
			GL11.glTranslated(0, 4, 0);
			if(launchpad.loadedApollo) {
				SoyuzPronter.prontApollo();
			} else {
				GL11.glRotatef(rotation, 0F, -1F, 0F);
				SoyuzPronter.prontSoyuz(launchpad.loadedType);
			}
		}
		
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	private void renderGate(String part, float hx, float hz, float angle, float open) {
		GL11.glPushMatrix();
		GL11.glTranslated(hx, 0, hz);
		GL11.glRotated(angle * open, 0, 1, 0);
		GL11.glTranslated(-hx, 0, -hz);
		ResourceManager.launchpad_rocket_bridge.renderPart(part);
		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.launchpad_rocket);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glTranslated(6, -1.5, 0);
				GL11.glScaled(1.125, 1.125, 1.125);
				GL11.glRotated(90, 0, 1, 0);
			}
			public void renderCommon() {
				GL11.glScaled(0.25, 0.25, 0.25);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.launchpad_rocket_tex);
				ResourceManager.launchpad_rocket.renderPart("Launchpad");
				GL11.glTranslated(0, 0, 3.25);
				ResourceManager.launchpad_rocket.renderPart("Strut1");
				ResourceManager.launchpad_rocket.renderPart("Strut2");
				ResourceManager.launchpad_rocket.renderPart("Strut3");
				ResourceManager.launchpad_rocket.renderPart("Strut4");
				ResourceManager.launchpad_rocket.renderPart("Strut5");
				GL11.glShadeModel(GL11.GL_FLAT);
			}};
	}
}
