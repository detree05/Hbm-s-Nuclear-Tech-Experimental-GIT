package com.hbm.render.block;

import org.lwjgl.opengl.GL11;

import com.gtnewhorizons.angelica.api.ThreadSafeISBRH;
import com.hbm.blocks.generic.BlockLogNT;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/** Vanilla log render, plus a second emissive pass on the bark faces. See BlockLogNT.withGlow. */
@ThreadSafeISBRH(perThread = false) // COMPAT(Angelica): meshed off the main thread
public class RenderBlockLogGlow implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {

		Tessellator tess = Tessellator.instance;
		block.setBlockBoundsForItemRender();
		renderer.setRenderBoundsFromBlock(block);
		GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);

		tess.startDrawingQuads();
		tess.setNormal(0.0F, -1.0F, 0.0F);
		renderer.renderFaceYNeg(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 0, metadata));
		tess.setNormal(0.0F, 1.0F, 0.0F);
		renderer.renderFaceYPos(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 1, metadata));
		tess.setNormal(0.0F, 0.0F, -1.0F);
		renderer.renderFaceZNeg(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 2, metadata));
		tess.setNormal(0.0F, 0.0F, 1.0F);
		renderer.renderFaceZPos(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 3, metadata));
		tess.setNormal(-1.0F, 0.0F, 0.0F);
		renderer.renderFaceXNeg(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 4, metadata));
		tess.setNormal(1.0F, 0.0F, 0.0F);
		renderer.renderFaceXPos(block, 0.0D, 0.0D, 0.0D, renderer.getBlockIconFromSideAndMetadata(block, 5, metadata));
		tess.draw();

		GL11.glTranslatef(0.5F, 0.5F, 0.5F);
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {

		boolean rendered = renderer.renderBlockLog(block, x, y, z);

		BlockLogNT log = (BlockLogNT) block;
		IIcon glow = log.getGlowIcon();

		Tessellator tess = Tessellator.instance;
		int meta = world.getBlockMetadata(x, y, z);

		// same UV rotation renderBlockLog applies, or the overlay runs crossways on horizontal logs
		int rot = meta & 12;
		if(rot == 4) {
			renderer.uvRotateEast = 1;
			renderer.uvRotateWest = 1;
			renderer.uvRotateTop = 1;
			renderer.uvRotateBottom = 1;
		} else if(rot == 8) {
			renderer.uvRotateSouth = 1;
			renderer.uvRotateNorth = 1;
		}

		renderer.setRenderBoundsFromBlock(block);
		tess.setBrightness(240); // block light only; sky light gets scaled down at night
		float intensity = 1.0F - (meta & 3) * 0.2F; // gradient baked into meta: 100% at the earth line, 40% at the crown
		tess.setColorOpaque_F(intensity, intensity, intensity);

		if(draws(log, world, x, y, z, meta, 0, renderer)) { tess.setNormal(0.0F, -1.0F, 0.0F); renderer.renderFaceYNeg(block, x, y, z, glow); }
		if(draws(log, world, x, y, z, meta, 1, renderer)) { tess.setNormal(0.0F, 1.0F, 0.0F); renderer.renderFaceYPos(block, x, y, z, glow); }
		if(draws(log, world, x, y, z, meta, 2, renderer)) { tess.setNormal(0.0F, 0.0F, -1.0F); renderer.renderFaceZNeg(block, x, y, z, glow); }
		if(draws(log, world, x, y, z, meta, 3, renderer)) { tess.setNormal(0.0F, 0.0F, 1.0F); renderer.renderFaceZPos(block, x, y, z, glow); }
		if(draws(log, world, x, y, z, meta, 4, renderer)) { tess.setNormal(-1.0F, 0.0F, 0.0F); renderer.renderFaceXNeg(block, x, y, z, glow); }
		if(draws(log, world, x, y, z, meta, 5, renderer)) { tess.setNormal(1.0F, 0.0F, 0.0F); renderer.renderFaceXPos(block, x, y, z, glow); }

		renderer.uvRotateSouth = 0;
		renderer.uvRotateEast = 0;
		renderer.uvRotateWest = 0;
		renderer.uvRotateNorth = 0;
		renderer.uvRotateTop = 0;
		renderer.uvRotateBottom = 0;

		return rendered;
	}

	/** Bark faces only, and only where the base pass drew one to sit on. */
	private boolean draws(BlockLogNT log, IBlockAccess world, int x, int y, int z, int meta, int side, RenderBlocks renderer) {
		if(!log.isBarkFace(side, meta)) return false;
		if(renderer.renderAllFaces) return true;

		switch(side) {
		case 0: return log.shouldSideBeRendered(world, x, y - 1, z, 0);
		case 1: return log.shouldSideBeRendered(world, x, y + 1, z, 1);
		case 2: return log.shouldSideBeRendered(world, x, y, z - 1, 2);
		case 3: return log.shouldSideBeRendered(world, x, y, z + 1, 3);
		case 4: return log.shouldSideBeRendered(world, x - 1, y, z, 4);
		default: return log.shouldSideBeRendered(world, x + 1, y, z, 5);
		}
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return BlockLogNT.renderID;
	}
}
