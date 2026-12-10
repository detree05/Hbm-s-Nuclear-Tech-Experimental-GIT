package com.hbm.render.block;

import com.gtnewhorizons.angelica.api.ThreadSafeISBRH;
import com.hbm.blocks.BlockAmethystCluster;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

/** Vanilla "block/cross" model (two diagonal double-sided planes) turned so the tip points along the block meta. */
@ThreadSafeISBRH(perThread = false) // COMPAT(Angelica): meshed off the main thread
public class RenderAmethystCluster implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) { }

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {
		Tessellator tess = Tessellator.instance;
		int colorMult = block.colorMultiplier(world, x, y, z);
		tess.setColorOpaque_F((colorMult >> 16 & 255) / 255.0F, (colorMult >> 8 & 255) / 255.0F, (colorMult & 255) / 255.0F);
		tess.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));

		IIcon icon = block.getIcon(0, 0);
		int meta = world.getBlockMetadata(x, y, z) % 6;

		renderPlane(tess, icon, x, y, z, meta, -0.45D, -0.45D, 0.45D, 0.45D);
		renderPlane(tess, icon, x, y, z, meta, 0.45D, -0.45D, -0.45D, 0.45D);

		return true;
	}

	/** One plane of the cross, a vertical strip from (ax, az) to (bx, bz) around the block centre, drawn from both sides. */
	private void renderPlane(Tessellator tess, IIcon icon, int x, int y, int z, int meta, double ax, double az, double bx, double bz) {
		double minU = icon.getMinU();
		double minV = icon.getMinV();
		double maxU = icon.getMaxU();
		double maxV = icon.getMaxV();

		vertex(tess, x, y, z, meta, ax, -0.5D, az, maxU, maxV);
		vertex(tess, x, y, z, meta, ax, 0.5D, az, maxU, minV);
		vertex(tess, x, y, z, meta, bx, 0.5D, bz, minU, minV);
		vertex(tess, x, y, z, meta, bx, -0.5D, bz, minU, maxV);

		vertex(tess, x, y, z, meta, bx, -0.5D, bz, maxU, maxV);
		vertex(tess, x, y, z, meta, bx, 0.5D, bz, maxU, minV);
		vertex(tess, x, y, z, meta, ax, 0.5D, az, minU, minV);
		vertex(tess, x, y, z, meta, ax, -0.5D, az, minU, maxV);
	}

	/** Takes a point relative to the block centre, turns it so +Y becomes the facing direction, and emits it. */
	private void vertex(Tessellator tess, int x, int y, int z, int meta, double dx, double dy, double dz, double u, double v) {
		double rx = dx;
		double ry = dy;
		double rz = dz;

		switch(meta) {
		case 0: ry = -dy; rz = -dz; break;
		case 2: ry = dz; rz = -dy; break;
		case 3: ry = -dz; rz = dy; break;
		case 4: rx = -dy; ry = dx; break;
		case 5: rx = dy; ry = -dx; break;
		default: break;
		}

		tess.addVertexWithUV(x + 0.5D + rx, y + 0.5D + ry, z + 0.5D + rz, u, v);
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return false;
	}

	@Override
	public int getRenderId() {
		return BlockAmethystCluster.renderID;
	}
}
