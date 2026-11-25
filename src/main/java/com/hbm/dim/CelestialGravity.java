package com.hbm.dim;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.util.AstronomyUtil;

import net.minecraft.entity.EntityFlying;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Per-body gravity for living entities. Values are in Minecraft units where
 * {@link AstronomyUtil#STANDARD_GRAVITY} (0.08 blocks/tick^2) is vanilla gravity, which Kerbin matches.
 * Applied from {@code LivingUpdateEvent} on both sides, so the client-controlled player moves with it too.
 */
public class CelestialGravity {

	/** Below this, gravity is clamped so entities don't float off the ground between ticks. */
	public static final float MIN_GRAVITY = 0.2F;

	/** Gravity acting on this entity: the orbital station's in orbit, the body's surface gravity elsewhere. */
	public static float getGravity(EntityLivingBase entity) {
		if(entity instanceof EntityWaterMob) return AstronomyUtil.STANDARD_GRAVITY;
		if(SpaceConfig.inOrbit(entity.worldObj)) return OrbitalStation.getGravity(entity);

		// Unknown dimensions and standalone ones (nether, end) keep vanilla gravity
		CelestialBody body = CelestialRegistry.getBody(entity.worldObj);
		if(body == null || body.isStandalone()) return AstronomyUtil.STANDARD_GRAVITY;

		return body.getSurfaceGravity() * AstronomyUtil.PLAYER_GRAVITY_MODIFIER;
	}

	/** Gravity this close to vanilla is left to vanilla physics. */
	private static boolean isStandard(float gravity) {
		return gravity >= 1.5F && gravity <= 1.7F;
	}

	/** Removes vanilla gravity from the last tick's motion and applies the local gravity instead. */
	public static void applyMotion(EntityLivingBase entity) {
		if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isFlying) return;
		if(entity instanceof EntityFlying) return;

		float gravity = getGravity(entity);

		if(gravity == 0) {
			entity.motionY /= 0.98F;
			entity.motionY += (AstronomyUtil.STANDARD_GRAVITY / 20F);

			if(entity instanceof EntityPlayer) {
				EntityPlayer player = (EntityPlayer) entity;
				if(player.isSneaking()) entity.motionY -= 0.01F;
				if(player.isJumping) entity.motionY += 0.01F;
			} else if(entity instanceof EntityChicken) {
				entity.motionY = 0;
			}

			entity.motionY *= 0.91F;
		} else if(!entity.isInWater() && entity.ticksExisted > 20 && !isStandard(gravity)) {
			// Do nothing in water, or if we've been alive less than a second (so we don't glitch into the ground)
			if(gravity < MIN_GRAVITY) gravity = MIN_GRAVITY;

			// Undo falling, and add our intended falling speed
			// With high gravity, only apply falling speed when descending, so we can still jump up single blocks
			if((gravity < 1.5F || entity.motionY < 0) && !(entity instanceof EntityChicken)) {
				entity.motionY /= 0.98F;
				entity.motionY += (AstronomyUtil.STANDARD_GRAVITY / 20F);
				entity.motionY -= (gravity / 20F);
				entity.motionY *= 0.98F;
			}
		}
	}

	/**
	 * Scales a fall so the damage matches the impact speed: fall distance is counted in blocks,
	 * but the energy of a fall from the same height grows linearly with gravity.
	 */
	public static float scaleFallDistance(EntityLivingBase entity, float distance) {
		float gravity = getGravity(entity);
		if(gravity == 0) return 0;
		if(isStandard(gravity)) return distance;
		return distance * Math.max(gravity, MIN_GRAVITY) / AstronomyUtil.STANDARD_GRAVITY;
	}
}
