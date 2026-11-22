package com.hbm.world;

import com.hbm.config.GeneralConfig;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.handler.ImpactWorldHandler;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;

public class WorldProviderNTM extends WorldProviderCelestial {

	public WorldProviderNTM() {
	}

	@Override
	public float calculateCelestialAngle(long worldTime, float partialTicks) {
		return super.calculateCelestialAngle(worldTime, partialTicks);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float[] calcSunriseSunsetColors(float par1, float par2) {
		float[] colors = super.calcSunriseSunsetColors(par1, par2);
		if(!GeneralConfig.enableImpactWorldProvider) return colors;
		float dust = MainRegistry.proxy.getImpactDust(worldObj);

		if(colors != null) {
			float dustFactor = 1 - dust;
			colors[0] *= dustFactor;
			colors[1] *= dustFactor;
			colors[2] *= dustFactor;
			colors[3] *= dustFactor;
		}

		return colors;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getStarBrightness(float par1) {
		float starBr = super.getStarBrightness(par1);
		if(!GeneralConfig.enableImpactWorldProvider) return starBr;
		float dust = MainRegistry.proxy.getImpactDust(worldObj);
		return starBr * (1 - dust);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getSunBrightness(float par1) {
		float sunBr;

		if(isCelestialSky()) {
			sunBr = super.getSunBrightness(par1);
		} else {
			// unchanged overworld behaviour: derived from the plain sun brightness factor
			sunBr = worldObj.getSunBrightnessFactor(par1) * 0.8F + 0.2F;
		}

		if(!GeneralConfig.enableImpactWorldProvider) return sunBr;

		float dust = ImpactWorldHandler.getDustForClient(MainRegistry.proxy.me().worldObj);
		return sunBr * (1 - dust);
	}

	@Override
	public boolean isDaytime() {
		if(!GeneralConfig.enableImpactWorldProvider) return super.isDaytime();

		float dust = MainRegistry.proxy.getImpactDust(worldObj);

		if(dust >= 0.75F) {
			return false;
		}
		return super.isDaytime();
	}

	@Override
	public float getSunBrightnessFactor(float par1) {
		float sunBr = super.getSunBrightnessFactor(par1);
		if(!GeneralConfig.enableImpactWorldProvider) return sunBr;
		float dust = MainRegistry.proxy.getImpactDust(worldObj);
		float dimSun = sunBr * (1 - dust);
		return dimSun;
	}

	/**
	 * Return Vec3D with biome specific fog color
	 */
	@SideOnly(Side.CLIENT)
	@Override
	public Vec3 getFogColor(float p_76562_1_, float p_76562_2_) {
		Vec3 fog = super.getFogColor(p_76562_1_, p_76562_2_);
		if(!GeneralConfig.enableImpactWorldProvider) return fog;
		float dust = MainRegistry.proxy.getImpactDust(worldObj);
		float fire = MainRegistry.proxy.getImpactFire(worldObj);

		float f3 = (float) fog.xCoord;
		float f4 = (float) fog.yCoord * (1 - (dust * 0.5F));
		float f5 = (float) fog.zCoord * (1 - dust);

		if(fire > 0) {
			return Vec3.createVectorHelper((double) f3 * (Math.max((1 - (dust * 2)), 0)), (double) f4 * (Math.max((1 - (dust * 2)), 0)), (double) f5 * (Math.max((1 - (dust * 2)), 0)));
		}
		return Vec3.createVectorHelper((double) f3 * (1 - dust), (double) f4 * (1 - dust), (double) f5 * (1 - dust));
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Vec3 getSkyColor(Entity cameraEntity, float partialTicks) {
		Vec3 sky = super.getSkyColor(cameraEntity, partialTicks);
		if(!GeneralConfig.enableImpactWorldProvider) return sky;
		float dust = MainRegistry.proxy.getImpactDust(worldObj);
		float fire = MainRegistry.proxy.getImpactFire(worldObj);

		float f4;
		float f5;
		float f6;

		if(fire > 0) {
			f4 = (float) (sky.xCoord * 1.3f);
			f5 = (float) sky.yCoord * ((Math.max((1 - (dust * 1.4f)), 0)));
			f6 = (float) sky.zCoord * ((Math.max((1 - (dust * 4)), 0)));
		} else {
			f4 = (float) sky.xCoord;
			f5 = (float) sky.yCoord * (1 - (dust * 0.5F));
			f6 = (float) sky.zCoord * (1 - dust);
		}

		return Vec3.createVectorHelper((double) f4 * (fire + (1 - dust)), (double) f5 * (fire + (1 - dust)), (double) f6 * (fire + (1 - dust)));
	}

	@SideOnly(Side.CLIENT)
	public Vec3 drawClouds(float partialTicks) {
		Vec3 clouds = super.drawClouds(partialTicks);
		if(!GeneralConfig.enableImpactWorldProvider) return clouds;
		float dust = MainRegistry.proxy.getImpactDust(worldObj);;
		float f3 = (float) clouds.xCoord;
		float f4 = (float) clouds.yCoord;
		float f5 = (float) clouds.zCoord;
		return Vec3.createVectorHelper((double) f3 * (1 - dust), (double) f4 * (1 - dust), (double) f5 * (1 - dust));
	}
}