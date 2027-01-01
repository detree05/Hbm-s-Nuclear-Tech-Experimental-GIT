package com.hbm.sound;

import java.util.Random;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MusicTicker.MusicType;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/** Background music on the orbit and other planets, with the pauses of the vanilla MusicTicker, which is muted there. */
@SideOnly(Side.CLIENT)
public class SpaceMusicTicker {

	public static final ResourceLocation LOCATION = new ResourceLocation(RefStrings.MODID, "music.game.space");

	private static final Random rand = new Random();
	private static boolean wasActive;
	private static ISound currentMusic;
	private static int timeUntilNextMusic;

	/** Call once per unpaused client tick. */
	public static void update(Minecraft mc, boolean active) {

		if(!active) {
			if(currentMusic != null) mc.getSoundHandler().stopSound(currentMusic);
			currentMusic = null;
			wasActive = false;
			return;
		}

		// survival or creative pauses, same as vanilla
		MusicType type = mc.func_147109_W();

		if(!wasActive) {
			wasActive = true;
			timeUntilNextMusic = MathHelper.getRandomIntegerInRange(rand, 0, type.func_148634_b() / 2);
		}

		if(currentMusic != null) {
			if(mc.getSoundHandler().isSoundPlaying(currentMusic)) return;
			currentMusic = null;
			timeUntilNextMusic = MathHelper.getRandomIntegerInRange(rand, type.func_148634_b(), type.func_148633_c());
		}

		if(timeUntilNextMusic-- <= 0) {
			currentMusic = PositionedSoundRecord.func_147673_a(LOCATION);
			mc.getSoundHandler().playSound(currentMusic);
		}
	}
}
