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
	/** x and z of the pad, satellites start out above it and not where the rocket deploys them. */
	private double[] launchPos;

	public EntityRocketSoyuz(World world) {
		super(world, 18);
		this.setSize(5.0F, 50.0F);
	}

	protected ItemStack getRocketItem() {
		return new ItemStack(ModItems.missile_soyuz);
	}
	
	@Override
	public void onUpdate() {
		if(launchPos == null) launchPos = new double[] { posX, posZ };

		super.onUpdate();
		
		if(!worldObj.isRemote) {
			exhaustDamage(5);
		}
		
		if(worldObj.isRemote) {
			updateClientAudio();
		}
	}

	@Override
	protected void spawnExhaust(double x, double y, double z) {
		spawnKeroseneExhaust(x, y, z, new double[][] { {0, 0}, {2.75, 0}, {-2.75, 0}, {0, 2.75}, {0, -2.75} });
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

			RouteLaunch.deliver(worldObj, satellites, getRocketItem(), routePlate, launchPos[0], posY, launchPos[1]);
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
		if(nbt.hasKey("launchX")) launchPos = new double[] { nbt.getDouble("launchX"), nbt.getDouble("launchZ") };
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound nbt) {
		super.writeEntityToNBT(nbt);

		nbt.setInteger("skin", this.getSkin());
		nbt.setInteger("targetX", targetX);
		nbt.setInteger("targetZ", targetZ);
		nbt.setInteger("mode", mode);

		if(launchPos != null) {
			nbt.setDouble("launchX", launchPos[0]);
			nbt.setDouble("launchZ", launchPos[1]);
		}
	}
}
