package com.hbm.render.util;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialState;
import com.hbm.dim.trait.CBT_Terraform;
import com.hbm.lib.RefStrings;
import com.hbm.render.shader.Shader;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

/**
 * Draws the terraformed Mun overlay with the same quad, colour and blend right after the body's
 * base texture. The mask is made by tools/mun_terraform/make_mask.py.
 */
@SideOnly(Side.CLIENT)
public final class MunTerraformOverlay {

	private static final Shader SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/terraform.frag"));
	private static final ResourceLocation MASK = new ResourceLocation(RefStrings.MODID, "textures/misc/space/mun_terraform.png");

	private MunTerraformOverlay() { }

	/** Binds the overlay shader and mask if the body is a terraforming Mun, returning whether to draw it. */
	public static boolean begin(CelestialBody body) {
		if(!SHADER.isLoaded() || !"mun".equals(body.id)) return false;

		Minecraft mc = Minecraft.getMinecraft();
		if(mc.theWorld == null) return false;

		CBT_Terraform trait = CelestialState.getTrait(mc.theWorld, body, CBT_Terraform.class);
		if(trait == null || (trait.progress <= 0.0F && trait.water < 1.0F)) return false;

		mc.getTextureManager().bindTexture(MASK);
		SHADER.use();
		SHADER.setUniform1i("mask", 0);
		SHADER.setUniform1f("progress", trait.progress);
		SHADER.setUniform1f("water", trait.water);
		return true;
	}

	/** Stops the shader and binds the body texture back: later passes read its alpha from unit 0. */
	public static void end(CelestialBody body) {
		SHADER.stop();
		Minecraft.getMinecraft().getTextureManager().bindTexture(body.texture);
	}
}
