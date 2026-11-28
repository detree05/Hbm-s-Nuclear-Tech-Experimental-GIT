package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ILookOverlay;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityLaunchpadSoyuz;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

public class EntitySoyuzCrewCapsule extends Entity implements ILookOverlay {

	private TileEntityLaunchpadSoyuz pad;
	private Seat[] seats = new Seat[3];

	public EntitySoyuzCrewCapsule(World world) {
		this(world, null);
	}

	public EntitySoyuzCrewCapsule(World world, TileEntityLaunchpadSoyuz pad) {
		super(world);
		this.pad = pad;
		this.setSize(3.0F, 2.7F);
	}

	@Override
	protected void entityInit() { }

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) { }

	@Override
	public boolean writeToNBTOptional(NBTTagCompound nbt) {
		return false;
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		this.setDead();
	}

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean canBePushed() {
		return false;
	}

	@Override
	public boolean canBeCollidedWith() {
		return true;
	}

	@Override
	public AxisAlignedBB getBoundingBox() {
		return this.boundingBox;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
		this.setPosition(x, y, z);
		this.setRotation(yaw, pitch);
	}

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(worldObj.isRemote) return;

		if(pad == null || pad.isInvalid()) {
			this.setDead();
		}
	}

	@Override
	public boolean interactFirst(EntityPlayer player) {
		if(worldObj.isRemote) return true;
		if(player.ridingEntity instanceof Seat) return true;
		if(pad == null || pad.isInvalid() || !pad.isDoorOpen()) return true;

		int index = -1;
		for(int i = 0; i < seats.length; i++) {
			if(seats[i] == null || seats[i].isDead) {
				index = i;
				break;
			}
		}

		if(index < 0) return true;

		Vec3 pos = pad.getCrewSeatPos(index);
		Seat seat = new Seat(worldObj, player);
		seat.setLocationAndAngles(pos.xCoord, pos.yCoord, pos.zCoord, pad.getCrewYaw(), 0F);
		seats[index] = seat;
		worldObj.spawnEntityInWorld(seat);
		player.mountEntity(seat);

		return true;
	}

	@Override
	public void setDead() {
		if(!worldObj.isRemote && !this.isDead) {
			for(Seat seat : seats) {
				if(seat != null && !seat.isDead) seat.setDead();
			}
		}

		super.setDead();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(RenderGameOverlayEvent.Pre event, World world, int x, int y, int z) {
		EntityPlayer player = MainRegistry.proxy.me();

		if(player != null && player.ridingEntity instanceof Seat) return;

		List<String> text = new ArrayList<String>();
		text.add(I18nUtil.resolveKey("desc.soyuz.crew.board"));
		ILookOverlay.printGeneric(event, I18nUtil.resolveKey("desc.soyuz.crew.title"), 0xffff00, 0x404000, text);
	}

	public static class Seat extends Entity {

		private double exitX;
		private double exitY;
		private double exitZ;
		private Entity lastRider;

		public Seat(World world) {
			super(world);
			this.setSize(0.5F, 0.1F);
		}

		public Seat(World world, EntityPlayer player) {
			this(world);
			this.exitX = player.posX;
			this.exitY = player.posY;
			this.exitZ = player.posZ;
		}

		@Override
		protected void entityInit() { }

		@Override
		protected void writeEntityToNBT(NBTTagCompound nbt) { }

		@Override
		public boolean writeToNBTOptional(NBTTagCompound nbt) {
			return false;
		}

		@Override
		public void readEntityFromNBT(NBTTagCompound nbt) {
			this.setDead();
		}

		@Override
		public boolean attackEntityFrom(DamageSource source, float amount) {
			return false;
		}

		@Override
		public boolean canBePushed() {
			return false;
		}

		@Override
		public boolean canBeCollidedWith() {
			return false;
		}

		@Override
		public double getMountedYOffset() {
			return 0;
		}

		@Override
		@SideOnly(Side.CLIENT)
		public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
			this.setPosition(x, y, z);
			this.setRotation(yaw, pitch);
		}

		@Override
		public void updateRiderPosition() {
			super.updateRiderPosition();

			if(this.riddenByEntity instanceof EntityLivingBase) {
				EntityLivingBase living = (EntityLivingBase) this.riddenByEntity;
				living.renderYawOffset = this.rotationYaw;
				living.prevRenderYawOffset = this.rotationYaw;
			}
		}

		@Override
		public void onUpdate() {
			super.onUpdate();

			if(worldObj.isRemote) return;

			if(this.riddenByEntity != null) {
				this.lastRider = this.riddenByEntity;
			} else if(this.lastRider != null) {
				this.teleportOut(this.lastRider);
				this.lastRider = null;
				this.setDead();
			}
		}

		@Override
		public void setDead() {
			if(!worldObj.isRemote && !this.isDead && this.riddenByEntity != null) {
				Entity rider = this.riddenByEntity;
				rider.mountEntity(null);
				this.teleportOut(rider);
			}

			super.setDead();
		}

		private void teleportOut(Entity entity) {
			if(entity instanceof EntityPlayerMP) {
				EntityPlayerMP player = (EntityPlayerMP) entity;
				player.playerNetServerHandler.setPlayerLocation(this.exitX, this.exitY, this.exitZ, player.rotationYaw, player.rotationPitch);
			} else {
				entity.setPosition(this.exitX, this.exitY, this.exitZ);
			}

			entity.fallDistance = 0;
		}
	}
}
