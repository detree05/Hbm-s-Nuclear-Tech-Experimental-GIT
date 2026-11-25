package com.hbm.render.util;

import java.nio.DoubleBuffer;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.renderer.GLAllocation;

public class RenderUtil {

	private static final DoubleBuffer buffer;

	static {
		buffer = GLAllocation.createDirectByteBuffer(8 * 4).asDoubleBuffer(); // four doubles
	}

	public static void setClip(double x, double y, double z, double distance) {
		buffer.put(new double[] { x, y, z, distance });
		buffer.rewind();

		GL11.glEnable(GL11.GL_CLIP_PLANE0);
		GL11.glClipPlane(GL11.GL_CLIP_PLANE0, buffer);
	}

	public static void clearClip() {
		GL11.glDisable(GL11.GL_CLIP_PLANE0);
	}

}
