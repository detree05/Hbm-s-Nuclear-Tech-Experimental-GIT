package com.hbm.sound;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.util.ResourceLocation;

/** Warp loop with attenuation disabled, so vacuum muffling doesn't eat it. */
@SideOnly(Side.CLIENT)
public class SoundLoopFTL extends PositionedSound {

	public SoundLoopFTL(ResourceLocation path) {
		super(path);
		this.repeat = true;
		this.volume = 1.0F;
		this.field_147663_c = 1;
		this.field_147665_h = 0;
		this.field_147666_i = AttenuationType.NONE;
	}
}
