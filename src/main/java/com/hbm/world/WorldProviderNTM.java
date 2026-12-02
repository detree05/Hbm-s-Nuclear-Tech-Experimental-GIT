package com.hbm.world;

import com.hbm.dim.WorldProviderCelestial;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class WorldProviderNTM extends WorldProviderCelestial {

	@Override
	@SideOnly(Side.CLIENT)
	public float getSunBrightness(float par1) {
		if(isCelestialSky()) {
			return super.getSunBrightness(par1);
		} else {
			// unchanged overworld behaviour: derived from the plain sun brightness factor
			return worldObj.getSunBrightnessFactor(par1) * 0.8F + 0.2F;
		}
	}
}
