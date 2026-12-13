package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import com.hbm.blocks.ILookOverlay;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitTeleporter;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.explosion.ExplosionLarge;
import com.hbm.handler.threading.ServerTasks;
import com.hbm.items.ModItems;
import com.hbm.main.MainRegistry;
import com.hbm.sound.AudioWrapper;
import com.hbm.util.ParticleUtil;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.DimensionManager;

/**
 * A crew lander that drops from an orbital station's single docking port to the surface of the body the
 * station orbits. A seated crew member presses jump to undock and land; after touchdown the pod rests on
 * its legs and can fly back up to the port of the station it came from while that port is free. The pod
 * moves itself, vanilla never applies gravity or motion to it.
 */
public class EntityDropPod extends Entity implements EntityCrewSeat.SlotOwner, EntityCrewSeat.CrewVehicle, ILookOverlay {

	public enum State {
		DOCKED,
		UNDOCKING,
		LANDING,
		LANDED,
		DOCKING,
		TIPPING,
		LAUNCHING,
		NEEDSFUEL
	}

	/** Mass used for the station port's fuel requirement, as upstream's rp_pod_20. */
	public static final int POD_MASS = 4_000;

	/** Model origin below the dock block, as upstream: 2.5 below the port core (spawnRocket: yCoord + 1.5 - entity height 4). */
	public static final double DOCKED_Y_OFFSET = 1.5D;
	private static final double DOCK_SPAWN_DEPTH = 40D;
	private static final double DOCK_MAX_SPEED = 0.25D;
	private static final double DOCK_MIN_SPEED = 0.02D;
	private static final double DOCK_EASE = 0.08D;
	private static final int DOCK_HOLD = 20;

	private static final int UNDOCK_HOLD = 40;
	private static final double UNDOCK_START_SPEED = 0.05D;
	private static final double UNDOCK_ACCEL = 0.01D;
	private static final double UNDOCK_MAX_SPEED = 1.5D;
	private static final double UNDOCK_DEPTH = 60D;

	private static final double LANDING_DECEL = 0.02D; // block/tick^2, constant deceleration during landing
	private static final double LANDING_TOUCHDOWN_STEP = 0.05D; // block/tick at h = 0, so it lands with a gentle step
	private static final double LANDING_MAX_STEP = 4D; // block/tick cap on the descent step
	private static final double WATER_SINK_STEP = 0.02D; // block/tick sink step while the pod is over water
	private static final double LANDING_MOTION_MULT = 4D;
	private static final double LANDING_START_Y = 800D;
	private static final double BRAKE_THRESHOLD = -0.4D;
	private static final float BRAKE_ANGLE = 65F;
	private static final int BRAKE_RETURN_TICKS = 20;
	private static final double BRAKE_DEPLOY_HEIGHT = 100D;

	private static final double LEGS_DEPLOY_HEIGHT = 40D;
	private static final int LEGS_TICKS = 20;
	public static final float LEGS_DROP = 0.5F;
	public static final float LEGS_LIFT = 0.3125F;

	private static final int LAUNCH_HOLD = 20;
	private static final int LEGS_RETRACT_DELAY = 10;
	private static final double LAUNCH_EXIT_Y = 600D;

	private static final int DW_STATE = 10;
	private static final int DW_DEST_DIM = 11;
	private static final int DW_HAS_HOME = 12;
	private static final int DW_BRAKES = 14;
	private static final int DW_SERVER_Y = 15;
	private static final int DW_LEGS = 16;

	private int stateTimer;
	private ItemStack[] payload = new ItemStack[EntityApolloModule.PAYLOAD_SLOTS];
	private int destX;
	private int destZ;
	private int destDim;
	private final EntityCrewSeat[] seats = new EntityCrewSeat[EntityApolloModule.MAX_CREW];
	private final ApolloCrew crew = new ApolloCrew();
	private final Entity[] seatRiders = new Entity[EntityApolloModule.MAX_CREW];

	private boolean landingAdjusted;
	private double flightDockY = Double.NaN;

	private int homeX;
	private int homeZ;
	private boolean hasHome;
	private boolean handedOver;
	private int launchMsgCooldown;

	@SideOnly(Side.CLIENT)
	private int clientBrakeTimer = -1;
	@SideOnly(Side.CLIENT)
	private int clientLegTimer = -1;
	@SideOnly(Side.CLIENT)
	private int clientTipTimer;
	@SideOnly(Side.CLIENT)
	private int clientLaunchTimer;
	@SideOnly(Side.CLIENT)
	private AudioWrapper burnSound;
	@SideOnly(Side.CLIENT)
	private int turnProgress;
	@SideOnly(Side.CLIENT)
	private double syncPosX;
	@SideOnly(Side.CLIENT)
	private double syncPosY;
	@SideOnly(Side.CLIENT)
	private double syncPosZ;
	@SideOnly(Side.CLIENT)
	private boolean hasSyncPos;

	public EntityDropPod(World world) {
		super(world);
		this.ignoreFrustumCheck = true;
		this.isImmuneToFire = true;
		this.setSize(2.5F, 3.5F);
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(DW_STATE, Integer.valueOf(State.DOCKED.ordinal()));
		this.dataWatcher.addObject(DW_DEST_DIM, Integer.valueOf(0));
		this.dataWatcher.addObject(DW_HAS_HOME, Byte.valueOf((byte) 0));
		this.dataWatcher.addObject(DW_BRAKES, Byte.valueOf((byte) 0));
		this.dataWatcher.addObject(DW_SERVER_Y, Float.valueOf(0F));
		this.dataWatcher.addObject(DW_LEGS, Byte.valueOf((byte) 0));
	}

	/* ------------------------------------------------------------------ */
	/* Synced state                                                        */
	/* ------------------------------------------------------------------ */

	public State getState() {
		int ordinal = this.dataWatcher.getWatchableObjectInt(DW_STATE);
		State[] values = State.values();
		return ordinal < 0 || ordinal >= values.length ? State.DOCKED : values[ordinal];
	}

	public void setState(State state) {
		this.dataWatcher.updateObject(DW_STATE, Integer.valueOf(state.ordinal()));
		this.stateTimer = 0;
	}

	private boolean getBrakes() {
		return this.dataWatcher.getWatchableObjectByte(DW_BRAKES) != 0;
	}

	private void setBrakes(boolean brakes) {
		this.dataWatcher.updateObject(DW_BRAKES, Byte.valueOf((byte) (brakes ? 1 : 0)));
	}

	private boolean getLegs() {
		return this.dataWatcher.getWatchableObjectByte(DW_LEGS) != 0;
	}

	private void setLegs(boolean legs) {
		this.dataWatcher.updateObject(DW_LEGS, Byte.valueOf((byte) (legs ? 1 : 0)));
	}

	@SideOnly(Side.CLIENT)
	public float getBrakeAngle() {
		return BRAKE_ANGLE * MathHelper.clamp_float((float) this.clientBrakeTimer / (float) BRAKE_RETURN_TICKS, 0F, 1F);
	}

	@SideOnly(Side.CLIENT)
	public float getLegExtension() {
		return MathHelper.clamp_float((float) this.clientLegTimer / (float) LEGS_TICKS, 0F, 1F);
	}

	@SideOnly(Side.CLIENT)
	public double getPodLift() {
		return -0.25D + LEGS_LIFT * getLegExtension();
	}

	/* ------------------------------------------------------------------ */
	/* Cargo and station identity                                          */
	/* ------------------------------------------------------------------ */

	public ItemStack[] takePayload() {
		ItemStack[] taken = this.payload;
		this.payload = new ItemStack[EntityApolloModule.PAYLOAD_SLOTS];
		return taken;
	}

	public boolean hasPayload() {
		for(ItemStack stack : this.payload) if(stack != null) return true;
		return false;
	}

	public void setPayload(ItemStack[] cargo) {
		this.payload = new ItemStack[EntityApolloModule.PAYLOAD_SLOTS];
		System.arraycopy(cargo, 0, this.payload, 0, Math.min(cargo.length, this.payload.length));
	}

	/** Remembers the body the station orbits. */
	public void setOrbitedDim(OrbitalStation station) {
		if(station.orbiting != null) this.destDim = station.orbiting.dimensionId;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean isInRangeToRenderDist(double distance) {
		return distance < 500000;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
		this.syncPosX = x;
		this.syncPosY = y;
		this.syncPosZ = z;
		this.hasSyncPos = true;
		this.turnProgress = increments;
	}

	/** All three seats sit on the same point inside the cabin: the riders are never drawn. */
	@Override
	public double[] getSeatOffset(int slot) {
		double radians = Math.toRadians(getTipAngle());
		double sin = Math.sin(radians);
		double cos = Math.cos(radians);
		return new double[] { -1.6D * sin, 1.6D * cos, 0D };
	}

	public float getTipAngle() {
		if(getState() != State.TIPPING) return 0F;

		int timer = worldObj.isRemote ? this.clientTipTimer : this.stateTimer;
		return tipAngle(timer);
	}

	@SideOnly(Side.CLIENT)
	public float getTipAngle(float partialTicks) {
		if(getState() != State.TIPPING) return 0F;

		return tipAngle(this.clientTipTimer + partialTicks);
	}

	private static float tipAngle(float timer) {
		float time = timer * 0.1F;
		return MathHelper.clamp_float(time * time, 0F, 90F);
	}

	@Override
	public boolean canBeCollidedWith() {
		return true;
	}

	@Override
	public boolean interactFirst(EntityPlayer player) {
		return board(player);
	}

	/** Adds the player to the crew and seats him in a free seat while the pod waits at the port, or on the surface when it has a home station. */
	public boolean board(EntityPlayer player) {
		if(worldObj.isRemote || player.ridingEntity != null) return false;

		State state = getState();
		if(state != State.DOCKED && state != State.NEEDSFUEL && !(state == State.LANDED && this.hasHome)) return false;
		if(crew.size() >= EntityApolloModule.MAX_CREW) return false;

		updateSeats();

		for(int i = 0; i < seats.length; i++) {
			EntityCrewSeat seat = seats[i];

			if(seat == null || seat.isDead) {
				seat = new EntityCrewSeat(worldObj);
				seats[i] = seat;
				seat.setOwner(this);
				seat.setSlot(i);
				worldObj.spawnEntityInWorld(seat);
			}

			if(seat.riddenByEntity == null) {
				crew.add(player.getUniqueID());
				player.mountEntity(seat);
				player.fallDistance = 0F;
				return true;
			}
		}

		return false;
	}

	/* ------------------------------------------------------------------ */
	/* Ticking                                                             */
	/* ------------------------------------------------------------------ */

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(worldObj.isRemote) {
			updateClient();
		} else {
			this.stateTimer++;
			if(this.launchMsgCooldown > 0) this.launchMsgCooldown--;

			this.dataWatcher.updateObject(DW_DEST_DIM, Integer.valueOf(this.destDim));
			this.dataWatcher.updateObject(DW_HAS_HOME, Byte.valueOf((byte) (this.hasHome ? 1 : 0)));

			updateCrewMembers();
			updateSeats();
			updateCrewMounting();

			State state = getState();
			if(state == State.DOCKED || state == State.LANDED) {
				for(EntityCrewSeat seat : seats) {
					if(seat != null && !seat.isDead && seat.riddenByEntity instanceof EntityPlayer && ((EntityPlayer) seat.riddenByEntity).isJumping) {
						if(state == State.DOCKED) {
							startDescent();
						} else {
							tryLaunch((EntityPlayer) seat.riddenByEntity);
						}
						break;
					}
				}
			}

			updateFlight();
		}

		EntityCrewSeat.placeSeatsOf(this);

		if(!worldObj.isRemote) {
			this.dataWatcher.updateObject(DW_SERVER_Y, Float.valueOf((float) this.posY));
		}
	}

	private static boolean isLocked(State state) {
		return state == State.UNDOCKING || state == State.LANDING || state == State.DOCKING || state == State.LAUNCHING;
	}

	/** Recreates any missing seat and locks the crew in during flight; on the ground the seats let their rider leave. */
	private void updateSeats() {
		State state = getState();
		boolean locked = isLocked(state);
		double[] exit = locked ? null : getSeatExit();

		for(int i = 0; i < seats.length; i++) {
			EntityCrewSeat seat = seats[i];

			if(seat == null || seat.isDead) {
				// a parked pod does not bring back a seat the crew left
				if(seat != null && !locked) continue;

				seat = new EntityCrewSeat(worldObj);
				seats[i] = seat;
				seat.setOwner(this);
				seat.setSlot(i);
				worldObj.spawnEntityInWorld(seat);
			}

			seat.setLocked(locked);
			if(exit != null) seat.setExit(exit[0], exit[1], exit[2]);
		}
	}

	private void updateCrewMounting() {
		if(!isLocked(getState())) return;
		crew.mount(worldObj, seats, posX, posY, posZ);
	}

	/** A crew member who steps out of an unlocked seat is no longer part of the crew. */
	private void updateCrewMembers() {
		boolean locked = isLocked(getState());

		for(int i = 0; i < seats.length; i++) {
			EntityCrewSeat seat = seats[i];
			Entity rider = seat != null && !seat.isDead ? seat.riddenByEntity : null;
			Entity previous = this.seatRiders[i];

			if(!locked && previous != null && rider == null && previous instanceof EntityPlayer) {
				crew.remove(previous.getUniqueID());
			}

			this.seatRiders[i] = rider;
		}
	}

	private double[] getSeatExit() {
		if(SpaceConfig.inOrbit(worldObj)) {
			OrbitalStation station = findStationAtPosition();

			if(station != null) {
				int[] dock = OrbitalStation.getDockPos(station);
				return new double[] { dock[0] + 0.5D, dock[1] + 3D, dock[2] + 0.5D };
			}
		}

		return new double[] { posX + 2.0D, posY, posZ };
	}

	private void updateFlight() {
		switch(getState()) {
		case UNDOCKING: updateUndocking(); break;
		case LANDING: updateLanding(); break;
		case DOCKING: updateDocking(); break;
		case LAUNCHING: updateLaunching(); break;
		default: break;
		}
	}

	/* ------------------------------------------------------------------ */
	/* Descent and undocking                                               */
	/* ------------------------------------------------------------------ */

	private void startDescent() {
		CelestialBody orbited = getOrbitedBody();
		if(orbited != null) this.destDim = orbited.dimensionId;

		OrbitalStation home = findStationAtPosition();
		this.hasHome = home != null;
		if(home != null) {
			this.homeX = home.dX;
			this.homeZ = home.dZ;
		}

		int[] point = randomLandingPoint(this.rand);
		this.destX = point[0];
		this.destZ = point[1];

		clearReservation(home);
		this.flightDockY = posY + DOCKED_Y_OFFSET;
		setState(State.UNDOCKING);
	}

	private void updateUndocking() {
		if(this.stateTimer <= UNDOCK_HOLD) return;

		double speed = Math.min(UNDOCK_START_SPEED + UNDOCK_ACCEL * (this.stateTimer - UNDOCK_HOLD), UNDOCK_MAX_SPEED);
		this.motionY = -speed;
		setPosition(posX, posY - speed, posZ);

		if(posY <= this.flightDockY - UNDOCK_DEPTH) {
			beginSurfaceDescent(this.destX, this.destZ, this.destDim, this.hasHome ? new int[] { this.homeX, this.homeZ } : null);
			setDead();
		}
	}

	/* ------------------------------------------------------------------ */
	/* Descent to the surface                                              */
	/* ------------------------------------------------------------------ */

	private void updateLanding() {
		if(!this.landingAdjusted) adjustLandingSpot();

		int x = MathHelper.floor_double(posX);
		int z = MathHelper.floor_double(posZ);
		double groundY = worldObj.getHeightValue(x, z);

		setLegs(posY - groundY <= LEGS_DEPLOY_HEIGHT && !isWaterSurface(x, z, groundY));

		Material material = worldObj.getBlock(x, MathHelper.floor_double(posY), z).getMaterial();

		if(material.isLiquid() && material != Material.lava) {
			splashDown();
			return;
		}

		setBrakes(posY - groundY <= BRAKE_DEPLOY_HEIGHT);

		double nextY = landingStepY();

		if(nextY <= groundY) {
			// liquids are ignored by the landing collision, so keep sinking until the pod itself is in the water
			if(isWaterSurface(x, z, groundY)) {
				setPosition(posX, nextY, posZ);
				return;
			}

			setPosition(posX, groundY, posZ);
			this.motionY = 0D;

			int by = MathHelper.floor_double(posY);

			// lava does not count for the height map, so the pod comes to rest inside it
			if(worldObj.getBlock(x, by, z).getMaterial() == Material.lava || worldObj.getBlock(x, by - 1, z).getMaterial() == Material.lava) {
				worldObj.newExplosion(this, posX, posY, posZ, 4F, true, true);
				setDead();
				return;
			}

			setState(State.LANDED);
			syncTeleport();
			return;
		}

		setPosition(posX, nextY, posZ);
	}

	/**
	 * The next Y of a LANDING descent, shared by both sides so the client can predict the descent from its own
	 * world. The descent follows a constant-deceleration profile: speed falls linearly with time (step grows
	 * with the square root of the remaining height) and touches down at LANDING_TOUCHDOWN_STEP instead of
	 * crawling. This includes the over-water sinking and the clamp to the ground; all state changes stay
	 * server-only.
	 */
	private double landingStepY() {
		int x = MathHelper.floor_double(posX);
		int z = MathHelper.floor_double(posZ);
		double groundY = worldObj.getHeightValue(x, z);
		double h = Math.max(posY - groundY, 0D);
		double step = Math.min(Math.sqrt(LANDING_TOUCHDOWN_STEP * LANDING_TOUCHDOWN_STEP + 2D * LANDING_DECEL * h), LANDING_MAX_STEP);
		this.motionY = -step / LANDING_MOTION_MULT;

		double nextY = posY - step;

		if(nextY <= groundY) {
			// liquids are ignored by the landing collision, so keep sinking until the pod itself is in the water
			if(isWaterSurface(x, z, groundY)) return posY - WATER_SINK_STEP;
			return groundY;
		}

		return nextY;
	}

	private boolean isWaterSurface(int x, int z, double groundY) {
		Material top = worldObj.getBlock(x, MathHelper.floor_double(groundY) - 1, z).getMaterial();
		return top.isLiquid() && top != Material.lava;
	}

	private void splashDown() {
		this.motionY = 0D;
		setBrakes(true);
		setLegs(false);
		setState(State.TIPPING);
		syncTeleport();
	}

	private void syncTeleport() {
		if(worldObj instanceof WorldServer) {
			((WorldServer) worldObj).getEntityTracker().func_151247_a(this, new S18PacketEntityTeleport(this));
		}
	}

	private void adjustLandingSpot() {
		this.landingAdjusted = true;

		int x = MathHelper.floor_double(posX);
		int z = MathHelper.floor_double(posZ);
		double groundY = worldObj.getHeightValue(x, z);
		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x - 3D, groundY - 3D, z - 3D, x + 4D, groundY + 4D, z + 4D);

		@SuppressWarnings("unchecked")
		List<EntityDropPod> pods = worldObj.getEntitiesWithinAABB(EntityDropPod.class, box);
		for(EntityDropPod pod : pods) {
			if(pod == this) continue;

			this.destX += 5;
			setPosition(this.destX + 0.5D, posY, this.destZ + 0.5D);
			worldObj.getChunkProvider().loadChunk(this.destX >> 4, this.destZ >> 4);
			return;
		}
	}

	private void beginSurfaceDescent(int x, int z, int dim, int[] home) {
		CelestialBody body = CelestialRegistry.getBody(dim);
		if(body == null) body = CelestialRegistry.kerbin();

		releaseSeats();

		ApolloCrew crew = new ApolloCrew();
		crew.addAll(this.crew);
		ItemStack[] payload = this.payload;
		boolean brakes = getBrakes();
		CelestialBody target = body;

		ServerTasks.add(() -> {
			WorldServer targetWorld = getWorld(target.dimensionId);
			if(targetWorld != null) spawnLanding(targetWorld, target, x, z, payload, crew, brakes, home);
		});
	}

	/** Sends a transit crew down to a random point on the target body, or on Kerbin when the body has no world. */
	public static void landFromTransit(CelestialBody target, ItemStack[] payload, ApolloCrew crew) {
		ApolloCrew snapshot = new ApolloCrew();
		snapshot.addAll(crew);

		ServerTasks.add(() -> {
			CelestialBody body = target;
			if(body == null || body.dimensionId == CelestialBody.NO_DIMENSION) body = CelestialRegistry.kerbin();

			WorldServer targetWorld = getWorld(body.dimensionId);

			if(targetWorld == null) {
				body = CelestialRegistry.kerbin();
				targetWorld = getWorld(body.dimensionId);
			}

			if(targetWorld == null) return;

			int[] point = randomLandingPoint(targetWorld.rand);
			spawnLanding(targetWorld, body, point[0], point[1], payload, snapshot, false, null);
		});
	}

	/** Spawns the pod that carries the payload and crew down to the given landing point. */
	private static void spawnLanding(WorldServer targetWorld, CelestialBody body, int x, int z, ItemStack[] payload, ApolloCrew crew, boolean brakes, int[] home) {
		double spawnX = x + 0.5D;
		double spawnZ = z + 0.5D;

		EntityDropPod next = new EntityDropPod(targetWorld);
		next.setPayload(payload);
		next.crew.addAll(crew);
		next.setPosition(spawnX, LANDING_START_Y, spawnZ);
		next.destX = x;
		next.destZ = z;
		next.destDim = body.dimensionId;
		next.setBrakes(brakes);
		next.hasHome = home != null;
		if(home != null) {
			next.homeX = home[0];
			next.homeZ = home[1];
		}
		next.setState(State.LANDING);

		targetWorld.getChunkProvider().loadChunk(MathHelper.floor_double(spawnX) >> 4, MathHelper.floor_double(spawnZ) >> 4);
		targetWorld.spawnEntityInWorld(next);

		moveCrew(crew, body.dimensionId, spawnX, LANDING_START_Y, spawnZ);
	}

	/* ------------------------------------------------------------------ */
	/* Launch to the home station                                          */
	/* ------------------------------------------------------------------ */

	private void tryLaunch(EntityPlayer player) {
		OrbitalStation station = getHomeStation();

		String key = null;
		if(station == null || !station.orbits(CelestialRegistry.getBody(worldObj))) {
			key = "drop_pod.msg.no_home";
		} else if(station.dockOccupied) {
			key = "drop_pod.msg.port_occupied";
		}

		if(key != null) {
			if(this.launchMsgCooldown <= 0) {
				player.addChatComponentMessage(new ChatComponentTranslation(key).setChatStyle(new ChatStyle().setColor(EnumChatFormatting.RED)));
				this.launchMsgCooldown = 40;
			}
			return;
		}

		station.dockOccupied = true;
		markStationsDirty();
		setBrakes(false);
		setState(State.LAUNCHING);
	}

	private void updateLaunching() {
		double step = launchStep(this.stateTimer);

		this.motionY = step;
		setPosition(posX, posY + step, posZ);

		if(this.stateTimer > LAUNCH_HOLD + LEGS_RETRACT_DELAY) setLegs(false);

		if(posY < LAUNCH_EXIT_Y) return;

		OrbitalStation station = getHomeStation();

		if(station == null || !station.orbits(CelestialRegistry.getBody(worldObj))) {
			clearReservation(station);
			beginSurfaceDescent(MathHelper.floor_double(posX), MathHelper.floor_double(posZ), worldObj.provider.dimensionId, null);
			setDead();
			return;
		}

		releaseSeats();
		dockFromTransit(station, this.payload, this.crew);

		this.handedOver = true;
		setDead();
	}

	private static double launchStep(int timer) {
		return timer <= LAUNCH_HOLD ? 0D : Math.min(0.02D * (timer - LAUNCH_HOLD), 2.5D);
	}

	/* ------------------------------------------------------------------ */
	/* Docking                                                             */
	/* ------------------------------------------------------------------ */

	/** Places the given pod below the target's port and spawns it. */
	private static void spawnDocking(EntityDropPod pod, OrbitalStation target, WorldServer orbitWorld) {
		int[] dock = OrbitalStation.getDockPos(target);
		OrbitalStation.spawn(orbitWorld, dock[0], dock[2]);

		double x = dock[0] + 0.5D;
		double y = dock[1] - DOCKED_Y_OFFSET - DOCK_SPAWN_DEPTH;
		double z = dock[2] + 0.5D;

		pod.setPosition(x, y, z);
		pod.setOrbitedDim(target);
		pod.setState(State.DOCKING);

		orbitWorld.getChunkProvider().loadChunk(MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4);
		orbitWorld.spawnEntityInWorld(pod);
	}

	/** Arrives from transit as the docking pod itself, with the payload, and moves the crew over once. */
	public static void dockFromTransit(OrbitalStation target, ItemStack[] payload, ApolloCrew crew) {
		ApolloCrew snapshot = new ApolloCrew();
		snapshot.addAll(crew);

		ServerTasks.add(() -> {
			WorldServer orbitWorld = getWorld(SpaceConfig.orbitDimension);

			EntityDropPod pod = new EntityDropPod(orbitWorld);
			pod.setPayload(payload);
			pod.crew.addAll(snapshot);

			spawnDocking(pod, target, orbitWorld);
			moveCrew(snapshot, orbitWorld.provider.dimensionId, pod.posX, pod.posY, pod.posZ);
		});
	}

	private void updateDocking() {
		OrbitalStation target = findStationAtPosition();

		if(target == null) {
			// the port is gone: drop the pod at a random landing point around the orbited body
			CelestialBody body = getOrbitedBody();
			int[] point = randomLandingPoint(this.rand);
			beginSurfaceDescent(point[0], point[1], body != null ? body.dimensionId : 0, null);
			setDead();
			return;
		}

		int[] dock = OrbitalStation.getDockPos(target);
		double targetX = dock[0] + 0.5D;
		double targetY = dock[1] - DOCKED_Y_OFFSET;
		double targetZ = dock[2] + 0.5D;

		if(this.stateTimer <= DOCK_HOLD) return;

		double remaining = targetY - posY;
		double step = MathHelper.clamp_double(remaining * DOCK_EASE, DOCK_MIN_SPEED, DOCK_MAX_SPEED);

		if(step >= remaining) {
			finishDocking(target, targetX, targetY, targetZ);
			return;
		}

		this.motionY = step;
		setPosition(targetX, posY + step, targetZ);
	}

	private void finishDocking(OrbitalStation station, double x, double y, double z) {
		int[] dock = OrbitalStation.getDockPos(station);

		setPosition(x, y, z);
		this.motionY = 0D;
		station.moduleDocked = true;
		station.dockOccupied = true;
		markStationsDirty();

		double standX = dock[0] + 0.5D;
		double standY = dock[1] + 3D;
		double standZ = dock[2] + 0.5D;

		releaseSeats();
		moveCrew(this.crew, worldObj.provider.dimensionId, standX, standY, standZ);
		setState(State.DOCKED);
	}

	private void clearReservation(OrbitalStation station) {
		if(station == null) return;
		station.dockOccupied = false;
		station.moduleDocked = false;
		markStationsDirty();
	}

	public static int[] randomLandingPoint(Random rand) {
		double r = SpaceConfig.crewLandingRadius * Math.sqrt(rand.nextDouble());
		double angle = rand.nextDouble() * Math.PI * 2D;
		return new int[] { (int) (Math.cos(angle) * r), (int) (Math.sin(angle) * r) };
	}

	public static void giveItem(EntityPlayer player, ItemStack stack) {
		if(!player.inventory.addItemStackToInventory(stack) || stack.stackSize > 0) {
			player.dropPlayerItemWithRandomChoice(stack, false);
		}
	}

	/* ------------------------------------------------------------------ */
	/* Breaking                                                            */
	/* ------------------------------------------------------------------ */

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		if(worldObj.isRemote) return false;

		State state = getState();
		if(state != State.LANDED && state != State.TIPPING) return false;
		if(!(source.getEntity() instanceof EntityPlayer)) return false;
		if(hasCrew()) return false;

		entityDropItem(new ItemStack(ModItems.drop_pod), 0.5F);

		for(ItemStack stack : this.payload) {
			if(stack != null) entityDropItem(stack, 0.5F);
		}

		this.payload = new ItemStack[EntityApolloModule.PAYLOAD_SLOTS];
		setDead();
		return true;
	}

	/* ------------------------------------------------------------------ */
	/* Client                                                              */
	/* ------------------------------------------------------------------ */

	@SideOnly(Side.CLIENT)
	private void updateClient() {
		State state = getState();

		this.clientLaunchTimer = state == State.LAUNCHING ? this.clientLaunchTimer + 1 : 0;

		if(state == State.LANDING) {
			updateClientLanding();
		} else if(state == State.LAUNCHING) {
			updateClientLaunching();
		} else if(this.turnProgress > 0) {
			double targetY = (state == State.LANDED || state == State.TIPPING) ? this.dataWatcher.getWatchableObjectFloat(DW_SERVER_Y) : this.syncPosY;
			double interpX = this.posX + (this.syncPosX - this.posX) / (double) this.turnProgress;
			double interpY = this.posY + (targetY - this.posY) / (double) this.turnProgress;
			double interpZ = this.posZ + (this.syncPosZ - this.posZ) / (double) this.turnProgress;
			--this.turnProgress;
			this.setPosition(interpX, interpY, interpZ);
		}

		updateClientTip(state);

		if(this.clientBrakeTimer < 0) {
			this.clientBrakeTimer = getBrakes() ? BRAKE_RETURN_TICKS : 0;
		} else if(getBrakes()) {
			if(this.clientBrakeTimer < BRAKE_RETURN_TICKS) this.clientBrakeTimer++;
		} else if(this.clientBrakeTimer > 0) {
			this.clientBrakeTimer--;
		}

		if(this.clientLegTimer < 0) {
			this.clientLegTimer = getLegs() ? LEGS_TICKS : 0;
		} else if(getLegs()) {
			if(this.clientLegTimer < LEGS_TICKS) this.clientLegTimer++;
		} else if(this.clientLegTimer > 0) {
			this.clientLegTimer--;
		}

		spawnEffects(state);
	}

	/**
	 * Predicts the descent locally every tick, the same way the server does, so the pod reaches the ground
	 * on its own. A received server position continuously pulls the prediction towards the server estimate.
	 */
	@SideOnly(Side.CLIENT)
	private void updateClientLanding() {
		double nextY = landingStepY();

		if(this.hasSyncPos) {
			double serverY = this.dataWatcher.getWatchableObjectFloat(DW_SERVER_Y);
			int x = MathHelper.floor_double(posX);
			int z = MathHelper.floor_double(posZ);
			double groundY = worldObj.getHeightValue(x, z);
			double limitY = groundY;
			if(isWaterSurface(x, z, groundY)) limitY = serverY - WATER_SINK_STEP;

			double target = Math.max(serverY + this.motionY * LANDING_MOTION_MULT, limitY);
			nextY += (target - nextY) * 0.2D;
		}

		if(this.turnProgress > 0) {
			double interpX = this.posX + (this.syncPosX - this.posX) / (double) this.turnProgress;
			double interpZ = this.posZ + (this.syncPosZ - this.posZ) / (double) this.turnProgress;

			--this.turnProgress;
			this.setPosition(interpX, nextY, interpZ);
		} else {
			this.setPosition(this.posX, nextY, this.posZ);
		}
	}

	/**
	 * Predicts the launch locally every tick with the same step profile as the server. A received server
	 * position continuously pulls the prediction towards the server estimate.
	 */
	@SideOnly(Side.CLIENT)
	private void updateClientLaunching() {
		double step = launchStep(this.clientLaunchTimer);
		double nextY = this.posY + step;

		if(this.hasSyncPos) {
			double serverY = this.dataWatcher.getWatchableObjectFloat(DW_SERVER_Y);
			nextY += (serverY + step - nextY) * 0.2D;
		}

		if(this.turnProgress > 0) {
			double interpX = this.posX + (this.syncPosX - this.posX) / (double) this.turnProgress;
			double interpZ = this.posZ + (this.syncPosZ - this.posZ) / (double) this.turnProgress;

			--this.turnProgress;
			this.setPosition(interpX, nextY, interpZ);
		} else {
			this.setPosition(this.posX, nextY, this.posZ);
		}
	}

	@SideOnly(Side.CLIENT)
	private void updateClientTip(State state) {
		if(state == State.TIPPING) {
			this.clientTipTimer++;
		} else {
			this.clientTipTimer = 0;
		}
	}

	@SideOnly(Side.CLIENT)
	private void spawnEffects(State state) {
		boolean flames = (state == State.LANDING && this.motionY > BRAKE_THRESHOLD) || state == State.LAUNCHING;

		if(flames) {
			int x = MathHelper.floor_double(posX);
			int z = MathHelper.floor_double(posZ);
			double groundY = worldObj.getHeightValue(x, z);

			double exitY = posY + getPodLift();

			ParticleUtil.spawnGasFlame(worldObj, posX + 0.5D, exitY, posZ, 0D, -1D, 0D);
			ParticleUtil.spawnGasFlame(worldObj, posX - 0.5D, exitY, posZ, 0D, -1D, 0D);
			ParticleUtil.spawnGasFlame(worldObj, posX, exitY, posZ + 0.5D, 0D, -1D, 0D);
			ParticleUtil.spawnGasFlame(worldObj, posX, exitY, posZ - 0.5D, 0D, -1D, 0D);

			if(posY - groundY < 10D) {
				ExplosionLarge.spawnShock(worldObj, posX, groundY + 0.5D, posZ, 1 + this.rand.nextInt(3), 1 + this.rand.nextGaussian());
			}

			if(this.burnSound == null || !this.burnSound.isPlaying()) {
				this.burnSound = MainRegistry.proxy.getLoopedSound("hbm:entity.rocketFlyLight", (float) posX, (float) posY, (float) posZ, 1.0F, 250.0F, 1.0F, 5);
				this.burnSound.startSound();
			}

			this.burnSound.updatePosition((float) posX, (float) posY, (float) posZ);
			this.burnSound.keepAlive();
		} else {
			stopClientAudio();
		}
	}

	@SideOnly(Side.CLIENT)
	private void stopClientAudio() {
		if(this.burnSound != null) {
			this.burnSound.stopSound();
			this.burnSound = null;
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(RenderGameOverlayEvent.Pre event, World world, int x, int y, int z) {
		State state = getState();
		boolean home = this.dataWatcher.getWatchableObjectByte(DW_HAS_HOME) != 0;

		if(state != State.DOCKED && state != State.NEEDSFUEL && !(state == State.LANDED && home)) return;

		List<String> text = new ArrayList<String>();
		EntityPlayer player = Minecraft.getMinecraft().thePlayer;

		if(state == State.NEEDSFUEL) {
			text.add(EnumChatFormatting.RED + "Rocket has no fuel!");
		}

		if(!isSeated(player)) {
			text.add(hasFreeSeat() ? "Interact to enter" : "OCCUPIED");
		} else if(state == State.DOCKED || state == State.NEEDSFUEL) {
			CelestialBody body = getOrbitedBody();
			text.add("Destination: " + I18nUtil.resolveKey("body." + body.id));
		} else if(state == State.LANDED) {
			text.add("Destination: ORBITAL STATION");
		}

		if(state == State.DOCKED || (state == State.LANDED && home)) {
			text.add("JUMP TO LAUNCH");
		}

		ILookOverlay.printGeneric(event, "Rocket", 0xffff00, 0x404000, text);
	}

	@SideOnly(Side.CLIENT)
	private boolean isSeated(EntityPlayer player) {
		return player.ridingEntity instanceof EntityCrewSeat && ((EntityCrewSeat) player.ridingEntity).getOwner() == this;
	}

	@SideOnly(Side.CLIENT)
	@SuppressWarnings("unchecked")
	private boolean hasFreeSeat() {
		List<EntityCrewSeat> seats = worldObj.getEntitiesWithinAABB(EntityCrewSeat.class, boundingBox.expand(8D, 8D, 8D));
		boolean found = false;

		for(EntityCrewSeat seat : seats) {
			if(seat.isDead || seat.getOwner() != this) continue;
			found = true;
			if(seat.riddenByEntity == null) return true;
		}

		return !found;
	}

	/* ------------------------------------------------------------------ */
	/* Helpers                                                             */
	/* ------------------------------------------------------------------ */

	public boolean hasCrew() {
		if(!this.crew.isEmpty()) return true;

		for(EntityCrewSeat seat : seats) {
			if(seat != null && seat.riddenByEntity != null) return true;
		}

		return false;
	}

	@Override
	public void removeCrewMember(UUID id) {
		this.crew.remove(id);
	}

	private void releaseSeats() {
		for(EntityCrewSeat seat : seats) {
			if(seat != null && !seat.isDead) seat.release();
		}
	}

	private static void moveCrew(ApolloCrew crew, int dim, double x, double y, double z) {
		crew.rememberOffline(dim, x, y, z);

		for(int i = 0; i < crew.size(); i++) {
			EntityPlayerMP player = ApolloCrew.findOnline(crew.get(i));
			if(player != null) movePlayer(player, dim, x, y, z);
		}

		crew.clear();
	}

	private static void movePlayer(EntityPlayerMP player, int dim, double x, double y, double z) {
		if(player.dimension == dim) {
			player.playerNetServerHandler.setPlayerLocation(x, y, z, player.rotationYaw, player.rotationPitch);
			player.fallDistance = 0F;
		} else {
			OrbitTeleporter.teleport(player, dim, x, y, z, false);
		}
	}

	private OrbitalStation findStationAtPosition() {
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return null;
		return data.getStationFromPosition(MathHelper.floor_double(posX), MathHelper.floor_double(posZ));
	}

	private OrbitalStation getHomeStation() {
		if(!this.hasHome) return null;
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return null;
		return data.getStationAt(this.homeX, this.homeZ);
	}

	private CelestialBody getOrbitedBody() {
		OrbitalStation station = findStationAtPosition();
		if(station != null && station.orbiting != null) return station.orbiting;

		// a pod in flight has no station: the body is remembered with the leg
		int dim = worldObj.isRemote ? this.dataWatcher.getWatchableObjectInt(DW_DEST_DIM) : this.destDim;
		CelestialBody remembered = CelestialRegistry.getBody(dim);
		if(remembered != null) return remembered;

		CelestialBody body = CelestialRegistry.getBody(worldObj);
		return body != null ? body : CelestialRegistry.kerbin();
	}

	private static void markStationsDirty() {
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data != null) data.markDirty();
	}

	public static WorldServer getWorld(int dim) {
		WorldServer world = DimensionManager.getWorld(dim);
		if(world == null) {
			DimensionManager.initDimension(dim);
			world = DimensionManager.getWorld(dim);
		}
		return world;
	}

	public static EntityDropPod findDockedPod(World world, OrbitalStation station) {
		if(world == null || station == null) return null;

		int[] dock = OrbitalStation.getDockPos(station);
		return findDockedPod(world, dock[0], dock[1], dock[2]);
	}

	/** The pod held by the port whose dock block is at the given position; also works on the client, which does not know the station cell. */
	@SuppressWarnings("unchecked")
	public static EntityDropPod findDockedPod(World world, int dockX, int dockY, int dockZ) {
		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(dockX - 2D, dockY - 8D, dockZ - 2D, dockX + 3D, dockY + 3D, dockZ + 3D);

		for(EntityDropPod pod : (List<EntityDropPod>) world.getEntitiesWithinAABB(EntityDropPod.class, box)) {
			if(pod.getState() == State.DOCKED || pod.getState() == State.NEEDSFUEL) return pod;
		}

		return null;
	}

	/* ------------------------------------------------------------------ */
	/* Save                                                                */
	/* ------------------------------------------------------------------ */

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
		nbt.setInteger("state", getState().ordinal());
		nbt.setInteger("stateTimer", this.stateTimer);
		nbt.setInteger("destX", this.destX);
		nbt.setInteger("destZ", this.destZ);
		nbt.setInteger("destDim", this.destDim);
		nbt.setDouble("flightDockY", this.flightDockY);
		nbt.setBoolean("brakes", getBrakes());
		nbt.setBoolean("legs", getLegs());
		nbt.setInteger("homeX", this.homeX);
		nbt.setInteger("homeZ", this.homeZ);
		nbt.setBoolean("hasHome", this.hasHome);

		NBTTagList items = new NBTTagList();
		for(int i = 0; i < this.payload.length; i++) {
			if(this.payload[i] != null) {
				NBTTagCompound item = new NBTTagCompound();
				item.setByte("slot", (byte) i);
				this.payload[i].writeToNBT(item);
				items.appendTag(item);
			}
		}
		nbt.setTag("items", items);

		this.crew.writeToNBT(nbt, "crew");
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		State[] states = State.values();
		int ordinal = MathHelper.clamp_int(nbt.getInteger("state"), 0, states.length - 1);
		setState(states[ordinal]);
		this.stateTimer = nbt.getInteger("stateTimer");

		this.destX = nbt.getInteger("destX");
		this.destZ = nbt.getInteger("destZ");
		this.destDim = nbt.getInteger("destDim");
		this.flightDockY = nbt.hasKey("flightDockY") ? nbt.getDouble("flightDockY") : Double.NaN;
		setBrakes(nbt.getBoolean("brakes"));
		setLegs(nbt.getBoolean("legs"));
		this.homeX = nbt.getInteger("homeX");
		this.homeZ = nbt.getInteger("homeZ");
		this.hasHome = nbt.getBoolean("hasHome");

		this.payload = new ItemStack[EntityApolloModule.PAYLOAD_SLOTS];
		NBTTagList items = nbt.getTagList("items", 10);
		for(int i = 0; i < items.tagCount(); i++) {
			NBTTagCompound item = items.getCompoundTagAt(i);
			int slot = item.getByte("slot") & 255;
			if(slot < this.payload.length) this.payload[slot] = ItemStack.loadItemStackFromNBT(item);
		}

		this.crew.readFromNBT(nbt, "crew");

		this.dataWatcher.updateObject(DW_SERVER_Y, Float.valueOf((float) this.posY));
	}

	@Override
	public void setDead() {
		if(worldObj.isRemote) {
			stopClientAudio();
		} else if(!this.isDead) {
			releaseSeats();

			// a pod that ends while held by the port frees it
			State state = getState();
			if(state == State.DOCKED || state == State.NEEDSFUEL) {
				OrbitalStation station = findStationAtPosition();
				if(station != null) clearReservation(station);
			} else if(state == State.LAUNCHING && !this.handedOver) {
				OrbitalStation station = getHomeStation();
				if(station != null) clearReservation(station);
			}
		}

		super.setDead();
	}
}
