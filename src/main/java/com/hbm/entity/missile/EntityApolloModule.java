package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.orbit.OrbitTeleporter;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.dim.route.TransitFlight;
import com.hbm.handler.threading.ServerTasks;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.lib.Library;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.saveddata.CrewRescueSavedData;
import com.hbm.sound.AudioWrapper;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * The Apollo stack after it left the atmosphere. In TRANSIT the whole Saturn V hangs in a temporary station slot
 * of the orbit dimension and sheds its stages (the origin is the base of the first stage, like the rocket's).
 * On arrival the crew changes into a drop pod for the surface descent, and the stack is removed.
 */
public class EntityApolloModule extends Entity implements EntityCrewSeat.SlotOwner, EntityCrewSeat.CrewVehicle {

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
	public static final int PAYLOAD_SLOTS = 18;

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

	private static final int DW_ROUTE = 11;
	private static final int DW_LAUNCH_TICK = 12;
	private static final int DW_ARRIVAL_TICK = 13;
	private static final int DW_ROTATION = 14;

	private final EntityCrewSeat[] seats = new EntityCrewSeat[MAX_CREW];
	private final ApolloCrew crew = new ApolloCrew();
	private ItemStack[] payload = new ItemStack[PAYLOAD_SLOTS];
	private TransitFlight flight;
	private String flightRoute;
	private double noseElapsed = Double.NaN;
	private double[] nose = UP;
	private final double[][] separationNoses = new double[Part.values().length][];

	private String route = "";
	private long arrivalTick;
	private AudioWrapper burnSound;
	/** Client: how many stages have separated so far, -1 before the first tick. */
	private int separatedStages = -1;

	private boolean stationTarget;
	private int stationX;
	private int stationZ;

	public EntityApolloModule(World world) {
		super(world);
		this.ignoreFrustumCheck = true;
		this.isImmuneToFire = true;
		this.setSize(2.5F, 2.1F);
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(DW_ROUTE, "");
		this.dataWatcher.addObject(DW_LAUNCH_TICK, "0");
		this.dataWatcher.addObject(DW_ARRIVAL_TICK, "0");
		this.dataWatcher.addObject(DW_ROTATION, Float.valueOf(0F));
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

	/** Offset of a seat slot from the module, asked by the seat every tick on both sides: it follows the stack's nose. */
	@Override
	public double[] getSeatOffset(int slot) {
		return transitSeatOffset(slot, getStackRotation(), getNose(getTransitElapsed(0F)));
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
		crew.mount(worldObj, seats, posX, posY, posZ);

		// keep the login spot of offline members on the vehicle, it moves through orbit
		if(this.ticksExisted % 10 == 0) {
			double[] offset = getSeatOffset(0);
			crew.rememberOffline(worldObj.provider.dimensionId, posX + offset[0], posY + offset[1], posZ + offset[2]);
		}

		if(RouteLaunch.nowTick(worldObj) >= arrivalTick) arrive();

		EntityCrewSeat.placeSeatsOf(this);
	}

	private void updateSeats() {
		for(int i = 0; i < seats.length; i++) {
			EntityCrewSeat seat = seats[i];

			if(seat == null || seat.isDead) {
				seat = new EntityCrewSeat(worldObj);
				seats[i] = seat;
				seat.setOwner(this);
				seat.setSlot(i);
				worldObj.spawnEntityInWorld(seat);
			}

			seat.setLocked(true);
		}
	}

	/**
	 * Sends the crew down in a drop pod. When the route's destination has no world (a body that was removed or
	 * could not be loaded) the pod falls on Kerbin instead, so the crew is never stranded in orbit or at (0, 0, 0).
	 * Offline members get a login spot where the pod comes down instead of at the old transit position.
	 */
	private void arrive() {
		if(stationTarget) {
			OrbitalStation station = findStation();

			if(station != null) {
				beginDocking(station);
				return;
			}

			// the station is gone: land on the target body instead
			clearStationReservation();
		}

		releaseSeats();
		EntityDropPod.landFromTransit(getTargetBody(), this.payload, this.crew);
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
	private void beginDocking(OrbitalStation station) {
		releaseSeats();

		EntityDropPod.dockFromTransit(station, this.payload, this.crew);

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
	 * teleported along, offline ones get a login spot at their own seat so they rejoin after a restart. The module
	 * is spawned by a Server-thread task next tick. Returns false when the station data is missing.
	 */
	public static boolean startTransit(ApolloCrew crew, ItemStack plate, long launchTick, ItemStack[] cargo, float rotation) {
		OrbitalStationSavedData stationData = OrbitalStationSavedData.get();
		if(stationData == null) return false;

		ApolloCrew snapshot = new ApolloCrew();
		snapshot.addAll(crew);

		ServerTasks.add(() -> spawnTransit(stationData, snapshot, plate, launchTick, cargo, rotation));
		return true;
	}

	private static void spawnTransit(OrbitalStationSavedData stationData, ApolloCrew crew, ItemStack plate, long launchTick, ItemStack[] cargo, float rotation) {
		WorldServer orbitWorld = EntityDropPod.getWorld(SpaceConfig.orbitDimension);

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
		double elapsed = getTransitElapsed(0F);
		double scale = getTimelineScale();
		int stage = burningStage(elapsed, scale);

		playSeparationSound(elapsed, scale);

		if(stage >= 0) {
			spawnPlumes(stage, getNose(elapsed));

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

	/** The bang and hiss of a depressurizing room whenever a stage lets go, the small parts go silently. The count never drops, as the synced clock may step back. */
	@SideOnly(Side.CLIENT)
	private void playSeparationSound(double elapsed, double scale) {
		int separated = 0;

		for(int stage = 0; stage < BURN_END.length; stage++) {
			if(elapsed >= burnEnd(stage, scale)) separated++;
		}

		if(separatedStages >= 0 && separated > separatedStages) {
			// volume 16 = 256 blocks of range, the crew sits 47 blocks above the origin
			MainRegistry.proxy.playSoundClient(posX, posY, posZ, "random.explode", 16F, 1.6F);
			MainRegistry.proxy.playSoundClient(posX, posY, posZ, NTMSounds.VANILLA_HISS, 16F, 0.25F);
		}

		separatedStages = Math.max(separatedStages, separated);
	}

	/** Exhaust of the burning stage, from its engines on the tipped stack and blowing back along it. */
	@SideOnly(Side.CLIENT)
	private void spawnPlumes(int stage, double[] nose) {
		for(double[] engine : engines(stage)) {
			double[] offset = TransitFlight.turnFromUp(yaw(engine[0], engineY(stage), engine[1], getStackRotation()), nose);
			EntityRocketBase.spawnKeroseneExhaust(worldObj, posX + offset[0], posY + offset[1], posZ + offset[2], -nose[0], -nose[1], -nose[2], 1F);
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
			// a flight that ends before arrival never docks, so its reserved port becomes free again
			clearStationReservation();
			if(worldObj.provider.dimensionId == SpaceConfig.orbitDimension) freeTransitSlot();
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
		nbt.setString("route", route);
		nbt.setLong("launchTick", getLaunchTick());
		nbt.setLong("arrivalTick", getArrivalTick());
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
		setRoute(nbt.getString("route"));
		setTicks(nbt.getLong("launchTick"), nbt.getLong("arrivalTick"));
		setStackRotation(nbt.getFloat("rotation"));

		this.stationTarget = nbt.getBoolean("stationTarget");
		this.stationX = nbt.getInteger("stationX");
		this.stationZ = nbt.getInteger("stationZ");

		this.payload = new ItemStack[PAYLOAD_SLOTS];
		NBTTagList items = nbt.getTagList("items", 10);
		for(int i = 0; i < items.tagCount(); i++) {
			NBTTagCompound item = items.getCompoundTagAt(i);
			int slot = item.getByte("slot") & 255;
			if(slot < this.payload.length) this.payload[slot] = ItemStack.loadItemStackFromNBT(item);
		}

		this.crew.readFromNBT(nbt, "crew");
	}
}
