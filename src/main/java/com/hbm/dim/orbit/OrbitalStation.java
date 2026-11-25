package com.hbm.dim.orbit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Stack;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.BlockOrbitalStation;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.OrbitalMechanics.AstroMetric;
import com.hbm.dim.SolarSystem;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.handler.ThreeInts;
import com.hbm.tileentity.machine.TileEntityOrbitalStation;
import com.hbm.util.AstronomyUtil;
import com.hbm.util.BufferUtil;

import api.hbm.tile.IPropulsion;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class OrbitalStation {

	public String name = ""; // I dub thee

	public CelestialBody orbiting;
	public CelestialBody target;

	private double eclipseAmount;

	public StationState state = StationState.ORBIT;
	public int stateTimer;
	public int maxStateTimer = 100;

	public boolean hasStation = false;

	// the coordinates of the station within the dimension
	public int dX;
	public int dZ;

	public boolean hasEngines = true;
	public List<ThreeInts> errorsAt = new ArrayList<ThreeInts>();
	public int errorTimer;

	public float gravityMultiplier = 1;

	public enum StationState {
		ORBIT, // big chillin
		LEAVING, // prepare engines for transfer
		TRANSFER, // going from A to B
		ARRIVING, // spool down engines
		FTL, // infinite nyoom
	}

	public enum TravelResult {
		SUCCESS_TRANSFER,
		SUCCESS_FTL,
		ALREADY_TRAVELLING,
		ALREADY_ORBITING,
		CANNOT_TRAVEL,
	}

	private TileEntityOrbitalStation mainPort;

	private HashSet<IPropulsion> engines = new HashSet<IPropulsion>();

	public static OrbitalStation clientStation = new OrbitalStation(CelestialRegistry.kerbin());
	public static List<OrbitalStation> orbitingStations = new ArrayList<OrbitalStation>();

	public static final int STATION_SIZE = 1024; // total area for each station
	public static final int BUFFER_SIZE = 256; // size of the buffer region that drops you out of orbit (preventing seeing other stations)
	public static final int WARNING_SIZE = 32; // size of the region that warns the player about falling out of orbit

	public static final int FTL_TICKS_PER_LIGHT_YEAR = 140; // 7 seconds per lightyear
	public static final int FTL_MIN_TIME = 400; // 20 seconds, so the warp effect and sounds play out
	public static final int FTL_ARRIVE_TIME = 120; // long enough to watch the tear close and the sky swing round


	/**
	 * Space station spatial space
	 * - Stations are spread out over the orbital dimension, in restricted areas
	 * - Attempting to leave the region your station is in will cause you to fall back to the orbited planet
	 * - The current station you are near is fetched using the player's XZ coordinate
	 * - The station will determine what body is being orbited, and therefore what to show in the skybox
	 */

	// For client
	public OrbitalStation(CelestialBody orbiting) {
		this.orbiting = orbiting;
		this.target = orbiting;
	}

	// For server
	public OrbitalStation(CelestialBody orbiting, int x, int z) {
		this(orbiting);
		this.dX = x;
		this.dZ = z;
	}

	public TravelResult travelTo(World world, CelestialBody target) {
		if(state != StationState.ORBIT) return TravelResult.ALREADY_TRAVELLING; // only when at rest can we start a new journey
		if(target == orbiting) return TravelResult.ALREADY_ORBITING;
		if(!canTravel(orbiting, target)) return TravelResult.CANNOT_TRAVEL;

		boolean crossSystem = orbiting.getStar() != target.getStar();
		setState(StationState.LEAVING, getLeaveTime());
		this.target = target;
		return crossSystem ? TravelResult.SUCCESS_FTL : TravelResult.SUCCESS_TRANSFER;
	}

	public void update(World world) {
		if(!world.isRemote) {
			eclipseAmount = -1;

			if(state == StationState.LEAVING) {
				if(stateTimer > maxStateTimer) {
					if(orbiting.getStar() == target.getStar()) {
						setState(StationState.TRANSFER, getTransferTime());
					} else {
						setState(StationState.FTL, getFtlTime());
					}
				}
			} else if(state == StationState.TRANSFER || state == StationState.FTL) {
				if(stateTimer > maxStateTimer) {
					int arriveTime = getArriveTime();
					if(state == StationState.FTL) arriveTime = Math.max(arriveTime, FTL_ARRIVE_TIME);
					setState(StationState.ARRIVING, arriveTime);
					orbiting = target;
				}
			} else if(state == StationState.ARRIVING) {
				if(stateTimer > maxStateTimer) {
					setState(StationState.ORBIT, 0);
				}
			}

			OrbitalStationSavedData data = OrbitalStationSavedData.get();
			if(data != null) data.markDirty();

			hasEngines = engines.size() > 0;

			errorTimer--;
			if(errorTimer <= 0) {
				errorsAt = new ArrayList<ThreeInts>();
				errorTimer = 0;
			}
		}

		stateTimer++;
	}

	private boolean canTravel(CelestialBody from, CelestialBody to) {
		if(engines.size() == 0) return false;

		boolean crossSystem = from.getStar() != to.getStar();
		double deltaV = crossSystem ? 0 : OrbitalMechanics.getDeltaVBetween(from, to);
		int shipMass = 200_000; // Always static, to not punish building big cool stations

		float totalThrust = 0;
		if(crossSystem) {
			for(IPropulsion engine : engines) {
				if(engine.isFtlCapable()) totalThrust += engine.getThrust();
			}
			if(totalThrust <= 0) return false; // no FTL engine, no jump
		} else {
			totalThrust = getTotalThrust();
		}

		boolean canTravel = true;
		errorsAt = new ArrayList<ThreeInts>();

		for(IPropulsion engine : engines) {
			if(crossSystem && !engine.isFtlCapable()) continue; // only FTL engines take part in a jump

			float massPortion = engine.getThrust() / totalThrust;
			if(!engine.canPerformBurn(Math.round(shipMass * massPortion), deltaV)) {
				TileEntity te = engine.getTileEntity();
				canTravel = false;
				errorsAt.add(new ThreeInts(te.xCoord, te.yCoord, te.zCoord));
				errorTimer = 100;
			}
		}

		return canTravel;
	}

	private float getTotalThrust() {
		float thrust = 0;
		for(IPropulsion engine : engines) {
			thrust += engine.getThrust();
		}
		return thrust;
	}

	// Has the side effect of beginning engine burns
	private int getLeaveTime() {
		int leaveTime = 20;
		for(IPropulsion engine : engines) {
			int time = engine.startBurn();
			if(time > leaveTime) leaveTime = time;
		}
		return leaveTime;
	}

	// And this one will end engine burns
	private int getArriveTime() {
		int arriveTime = 20;
		for(IPropulsion engine : engines) {
			int time = engine.endBurn();
			if(time > arriveTime) arriveTime = time;
		}
		return arriveTime;
	}

	private int getFtlTime() {
		double lightYears = SolarSystem.getLightYearsBetweenSystems(orbiting, target);
		return Math.max(FTL_MIN_TIME, (int)Math.round(lightYears * FTL_TICKS_PER_LIGHT_YEAR));
	}

	private int getTransferTime() {
		if(mainPort == null) return -1;

		int size = calculateSize();
		double distance = OrbitalMechanics.calculateDistanceBetweenTwoBodies(mainPort.getWorldObj(), orbiting, target);
		float thrust = getTotalThrust();

		return calculateTransferTime(distance, size, thrust);
	}

	public static int calculateTransferTime(double distance, int size, float thrust) {
		return (int)(Math.log(1 + (distance * size / thrust * 100)) * 150);
	}

	public void setState(StationState state, int timeUntilNext) {
		this.state = state;
		stateTimer = 0;
		maxStateTimer = timeUntilNext;
	}

	public static void addPropulsion(IPropulsion propulsion) {
		TileEntity te = propulsion.getTileEntity();
		OrbitalStation station = getStationFromPosition(te.xCoord, te.zCoord);
		station.engines.add(propulsion);
	}

	public static void removePropulsion(IPropulsion propulsion) {
		TileEntity te = propulsion.getTileEntity();
		OrbitalStation station = getStationFromPosition(te.xCoord, te.zCoord);
		station.engines.remove(propulsion);
	}

	public void addPort(TileEntityOrbitalStation port) {
		mainPort = port;
	}

	public void removePort(TileEntityOrbitalStation port) {
		if(mainPort == port) mainPort = null;
	}

	// I can't stop pronouncing this as hors d'oeuvre
	private static final ForgeDirection[] horDir = new ForgeDirection[] { ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.EAST };

	// calculates the top down area of the station
	// super fucking fast but like, don't call it every frame
	public int calculateSize() {
		if(mainPort == null) return 0;
		World world = mainPort.getWorldObj();

		int minX, maxX;
		int minZ, maxZ;
		minX = maxX = mainPort.xCoord;
		minZ = maxZ = mainPort.zCoord;

		Stack<ThreeInts> stack = new Stack<ThreeInts>();
		stack.push(new ThreeInts(mainPort.xCoord, mainPort.yCoord, mainPort.zCoord));

		HashSet<ThreeInts> visited = new HashSet<ThreeInts>();

		while(!stack.isEmpty()) {
			ThreeInts pos = stack.pop();
			visited.add(pos);

			if(pos.x < minX) minX = pos.x;
			if(pos.x > maxX) maxX = pos.x;
			if(pos.z < minZ) minZ = pos.z;
			if(pos.z > maxZ) maxZ = pos.z;

			for(ForgeDirection dir : horDir) {
				ThreeInts nextPos = pos.getPositionAtOffset(dir);

				if(!visited.contains(nextPos) && isInStation(world, nextPos)) {
					stack.push(nextPos);
				}
			}
		}

		return (maxX - minX + 1) * (maxZ - minZ + 1);
	}

	private boolean isInStation(World world, ThreeInts pos) {
		if(world.getHeightValue(pos.x, pos.z) > 1) return true;
		return Math.abs(pos.x - mainPort.xCoord) < 5 && Math.abs(pos.z - mainPort.zCoord) < 5; // minimum station size
	}

	// the wipe plays during the leave burn, not the jump
	public boolean isWarpingIn() {
		return state == StationState.LEAVING && orbiting.getStar() != target.getStar();
	}

	public boolean isWarping() {
		return state == StationState.FTL || isWarpingIn();
	}

	public double getUnscaledProgress(float partialTicks) {
		if(state == StationState.ORBIT) return 0;
		return MathHelper.clamp_double(((double)stateTimer + partialTicks) / (double)maxStateTimer, 0, 1);
	}

	public double getTransferProgress(float partialTicks) {
		if(state != StationState.TRANSFER) return 0;
		return easeInOutCirc(getUnscaledProgress(partialTicks));
	}

	public double getStarDistanceKm(World world, float partialTicks) {
		double distanceKm = OrbitalMechanics.calculateDistanceFromStar(world, orbiting);

		double progress = getTransferProgress(partialTicks);
		if(progress > 0 && target != null) {
			double targetKm = OrbitalMechanics.calculateDistanceFromStar(world, target);
			distanceKm = distanceKm + (targetKm - distanceKm) * progress;
		}

		return distanceKm;
	}

	/** Blends the eclipse factor towards full darkening while the warp is active. */
	public double getWarpEclipseAmount(double eclipse, float partialTicks) {
		if(!isWarping()) return eclipse;
		double warp = getUnscaledProgress(partialTicks);
		return eclipse + (1 - eclipse) * warp;
	}

	public double getEclipseAmount(World world) {
		if(eclipseAmount > -1) return eclipseAmount;
		if(world == null || orbiting == null || target == null) return 0;
		if(state == StationState.FTL) {
			eclipseAmount = 1;
			return eclipseAmount;
		}

		double progress = getTransferProgress(0);

		List<AstroMetric> metrics = new ArrayList<AstroMetric>();
		OrbitalMechanics.AstroPosition observer = new OrbitalMechanics.AstroPosition();

		if(state == StationState.ORBIT) {
			double altitude = OrbitalMechanics.getOrbitalAltitude(orbiting);
			OrbitalMechanics.calculateMetricsFromSatellite(world, 0, orbiting, altitude, metrics, observer);
		} else {
			double fromAlt = OrbitalMechanics.getOrbitalAltitude(orbiting);
			double toAlt = OrbitalMechanics.getOrbitalAltitude(target);
			OrbitalMechanics.calculateMetricsBetweenSatelliteOrbits(world, 0, orbiting, target, fromAlt, toAlt, progress, metrics, observer);
		}

		double sunSize = OrbitalMechanics.calculateSunSize(orbiting, observer.length());

		eclipseAmount = getWarpEclipseAmount(OrbitalMechanics.getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_ORBIT), 0);

		return eclipseAmount;
	}

	private double easeInOutCirc(double t) {
		return t < 0.5
			? (1 - Math.sqrt(1 - Math.pow(2 * t, 3))) / 2
			: (Math.sqrt(1 - Math.pow(-2 * t + 2, 3)) + 1) / 2;
	}

	// Finds a space station for a given set of coordinates
	public static OrbitalStation getStationFromPosition(int x, int z) {
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return new OrbitalStation(CelestialRegistry.kerbin());

		OrbitalStation station = data.getStationFromPosition(x, z);

		// Fallback for when a station doesn't exist (should only occur when using debug wand!)
		if(station == null) {
			station = data.addStation(MathHelper.floor_float((float)x / STATION_SIZE), MathHelper.floor_float((float)z / STATION_SIZE), CelestialRegistry.kerbin());
		}

		return station;
	}

	/** The dimension of the orbited body, or the overworld when that body has no world of its own. */
	public int getSurfaceDimension() {
		if(orbiting != null && CelestialRegistry.getBody(orbiting.dimensionId) == orbiting) return orbiting.dimensionId;
		return 0;
	}

	public static OrbitalStation getStation(int x, int z) {
		return getStationFromPosition(x * STATION_SIZE, z * STATION_SIZE);
	}

	public void serialize(ByteBuf buf) {
		buf.writeInt(CelestialRegistry.netIdOf(orbiting));
		buf.writeInt(CelestialRegistry.netIdOf(target));
		buf.writeInt(state.ordinal());
		buf.writeInt(stateTimer);
		buf.writeInt(maxStateTimer);
		buf.writeBoolean(hasEngines);
		buf.writeFloat(gravityMultiplier);

		BufferUtil.writeString(buf, name);

		buf.writeInt(errorsAt.size());
		for(ThreeInts error : errorsAt) {
			buf.writeInt(error.x);
			buf.writeInt(error.y);
			buf.writeInt(error.z);
		}
	}

	public static OrbitalStation deserialize(ByteBuf buf) {
		OrbitalStation station = new OrbitalStation(readBody(buf.readInt()));
		station.target = readBody(buf.readInt());
		station.state = StationState.values()[buf.readInt()];
		station.stateTimer = buf.readInt();
		station.maxStateTimer = buf.readInt();
		station.hasEngines = buf.readBoolean();
		station.gravityMultiplier = buf.readFloat();

		station.name = BufferUtil.readString(buf);

		station.errorsAt = new ArrayList<ThreeInts>();
		int count = buf.readInt();
		for(int i = 0; i < count; i++) {
			int x = buf.readInt();
			int y = buf.readInt();
			int z = buf.readInt();

			station.errorsAt.add(new ThreeInts(x, y, z));
		}
		return station;
	}

	private static CelestialBody readBody(int netId) {
		CelestialBody body = CelestialRegistry.byNetId(netId);
		return body != null ? body : CelestialRegistry.kerbin();
	}

	public static void spawn(World world, int x, int z) {
		int y = 127;
		if(world.getBlock(x, y, z) == ModBlocks.orbital_station) return;

		BlockOrbitalStation block = (BlockOrbitalStation) ModBlocks.orbital_station;

		BlockDummyable.safeRem = true;
		world.setBlock(x, y, z, block, 12, 3);
		block.fillSpace(world, x, y, z, ForgeDirection.NORTH, 0);
		BlockDummyable.safeRem = false;
	}

	// Gravity inside the orbit dimension, as dictated by the station the entity is in.
	// Artificial gravity only acts inside the station's sealed atmosphere, open space stays weightless.
	public static float getGravity(EntityLivingBase entity) {
		if(!HbmLivingProps.isInAtmosphere(entity)) return 0;

		OrbitalStation station = entity.worldObj.isRemote
			? clientStation
			: getStationFromPosition((int) entity.posX, (int) entity.posZ);

		float gravity = AstronomyUtil.STANDARD_GRAVITY * station.gravityMultiplier;
		if(gravity < 0.2) return 0;
		return gravity;
	}
	// Mark the station as travelable
	public static void addStation(int x, int z, CelestialBody body) {
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return;

		OrbitalStation station = data.getStationFromPosition(x * STATION_SIZE, z * STATION_SIZE);

		if(station == null) {
			station = data.addStation(x, z, body);
		}

		station.orbiting = station.target = body;
		station.hasStation = true;
	}

}
