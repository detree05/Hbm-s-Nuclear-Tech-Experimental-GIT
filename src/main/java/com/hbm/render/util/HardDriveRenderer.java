package com.hbm.render.util;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.Tessellator;

@SideOnly(Side.CLIENT)
public final class HardDriveRenderer {

	private HardDriveRenderer() { }

	public static void render(double width, double height, double thick) {
		double x0 = -width / 2D;
		double x1 = width / 2D;
		double z0 = -thick / 2D;
		double z1 = thick / 2D;

		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.setColorRGBA_F(1F, 1F, 1F, 1F);

		tess.setNormal(0F, 0F, 1F);
		tess.addVertexWithUV(x0, 0D, z1, 0D, 14D / 16D);
		tess.addVertexWithUV(x1, 0D, z1, 10D / 32D, 14D / 16D);
		tess.addVertexWithUV(x1, height, z1, 10D / 32D, 0D);
		tess.addVertexWithUV(x0, height, z1, 0D, 0D);

		tess.setNormal(0F, 0F, -1F);
		tess.addVertexWithUV(x1, 0D, z0, 10D / 32D, 14D / 16D);
		tess.addVertexWithUV(x0, 0D, z0, 20D / 32D, 14D / 16D);
		tess.addVertexWithUV(x0, height, z0, 20D / 32D, 0D);
		tess.addVertexWithUV(x1, height, z0, 10D / 32D, 0D);

		tess.setNormal(0F, 1F, 0F);
		tess.addVertexWithUV(x0, height, z1, 20D / 32D, 2D / 16D);
		tess.addVertexWithUV(x1, height, z1, 30D / 32D, 2D / 16D);
		tess.addVertexWithUV(x1, height, z0, 30D / 32D, 0D);
		tess.addVertexWithUV(x0, height, z0, 20D / 32D, 0D);

		tess.setNormal(-1F, 0F, 0F);
		tess.addVertexWithUV(x0, 0D, z0, 30D / 32D, 14D / 16D);
		tess.addVertexWithUV(x0, 0D, z1, 1D, 14D / 16D);
		tess.addVertexWithUV(x0, height, z1, 1D, 0D);
		tess.addVertexWithUV(x0, height, z0, 30D / 32D, 0D);

		tess.setNormal(1F, 0F, 0F);
		tess.addVertexWithUV(x1, 0D, z1, 1D, 14D / 16D);
		tess.addVertexWithUV(x1, 0D, z0, 30D / 32D, 14D / 16D);
		tess.addVertexWithUV(x1, height, z0, 30D / 32D, 0D);
		tess.addVertexWithUV(x1, height, z1, 1D, 0D);

		tess.draw();
	}
}
