/**
 * Adapted from Astrocraft by lwhrvw (https://modrinth.com/mod/astrocraft)
 *
 * MIT License
 *
 * Copyright (c) 2021 lwhrvw
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.hbm.render.world.sky;

import net.minecraft.util.ResourceLocation;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class DeepSkyObject {

	public static final String TYPE_NEBULA = "nebula";
	public static final String TYPE_GALAXY = "galaxy";
	public static final String TYPE_GLOBULAR = "globular";
	public static final String TYPE_SKYBOX = "skybox";

	public static final int PZ = 0;
	public static final int NZ = 1;
	public static final int PY = 2;
	public static final int NY = 3;
	public static final int PX = 4;
	public static final int NX = 5;

	public final String type;
	public final float x;
	public final float y;
	public final float z;
	public final float rightAscension;
	public final float declination;
	public final float width;
	public final float height;
	public final float orientation;
	public final float magnitude;
	public final float bvindex;
	public final float hmradius;
	public final ResourceLocation texture;
	public final ResourceLocation[] skybox;

	public DeepSkyObject(String type, float x, float y, float z, float rightAscension, float declination, float width, float height, float orientation, float magnitude, float bvindex, float hmradius, ResourceLocation texture, ResourceLocation[] skybox) {
		this.type = type;
		this.x = x;
		this.y = y;
		this.z = z;
		this.rightAscension = rightAscension;
		this.declination = declination;
		this.width = width;
		this.height = height;
		this.orientation = orientation;
		this.magnitude = magnitude;
		this.bvindex = bvindex;
		this.hmradius = hmradius;
		this.texture = texture;
		this.skybox = skybox;
	}
}
