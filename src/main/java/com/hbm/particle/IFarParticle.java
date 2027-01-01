package com.hbm.particle;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.Tessellator;

// COMPAT(DistantHorizons): a particle FarRocketEffects can keep and draw past the vanilla render distance
@SideOnly(Side.CLIENT)
public interface IFarParticle {

	/** Adds the particle, relative to the camera, to an open quad draw with particle_base.png bound; smokeLight is the brightness of white smoke under the current sun. */
	public void renderFar(Tessellator tess, double camX, double camY, double camZ, float interp, float smokeLight);
}
