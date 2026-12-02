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
		//hinge at the walkway deck edge (model z = pad v + 4), upright when raised; lowered it lies level with the walkway deck, reaching the CM door sill, must match the launchpad bridge model
		double hingeZ = 1.5F + 4D;
		GL11.glTranslated(0, 51.625F, hingeZ);
		GL11.glRotated(90D * (1D - gangway), 1, 0, 0);
		GL11.glTranslated(0, -51.625F, -hingeZ);
		ResourceManager.launchpad_rocket_bridge.renderPart("Gangway");
		GL11.glPopMatrix();
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftFrame");
		float lift = launchpad.getInterpPos(TileEntityLaunchpadRocket.INDEX_LIFT, interp);
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftMachine");
		GL11.glPushMatrix();
		double ropeScale = 1D - 47.5F * lift / (54.125 - 6.3125);
		GL11.glTranslated(0, 54.125, 0);
		GL11.glScaled(1, ropeScale, 1);
		GL11.glTranslated(0, -54.125, 0);
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftRopes");
		GL11.glPopMatrix();
		GL11.glPushMatrix();
		GL11.glTranslated(0, 54.5, 9.25);
		GL11.glRotated(Math.toDegrees(47.5F * lift / 0.25), 1, 0, 0);
		GL11.glTranslated(0, -54.5, -9.25);
		ResourceManager.launchpad_rocket_bridge.renderPart("LiftDrum");
		GL11.glPopMatrix();
		GL11.glPushMatrix();
		GL11.glTranslated(0, 47.5F * lift, 0);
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
			if(launchpad.loadedApollo) GL11.glTranslated(0, 0, -new float[]{1.125F, 1.125F, 1.328125F, 0.453125F, 0.453125F}[i - 1]);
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
