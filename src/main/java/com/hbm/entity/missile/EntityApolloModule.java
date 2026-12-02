package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.hbm.blocks.machine.ApolloLanded;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.orbit.OrbitTeleporter;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.dim.route.RouteMath;
import com.hbm.dim.route.TransitFlight;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.lib.Library;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.CrewRescueSavedData;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.machine.storage.TileEntityApolloLanded;
import com.hbm.util.ParticleUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The Apollo stack after it left the atmosphere, in two lives. In TRANSIT the whole Saturn V hangs in a
 * temporary station slot of the orbit dimension and sheds its stages (the origin is the base of the first
 * stage, like the rocket's). On arrival it becomes the command module alone in the target dimension (origin =
 * base of the module) and falls on the autopilot: bare, then under its parachute, until it touches down.
 * Once the crew has left it, it turns into a capsule block holding the cargo.
 *
 * Where the air is too thin for a parachute the crew rides the lunar module instead: it falls freely and then
 * brakes on its descent engine, and the landed block uses the lander metadata. Boarding, transit and cargo stay
 * as they are.
 */
public class EntityApolloModule extends Entity implements EntityCrewSeat.SlotOwner, EntityCrewSeat.CrewVehicle {

	public enum Phase {
		TRANSIT,
		DESCENT,
		CHUTE,
		BURN,
		LANDED
	}

	/**
	 * The parts of the stack that are let go on the way. A part separates {@code delay} ticks after the cutoff of
	 * stage {@code cutoffStage} (after lift-off for -1), is pushed off at {@code push} blocks per tick, then falls behind
	 * the stack (see {@link #separationGap}) tumbling around its {@code middle} height.
	 */
	public enum Part {
		S1(0, 0D, 0.5D, 10D, 0.4D, "S1Engines", "S1"),
		S2_INTERSTAGE(0, 25D, 0.4D, 21.28125D, 0.4D, "S2Interstage"),
		LES(-1, LES_JETTISON, 1D, 49.875D, 0.7D, "LES"),
		S2(1, 0D, 0.4D, 27D, 0.4D, "S2", "S2Engines"),
		S3(2, 0D, 0.4D, 37D, 0.4D, "S3", "S3Engines"),
		SLA(2, 10D, 0.4D, 42.75D, 0.4D, "SLA");

		public final int cutoffStage;
		public final double delay;
		public final double push;
		public final double middle;
		public final double spin;
		public final String[] groups;

		Part(int cutoffStage, double delay, double push, double middle, double spin, String... groups) {
			this.cutoffStage = cutoffStage;
			this.delay = delay;
			this.push = push;
			this.middle = middle;
			this.spin = spin;
			this.groups = groups;
		}

		/** Ticks since lift-off at which this part separates. */
		public double separationTime(double scale) {
			return ((cutoffStage >= 0 ? BURN_END[cutoffStage] : 0D) + delay) * scale;
		}
	}

	public static final int MAX_CREW = 3;
	/** Facing of the landed module's block for each quarter turn of the stack rotation. */
	private static final ForgeDirection[] LANDED_FACING = { ForgeDirection.SOUTH, ForgeDirection.EAST, ForgeDirection.NORTH, ForgeDirection.WEST };

	/** Celestial ticks (at full flight length) at which stage 1, 2, 3 ignite and cut off; a stage separates at its cutoff. */
	private static final double[] BURN_START = { 0D, 55D, 185D };
	private static final double[] BURN_END = { 45D, 175D, 300D };
	/** How hard the still attached stack pulls away while each stage burns, in blocks per tick squared (at full timeline length). */
	private static final double[] BURN_ACCELERATION = { 0.012D, 0.02D, 0.016D };
	/** The launch escape tower is jettisoned right after the second stage ignites. */
	private static final double LES_JETTISON = 60D;
	private static final double[] UP = { 0D, 1D, 0D };
	/** The stages are done after this many ticks; shorter flights compress the timeline to fit. */
	private static final double STAGING_TICKS = 300D;

	/** Further rings and sidesteps tried when the first exit spot is blocked. */
	private static final int EXIT_RINGS = 3;
	private static final int[] EXIT_SIDESTEPS = { 0, 1, -1, 2, -2 };

	private static final double ARRIVAL_SPEED = 3D;
	private static final double CHUTE_ALTITUDE = 320D;
	private static final double CHUTE_HEIGHT = 250D;
	private static final double SAFE_TOUCHDOWN_SPEED = 0.6D;
	/** Ground is probed below this height on a lander: high enough for the free fall to brake at the weakest descent engine. */
	private static final double PROBE_ALTITUDE = 512D;
	/** Weakest descent engine acceleration, in blocks/tick^2; stronger gravity gets three times its pull. */
	private static final double MIN_BURN_ACCELERATION = 0.04D;
	/** Hovering descent speed once the engine has cancelled the fall, in blocks/tick. */
	private static final double BURN_TOUCHDOWN_SPEED = 0.1D;
	private static final int DW_PHASE = 10;
	private static final int DW_ROUTE = 11;
	private static final int DW_LAUNCH_TICK = 12;
	private static final int DW_ARRIVAL_TICK = 13;
	private static final int DW_ROTATION = 14;
	private static final int DW_LANDER = 15;
	private static final int DW_SERVER_Y = 16;

	private final EntityCrewSeat[] seats = new EntityCrewSeat[MAX_CREW];
	private final ApolloCrew crew = new ApolloCrew();
	private ItemStack[] payload = new ItemStack[TileEntityApolloLanded.SLOTS];
	private TransitFlight flight;
	private String flightRoute;
	private double noseElapsed = Double.NaN;
	private double[] nose = UP;
	private final double[][] separationNoses = new double[Part.values().length][];

	private Phase phase = Phase.TRANSIT;
	private String route = "";
	private long arrivalTick;
	private double speed;
	private boolean descentStarted;
	private int descentHoldTicks;
	private AudioWrapper burnSound;

	private boolean stationTarget;
	private int stationX;
	private int stationZ;

	@SideOnly(Side.CLIENT)
	private boolean hasSyncPos;

	public EntityApolloModule(World world) {
		super(world);
		this.ignoreFrustumCheck = true;
		this.isImmuneToFire = true;
		this.setSize(2.5F, 2.1F);
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(DW_PHASE, Integer.valueOf(Phase.TRANSIT.ordinal()));
		this.dataWatcher.addObject(DW_ROUTE, "");
		this.dataWatcher.addObject(DW_LAUNCH_TICK, "0");
		this.dataWatcher.addObject(DW_ARRIVAL_TICK, "0");
		this.dataWatcher.addObject(DW_ROTATION, Float.valueOf(0F));
		this.dataWatcher.addObject(DW_LANDER, Integer.valueOf(0));
		this.dataWatcher.addObject(DW_SERVER_Y, Float.valueOf(0F));
	}

	/** A vector of the stack's frame turned by the pad rotation (degrees, GL convention). */
	private static double[] yaw(double x, double y, double z, float rotation) {
		double angle = Math.toRadians(rotation);
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);

		return new double[] { x * cos + z * sin, y, -x * sin + z * cos };
	}

	/** World-frame offset of a seat from the entity origin, for a stack turned by the pad rotation (degrees, GL convention). */
	public static double[] seatOffset(int index, float rotation) {
		double[] seat = new double[][] { {-0.55, 47.65, 0}, {0, 47.65, 0}, {0.55, 47.65, 0} }[index];

		return yaw(seat[0], seat[1], seat[2], rotation);
	}

	/** World-frame offset of a transit seat: the upright stack's seat turned onto the nose (see {@link #getNose}). */
	public static double[] transitSeatOffset(int index, float rotation, double[] nose) {
		return TransitFlight.turnFromUp(seatOffset(index, rotation), nose);
	}

	/** Offset of a seat slot from the module, asked by the seat every tick on both sides: in transit it follows the stack's nose. */
	@Override
	public double[] getSeatOffset(int slot) {
		if(getPhase() == Phase.TRANSIT) return transitSeatOffset(slot, getStackRotation(), getNose(getTransitElapsed(0F)));

		// Seated players are not drawn, so on the small descent vehicles all seats sit on the axis and the third-person camera (which orbits the player) stays centred on the capsule/lander instead of being 0.55 blocks off to the side.
		return new double[] { 0D, isLander() ? 3.3D : 0.21D, 0D };
	}

	public Phase getPhase() {
		int ordinal = this.dataWatcher.getWatchableObjectInt(DW_PHASE);
		Phase[] values = Phase.values();
		return ordinal < 0 || ordinal >= values.length ? Phase.TRANSIT : values[ordinal];
	}

	private void setPhase(Phase phase) {
		this.phase = phase;
		this.dataWatcher.updateObject(DW_PHASE, Integer.valueOf(phase.ordinal()));
	}

	/** Whether this module is the lunar module for an airless landing instead of the command module. */
	public boolean isLander() {
		return this.dataWatcher.getWatchableObjectInt(DW_LANDER) != 0;
	}

	private void setLander(boolean lander) {
		this.dataWatcher.updateObject(DW_LANDER, Integer.valueOf(lander ? 1 : 0));
	}

	public String getRouteString() {
		return this.dataWatcher.getWatchableObjectString(DW_ROUTE);
	}

	private void setRoute(String route) {
		this.route = route;
		this.dataWatcher.updateObject(DW_ROUTE, route);
	}

	public long getLaunchTick() {
		return parseLong(this.dataWatcher.getWatchableObjectString(DW_LAUNCH_TICK));
	}

	public long getArrivalTick() {
		return parseLong(this.dataWatcher.getWatchableObjectString(DW_ARRIVAL_TICK));
	}

	private void setTicks(long launchTick, long arrivalTick) {
		this.arrivalTick = arrivalTick;
		this.dataWatcher.updateObject(DW_LAUNCH_TICK, Long.toString(launchTick));
		this.dataWatcher.updateObject(DW_ARRIVAL_TICK, Long.toString(arrivalTick));
	}

	public float getStackRotation() {
		return this.dataWatcher.getWatchableObjectFloat(DW_ROTATION);
	}

	private void setStackRotation(float rotation) {
		this.dataWatcher.updateObject(DW_ROTATION, Float.valueOf(rotation));
	}

	/* ------------------------------------------------------------------ */
	/* Staging timeline, shared with the renderer                          */
	/* ------------------------------------------------------------------ */

	/** Ticks of staging time per flight tick: the whole timeline fits into a flight of at least {@code STAGING_TICKS / 0.6} ticks. */
	public double getTimelineScale() {
		long total = getArrivalTick() - getLaunchTick();
		return total <= 0L ? 1D : Math.min(1D, total * 0.6D / STAGING_TICKS);
	}

	/** Ticks since lift-off on the celestial clock. */
	public double getTransitElapsed(float partialTicks) {
		return Math.max(0D, OrbitalMechanics.getCelestialTicks(worldObj, partialTicks) - getLaunchTick());
	}

	public static double engineY(int stage) { return new double[] { 0D, 20.9375D, 32.1875D }[stage]; }
	/** x/z of the engines of a stage in the stack's frame: five on the first stage, five on the second, one on the third. */
	public static double[][] engines(int stage) {
		if(stage == 0) return new double[][] { {0, 0}, {1.41, 1.41}, {1.41, -1.41}, {-1.41, 1.41}, {-1.41, -1.41} };
		return stage == 1 ? new double[][] { {0, 0}, {0.8839, 0.8839}, {-0.8839, 0.8839}, {-0.8839, -0.8839}, {0.8839, -0.8839} } : new double[][] { {0, 0} };
	}
	private static double burnEnd(int stage, double scale) { return BURN_END[stage] * scale; }

	/**
	 * How far behind the stack a separated part is, in blocks along the nose it separated with: the push it was given
	 * plus what the stack gains while any engine burns after the separation (accelerating, then coasting on the speed it
	 * reached). Closed form of the burn windows, so it stays a pure function of the elapsed time.
	 */
	public static double separationGap(Part part, double elapsed, double scale) {
		double time = elapsed / scale;
		double separation = part.separationTime(1D);
		if(time <= separation) return 0D;

		double gap = part.push * (time - separation);

		for(int stage = 0; stage < BURN_END.length; stage++) {
			double start = Math.max(BURN_START[stage], separation);
			double end = Math.min(BURN_END[stage], time);
			if(end <= start) continue;

			double burned = end - start;
			gap += BURN_ACCELERATION[stage] * burned * (burned / 2D + time - end);
		}

		return gap;
	}

	/** The stage whose engine is firing at this elapsed time, or -1 while coasting. */
	public static int burningStage(double elapsed, double scale) {
		for(int stage = 0; stage < BURN_END.length; stage++) {
			if(elapsed >= BURN_START[stage] * scale && elapsed < burnEnd(stage, scale)) return stage;
		}

		return -1;
	}

	/* ------------------------------------------------------------------ */
	/* Orientation of the transit stack, shared with the renderer          */
	/* ------------------------------------------------------------------ */

	/** The path of the flight, rebuilt when the route arrives or changes (a client may see the entity before its data). */
	public TransitFlight getFlight() {
		String route = getRouteString();

		if(flight == null || !route.equals(flightRoute)) {
			flight = new TransitFlight(route, getLaunchTick(), getArrivalTick());
			flightRoute = route;
		}

		return flight;
	}

	/**
	 * Unit vector the transit stack points along, in world space, at this time since lift-off (shared, do not modify).
	 * It starts pointing away from the launch planet and tips over onto the flight heading while the first two stages burn.
	 */
	public double[] getNose(double elapsed) {
		if(elapsed != noseElapsed) {
			noseElapsed = elapsed;
			nose = computeNose(elapsed);
		}

		return nose;
	}

	/** The nose the stack had when the part let go, which the part keeps while it tumbles away. */
	public double[] getSeparationNose(Part part) {
		int index = part.ordinal();

		if(separationNoses[index] == null) separationNoses[index] = computeNose(part.separationTime(getTimelineScale()));

		return separationNoses[index];
	}

	private double[] computeNose(double elapsed) {
		TransitFlight flight = getFlight();
		if(!flight.isValid()) return UP;

		double[] outward = flight.outward(getLaunchTick() + elapsed);
		double[] heading = flight.heading(getLaunchTick() + elapsed);
		double turn = Library.smoothstep(elapsed, 0D, burnEnd(1, getTimelineScale()));

		double x = outward[0] * (1D - turn) + heading[0] * turn;
		double y = outward[1] * (1D - turn) + heading[1] * turn;
		double z = outward[2] * (1D - turn) + heading[2] * turn;
		double length = Math.sqrt(x * x + y * y + z * z);

		return new double[] { x / length, y / length, z / length };
	}

	/* ------------------------------------------------------------------ */
	/* Ticking                                                             */
	/* ------------------------------------------------------------------ */

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(worldObj.isRemote) {
			updateClient();
			EntityCrewSeat.placeSeatsOf(this);
			return;
		}

		updateSeats();
		updateCrewMounting();

		// keep the login spot of offline members on the vehicle, it moves through orbit and down to the ground
		if(phase != Phase.LANDED && this.ticksExisted % 10 == 0) {
			double[] offset = getSeatOffset(0);
			crew.rememberOffline(worldObj.provider.dimensionId, posX + offset[0], posY + offset[1], posZ + offset[2]);
		}

		if(phase == Phase.TRANSIT) {
			if(RouteLaunch.nowTick(worldObj) >= arrivalTick) arrive();
		} else if(phase == Phase.DESCENT || phase == Phase.CHUTE || phase == Phase.BURN) {
			updateDescent();
		} else {
			updateLanded();
		}

		EntityCrewSeat.placeSeatsOf(this);
		this.dataWatcher.updateObject(DW_SERVER_Y, Float.valueOf((float) this.posY));
	}

	private void updateSeats() {
		boolean locked = phase != Phase.LANDED;
		double[] exit = locked ? null : findExit();

		for(int i = 0; i < seats.length; i++) {
			EntityCrewSeat seat = seats[i];

			if(seat == null || seat.isDead) {
				// a landed module does not bring back a seat the crew left
				if(seat != null && !locked) continue;

				seat = new EntityCrewSeat(worldObj);
				seats[i] = seat;
				seat.setOwner(this);
				seat.setSlot(i);
				worldObj.spawnEntityInWorld(seat);
			}

			seat.setLocked(locked);
			if(!locked) seat.setExit(exit[0], exit[1], exit[2]);
		}
	}

	private void updateCrewMounting() {
		if(phase == Phase.LANDED) return;

		crew.mount(worldObj, seats, posX, posY, posZ);
	}

	/**
	 * Spawns the command module in the target body's world and moves the online crew along. When the route's
	 * destination has no world (a body that was removed or could not be loaded) the flight ends at Kerbin, so
	 * the crew is never stranded in orbit or at (0, 0, 0). Offline members get a login spot where the module
	 * comes down instead of at the old transit position.
	 */
	private void arrive() {
		if(stationTarget) {
			OrbitalStation station = findStation();
			WorldServer orbitWorld = EntityDropPod.getWorld(SpaceConfig.orbitDimension);

			if(station != null && orbitWorld != null) {
				beginDocking(station, orbitWorld);
				return;
			}

			// the station is gone or its dimension cannot be loaded: land on the target body instead
			clearStationReservation();
		}

		CelestialBody target = getTargetBody();
		WorldServer targetWorld = getArrivalWorld(target);

		if(targetWorld == null) {
			target = CelestialRegistry.kerbin();
			targetWorld = getArrivalWorld(target);
		}

		if(targetWorld == null) {
			setDead();
			return;
		}

		double r = SpaceConfig.crewLandingRadius * Math.sqrt(rand.nextDouble());
		double angle = rand.nextDouble() * Math.PI * 2;
		double x = Math.cos(angle) * r + 0.5D;
		double z = Math.sin(angle) * r + 0.5D;

		EntityApolloModule next = new EntityApolloModule(targetWorld);
		next.setPosition(x, 600D, z);
		next.setRoute(route);
		next.setStackRotation(getStackRotation());
		next.payload = this.payload.clone();
		next.crew.addAll(crew);
		next.speed = ARRIVAL_SPEED;
		next.setLander(getAtmospherePressure(target) < RouteMath.MIN_CHUTE_PRESSURE);
		next.setPhase(Phase.DESCENT);

		// spawnEntityInWorld silently drops a non-player entity in an unloaded chunk
		targetWorld.getChunkProvider().loadChunk(MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4);
		targetWorld.spawnEntityInWorld(next);

		// members who are offline now come back at the landing site, not in the old orbit slot
		crew.rememberOffline(target.dimensionId, x, 600D, z);

		List<EntityPlayerMP> online = crew.online(worldObj);
		releaseSeats();

		for(EntityPlayerMP player : online) {
			OrbitTeleporter.teleport(player, target.dimensionId, x, 600D, z, false);
		}

		setDead();
	}

	/** The orbital station this flight is headed for, or null when it no longer exists or orbits another body. */
	private OrbitalStation findStation() {
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return null;

		OrbitalStation station = data.getStationAt(stationX, stationZ);
		return station != null && station.orbits(getTargetBody()) ? station : null;
	}

	/** Arrives as a drop pod, which keeps the port reservation and carries the crew down to the port. */
	private void beginDocking(OrbitalStation station, WorldServer orbitWorld) {
		releaseSeats();

		EntityDropPod.dockFromTransit(station, orbitWorld, this.payload, this.crew);

		// the drop pod owns the port reservation now
		this.stationTarget = false;
		setDead();
	}

	/** Frees the port reserved by a flight that will not dock after all. */
	private void clearStationReservation() {
		if(!stationTarget) return;

		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data != null) {
			OrbitalStation station = data.getStationAt(stationX, stationZ);
			if(station != null) {
				station.dockOccupied = false;
				data.markDirty();
			}
		}

		stationTarget = false;
	}

	/** The world of an arrival body, initialising it when needed, or null when it has no dimension or cannot be loaded. */
	private static WorldServer getArrivalWorld(CelestialBody body) {
		if(body == null || body.dimensionId == CelestialBody.NO_DIMENSION) return null;
		return EntityDropPod.getWorld(body.dimensionId);
	}

	private void updateDescent() {
		if(!descentStarted) {
			// let the crew arrive first; a crew member who never comes (offline) is waited for only briefly
			if(!allOnlineCrewSeated() && descentHoldTicks < 100) {
				descentHoldTicks++;
				return;
			}

			descentStarted = true;
		}

		CelestialBody body = CelestialRegistry.getBody(worldObj);
		double gravity = body != null ? RouteMath.gravityPerTick(body) : 0D;
		double pressure = getAtmospherePressure(body);

		double groundY = Double.NaN;
		double height = Double.MAX_VALUE;

		if(posY < (isLander() ? PROBE_ALTITUDE : 260D)) {
			groundY = worldObj.getTopSolidOrLiquidBlock(MathHelper.floor_double(posX), MathHelper.floor_double(posZ));
			height = posY - groundY;
		}

		if(isLander()) {
			double acceleration = Math.max(MIN_BURN_ACCELERATION, gravity * 3D);

			if(phase == Phase.DESCENT && !Double.isNaN(groundY)) {
				// brake once the remaining fall is exactly what the descent engine can cancel
				double burnHeight = speed * speed / (2D * (acceleration - gravity)) + 1.5D;
				if(height <= burnHeight) setPhase(Phase.BURN);
			}

			if(phase == Phase.BURN) {
				speed = Math.max(speed + gravity - acceleration, BURN_TOUCHDOWN_SPEED);
			} else {
				speed = RouteMath.descentSpeed(speed, gravity, 0D, false);
			}
		} else {
			if(phase == Phase.DESCENT && pressure >= RouteMath.MIN_CHUTE_PRESSURE && (posY < CHUTE_ALTITUDE || height < CHUTE_HEIGHT)) {
				setPhase(Phase.CHUTE);
			}

			speed = RouteMath.descentSpeed(speed, gravity, pressure, phase == Phase.CHUTE);
		}

		this.motionY = -speed;

		double nextY = posY - speed;

		if(!Double.isNaN(groundY) && nextY <= groundY) {
			land((int) groundY);
		} else if(nextY <= 0D) {
			land(0);
		} else {
			setPosition(posX, nextY, posZ);
		}
	}

	private boolean allOnlineCrewSeated() {
		List<EntityPlayerMP> online = crew.online(worldObj);

		// a crew member who has not arrived in this world yet (queued teleport) must not be left behind
		if(online.size() != crew.size()) return false;

		for(EntityPlayerMP player : online) {
			if(!ApolloCrew.isRiding(player, seats)) return false;
		}

		return true;
	}

	private double getAtmospherePressure(CelestialBody body) {
		if(body == null) return 0D;

		CBT_Atmosphere atmosphere = CelestialState.getTrait(worldObj, body, CBT_Atmosphere.class);
		return atmosphere != null ? atmosphere.getPressure() : 0D;
	}

	private void land(int groundY) {
		double touchdownSpeed = this.speed;
		setPosition(posX, groundY, posZ);
		this.motionY = 0D;
		this.speed = 0D;
		setPhase(Phase.LANDED);

		int x = MathHelper.floor_double(posX);
		int z = MathHelper.floor_double(posZ);
		Block below = worldObj.getBlock(x, groundY - 1, z);

		if(below.getMaterial() == Material.lava) {
			new ExplosionVNT(worldObj, posX, posY + 1D, posZ, 4F).makeStandard().explode();
			dropPayload();
			setDead();
			return;
		}

		if(touchdownSpeed > SAFE_TOUCHDOWN_SPEED) {
			float damage = Math.max(1F, (float) ((touchdownSpeed - SAFE_TOUCHDOWN_SPEED) * 10D));

			for(EntityPlayerMP player : crew.online(worldObj)) {
				if(player.isEntityAlive()) player.attackEntityFrom(DamageSource.fall, damage);
			}
		}
	}

	private void dropPayload() {
		for(ItemStack stack : payload) {
			if(stack != null) entityDropItem(stack, 0F);
		}
	}

	/** Once nobody sits in the module any more it becomes the landed module block with the cargo. */
	private void updateLanded() {
		for(EntityCrewSeat seat : seats) {
			if(seat != null && !seat.isDead && seat.riddenByEntity != null) return;
		}

		int x = MathHelper.floor_double(posX);
		int y = MathHelper.floor_double(posY);
		int z = MathHelper.floor_double(posZ);

		releaseSeats();
		ApolloLanded.land(worldObj, x, y, z, isLander(), getLandedFacing());

		if(worldObj.getTileEntity(x, y, z) instanceof TileEntityApolloLanded) {
			TileEntityApolloLanded landed = (TileEntityApolloLanded) worldObj.getTileEntity(x, y, z);

			for(int i = 0; i < payload.length; i++) {
				landed.setInventorySlotContents(i, payload[i]);
			}
		}

		setDead();
	}

	/** The facing the landed block gets: the stack rotation snapped to quarter turns, which is also the way its hatch and ladder face. */
	private ForgeDirection getLandedFacing() {
		return LANDED_FACING[MathHelper.floor_double(getStackRotation() / 90D + 0.5D) & 3];
	}

	/**
	 * Where a crew member leaving the landed vehicle is put: on the ground in front of its hatch (the lunar
	 * module's ladder side, outside the hull the block will get), the first free spot of a few rings and sidesteps.
	 */
	private double[] findExit() {
		ForgeDirection facing = getLandedFacing();
		double centerX = MathHelper.floor_double(posX) + 0.5D;
		double centerZ = MathHelper.floor_double(posZ) + 0.5D;
		double distance = isLander() ? 3.3D : 2.5D;

		for(int ring = 0; ring < EXIT_RINGS; ring++) {
			for(int side : EXIT_SIDESTEPS) {
				double x = centerX + facing.offsetX * (distance + ring) - facing.offsetZ * side;
				double z = centerZ + facing.offsetZ * (distance + ring) + facing.offsetX * side;
				double y = standingHeight(x, z);

				if(!Double.isNaN(y)) return new double[] { x, y, z };
			}
		}

		// nothing free around the hatch: the plain spot in front, on the ground
		double x = centerX + facing.offsetX * distance;
		double z = centerZ + facing.offsetZ * distance;

		return new double[] { x, worldObj.getTopSolidOrLiquidBlock(MathHelper.floor_double(x), MathHelper.floor_double(z)), z };
	}

	/** Height a player can stand at on this column near the module (the ground, no liquid, room for 0.6 x 1.8), or NaN. */
	private double standingHeight(double x, double z) {
		int blockX = MathHelper.floor_double(x);
		int blockZ = MathHelper.floor_double(z);
		int top = worldObj.getTopSolidOrLiquidBlock(blockX, blockZ);

		if(top < posY - 3D || top > posY + 2D) return Double.NaN;
		if(worldObj.getBlock(blockX, top, blockZ).getMaterial().isLiquid() || worldObj.getBlock(blockX, top - 1, blockZ).getMaterial().isLiquid()) return Double.NaN;

		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x - 0.3D, top, z - 0.3D, x + 0.3D, top + 1.8D, z + 0.3D);

		return worldObj.func_147461_a(box).isEmpty() ? top : Double.NaN;
	}

	@Override
	public void removeCrewMember(UUID id) {
		crew.remove(id);
	}

	private void releaseSeats() {
		for(EntityCrewSeat seat : seats) {
			if(seat != null && !seat.isDead) seat.release();
		}
	}

	private CelestialBody getTargetBody() {
		return getFlight().getLastBody();
	}

	/* ------------------------------------------------------------------ */
	/* Start of the transit                                                */
	/* ------------------------------------------------------------------ */

	/**
	 * Moves the stack into a temporary slot of the orbit dimension and seats the crew in it. Online members are
	 * teleported along, offline ones get a login spot at their own seat so they rejoin after a restart. Returns
	 * false without spawning anything when the orbit dimension or the station data is missing.
	 */
	public static boolean startTransit(ApolloCrew crew, ItemStack plate, long launchTick, ItemStack[] cargo, float rotation) {
		WorldServer orbitWorld = EntityDropPod.getWorld(SpaceConfig.orbitDimension);

		OrbitalStationSavedData stationData = OrbitalStationSavedData.get();
		if(orbitWorld == null || stationData == null) return false;

		// a temporary station slot reserves the spot until the module arrives or dies; never use far-off
		// coordinates, vanilla kicks a player beyond |x|, |z| > 3.2e7 ("Illegal position")
		CelestialBody from = ItemRoutePlate.getFrom(plate);
		OrbitalStation station = stationData.addStation(from);
		double x = station.dX * OrbitalStation.STATION_SIZE + OrbitalStation.STATION_SIZE / 2 + 0.5D;
		double z = station.dZ * OrbitalStation.STATION_SIZE + OrbitalStation.STATION_SIZE / 2 + 0.5D;

		EntityApolloModule module = new EntityApolloModule(orbitWorld);
		module.setPosition(x, 128D, z);
		module.setRoute(routeStringOf(plate));
		module.setTicks(launchTick, launchTick + ItemRoutePlate.getFlightTicks(plate));
		module.setStackRotation(rotation);
		System.arraycopy(cargo, 0, module.payload, 0, cargo.length);
		module.crew.addAll(crew);

		// reserve the station port; a plate without a station target flies to the body as before
		if(ItemRoutePlate.hasStation(plate)) {
			OrbitalStation targetStation = stationData.getStationAt(ItemRoutePlate.getStationX(plate), ItemRoutePlate.getStationZ(plate));

			if(targetStation != null && targetStation.orbits(ItemRoutePlate.getTarget(plate)) && !targetStation.dockOccupied) {
				targetStation.dockOccupied = true;
				stationData.markDirty();
				module.stationTarget = true;
				module.stationX = targetStation.dX;
				module.stationZ = targetStation.dZ;
			}
		}

		orbitWorld.getChunkProvider().loadChunk(MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4);
		orbitWorld.spawnEntityInWorld(module);

		// the member's index is his seat: online ones are moved there, offline ones log in there later
		for(int i = 0; i < module.crew.size(); i++) {
			double[] offset = module.getSeatOffset(i);
			double seatX = x + offset[0];
			double seatY = 128D + offset[1];
			double seatZ = z + offset[2];
			UUID id = module.crew.get(i);
			EntityPlayerMP player = ApolloCrew.findOnline(id);

			if(player != null) {
				OrbitTeleporter.teleport(player, SpaceConfig.orbitDimension, seatX, seatY, seatZ, false);
			} else {
				CrewRescueSavedData.put(id, SpaceConfig.orbitDimension, seatX, seatY, seatZ);
			}
		}

		return true;
	}

	private static String routeStringOf(ItemStack plate) {
		List<String> ids = new ArrayList<String>();
		ids.add(ItemRoutePlate.getFrom(plate).id);

		for(CelestialBody flyby : ItemRoutePlate.getFlybys(plate)) {
			ids.add(flyby.id);
		}

		ids.add(ItemRoutePlate.getTarget(plate).id);

		return String.join(",", ids);
	}

	private static long parseLong(String value) {
		try {
			return Long.parseLong(value);
		} catch(NumberFormatException ex) {
			return 0L;
		}
	}

	/* ------------------------------------------------------------------ */
	/* Client                                                              */
	/* ------------------------------------------------------------------ */

	@SideOnly(Side.CLIENT)
	private void updateClient() {
		Phase phase = getPhase();

		// the server's position updates are sparse, fall on in between
		if(phase == Phase.DESCENT || phase == Phase.CHUTE || phase == Phase.BURN) {
			double nextY = posY + motionY;

			if(this.hasSyncPos) {
				double serverY = this.dataWatcher.getWatchableObjectFloat(DW_SERVER_Y);
				nextY += (serverY + motionY - nextY) * 0.2D;
			}

			int x = MathHelper.floor_double(posX);
			int z = MathHelper.floor_double(posZ);
			double groundY = worldObj.getTopSolidOrLiquidBlock(x, z);
			if(nextY < groundY) nextY = groundY;

			setPosition(posX, nextY, posZ);
		}

		double elapsed = getTransitElapsed(0F);
		int stage = phase == Phase.TRANSIT ? burningStage(elapsed, getTimelineScale()) : -1;
		boolean landerBurn = phase == Phase.BURN && isLander();

		if(stage >= 0 || landerBurn) {
			if(stage >= 0) {
				spawnPlumes(stage, getNose(elapsed));
			} else {
				ParticleUtil.spawnGasFlame(worldObj, posX, posY + 0.88D, posZ, 0D, -1D, 0D);
			}

			if(burnSound == null || !burnSound.isPlaying()) {
				burnSound = MainRegistry.proxy.getLoopedSound("hbm:entity.rocketFlyLight", (float) posX, (float) posY, (float) posZ, 1.0F, 250.0F, 1.0F, 5);
				burnSound.startSound();
			}

			burnSound.keepAlive();
			burnSound.updatePosition((float) posX, (float) posY, (float) posZ);
		} else {
			stopClientAudio();
		}
	}

	/** Exhaust of the burning stage, from its engines on the tipped stack and blowing back along it. */
	@SideOnly(Side.CLIENT)
	private void spawnPlumes(int stage, double[] nose) {
		for(double[] engine : engines(stage)) {
			double[] offset = TransitFlight.turnFromUp(yaw(engine[0], engineY(stage), engine[1], getStackRotation()), nose);
			EntityRocketBase.spawnKeroseneExhaust(worldObj, posX + offset[0], posY + offset[1], posZ + offset[2], -nose[0], -nose[1], -nose[2]);
		}
	}

	@SideOnly(Side.CLIENT)
	private void stopClientAudio() {
		if(burnSound != null) {
			burnSound.stopSound();
			burnSound = null;
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean isInRangeToRenderDist(double distance) {
		return distance < 500000;
	}

	/**
	 * Vanilla pushes the entity up out of colliding blocks on every position packet, and its relative Y drifts
	 * by 1/32 per packet. During the descent the packet only supplies X/Z; the client keeps its own Y and pulls
	 * from DW_SERVER_Y instead. A landed module takes the exact server Y directly.
	 */
	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
		Phase phase = getPhase();
		this.hasSyncPos = true;

		if(phase == Phase.DESCENT || phase == Phase.CHUTE || phase == Phase.BURN) {
			this.setPosition(x, this.posY, z);
		} else if(phase == Phase.LANDED) {
			this.setPosition(x, this.dataWatcher.getWatchableObjectFloat(DW_SERVER_Y), z);
		} else {
			this.setPosition(x, y, z);
		}

		this.setRotation(yaw, pitch);
	}

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		if(!crew.isEmpty()) return false;
		return super.attackEntityFrom(source, amount);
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
	public void setDead() {
		if(worldObj.isRemote) {
			stopClientAudio();
		} else if(!this.isDead) {
			if(phase == Phase.TRANSIT) {
				// a flight that ends before arrival never docks, so its reserved port becomes free again
				clearStationReservation();
				if(worldObj.provider.dimensionId == SpaceConfig.orbitDimension) freeTransitSlot();
			} else {
				// the vehicle is gone (landed and emptied, or burnt up): offline crew log in at its exit, not in mid-air
				double[] exit = findExit();
				crew.rememberOffline(worldObj.provider.dimensionId, exit[0], exit[1], exit[2]);
			}

			releaseSeats();
		}

		super.setDead();
	}

	/** Frees the temporary station slot taken in {@link #startTransit}. Chunk unloads never reach setDead, so the slot survives them. */
	private void freeTransitSlot() {
		OrbitalStationSavedData stationData = OrbitalStationSavedData.get();
		if(stationData == null) return;

		stationData.removeStation(MathHelper.floor_double(posX / OrbitalStation.STATION_SIZE), MathHelper.floor_double(posZ / OrbitalStation.STATION_SIZE));
	}

	/* ------------------------------------------------------------------ */
	/* Save                                                                */
	/* ------------------------------------------------------------------ */

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) {
		nbt.setInteger("phase", phase.ordinal());
		nbt.setBoolean("lander", isLander());
		nbt.setString("route", route);
		nbt.setLong("launchTick", getLaunchTick());
		nbt.setLong("arrivalTick", getArrivalTick());
		nbt.setDouble("speed", speed);
		nbt.setBoolean("descentStarted", descentStarted);
		nbt.setInteger("descentHoldTicks", descentHoldTicks);
		nbt.setFloat("rotation", getStackRotation());
		nbt.setBoolean("stationTarget", stationTarget);
		nbt.setInteger("stationX", stationX);
		nbt.setInteger("stationZ", stationZ);

		NBTTagList items = new NBTTagList();
		for(int i = 0; i < payload.length; i++) {
			if(payload[i] != null) {
				NBTTagCompound item = new NBTTagCompound();
				item.setByte("slot", (byte) i);
				payload[i].writeToNBT(item);
				items.appendTag(item);
			}
		}
		nbt.setTag("items", items);

		crew.writeToNBT(nbt, "crew");
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		setPhase(Phase.values()[MathHelper.clamp_int(nbt.getInteger("phase"), 0, Phase.values().length - 1)]);
		setLander(nbt.getBoolean("lander"));
		setRoute(nbt.getString("route"));
		setTicks(nbt.getLong("launchTick"), nbt.getLong("arrivalTick"));
		setStackRotation(nbt.getFloat("rotation"));

		this.speed = nbt.getDouble("speed");
		this.descentStarted = nbt.getBoolean("descentStarted");
		this.descentHoldTicks = nbt.getInteger("descentHoldTicks");
		this.stationTarget = nbt.getBoolean("stationTarget");
		this.stationX = nbt.getInteger("stationX");
		this.stationZ = nbt.getInteger("stationZ");

		this.payload = new ItemStack[TileEntityApolloLanded.SLOTS];
		NBTTagList items = nbt.getTagList("items", 10);
		for(int i = 0; i < items.tagCount(); i++) {
			NBTTagCompound item = items.getCompoundTagAt(i);
			int slot = item.getByte("slot") & 255;
			if(slot < this.payload.length) this.payload[slot] = ItemStack.loadItemStackFromNBT(item);
		}

		this.crew.readFromNBT(nbt, "crew");

		this.dataWatcher.updateObject(DW_SERVER_Y, Float.valueOf((float) this.posY));
	}
}
