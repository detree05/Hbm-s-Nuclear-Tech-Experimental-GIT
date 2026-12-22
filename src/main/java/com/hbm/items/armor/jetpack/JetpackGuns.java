package com.hbm.items.armor.jetpack;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryJetpack;
import com.hbm.items.weapon.sedna.impl.ItemGunStinger;
import com.hbm.main.MainRegistry;
import com.hbm.main.ModEventHandlerClient;
import com.hbm.main.NTMSounds;
import com.hbm.util.BobMathUtil;
import com.hbm.util.HitscanUtil;
import com.hbm.util.Vec3NT;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public class JetpackGuns {
	
	private static final float BOMB_AIR_DRAG = 0.98F; // leaves at the player's speed, then falls behind
	
	public static double getPitch(EntityPlayer player) {
		Vec3NT heading = new Vec3NT(0, 1, 0).rotateAroundZDeg(-player.rotationPitch - 90).rotateAroundYDeg(-player.rotationYaw + 90);
		boolean remote = player.worldObj.isRemote && player != MainRegistry.proxy.me();
		Vec3NT vel = remote
				? new Vec3NT(player.posX - player.prevPosX, player.posY - player.prevPosY, player.posZ - player.prevPosZ)
				: new Vec3NT(player.motionX, player.motionY, player.motionZ);
		double newVel = vel.lengthVector();
		if(newVel < 1e-4) return 90D;
		
		// causes the tilt difference to lessen if the difference between velocity and heading is smaller
		double delta = BobMathUtil.getCrossAngle(heading, vel);
		double vMax = delta / 128D * 3D; // used to be static 1.5
		
		double velocity = newVel;
		if(player.worldObj.isRemote && !remote) {
			double prevVel = HbmPlayerProps.getData(player).prevVelocity;
			velocity = prevVel + (newVel - prevVel) * ModEventHandlerClient.globalInterp;
		}
		double vf = vMax > 0 ? MathHelper.clamp_double(velocity, 0.01, vMax) / vMax : 1D;
		double pitch = (-player.rotationPitch - 90) * vf + 90;
		return pitch;
	}

	public static void fireLMG(EntityPlayer player, ItemStack jetpack) {
		
		BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_LMG.getType(jetpack, player.inventory);
		int amount = XFactoryJetpack.MAG_LMG.getAmount(jetpack, player.inventory);
		
		if(amount <= 0 || cfg == null) return;
		if(amount > 2) amount = 2;
		
		double pitch = getPitch(player);
		double playerYaw = -player.rotationYaw;
		
		Vec3NT vec = new Vec3NT(1.5, 0, 0);
		vec.rotateAroundYDeg(playerYaw);
		
		for(int i = -1; i <= (amount == 2 ? 1 : -1); i += 2) {
			EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.worldObj, cfg, 5, 0.01F, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
			proj.setPositionAndRotation(player.posX + vec.xCoord * i, player.posY + vec.yCoord * i + 0.75, player.posZ + vec.zCoord * i, proj.rotationYaw, proj.rotationPitch);
			player.worldObj.spawnEntityInWorld(proj);
		}
		
		XFactoryJetpack.MAG_LMG.useUpAmmo(jetpack, player.inventory, amount);
		player.worldObj.playSoundEffect(player.posX, player.posY, player.posZ, NTMSounds.JETPACK_GUN_LMG, 5F, 0.9F + player.getRNG().nextFloat() * 0.2F);
		JetpackModular.setCooldown(jetpack, 10);
	}

	public static void fireHMG(EntityPlayer player, ItemStack jetpack) {
		
		BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_HMG.getType(jetpack, player.inventory);
		int amount = XFactoryJetpack.MAG_HMG.getAmount(jetpack, player.inventory);
		
		if(amount <= 0 || cfg == null) return;
		
		double pitch = getPitch(player);
		double playerYaw = -player.rotationYaw;
		
		Vec3NT vec = new Vec3NT(1.5, 0, 0);
		vec.rotateAroundYDeg(playerYaw);
		
		int shotsFired = JetpackModular.getShotsFired(jetpack);
		int i = shotsFired % 2 == 0 ? 1 : -1;
		
		EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.worldObj, cfg, 15, 0.005F, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
		proj.setPositionAndRotation(player.posX + vec.xCoord * i, player.posY + vec.yCoord * i + 0.75, player.posZ + vec.zCoord * i, proj.rotationYaw, proj.rotationPitch);
		player.worldObj.spawnEntityInWorld(proj);
		
		XFactoryJetpack.MAG_HMG.useUpAmmo(jetpack, player.inventory, 1);
		player.worldObj.playSoundEffect(player.posX, player.posY, player.posZ, NTMSounds.JETPACK_GUN_HMG, 5F, 0.9F + player.getRNG().nextFloat() * 0.2F);
		JetpackModular.setCooldown(jetpack, 5);
		JetpackModular.setShotsFired(jetpack, shotsFired + 1);
	}

	public static void fireLaser(EntityPlayer player, ItemStack jetpack) {
		
		BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_LASER.getType(jetpack, player.inventory);
		int amount = XFactoryJetpack.MAG_LASER.getAmount(jetpack, player.inventory);
		
		if(amount <= 0 || cfg == null) return;
		
		double pitch = getPitch(player);
		double playerYaw = -player.rotationYaw;
		
		Vec3NT vec = new Vec3NT(1, 0, 0);
		vec.rotateAroundYDeg(playerYaw);
		double inaccuracy = 1.5D;
		
		for(int i = -1; i <= 1; i += 2) {
			float beamYaw = (float) -(playerYaw + player.getRNG().nextGaussian() * inaccuracy);
			float beamPitch = (float) -(pitch + player.getRNG().nextGaussian() * inaccuracy);
			EntityBulletBeamBase proj = new EntityBulletBeamBase(player, cfg, 25);
			proj.setPositionAndRotation(player.posX + vec.xCoord * i, player.posY + vec.yCoord * i + 0.75, player.posZ + vec.zCoord * i, beamYaw, beamPitch);
			proj.setHeadingFromCurrentRotation();
			proj.performHitscanExternal(250);
			player.worldObj.spawnEntityInWorld(proj);
		}
		
		XFactoryJetpack.MAG_LASER.useUpAmmo(jetpack, player.inventory, 1);
		player.worldObj.playSoundEffect(player.posX, player.posY, player.posZ, NTMSounds.GUN_LASER_PISTOL_FIRE, 5F, 0.9F + player.getRNG().nextFloat() * 0.2F);
		JetpackModular.setCooldown(jetpack, 3);
	}

	public static void fireRocket(EntityPlayer player, ItemStack jetpack) {
		
		BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_ROCKET.getType(jetpack, player.inventory);
		int amount = XFactoryJetpack.MAG_ROCKET.getAmount(jetpack, player.inventory);
		
		if(amount <= 0 || cfg == null) return;
		
		double pitch = getPitch(player);
		double playerYaw = -player.rotationYaw;
		
		Vec3NT vec = new Vec3NT(1.5, 0, 0);
		vec.rotateAroundYDeg(playerYaw);
		
		int i = amount % 2 == 0 ? 1 : -1;

		int target = ItemGunStinger.getLockonTarget(player, 150D, 30D); // lol, lmao
		EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.worldObj, cfg, 30, 0F, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
		proj.setPositionAndRotation(player.posX + vec.xCoord * i, player.posY + vec.yCoord * i + 0.75, player.posZ + vec.zCoord * i, proj.rotationYaw, proj.rotationPitch);
		proj.accel = 4;
		if(target != -1) proj.lockonTarget = player.worldObj.getEntityByID(target);
		player.worldObj.spawnEntityInWorld(proj);
		
		XFactoryJetpack.MAG_ROCKET.useUpAmmo(jetpack, player.inventory, 1);
		player.worldObj.playSoundEffect(player.posX, player.posY, player.posZ, NTMSounds.GUN_ROCKET_FLAME, 5F, 0.9F + player.getRNG().nextFloat() * 0.2F);
		JetpackModular.setCooldown(jetpack, 10);
	}

	private static Vec3NT bombWingOffset(EntityPlayer player, int amount) {
		return new Vec3NT(amount % 2 == 0 ? 1.5 : -1.5, 0, 0).rotateAroundYDeg(-player.rotationYaw);
	}

	public static void fireBomb(EntityPlayer player, ItemStack jetpack) {
		
		BulletConfig cfg = (BulletConfig) XFactoryJetpack.MAG_BOMB.getType(jetpack, player.inventory);
		int amount = XFactoryJetpack.MAG_BOMB.getAmount(jetpack, player.inventory);
		
		if(amount <= 0 || cfg == null) return;
		
		double pitch = getPitch(player);
		double playerYaw = -player.rotationYaw;
		Vec3NT wing = bombWingOffset(player, amount);

		for(int j = 0; j < cfg.projectilesMin; j++) {
			EntityBulletBaseMK4 proj = new EntityBulletBaseMK4(player.worldObj, cfg, 250, 0, (float) -Math.toRadians(playerYaw), (float) Math.toRadians(pitch));
			proj.motionX = player.motionX / cfg.velocity;
			proj.motionY = (player.motionY - j * 0.075) / cfg.velocity; // make hives spread out
			proj.motionZ = player.motionZ / cfg.velocity;
			proj.airDrag = BOMB_AIR_DRAG;
			proj.setPosition(player.posX + wing.xCoord, player.posY + 0.75, player.posZ + wing.zCoord);
			player.worldObj.spawnEntityInWorld(proj);
		}
		
		XFactoryJetpack.MAG_BOMB.useUpAmmo(jetpack, player.inventory, 1);
		player.worldObj.playSoundEffect(player.posX, player.posY, player.posZ, NTMSounds.GUN_BOMB_WHISTLE, 15F, 0.9F + player.getRNG().nextFloat() * 0.2F);
		JetpackModular.setCooldown(jetpack, 20);
	}

	public static Vec3 predictBombImpact(EntityPlayer player, BulletConfig cfg, int amount, double x, double feetY, double z) {
		
		Vec3NT wing = bombWingOffset(player, amount);
		
		double posX = x + wing.xCoord;
		double posY = feetY + 0.75;
		double posZ = z + wing.zCoord;
		double dX = player.motionX;
		double dY = player.motionY;
		double dZ = player.motionZ;
		
		for(int tick = 0; tick < cfg.expires; tick++) {
			MovingObjectPosition mop = HitscanUtil.hitscanBlocks(player.worldObj,
					Vec3.createVectorHelper(posX, posY, posZ),
					Vec3.createVectorHelper(posX + dX, posY + dY, posZ + dZ),
					200, false, true, false, HitscanUtil.BULLET_COLLISION);
			if(mop != null) return mop.hitVec;
			posX += dX;
			posY += dY;
			posZ += dZ;
			dX *= BOMB_AIR_DRAG;
			dY *= BOMB_AIR_DRAG;
			dZ *= BOMB_AIR_DRAG;
			dY -= cfg.gravity * cfg.velocity;
		}
		
		return null;
	}
}
