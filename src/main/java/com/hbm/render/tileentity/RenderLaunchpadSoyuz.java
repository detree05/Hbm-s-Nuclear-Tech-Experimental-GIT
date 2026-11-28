package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.util.SoyuzPronter;
import com.hbm.tileentity.machine.TileEntityLaunchpadSoyuz;
import com.hbm.tileentity.machine.TileEntityLaunchpadSoyuz.SoyuzStatus;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.IItemRenderer;

public class RenderLaunchpadSoyuz extends TileEntitySpecialRenderer implements IItemRendererProvider {

	//must match tools/soyuz_crew/pad.py
	private static final double ROPE_TOP = 41.625;
	private static final double ROPE_Y0 = 6.3125;
	private static final double DRUM_Y = 42.0;
	private static final double DRUM_Z = 9.25;
	private static final double DRUM_R = 0.25;

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5, y, z + 0.5);
		GL11.glEnable(GL11.GL_LIGHTING);
		
		float rotation = 0F;

		switch(tile.getBlockMetadata() - 10) {
		case 2: rotation = 90F; break;
		case 4: rotation = 180F; break;
		case 3: rotation = 270F; break;
		case 5: rotation = 0F; break;
		}
		
		GL11.glRotatef(rotation, 0F, 1F, 0F);
		
		GL11.glTranslated(-4, 0, -4);
		
		TileEntityLaunchpadSoyuz launchpad = (TileEntityLaunchpadSoyuz) tile;
		
		float rotor = MathHelper.clamp_float(launchpad.getInterpPos(launchpad.INDEX_ROTOR, interp) * -180F + 180F, 0F, 180F);
		float carriage = MathHelper.clamp_float(launchpad.getInterpPos(launchpad.INDEX_CARRIAGE, interp) * -19.5F + 19.5F, 0F, 19.5F);
		float wheels = (float) (carriage * 360D / Math.PI);
		float tilt = launchpad.getInterpPos(launchpad.INDEX_TILT, interp) * 1;
		float gangway = launchpad.getInterpPos(launchpad.INDEX_GANGWAY, interp);
		float door = launchpad.getInterpPos(launchpad.INDEX_DOOR, interp);
		float cageFront = launchpad.getInterpPos(launchpad.INDEX_CAGE_FRONT, interp);
		float cageBack = launchpad.getInterpPos(launchpad.INDEX_CAGE_BACK, interp);
		float liftGate = launchpad.getInterpPos(launchpad.INDEX_LIFT_GATE, interp);
		
		boolean renderSoyuz = launchpad.loadedType >= 0 && launchpad.soyuzStatus != SoyuzStatus.ABSENT;
		boolean lockSoyuz = launchpad.soyuzStatus == SoyuzStatus.LAUNCHING;
		boolean crew = launchpad.mode == TileEntityLaunchpadSoyuz.MODE_CREW;
		
		if(renderSoyuz && lockSoyuz) {
			GL11.glPushMatrix();
			GL11.glTranslated(0, 4, 0);
			//drawn in the pad frame so the door faces the service tower
			if(crew) SoyuzPronter.prontCrewPayload(launchpad.loadedType, door);
			GL11.glRotatef(rotation, 0F, -1F, 0F);
			SoyuzPronter.prontSoyuz(launchpad.loadedType, !crew);
			GL11.glPopMatrix();
		}
		
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		
		bindTexture(ResourceManager.launchpad_soyuz_tex);

		ResourceManager.launchpad_soyuz.renderPart("Launchpad");
		
		for(int i = 1; i <= 5; i++) {
			GL11.glPushMatrix();
			float ext = i == 5 ? 3F : 4.5F;
			float strut = MathHelper.clamp_float(launchpad.getInterpPos(i - 1, interp) * -ext + ext, 0F, ext);
			GL11.glTranslated(0, 0, strut);
			ResourceManager.launchpad_soyuz.renderPart("Strut" + i);
			GL11.glPopMatrix();
		}
		
		boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		bindTexture(ResourceManager.launchpad_soyuz_bridge_tex);
		ResourceManager.launchpad_soyuz_bridge.renderPart("Platform");
		ResourceManager.launchpad_soyuz_bridge.renderPart("Supports");
		GL11.glPushMatrix();
		GL11.glTranslated(0, 39.125, 5.5);
		GL11.glRotated(90D * (1D - gangway), 1, 0, 0);
		GL11.glTranslated(0, -39.125, -5.5);
		ResourceManager.launchpad_soyuz_bridge.renderPart("Gangway");
		GL11.glPopMatrix();
		ResourceManager.launchpad_soyuz_bridge.renderPart("LiftFrame");
		float lift = launchpad.getInterpPos(TileEntityLaunchpadSoyuz.INDEX_LIFT, interp);
		ResourceManager.launchpad_soyuz_bridge.renderPart("LiftMachine");
		GL11.glPushMatrix();
		double ropeScale = 1D - TileEntityLaunchpadSoyuz.LIFT_TRAVEL * lift / (ROPE_TOP - ROPE_Y0);
		GL11.glTranslated(0, ROPE_TOP, 0);
		GL11.glScaled(1, ropeScale, 1);
		GL11.glTranslated(0, -ROPE_TOP, 0);
		ResourceManager.launchpad_soyuz_bridge.renderPart("LiftRopes");
		GL11.glPopMatrix();
		GL11.glPushMatrix();
		GL11.glTranslated(0, DRUM_Y, DRUM_Z);
		GL11.glRotated(Math.toDegrees(TileEntityLaunchpadSoyuz.LIFT_TRAVEL * lift / DRUM_R), 1, 0, 0);
		GL11.glTranslated(0, -DRUM_Y, -DRUM_Z);
		ResourceManager.launchpad_soyuz_bridge.renderPart("LiftDrum");
		GL11.glPopMatrix();
		GL11.glPushMatrix();
		GL11.glTranslated(0, TileEntityLaunchpadSoyuz.LIFT_TRAVEL * lift, 0);
		ResourceManager.launchpad_soyuz_bridge.renderPart("LiftCage");
		renderGate("LiftCageFrontL", -0.6875F, 8.03125F, -90F, cageFront);
		renderGate("LiftCageFrontR", 0.6875F, 8.03125F, 90F, cageFront);
		renderGate("LiftCageBackL", -0.6875F, 9.96875F, 90F, cageBack);
		renderGate("LiftCageBackR", 0.6875F, 9.96875F, -90F, cageBack);
		GL11.glPopMatrix();
		renderGate("LiftGateL", -0.71875F, 8.0F, 90F, liftGate);
		renderGate("LiftGateR", 0.71875F, 8.0F, -90F, liftGate);
		if(!alphaTest) GL11.glDisable(GL11.GL_ALPHA_TEST);
		bindTexture(ResourceManager.launchpad_soyuz_tex);
		
		GL11.glTranslated(0, 0, -carriage);
		
		GL11.glTranslated(0, 1.5, -32);
		GL11.glRotated(-tilt, 1, 0, 0);
		GL11.glTranslated(0, -1.5, 32);
		
		ResourceManager.launchpad_soyuz.renderPart("Carriage");

		double[] wheelsForward = new double[] {17D, 19D, 29D, 31D};
		double[] wheelsSide = new double[] {6.75D, 5.25D, -5.25D, -6.75D};
		
		for(int i = 1; i <= 4; i++) for(int j = 1; j <= 4; j++) {
			GL11.glPushMatrix();
			double v0 = wheelsForward[i - 1];
			double v1 = wheelsSide[j - 1];
			
			GL11.glTranslated(v1, 0, -v0);
			GL11.glRotated(wheels * (j % 2 == 0 ? -1 : 1), 0, 1, 0);
			GL11.glTranslated(-v1, 0, v0);
			
			ResourceManager.launchpad_soyuz.renderPart("Wheel_" + i + "_" + j);
			GL11.glPopMatrix();
		}

		GL11.glTranslated(0, 24.5, -18);
		GL11.glRotated(-rotor, 1, 0, 0);
		GL11.glTranslated(0, -24.5, 18);
		
		ResourceManager.launchpad_soyuz.renderPart("Rotor");

		GL11.glTranslated(0, 24.5, -6);
		GL11.glRotated(rotor, 1, 0, 0);
		GL11.glTranslated(0, -24.5, 6);
		
		ResourceManager.launchpad_soyuz.renderPart("Mount");
		
		if(renderSoyuz && !lockSoyuz) {
			GL11.glTranslated(0, 4, 0);
			//drawn in the pad frame so the door faces the service tower
			if(crew) SoyuzPronter.prontCrewPayload(launchpad.loadedType, door);
			GL11.glRotatef(rotation, 0F, -1F, 0F);
			SoyuzPronter.prontSoyuz(launchpad.loadedType, !crew);
		}
		
		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glPopMatrix();
	}

	private void renderGate(String part, float hx, float hz, float angle, float open) {
		GL11.glPushMatrix();
		GL11.glTranslated(hx, 0, hz);
		GL11.glRotated(angle * open, 0, 1, 0);
		GL11.glTranslated(-hx, 0, -hz);
		ResourceManager.launchpad_soyuz_bridge.renderPart(part);
		GL11.glPopMatrix();
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.launchpad_soyuz);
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
				bindTexture(ResourceManager.launchpad_soyuz_tex);
				ResourceManager.launchpad_soyuz.renderPart("Launchpad");
				GL11.glTranslated(0, 0, 3.25);
				ResourceManager.launchpad_soyuz.renderPart("Strut1");
				ResourceManager.launchpad_soyuz.renderPart("Strut2");
				ResourceManager.launchpad_soyuz.renderPart("Strut3");
				ResourceManager.launchpad_soyuz.renderPart("Strut4");
				ResourceManager.launchpad_soyuz.renderPart("Strut5");
				GL11.glShadeModel(GL11.GL_FLAT);
			}};
	}
}
