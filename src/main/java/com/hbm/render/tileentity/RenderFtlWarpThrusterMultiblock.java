package com.hbm.render.tileentity;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.MachineFtlWarpThruster;
import com.hbm.render.util.SmallBlockPronter;

import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

public class RenderFtlWarpThrusterMultiblock extends TileEntitySpecialRenderer {

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		GL11.glPushMatrix();
		GL11.glTranslated(x, y, z);
		
		bindTexture(TextureMap.locationBlocksTexture);
		SmallBlockPronter.startDrawing();
		
		for(int dx = -10; dx <= 8; dx++) {
			for(int iy = 0; iy <= 4; iy++) {
				for(int dz = -2; dz <= 2; dz++) {
					
					int meta = MachineFtlWarpThruster.getLayoutMeta(dx, iy, dz);
					if(meta < 0) continue;
					SmallBlockPronter.drawSmolBlockAt(ModBlocks.ftl_component, meta, dx, iy, dz);
				}
			}
		}
		
		SmallBlockPronter.draw();
		
		GL11.glPopMatrix();
	}
}
