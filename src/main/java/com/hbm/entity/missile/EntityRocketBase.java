package com.hbm.entity.missile;

import java.util.Collections;
import java.util.List;

import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.items.ISatChip;
import com.hbm.lib.ModDamageSource;
import com.hbm.main.MainRegistry;
import com.hbm.sound.AudioWrapper;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

public abstract class EntityRocketBase extends Entity {

	protected ItemStack[] payload;
	protected ItemStack routePlate;
	protected double acceleration = 0.00D;
	private AudioWrapper burnSound;

	public EntityRocketBase(World world, int payloadCapacity) {
		super(world);
		this.ignoreFrustumCheck = true;
		this.payload = new ItemStack[payloadCapacity];
	}

	@Override
	protected void entityInit() { }
	
	@Override
	public void onUpdate() {
		
		if(motionY < 2.0D) {
			acceleration += 0.00025D;
			motionY += acceleration;
		}

		this.prevPosX = this.lastTickPosX = this.posX;
		this.prevPosY = this.lastTickPosY = this.posY;
		this.prevPosZ = this.lastTickPosZ = this.posZ;
		
		this.setPosition(posX + this.motionX, posY + this.motionY, posZ + this.motionZ);
		
		if(this.posY > 600) {
			deployPayload();
			this.setDead();
		}
	}

	public void setSat(ItemStack stack) {
		this.payload[0] = stack;
	}
	
	public void setRoutePlate(ItemStack stack) {
		this.routePlate = stack;
	}
	
	public void setPayload(List<ItemStack> payload) {
		
		for(int i = 0; i < payload.size(); i++) {
			this.payload[i] = payload.get(i);
		}
	}
	
	protected void deployPayload() {
		
		if(payload != null && payload[0] != null) {
			
			ItemStack load = payload[0];
			
			if(load.getItem() instanceof ISatChip && CelestialRegistry.canHoldSatellites(worldObj)) {
				RouteLaunch.deliver(worldObj, Collections.singletonList(load), getRocketItem(), routePlate, posX, posY, posZ);
			}
		}
	}

	protected abstract ItemStack getRocketItem();

	/** Kerosene engine plume of the Soyuz and Apollo stacks, client only. */
	public static void spawnKeroseneExhaust(World world, double x, double y, double z) {
		spawnKeroseneExhaust(world, x, y, z, 0D, -1D, 0D);
	}

	/** Kerosene engine plume blowing along the given unit direction (the stack in transit points anywhere), client only. */
	public static void spawnKeroseneExhaust(World world, double x, double y, double z, double dirX, double dirY, double dirZ) {

		NBTTagCompound data = new NBTTagCompound();
		data.setString("type", "exhaust");
		data.setString("mode", "soyuz");
		data.setInteger("count", 1);
		data.setDouble("width", world.rand.nextDouble() * 0.25 - 0.5);
		data.setDouble("posX", x);
		data.setDouble("posY", y);
		data.setDouble("posZ", z);
		data.setDouble("dirX", dirX);
		data.setDouble("dirY", dirY);
		data.setDouble("dirZ", dirZ);

		MainRegistry.proxy.effectNT(data);
	}

	/** Engine sound loop of the rocket in flight, client only. */
	@SideOnly(Side.CLIENT)
	protected void updateClientAudio() {
		if(burnSound == null || !burnSound.isPlaying()) {
			burnSound = MainRegistry.proxy.getLoopedSound("hbm:entity.rocketFlyLight", (float) posX, (float) posY, (float) posZ, 1.0F, 250.0F, 1.0F, 5);
			burnSound.startSound();
		}

		burnSound.keepAlive();
		burnSound.updatePosition((float) posX, (float) posY, (float) posZ);
	}

	/** Burns entities in the exhaust below the rocket on the server. */
	protected void exhaustDamage(double halfSize) {
		List<Entity> list = worldObj.getEntitiesWithinAABBExcludingEntity(this, AxisAlignedBB.getBoundingBox(posX - halfSize, posY - 15, posZ - halfSize, posX + halfSize, posY, posZ + halfSize));

		for(Entity e : list) {
			e.setFire(15);
			e.attackEntityFrom(ModDamageSource.exhaust, 100.0F);
			onExhaustDamage(e);
		}
	}

	/** Reaction of a subclass to an entity caught in its exhaust, server side. */
	protected void onExhaustDamage(Entity entity) { }

	@Override
	public void setDead() {
		if(burnSound != null) {
			burnSound.stopSound();
			burnSound = null;
		}

		super.setDead();
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {

		NBTTagList list = nbt.getTagList("items", 10);

		for (int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound nbt1 = list.getCompoundTagAt(i);
			byte b0 = nbt1.getByte("slot");
			if (b0 >= 0 && b0 < payload.length) {
				payload[b0] = ItemStack.loadItemStackFromNBT(nbt1);
			}
		}

		if(nbt.hasKey("routePlate")) {
			routePlate = ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("routePlate"));
		}
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound nbt) {

		NBTTagList list = new NBTTagList();

		for (int i = 0; i < payload.length; i++) {
			if (payload[i] != null) {
				NBTTagCompound nbt1 = new NBTTagCompound();
				nbt1.setByte("slot", (byte) i);
				payload[i].writeToNBT(nbt1);
				list.appendTag(nbt1);
			}
		}
		nbt.setTag("items", list);

		if(routePlate != null) {
			NBTTagCompound tag = new NBTTagCompound();
			routePlate.writeToNBT(tag);
			nbt.setTag("routePlate", tag);
		}
	}
	
	@Override
	@SideOnly(Side.CLIENT)
	public boolean isInRangeToRenderDist(double distance) {
		return distance < 500000;
	}

	/** Vanilla pushes the entity up out of colliding blocks on every position packet, which snaps a tall rocket off the tower. */
	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
		this.setPosition(x, y, z);
		this.setRotation(yaw, pitch);
	}
}
