package com.hbm.render.world;

import java.util.Arrays;

import com.hbm.dim.SkyFrameState;
import com.hbm.dim.state.StarRingsClient;

import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;

/**
 * Tints the sky part of the vanilla lightmap with the system's star light.
 *
 * Vanilla rewrites the lightmap every client tick, so the array is compared with the last one
 * written here to tell fresh vanilla colours from our own tint.
 */
@SideOnly(Side.CLIENT)
public final class StarLightmap {

	private static final float LIGHTMAP_STAR_TINT = 0.5F;

	private static int[] lightmapColors;
	private static DynamicTexture lightmapTexture;
	private static int[] written;

	private StarLightmap() { }

	public static void update(float partialTicks) {
		Minecraft mc = Minecraft.getMinecraft();
		if(lightmapColors == null) {
			lightmapColors = ReflectionHelper.getPrivateValue(EntityRenderer.class, mc.entityRenderer, "lightmapColors", "field_78504_Q");
			lightmapTexture = ReflectionHelper.getPrivateValue(EntityRenderer.class, mc.entityRenderer, "lightmapTexture", "field_78513_d");
		}

		float[] tint = StarRingsClient.getSystemTint(SkyFrameState.get(mc.theWorld, partialTicks).getBody());
		if(tint == null) {
			written = null;
			return;
		}

		if(Arrays.equals(lightmapColors, written)) return;

		float sunBrightness = mc.theWorld.getSunBrightness(1.0F);
		float[] table = mc.theWorld.provider.lightBrightnessTable;

		for(int i = 0; i < 256; i++) {
			float sky = table[i / 16] * sunBrightness;
			float block = table[i % 16];
			float weight = sky + block > 0.0F ? sky / (sky + block) : 0.0F;
			float share = LIGHTMAP_STAR_TINT * weight;

			int color = lightmapColors[i];
			int red = (int) StarRingsClient.mixStarLight((color >> 16) & 0xFF, tint[0], share);
			int green = (int) StarRingsClient.mixStarLight((color >> 8) & 0xFF, tint[1], share);
			int blue = (int) StarRingsClient.mixStarLight(color & 0xFF, tint[2], share);
			lightmapColors[i] = (color & 0xFF000000) | (red << 16) | (green << 8) | blue;
		}

		lightmapTexture.updateDynamicTexture();
		written = lightmapColors.clone();
	}
}
