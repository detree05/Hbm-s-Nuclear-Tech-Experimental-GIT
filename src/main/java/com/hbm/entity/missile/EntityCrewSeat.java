package com.hbm.entity.missile;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.S1BPacketEntityAttach;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

/**
 * An invisible seat that rides on an owner entity (the pad's boarding hatch, the ascending rocket or the
 * flying module) at a fixed offset. Both sides place the seat from the owner every tick, so the owner can
 * move or change without the seat needing position packets. A locked seat takes its rider back when they
 * dismount; an unlocked one dies and puts the rider back where they boarded.
 * <p>
 * Seats are not saved with chunks, but a rider's file can still contain one as its mount. Such a restored
 * seat keeps its lock state and logout exit and moves its rider to safety on its first tick. Teleports
 * out of a seat are guarded: they only happen for a living entity in the seat's world when an exit was set.
 */
public class EntityCrewSeat extends Entity {

	/** An owner that moves its seats around, asked for the offset of a seat slot every tick on both sides instead of using the synced one. */
	public interface SlotOwner {
		double[] getSeatOffset(int slot);
	}

	/** A vehicle that owns a crew as UUIDs, told when a player leaves its flight by dying or changing dimension. */
	public interface CrewVehicle {
		void removeCrewMember(UUID id);
	}

	private static final int OWNER_MISSING_LIMIT = 40;

	private static final int DW_OWNER = 16;
	private static final int DW_OFFSET_X = 17;
	private static final int DW_OFFSET_Y = 18;
	private static final int DW_OFFSET_Z = 19;
	private static final int DW_SLOT = 20;

	/** The attach packet beats the seat's spawn packet on a fresh seat, a client that missed it never learns it rides. */
	private static final int MOUNT_DELAY = 10;
	private static final int UNUSED_LIFETIME = 100;

	private Entity owner;
	private Entity lastRider;
	private boolean locked;
	private double[] exit;
	private double[] logoutExit;
	private boolean restored;
	private int missingOwnerTicks;

	private static long clientTickStamp;
	private long lastTickStamp;

	public EntityCrewSeat(World world) {
		super(world);
		this.setSize(0.5F, 0.1F);
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(DW_OWNER, Integer.valueOf(-1));
		this.dataWatcher.addObject(DW_OFFSET_X, Float.valueOf(0F));
		this.dataWatcher.addObject(DW_OFFSET_Y, Float.valueOf(0F));
		this.dataWatcher.addObject(DW_OFFSET_Z, Float.valueOf(0F));
		this.dataWatcher.addObject(DW_SLOT, Integer.valueOf(-1));
	}

	/** Attaches the seat to a {@link SlotOwner} that places it by its slot, so no offset is needed. */
	public void setOwner(Entity owner) {
		setOwner(owner, 0D, 0D, 0D);
	}

	/** Attaches the seat to an owner at an offset, replacing any earlier owner. */
	public void setOwner(Entity owner, double offsetX, double offsetY, double offsetZ) {
		this.owner = owner;
		this.dataWatcher.updateObject(DW_OWNER, Integer.valueOf(owner.getEntityId()));
		this.dataWatcher.updateObject(DW_OFFSET_X, Float.valueOf((float) offsetX));
		this.dataWatcher.updateObject(DW_OFFSET_Y, Float.valueOf((float) offsetY));
		this.dataWatcher.updateObject(DW_OFFSET_Z, Float.valueOf((float) offsetZ));
		this.setPosition(owner.posX + offsetX, owner.posY + offsetY, owner.posZ + offsetZ);
	}

	public Entity getOwner() {
		int id = this.dataWatcher.getWatchableObjectInt(DW_OWNER);

		// the owner changes when the pad hands the seat to the rocket
		if(this.owner == null || this.owner.isDead || this.owner.getEntityId() != id) {
			this.owner = id < 0 ? null : worldObj.getEntityByID(id);
		}

		return this.owner;
	}

	/** Makes a {@link SlotOwner} owner place the seat by its slot, whatever the synced offset says. */
	public void setSlot(int slot) {
		this.dataWatcher.updateObject(DW_SLOT, Integer.valueOf(slot));
	}

	public int getSlot() {
		return this.dataWatcher.getWatchableObjectInt(DW_SLOT);
	}

	private double[] getOffset(Entity owner) {
		int slot = getSlot();

		if(slot >= 0 && owner instanceof SlotOwner) return ((SlotOwner) owner).getSeatOffset(slot);

		return new double[] { this.dataWatcher.getWatchableObjectFloat(DW_OFFSET_X), this.dataWatcher.getWatchableObjectFloat(DW_OFFSET_Y), this.dataWatcher.getWatchableObjectFloat(DW_OFFSET_Z) };
	}

	/** Places all of an owner's seats around it; works on both sides. */
	@SuppressWarnings("unchecked")
	public static void placeSeatsOf(Entity owner) {
		List<EntityCrewSeat> seats = owner.worldObj.getEntitiesWithinAABB(EntityCrewSeat.class, owner.boundingBox.expand(8D, 8D, 8D));

		for(EntityCrewSeat seat : seats) {
			if(seat.isDead || seat.getOwner() != owner) continue;
			double[] offset = seat.getOffset(owner);
			seat.setPosition(owner.posX + offset[0], owner.posY + offset[1], owner.posZ + offset[2]);

			// only move the rider once its own tick has run this round, otherwise its lastTickPos becomes this tick's pos and the camera stops interpolating
			if(seat.riddenByEntity != null && seat.hasTickedThisTick()) seat.updateRiderPosition();
		}
	}

	public void setLocked(boolean locked) {
		this.locked = locked;
	}

	/** Sets the normal exit used when the seat is released or its rider leaves the flight. */
	public void setExit(double x, double y, double z) {
		this.exit = new double[] { x, y, z };
	}

	/** Sets the optional fallback exit used for logout and crash recovery, for example the ground beside the pad. */
	public void setLogoutExit(double x, double y, double z) {
		this.logoutExit = new double[] { x, y, z };
	}

	/**
	 * The spot a player is placed at when he logs out or a saved seat is restored from his file. A locked seat
	 * keeps its rider with the vehicle and returns null; otherwise the logout exit wins over the normal exit.
	 */
	public double[] getLogoutExit() {
		if(this.locked) return null;
		if(this.logoutExit != null) return this.logoutExit;
		return this.exit;
	}

	/** True once the seat is old enough for a rider to be mounted on it. */
	public boolean isReady() {
		return !this.isDead && this.ticksExisted >= MOUNT_DELAY;
	}

	/** Advances the client-only tick stamp once per client tick, so client ticks can be compared like the server's world time. */
	@SideOnly(Side.CLIENT)
	public static void advanceClientTickStamp() {
		clientTickStamp++;
	}

	/** The stamp of the current tick round, on either side. */
	private static long tickStamp(World world) {
		return world.isRemote ? clientTickStamp : world.getTotalWorldTime();
	}

	/** True when this seat already ticked in the current round, so its rider did too. */
	public boolean hasTickedThisTick() {
		return this.lastTickStamp == tickStamp(this.worldObj);
	}

	/**
	 * Dismounts the rider and removes the seat. A rider still seated is not teleported anywhere, but one who
	 * has already left an unlocked seat this tick is put at the exit first (the owner may be about to turn into blocks).
	 */
	public void release() {
		Entity rider = this.riddenByEntity;
		Entity left = this.lastRider;
		this.lastRider = null;

		if(rider != null) {
			rider.mountEntity(null);
		} else if(!this.locked && left != null && left.isEntityAlive() && left.worldObj == this.worldObj) {
			this.teleportOut(left);
		}

		this.setDead();
	}

	/**
	 * Saves the lock state and, for an unlocked seat, its logout exit. The seat itself is never saved with a
	 * chunk ({@link #writeToNBTOptional} stays false), but a rider's file can still hold it as its mount.
	 */
	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
		nbt.setBoolean("locked", this.locked);
		double[] exit = this.getLogoutExit();

		if(exit != null) {
			nbt.setDouble("exitX", exit[0]);
			nbt.setDouble("exitY", exit[1]);
			nbt.setDouble("exitZ", exit[2]);
		}
	}

	@Override
	public boolean writeToNBTOptional(NBTTagCompound nbt) {
		return false;
	}

	/** Restores the lock state and logout exit of a seat read back from a player's mount and marks it for release. */
	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		this.locked = nbt.getBoolean("locked");

		if(nbt.hasKey("exitX")) {
			this.setLogoutExit(nbt.getDouble("exitX"), nbt.getDouble("exitY"), nbt.getDouble("exitZ"));
		}

		this.restored = true;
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
		if(this.getOwner() != null) return;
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
		this.lastTickStamp = tickStamp(this.worldObj);

		Entity owner = this.getOwner();

		if(owner != null) {
			double[] offset = getOffset(owner);
			this.setPosition(owner.posX + offset[0], owner.posY + offset[1], owner.posZ + offset[2]);
		}

		super.onUpdate();

		if(worldObj.isRemote) return;

		// a crash-restored seat is already mounted on its rider before the first tick, release him here
		if(this.restored) {
			this.restored = false;
			Entity rider = this.riddenByEntity;

			if(rider instanceof EntityPlayerMP) {
				EntityPlayerMP player = (EntityPlayerMP) rider;
				double[] exit = this.getLogoutExit();

				if(exit != null) {
					player.playerNetServerHandler.setPlayerLocation(exit[0], exit[1], exit[2], player.rotationYaw, player.rotationPitch);
					player.fallDistance = 0;
				}
			}

			// vanilla's mountEntity(null) would move the rider to the seat's position, so unlink the pair directly
			if(rider != null) rider.ridingEntity = null;
			this.riddenByEntity = null;
			this.setDead();
			return;
		}

		// the rider's updateRidden runs right after this update and dismounts a sneaking player, so a locked seat clears it first
		if(this.locked && this.riddenByEntity instanceof EntityPlayerMP) ((EntityPlayerMP) this.riddenByEntity).setSneaking(false);

		if(this.riddenByEntity instanceof EntityPlayerMP && this.ticksExisted % 20 == 0) {
			EntityPlayerMP rider = (EntityPlayerMP) this.riddenByEntity;
			rider.playerNetServerHandler.sendPacket(new S1BPacketEntityAttach(0, rider, this));
		}

		// a seat whose vehicle vanished is useless, drop it and let its rider leave through the guarded exit
		if(owner == null) {
			if(++this.missingOwnerTicks > OWNER_MISSING_LIMIT) {
				this.setDead();
				return;
			}
		} else {
			this.missingOwnerTicks = 0;
		}

		if(this.riddenByEntity != null) {
			this.lastRider = this.riddenByEntity;
		} else if(this.lastRider == null) {
			// an unlocked seat nobody ever took (the rider left before it was ready) is not kept
			if(!this.locked && this.ticksExisted > UNUSED_LIFETIME) this.setDead();
		} else {
			if(this.locked && this.lastRider.isEntityAlive() && this.lastRider.worldObj == this.worldObj) {
				this.lastRider.mountEntity(this);
			} else {
				// a player who died or changed dimension has left the flight, do not hold his reservation
				if(this.lastRider instanceof EntityPlayer && (!this.lastRider.isEntityAlive() || this.lastRider.worldObj != this.worldObj)) {
					Entity vehicle = this.getOwner();

					if(vehicle instanceof CrewVehicle) {
						((CrewVehicle) vehicle).removeCrewMember(this.lastRider.getUniqueID());
					}
				}

				this.teleportOut(this.lastRider);
				this.lastRider = null;
				this.setDead();
			}
		}
	}

	/**
	 * Called before the player file is written when the rider logs out. The player is dismounted and, unless a
	 * locked seat keeps him with its vehicle, placed at the logout exit without packets because he is leaving.
	 */
	public void onRiderLogout(EntityPlayerMP player) {
		this.lastRider = null;
		double[] exit = this.getLogoutExit();
		player.mountEntity(null);

		if(exit != null) {
			player.setLocationAndAngles(exit[0], exit[1], exit[2], player.rotationYaw, player.rotationPitch);
			player.fallDistance = 0;
		}

		this.setDead();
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

	/** Moves a living entity in the seat's world to the normal exit, but only when an exit was actually set. */
	private void teleportOut(Entity entity) {
		if(this.exit == null || !entity.isEntityAlive() || entity.worldObj != this.worldObj) return;

		if(entity instanceof EntityPlayerMP) {
			EntityPlayerMP player = (EntityPlayerMP) entity;
			player.playerNetServerHandler.setPlayerLocation(this.exit[0], this.exit[1], this.exit[2], player.rotationYaw, player.rotationPitch);
		} else {
			entity.setPosition(this.exit[0], this.exit[1], this.exit[2]);
		}

		entity.fallDistance = 0;
	}
}
