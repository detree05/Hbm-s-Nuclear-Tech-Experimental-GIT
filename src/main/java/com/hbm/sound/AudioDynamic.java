package com.hbm.sound;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class AudioDynamic extends MovingSound {

	public float maxVolume = 1;
	public float range;
	public int keepAlive;
	public int timeSinceKA;
	public boolean shouldExpire = false;
	// shitty addition that should make looped sounds on tools and guns work right
	// position updates happen automatically and if the parent is the client player, volume is always on max
	public Entity parentEntity = null;

	protected AudioDynamic(ResourceLocation loc) {
		super(loc);
		this.repeat = true;
		this.field_147666_i = ISound.AttenuationType.NONE;
		this.range = 10;
	}
	
	public void setPosition(float x, float y, float z) {
		this.xPosF = x;
		this.yPosF = y;
		this.zPosF = z;
	}
	
	public void attachTo(Entity e) {
		this.parentEntity = e;
	}

	@Override
	public void update() {

		EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
		float f = 0;
		
		if(parentEntity != null && player != parentEntity) {
			this.setPosition((float) parentEntity.posX, (float) parentEntity.posY, (float) parentEntity.posZ);
		}
		
		// only adjust volume over distance if the sound isn't attached to this entity
		if(player != null && player != parentEntity) {
			f = (float)Math.sqrt(Math.pow(xPosF - player.posX, 2) + Math.pow(yPosF - player.posY, 2) + Math.pow(zPosF - player.posZ, 2));
			volume = func(f);
		} else {
			// shitty hack that prevents stereo weirdness when using 0 0 0
			if(player == parentEntity) this.setPosition((float) parentEntity.posX, (float) parentEntity.posY + 10, (float) parentEntity.posZ);
			volume = maxVolume;
		}
	}
	
	public void start() {
		this.donePlaying = false;
		LoopedSoundManager.getInstance().register(this);
	}
	
	public void stop() {
		LoopedSoundManager.getInstance().unregister(this);
		
		// closing a GUI resumes sounds still listed as playing, so mark it done to keep it stopped
		this.donePlaying = true;
		Minecraft.getMinecraft().getSoundHandler().stopSound(this);
	}
	
	public boolean isSoundHandlerPlaying() {
		return Minecraft.getMinecraft().getSoundHandler().isSoundPlaying(this);
	}
	
	public ResourceLocation getSoundLocation() {
		return this.field_147664_a;
	}
	
	public float getXPos() {
		return this.xPosF;
	}
	
	public float getYPos() {
		return this.yPosF;
	}
	
	public float getZPos() {
		return this.zPosF;
	}
	
	public void tickKeepAlive() {
		if(this.shouldExpire) {
			
			if(this.timeSinceKA > this.keepAlive) {
				this.stop();
			} else {
				this.timeSinceKA++;
			}
		}
	}
	
	public void setVolume(float volume) {
		this.maxVolume = volume;
	}
	
	public void setRange(float range) {
		this.range = range;
	}
	
	public void setKeepAlive(int keepAlive) {
		this.keepAlive = keepAlive;
		this.shouldExpire = true;
	}
	
	public void keepAlive() {
		this.timeSinceKA = 0;
	}
	
	public void setPitch(float pitch) {
		this.field_147663_c = pitch;
	}
	
	public float func(float dist) {
		return (dist / range) * -maxVolume + maxVolume;
	}

	public boolean isPlaying() {
		return LoopedSoundManager.getInstance().isRegistered(this);
	}
}
