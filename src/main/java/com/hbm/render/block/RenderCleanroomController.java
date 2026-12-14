package com.hbm.render.block;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.BlockCleanroomController;
import com.hbm.blocks.machine.BlockCleanroomVent;
import com.hbm.blocks.machine.ICleanroomBlock;
import com.hbm.render.block.ct.CTContext;
import com.hbm.render.block.ct.RenderBlocksCT;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

@SideOnly(Side.CLIENT)
public class RenderCleanroomController implements ISimpleBlockRenderingHandler {

	private static final double OVERLAY_EPSILON = 1.0D / 512.0D;

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {
		int meta = metadata;
		if(block instanceof BlockCleanroomController || block instanceof BlockCleanroomVent) meta = 3;

		Tessellator tessellator = Tessellator.instance;
		block.setBlockBoundsForItemRender();
		renderer.setRenderBoundsFromBlock(block);
		GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
		if(block instanceof BlockCleanroomController) GL11.glScalef(0.85F, 0.85F, 0.85F);
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);

		boolean ao = renderer.enableAO;
		renderer.enableAO = false;

		IIcon base = ModBlocks.cleanroom_plating.getIcon(0, 0);
		for(int side = 0; side < 6; side++) {
			drawInventoryFace(tessellator, renderer, block, side, base, 0.0D);
		}

		ICleanroomBlock cleanroom = (ICleanroomBlock) block;
		for(int side = 0; side < 6; side++) {
			IIcon icon = cleanroom.getCleanroomOverlay(null, 0, 0, 0, side, meta);
			if(icon == null) continue;
			drawInventoryFace(tessellator, renderer, block, side, icon, OVERLAY_EPSILON);
		}

		renderer.enableAO = ao;

		if(block instanceof BlockCleanroomController) {
			tessellator.startDrawingQuads();
			renderKeyboard(tessellator, (BlockCleanroomController) block, meta, 0.0D, 0.0D, 0.0D, 0, false);
			renderKeyboard(tessellator, (BlockCleanroomController) block, meta ^ 1, 0.0D, 0.0D, 0.0D, 0, false);
			tessellator.draw();
		}

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
		RenderBlocksCT rbct = RenderBlocksCT.instance;
		rbct.prepWorld(world);

		CTContext.loadContext(world, x, y, z, block);
		rbct.renderAllFaces = renderer.renderAllFaces;
		rbct.renderStandardBlock(block, x, y, z);
		CTContext.dropContext();

		int metadata = world.getBlockMetadata(x, y, z);
		renderOverlays(world, x, y, z, block, metadata, renderer);

		if(block instanceof BlockCleanroomController && metadata >= 2 && metadata <= 5) {
			for(int face : new int[] { metadata, metadata ^ 1 }) {
				ForgeDirection dir = ForgeDirection.getOrientation(face);
				int bx = x + dir.offsetX;
				int bz = z + dir.offsetZ;
				if(!renderer.renderAllFaces && !block.shouldSideBeRendered(world, bx, y, bz, face)) continue;
				int brightness = block.getMixedBrightnessForBlock(world, bx, y, bz);
				renderKeyboard(Tessellator.instance, (BlockCleanroomController) block, face, x, y, z, brightness, true);
			}
		}

		return true;
	}

	private void renderOverlays(IBlockAccess world, int x, int y, int z, Block block, int metadata, RenderBlocks renderer) {
		ICleanroomBlock cleanroom = (ICleanroomBlock) block;
		Tessellator tessellator = Tessellator.instance;

		boolean ao = renderer.enableAO;
		renderer.enableAO = false;
		renderer.setRenderBounds(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);

		for(int side = 0; side < 6; side++) {
			ForgeDirection dir = ForgeDirection.getOrientation(side);

			if(!renderer.renderAllFaces && !block.shouldSideBeRendered(world, x + dir.offsetX, y + dir.offsetY, z + dir.offsetZ, side)) continue;

			IIcon icon = cleanroom.getCleanroomOverlay(world, x, y, z, side, metadata);
			if(icon == null) continue;

			// light of the air block in front of the face, like vanilla flat lighting; the block's own position is dark inside an opaque block
			int brightness = block.getMixedBrightnessForBlock(world, x + dir.offsetX, y + dir.offsetY, z + dir.offsetZ);

			float shade = getShade(side);
			tessellator.setBrightness(brightness);
			tessellator.setColorOpaque_F(shade, shade, shade);
			renderFace(renderer, block, x + dir.offsetX * OVERLAY_EPSILON, y + dir.offsetY * OVERLAY_EPSILON, z + dir.offsetZ * OVERLAY_EPSILON, side, icon);
		}

		renderer.enableAO = ao;
	}

	private void drawInventoryFace(Tessellator tessellator, RenderBlocks renderer, Block block, int side, IIcon icon, double offset) {
		ForgeDirection dir = ForgeDirection.getOrientation(side);

		tessellator.startDrawingQuads();
		setNormal(tessellator, side);
		tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
		renderFace(renderer, block, dir.offsetX * offset, dir.offsetY * offset, dir.offsetZ * offset, side, icon);
		tessellator.draw();
	}

	private void renderFace(RenderBlocks renderer, Block block, double x, double y, double z, int side, IIcon icon) {
		switch(side) {
		case 0: renderer.renderFaceYNeg(block, x, y, z, icon); break;
		case 1: renderer.renderFaceYPos(block, x, y, z, icon); break;
		case 2: renderer.renderFaceZNeg(block, x, y, z, icon); break;
		case 3: renderer.renderFaceZPos(block, x, y, z, icon); break;
		case 4: renderer.renderFaceXNeg(block, x, y, z, icon); break;
		case 5: renderer.renderFaceXPos(block, x, y, z, icon); break;
		}
	}

	private float getShade(int side) {
		switch(side) {
		case 0: return 0.5F;
		case 1: return 1.0F;
		case 2:
		case 3: return 0.8F;
		default: return 0.6F;
		}
	}

	private void setNormal(Tessellator tessellator, int side) {
		switch(side) {
		case 0: tessellator.setNormal(0.0F, -1.0F, 0.0F); break;
		case 1: tessellator.setNormal(0.0F, 1.0F, 0.0F); break;
		case 2: tessellator.setNormal(0.0F, 0.0F, -1.0F); break;
		case 3: tessellator.setNormal(0.0F, 0.0F, 1.0F); break;
		case 4: tessellator.setNormal(-1.0F, 0.0F, 0.0F); break;
		case 5: tessellator.setNormal(1.0F, 0.0F, 0.0F); break;
		}
	}

	private void renderKeyboard(Tessellator tessellator, BlockCleanroomController block, int metadata, double x, double y, double z, int brightness, boolean world) {

		IIcon icon = block.getKeyboardIcon();

		if(world) {
			tessellator.setBrightness(brightness);
		}

		tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
		setKeyboardNormal(tessellator, 0.0F, 1.0F, 0.0F, metadata);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 6.0F, 16.0F, metadata, icon, 2.0F, 0.0F);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 4.0F, 22.0F, metadata, icon, 2.0F, 6.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 4.0F, 22.0F, metadata, icon, 14.0F, 6.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 6.0F, 16.0F, metadata, icon, 14.0F, 0.0F);

		tessellator.setColorOpaque_F(0.8F, 0.8F, 0.8F);
		setKeyboardNormal(tessellator, 0.0F, 0.0F, 1.0F, metadata);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 3.0F, 22.0F, metadata, icon, 2.0F, 7.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 3.0F, 22.0F, metadata, icon, 14.0F, 7.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 4.0F, 22.0F, metadata, icon, 14.0F, 6.0F);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 4.0F, 22.0F, metadata, icon, 2.0F, 6.0F);

		tessellator.setColorOpaque_F(0.6F, 0.6F, 0.6F);
		setKeyboardNormal(tessellator, 1.0F, 0.0F, 0.0F, metadata);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 6.0F, 16.0F, metadata, icon, 2.0F, 6.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 4.0F, 22.0F, metadata, icon, 8.0F, 6.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 3.0F, 22.0F, metadata, icon, 8.0F, 7.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 5.0F, 16.0F, metadata, icon, 2.0F, 7.0F);

		setKeyboardNormal(tessellator, -1.0F, 0.0F, 0.0F, metadata);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 6.0F, 16.0F, metadata, icon, 2.0F, 6.0F);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 5.0F, 16.0F, metadata, icon, 2.0F, 7.0F);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 3.0F, 22.0F, metadata, icon, 8.0F, 7.0F);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 4.0F, 22.0F, metadata, icon, 8.0F, 6.0F);

		tessellator.setColorOpaque_F(0.5F, 0.5F, 0.5F);
		setKeyboardNormal(tessellator, 0.0F, -1.0F, 0.0F, metadata);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 5.0F, 16.0F, metadata, icon, 2.0F, 8.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 5.0F, 16.0F, metadata, icon, 14.0F, 8.0F);
		addKeyboardVertex(tessellator, x, y, z, 15.0F, 3.0F, 22.0F, metadata, icon, 14.0F, 14.0F);
		addKeyboardVertex(tessellator, x, y, z, 3.0F, 3.0F, 22.0F, metadata, icon, 2.0F, 14.0F);

		tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
	}

	private void addKeyboardVertex(Tessellator tessellator, double x, double y, double z, float px, float py, float pz, int metadata, IIcon icon, float u, float v) {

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

	private void setKeyboardNormal(Tessellator tessellator, float nx, float ny, float nz, int metadata) {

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
		return ICleanroomBlock.renderID;
	}
}
