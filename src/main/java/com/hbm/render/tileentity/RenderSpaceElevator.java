package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntityMachineSpaceElevator;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.client.IItemRenderer;

public class RenderSpaceElevator extends TileEntitySpecialRenderer implements IItemRendererProvider {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float f) {
		TileEntityMachineSpaceElevator elevator = (TileEntityMachineSpaceElevator) tile;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_ALPHA_TEST);

		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(270, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(90, 0F, 1F, 0F); break;
		}

		GL11.glShadeModel(GL11.GL_SMOOTH);
		GL11.glDisable(GL11.GL_CULL_FACE);
		drawModel(elevator.power > 0);
		drawCapsule(elevator, f);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glShadeModel(GL11.GL_FLAT);

		GL11.glPopMatrix();
	}

	private void drawModel(boolean lights) {
		bindTexture(ResourceManager.space_elevator_tex);
		ResourceManager.space_elevator.renderPart("Base");
		bindTexture(ResourceManager.ground_laser_ring_tex);
		drawRings();

		RenderGroundLaser.drawGlowPass(ResourceManager.space_elevator_glow_tex, () -> ResourceManager.space_elevator.renderPart("Base"));
		RenderGroundLaser.drawGlowPass(ResourceManager.ftl_warp_thruster_glow_tex, this::drawRings);
		if(lights) drawLights();
	}

	private void drawCapsule(TileEntityMachineSpaceElevator elevator, float partialTicks) {
		double capsuleY = -1;

		if(elevator.flight >= 0 && elevator.flight <= TileEntityMachineSpaceElevator.LAUNCH_TICKS) {
			capsuleY = TileEntityMachineSpaceElevator.capsuleY((elevator.flight + partialTicks) * TileEntityMachineSpaceElevator.LAUNCH_SPEED);
		}

		if(elevator.arriveIn >= 0 && elevator.arriveIn <= TileEntityMachineSpaceElevator.FALL_TICKS) {
			capsuleY = TileEntityMachineSpaceElevator.capsuleY(elevator.arriveIn - partialTicks);
		}

		if(capsuleY < 0 || capsuleY >= 330) return;

		GL11.glPushMatrix();
		GL11.glTranslated(0, capsuleY, 0);
		bindTexture(ResourceManager.space_elevator_capsule_tex);
		ResourceManager.space_elevator_capsule.renderPart("Capsule");
		GL11.glPopMatrix();
	}

	/** The pulse runs while the elevator is powered; the item render always shows it. */
	private void drawLights() {
		RenderGroundLaser.drawGlowPass(ResourceManager.space_elevator_light_tex, () -> {
			GL11.glMatrixMode(GL11.GL_TEXTURE);
			GL11.glPushMatrix();
			GL11.glTranslated(0, -(System.currentTimeMillis() / 1500D % 1D), 0);
			ResourceManager.space_elevator.renderPart("Light");
			GL11.glPopMatrix();
			GL11.glMatrixMode(GL11.GL_MODELVIEW);
		});
	}

	private void drawRings() {
		for(int i = 1; i <= 5; i++) ResourceManager.space_elevator.renderPart("Ring" + i);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.machine_space_elevator);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glTranslated(0, -3.5, 0);
				GL11.glScaled(0.28, 0.28, 0.28);
			}
			public void renderNonInv() {
				GL11.glRotated(90, 0, 1, 0);
				GL11.glScaled(0.09, 0.09, 0.09);
			}
			public void renderCommon() {
				GL11.glEnable(GL11.GL_ALPHA_TEST);
				GL11.glShadeModel(GL11.GL_SMOOTH);
				GL11.glDisable(GL11.GL_CULL_FACE);
				drawModel(true);
				GL11.glEnable(GL11.GL_CULL_FACE);
				GL11.glShadeModel(GL11.GL_FLAT);
			}
		};
	}
}
