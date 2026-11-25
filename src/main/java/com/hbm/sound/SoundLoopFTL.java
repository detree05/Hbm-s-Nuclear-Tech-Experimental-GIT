package com.hbm.sound;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.util.ResourceLocation;

/** Non-positional warp loop, so vacuum muffling doesn't eat it. */
@SideOnly(Side.CLIENT)
public class SoundLoopFTL extends PositionedSound implements ITickableSound {

	private boolean donePlaying = false;

	public SoundLoopFTL(ResourceLocation path, float volume) {
		super(path);
		this.repeat = true;
		this.volume = volume;
		this.field_147663_c = 1;
		this.field_147665_h = 0;
		this.field_147666_i = AttenuationType.NONE;
	}

	@Override
	public void update() { }

	@Override
	public boolean isDonePlaying() {
		return this.donePlaying;
	}

	public void stop() {
		this.donePlaying = true;
	}
}
