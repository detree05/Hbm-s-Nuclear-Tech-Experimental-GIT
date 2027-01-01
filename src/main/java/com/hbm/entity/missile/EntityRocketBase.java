package com.hbm.entity.missile;

import java.util.Collections;
import java.util.List;

import com.hbm.dim.route.TransitFlight;
import com.hbm.entity.logic.IChunkLoader;
import com.hbm.lib.ModDamageSource;
import com.hbm.main.MainRegistry;
import com.hbm.particle.FarRocketEffects;
import com.hbm.sound.AudioWrapper;
import com.hbm.util.ChunkShapeHelper;
import com.hbm.util.TrackerUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.ForgeChunkManager.Type;

/**
 * A launcher climbing to orbit: straight up until it clears the tower, then a gravity turn to the east. The server
 * deploys the payload at {@link #DEPLOY_HEIGHT} and drops the entity; clients fly it on and fade it out.
 */
public abstract class EntityRocketBase extends Entity implements IChunkLoader {

	private static final int DEPLOY_HEIGHT = 600;
	/** Client ticks from the deployment until the rocket has faded out. */
	private static final int DEPART_TIME = 400;

	protected ItemStack[] payload;
	protected ItemStack routePlate;
	protected double acceleration = 0.00D;
	private AudioWrapper burnSound;
	private Ticket loaderTicket;
	private ChunkCoordIntPair loadedChunk;
	private int departTicks;

	public EntityRocketBase(World world, int payloadCapacity) {
		super(world);
		this.ignoreFrustumCheck = true;
		this.forceSpawn = true;
		this.payload = new ItemStack[payloadCapacity];
	}

	@Override
	protected void entityInit() { }
	
	@Override
	public void onUpdate() {
		
		if(ticksExisted == 1 && !worldObj.isRemote) {
			TrackerUtil.setTrackingRange(worldObj, this, TrackerUtil.LOD_TRACKING_RANGE);
			// a rocket loaded from disk already has its saved ticket
			if(loaderTicket == null) init(ForgeChunkManager.requestTicket(MainRegistry.instance, worldObj, Type.ENTITY));
		}

		if(departTicks > 0) {
			motionX += 0.015D;
			motionY *= 0.994D;
		} else if(motionY < 2.0D) {
			acceleration += 0.00025D;
			motionY += acceleration;
		} else {
			motionX += Math.min(motionX * 0.05D + 0.0005D, 0.01D);
		}

		this.prevPosX = this.lastTickPosX = this.posX;
		this.prevPosY = this.lastTickPosY = this.posY;
		this.prevPosZ = this.lastTickPosZ = this.posZ;
		
		this.setPosition(posX + this.motionX, posY + this.motionY, posZ + this.motionZ);
		
		this.prevRotationPitch = this.rotationPitch;
		this.rotationPitch = (float) Math.toDegrees(Math.atan2(motionX, motionY));
		
		if(worldObj.isRemote) {
			if(departTicks > 0 || posY > DEPLOY_HEIGHT) departTicks++;

			if(departTicks >= DEPART_TIME) {
				this.setDead();
				return;
			}

			// one puff of exhaust every 2 blocks or so, however fast it flies
			int steps = (int) Math.ceil(Math.sqrt(motionX * motionX + motionY * motionY) / 2.1D);
			for(int i = 0; i < steps; i++) {
				double back = (double) i / steps;
				spawnExhaust(posX - motionX * back, posY - motionY * back, posZ);
			}
			return;
		}

		loadCurrentChunk();

		if(this.posY > DEPLOY_HEIGHT) {
			deployPayload();
			this.setDead();
		}
	}

	/** Direction the rocket points in, leaning from straight up towards +X. */
	public double[] getNose(float partialTicks) {
		double pitch = Math.toRadians(prevRotationPitch + (rotationPitch - prevRotationPitch) * partialTicks);
		return new double[] { Math.sin(pitch), Math.cos(pitch), 0D };
	}

	/** Strength of the flare and the exhaust: 1 in flight, falling to 0 while the rocket leaves for orbit. */
	public float getFade() {
		return 1F - (float) departTicks / (float) DEPART_TIME;
	}

	/** Exhaust of all engines with the base of the rocket at this position, client only. */
	protected abstract void spawnExhaust(double x, double y, double z);

	/** The flight leaves the chunks loaded around the pad, an entity in an unloaded one would freeze. */
	private void loadCurrentChunk() {
		ChunkCoordIntPair chunk = new ChunkCoordIntPair(MathHelper.floor_double(posX) >> 4, MathHelper.floor_double(posZ) >> 4);
		if(loaderTicket == null || chunk.equals(loadedChunk)) return;

		loadedChunk = chunk;
		ChunkShapeHelper.setForcedChunks(loaderTicket, Collections.singleton(chunk));
		worldObj.getChunkFromChunkCoords(chunk.chunkXPos, chunk.chunkZPos);
	}

	@Override
	public void init(Ticket ticket) {
		if(ticket == null || loaderTicket != null) return;

		loaderTicket = ticket;
		loaderTicket.bindEntity(this);
	}

	public void setRoutePlate(ItemStack stack) {
		this.routePlate = stack;
	}
	
	public void setPayload(List<ItemStack> payload) {
		
		for(int i = 0; i < payload.size(); i++) {
			this.payload[i] = payload.get(i);
		}
	}
	
	/** Server side. */
	protected void deployPayload() { }

	/** Kerosene engine plumes of the climbing rocket at the given x/z offsets from its axis. */
	protected void spawnKeroseneExhaust(double x, double y, double z, double[][] engines) {
		double[] nose = getNose(1F);
		double scale = FarRocketEffects.getExhaustScale(x, y, z);

		for(double[] engine : engines) {
			double[] offset = TransitFlight.turnFromUp(new double[] { engine[0] * scale, 0D, engine[1] * scale }, nose);
			spawnKeroseneExhaust(worldObj, x + offset[0], y + offset[1], z + offset[2], -nose[0], -nose[1], -nose[2], getFade());
		}
	}

	/** Kerosene engine plume of the Soyuz and Apollo stacks blowing along the given unit direction, client only. */
	public static void spawnKeroseneExhaust(World world, double x, double y, double z, double dirX, double dirY, double dirZ, float opacity) {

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
		data.setFloat("opacity", opacity);

		MainRegistry.proxy.effectNT(data);
	}

	/** Engine sound loop of the rocket in flight, client only. */
	@SideOnly(Side.CLIENT)
	protected void updateClientAudio() {
		if(isDead) return;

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
		// the server drops the rocket once its payload is deployed, the client may still be a bit below that
		if(worldObj.isRemote && posY > DEPLOY_HEIGHT - 100 && departTicks < DEPART_TIME) {
			if(departTicks == 0) departTicks = 1;
			return;
		}

		if(loaderTicket != null) {
			ForgeChunkManager.releaseTicket(loaderTicket);
			loaderTicket = null;
		}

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

	/**
	 * Vanilla pushes the entity up out of colliding blocks on every position packet, which snaps a tall rocket off the tower.
	 * The rotation follows from the motion, the packet's 1.4 degree steps would shake the stack and its crew.
	 */
	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
		this.setPosition(x, y, z);
	}
}
