package com.hbm.render.block;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.machine.BlockCleanroomController;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

public class RenderCleanroomController implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {

		Tessellator tessellator = Tessellator.instance;
		block.setBlockBoundsForItemRender();
		renderer.setRenderBoundsFromBlock(block);
		GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);

		tessellator.startDrawingQuads();
		tessellator.setNormal(0.0F, -1.0F, 0.0F);
		renderer.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, block.getIcon(0, 3));
		tessellator.draw();
		tessellator.startDrawingQuads();
		tessellator.setNormal(0.0F, 1.0F, 0.0F);
		renderer.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, block.getIcon(1, 3));
		tessellator.draw();
		tessellator.startDrawingQuads();
		tessellator.setNormal(0.0F, 0.0F, -1.0F);
		renderer.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, block.getIcon(2, 3));
		tessellator.draw();
		tessellator.startDrawingQuads();
		tessellator.setNormal(0.0F, 0.0F, 1.0F);
		renderer.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, block.getIcon(3, 3));
		tessellator.draw();
		tessellator.startDrawingQuads();
		tessellator.setNormal(-1.0F, 0.0F, 0.0F);
		renderer.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, block.getIcon(4, 3));
		tessellator.draw();
		tessellator.startDrawingQuads();
		tessellator.setNormal(1.0F, 0.0F, 0.0F);
		renderer.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, block.getIcon(5, 3));
		tessellator.draw();

		tessellator.startDrawingQuads();
		renderKeyboard(tessellator, (BlockCleanroomController) block, 3, 0.0D, 0.0D, 0.0D, 0, false);
		tessellator.draw();

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {

		Tessellator tessellator = Tessellator.instance;
		renderer.renderStandardBlock(block, x, y, z);

		int metadata = world.getBlockMetadata(x, y, z);

		if(metadata >= 2 && metadata <= 5) {
			int bx = x;
			int bz = z;

			switch(metadata) {
			case 2: bz--; break;
			case 4: bx--; break;
			case 5: bx++; break;
			default: bz++; break;
			}

			int brightness = block.getMixedBrightnessForBlock(world, bx, y, bz);
			renderKeyboard(tessellator, (BlockCleanroomController) block, metadata, x, y, z, brightness, true);
		}

		return true;
	}

	private void renderKeyboard(Tessellator tessellator, BlockCleanroomController block, int metadata, double x, double y, double z, int brightness, boolean world) {

		IIcon icon = block.getKeyboardIcon();

		if(world) {
			tessellator.setBrightness(brightness);
		}

		tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
		setNormal(tessellator, 0.0F, 1.0F, 0.0F, metadata);
		addVertex(tessellator, x, y, z, 2.0F, 6.0F, 16.0F, metadata, icon, 2.0F, 0.0F);
		addVertex(tessellator, x, y, z, 2.0F, 4.0F, 22.0F, metadata, icon, 2.0F, 6.0F);
		addVertex(tessellator, x, y, z, 14.0F, 4.0F, 22.0F, metadata, icon, 14.0F, 6.0F);
		addVertex(tessellator, x, y, z, 14.0F, 6.0F, 16.0F, metadata, icon, 14.0F, 0.0F);

		tessellator.setColorOpaque_F(0.8F, 0.8F, 0.8F);
		setNormal(tessellator, 0.0F, 0.0F, 1.0F, metadata);
		addVertex(tessellator, x, y, z, 2.0F, 3.0F, 22.0F, metadata, icon, 2.0F, 7.0F);
		addVertex(tessellator, x, y, z, 14.0F, 3.0F, 22.0F, metadata, icon, 14.0F, 7.0F);
		addVertex(tessellator, x, y, z, 14.0F, 4.0F, 22.0F, metadata, icon, 14.0F, 6.0F);
		addVertex(tessellator, x, y, z, 2.0F, 4.0F, 22.0F, metadata, icon, 2.0F, 6.0F);

		tessellator.setColorOpaque_F(0.6F, 0.6F, 0.6F);
		setNormal(tessellator, 1.0F, 0.0F, 0.0F, metadata);
		addVertex(tessellator, x, y, z, 14.0F, 6.0F, 16.0F, metadata, icon, 2.0F, 6.0F);
		addVertex(tessellator, x, y, z, 14.0F, 4.0F, 22.0F, metadata, icon, 8.0F, 6.0F);
		addVertex(tessellator, x, y, z, 14.0F, 3.0F, 22.0F, metadata, icon, 8.0F, 7.0F);
		addVertex(tessellator, x, y, z, 14.0F, 5.0F, 16.0F, metadata, icon, 2.0F, 7.0F);

		setNormal(tessellator, -1.0F, 0.0F, 0.0F, metadata);
		addVertex(tessellator, x, y, z, 2.0F, 6.0F, 16.0F, metadata, icon, 2.0F, 6.0F);
		addVertex(tessellator, x, y, z, 2.0F, 5.0F, 16.0F, metadata, icon, 2.0F, 7.0F);
		addVertex(tessellator, x, y, z, 2.0F, 3.0F, 22.0F, metadata, icon, 8.0F, 7.0F);
		addVertex(tessellator, x, y, z, 2.0F, 4.0F, 22.0F, metadata, icon, 8.0F, 6.0F);

		tessellator.setColorOpaque_F(0.5F, 0.5F, 0.5F);
		setNormal(tessellator, 0.0F, -1.0F, 0.0F, metadata);
		addVertex(tessellator, x, y, z, 2.0F, 5.0F, 16.0F, metadata, icon, 2.0F, 8.0F);
		addVertex(tessellator, x, y, z, 14.0F, 5.0F, 16.0F, metadata, icon, 14.0F, 8.0F);
		addVertex(tessellator, x, y, z, 14.0F, 3.0F, 22.0F, metadata, icon, 14.0F, 14.0F);
		addVertex(tessellator, x, y, z, 2.0F, 3.0F, 22.0F, metadata, icon, 2.0F, 14.0F);

		tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
	}

	private void addVertex(Tessellator tessellator, double x, double y, double z, float px, float py, float pz, int metadata, IIcon icon, float u, float v) {

		float dx = px - 8.0F;
		float dz = pz - 8.0F;
		float rx;
		float rz;

		switch(metadata) {
		case 2:
			rx = -dx;
			rz = -dz;
			break;
		case 4:
			rx = -dz;
			rz = dx;
			break;
		case 5:
			rx = dz;
			rz = -dx;
			break;
		default:
			rx = dx;
			rz = dz;
			break;
		}

		tessellator.addVertexWithUV(x + (rx + 8.0F) / 16.0F, y + py / 16.0F, z + (rz + 8.0F) / 16.0F, icon.getInterpolatedU(u), icon.getInterpolatedV(v));
	}

	private void setNormal(Tessellator tessellator, float nx, float ny, float nz, int metadata) {

		float rx;
		float rz;

		switch(metadata) {
		case 2:
			rx = -nx;
			rz = -nz;
			break;
		case 4:
			rx = -nz;
			rz = nx;
			break;
		case 5:
			rx = nz;
			rz = -nx;
			break;
		default:
			rx = nx;
			rz = nz;
			break;
		}

		tessellator.setNormal(rx, ny, rz);
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return BlockCleanroomController.renderID;
	}
}
