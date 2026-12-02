package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.explosion.ExplosionLarge;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.main.MainRegistry;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;

public class EntityRocketSoyuz extends EntityRocketBase {
	
	public int mode;
	public int targetX;
	public int targetZ;
	boolean memed = false;

	public EntityRocketSoyuz(World world) {
		super(world, 18);
		this.setSize(5.0F, 50.0F);
	}

	@Override
	protected ItemStack getRocketItem() {
		return new ItemStack(ModItems.missile_soyuz);
	}
	
	@Override
	public void onUpdate() {
		super.onUpdate();
		
		if(!worldObj.isRemote) {
			exhaustDamage(5);
		}
		
		if(worldObj.isRemote) {
			spawnKeroseneExhaust(worldObj, posX, posY, posZ);
			spawnKeroseneExhaust(worldObj, posX + 2.75, posY, posZ);
			spawnKeroseneExhaust(worldObj, posX - 2.75, posY, posZ);
			spawnKeroseneExhaust(worldObj, posX, posY, posZ + 2.75);
			spawnKeroseneExhaust(worldObj, posX, posY, posZ - 2.75);

			updateClientAudio();
		}
	}
	
	@Override
	protected void onExhaustDamage(Entity e) {
		if(e instanceof EntityPlayer) {
			if(!memed) {
				memed = true;
				worldObj.playSoundEffect(posX, posY, posZ, "hbm:alarm.soyuzed", 100, 1.0F);
			}
			
			((EntityPlayer)e).triggerAchievement(MainRegistry.achSoyuz);
		}
	}
	
	@Override
	protected void deployPayload() {

		if(mode == 0 && payload != null) {

			List<ItemStack> satellites = new ArrayList<ItemStack>();

			for(ItemStack load : payload) {
				if(load == null) continue;
				
				if(load.getItem() == ModItems.flame_pony) {
					ExplosionLarge.spawnTracers(worldObj, posX, posY, posZ, 25);
					for(Object p : worldObj.playerEntities)
						((EntityPlayer)p).triggerAchievement(MainRegistry.achSpace);
				}

				if(load.getItem() == ModItems.orbital_station_module) {
					OrbitalStation.create(ItemRoutePlate.getTarget(routePlate), load.hasDisplayName() ? load.getDisplayName() : "", ISatChip.getFreqS(load));
					continue;
				}
				
				if(load.getItem() instanceof ISatChip && CelestialRegistry.canHoldSatellites(worldObj)) {
					satellites.add(load);
				}
			}

			RouteLaunch.deliver(worldObj, satellites, getRocketItem(), routePlate, posX, posY, posZ);
		}
		
		if(mode == 1) {
			
			EntitySoyuzCapsule capsule = new EntitySoyuzCapsule(worldObj);
			capsule.payload = this.payload;
			capsule.soyuz = this.getSkin();
			capsule.setPosition(targetX + 0.5, 600, targetZ + 0.5);
			
			IChunkProvider provider = worldObj.getChunkProvider();
			provider.loadChunk(targetX >> 4, targetZ >> 4);
			
			worldObj.spawnEntityInWorld(capsule);
		}
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(8, 0);
	}
	
	public void setSkin(int i) {
		this.dataWatcher.updateObject(8, i);
	}
	
	public int getSkin() {
		return this.dataWatcher.getWatchableObjectInt(8);
	}
	
	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		super.readEntityFromNBT(nbt);

		this.setSkin(nbt.getInteger("skin"));
		targetX = nbt.getInteger("targetX");
		targetZ = nbt.getInteger("targetZ");
		mode = nbt.getInteger("mode");
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound nbt) {
		super.writeEntityToNBT(nbt);

		nbt.setInteger("skin", this.getSkin());
		nbt.setInteger("targetX", targetX);
		nbt.setInteger("targetZ", targetZ);
		nbt.setInteger("mode", mode);
	}
}
