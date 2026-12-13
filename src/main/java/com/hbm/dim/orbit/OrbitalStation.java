package com.hbm.dim.orbit;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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

	public int freq = 0; // satellite ID, 0 = none
	public boolean dockOccupied = false; // a crew vehicle is docked or on its way
	public boolean moduleDocked = false; // the docked crew module is held by the port clamps

	// the coordinates of the station within the dimension
	public int dX;
	public int dZ;

	public boolean hasEngines = true;
	// Replaced by engine/update threads, read by render and overlay threads; volatile so readers see a complete list.
	public volatile List<ThreeInts> errorsAt = new ArrayList<ThreeInts>();
	public int errorTimer;

	public float gravityMultiplier = 1;

	public enum StationState {
		ORBIT, // big chillin
		LEAVING, // prepare engines for transfer
		ARRIVING, // spool down engines
		FTL, // infinite nyoom
	}

	public enum TravelResult {
		SUCCESS_FTL,
		SAME_SYSTEM,
		ALREADY_TRAVELLING,
		ALREADY_ORBITING,
		CANNOT_TRAVEL,
	}

	// Changed by engine tile entities from world threads, iterated by station updates and jumps.
	private final Set<IPropulsion> engines = ConcurrentHashMap.newKeySet();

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
		if(target.getStar() == orbiting.getStar()) return TravelResult.SAME_SYSTEM;
		if(!canTravel()) return TravelResult.CANNOT_TRAVEL;

		setState(StationState.LEAVING, getLeaveTime());
		this.target = target;
		return TravelResult.SUCCESS_FTL;
	}

	public void update(World world) {
		if(!world.isRemote) {
			eclipseAmount = -1;

			if(state == StationState.LEAVING) {
				if(stateTimer > maxStateTimer) {
					setState(StationState.FTL, getFtlTime());
				}
			} else if(state == StationState.FTL) {
				if(stateTimer > maxStateTimer) {
					int arriveTime = Math.max(getArriveTime(), FTL_ARRIVE_TIME);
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

	private boolean canTravel() {
		if(engines.size() == 0) return false;

		int shipMass = 200_000; // Always static, to not punish building big cool stations

		float totalThrust = 0;
		for(IPropulsion engine : engines) {
			if(engine.isFtlCapable()) totalThrust += engine.getThrust();
		}
		if(totalThrust <= 0) return false; // no FTL engine, no jump

		boolean canTravel = true;
		List<ThreeInts> errors = new ArrayList<ThreeInts>();

		for(IPropulsion engine : engines) {
			if(!engine.isFtlCapable()) continue; // only FTL engines take part in a jump

			float massPortion = engine.getThrust() / totalThrust;
			if(!engine.canPerformBurn(Math.round(shipMass * massPortion))) {
				TileEntity te = engine.getTileEntity();
				canTravel = false;
				errors.add(new ThreeInts(te.xCoord, te.yCoord, te.zCoord));
				errorTimer = 100;
			}
		}

		errorsAt = errors;

		return canTravel;
	}

	// Has the side effect of beginning engine burns
	private int getLeaveTime() {
		int leaveTime = 10;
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

	// the wipe plays during the leave burn, not the jump
	public boolean isWarpingIn() {
		return state == StationState.LEAVING;
	}

	public boolean isWarping() {
		return state == StationState.FTL || isWarpingIn();
	}

	public double getUnscaledProgress(float partialTicks) {
		if(state == StationState.ORBIT) return 0;
		return MathHelper.clamp_double(((double)stateTimer + partialTicks) / (double)maxStateTimer, 0, 1);
	}

	public double getStarDistanceKm(World world) {
		return OrbitalMechanics.calculateDistanceFromStar(world, orbiting);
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

		List<AstroMetric> metrics = new ArrayList<AstroMetric>();
		OrbitalMechanics.AstroPosition observer = new OrbitalMechanics.AstroPosition();

		double altitude = OrbitalMechanics.getOrbitalAltitude(orbiting);
		OrbitalMechanics.calculateMetricsFromSatellite(world, 0, orbiting, altitude, metrics, observer);

		double sunSize = OrbitalMechanics.calculateSunSize(orbiting, observer.length());
		double sunInclination = OrbitalMechanics.getApparentInclinationDegrees(observer, new OrbitalMechanics.AstroPosition());

		eclipseAmount = getWarpEclipseAmount(OrbitalMechanics.getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_ORBIT, orbiting, sunInclination, world.getWorldTime()), 0);

		return eclipseAmount;
	}

	// Mirrors the orbit transforms in SkyTargets to test the distant star against the orbited body's disk.
	public boolean hidesDistantStar(World world, SolarSystem.DistantStar distant) {
		if(orbiting == null) return false;

		List<AstroMetric> metrics = new ArrayList<AstroMetric>();
		OrbitalMechanics.AstroPosition observer = new OrbitalMechanics.AstroPosition();

		double altitude = OrbitalMechanics.getOrbitalAltitude(orbiting);
		OrbitalMechanics.calculateMetricsFromSatellite(world, 0, orbiting, altitude, metrics, observer);

		AstroMetric planet = null;
		for(AstroMetric metric : metrics) {
			if(metric.body == orbiting) { planet = metric; break; }
		}
		if(planet == null) return false;

		double[] star = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateZ(star, distant.roll);
		SolarSystem.rotateX(star, distant.pitch);
		SolarSystem.rotateX(star, Math.toDegrees(Math.atan2(-observer.y, -observer.x)));

		double[] body = { 0.0D, 1.0D, 0.0D };
		SolarSystem.rotateY(body, 90.0D);
		SolarSystem.rotateZ(body, planet.inclination);
		SolarSystem.rotateX(body, planet.angle);

		double dot = star[0] * body[0] + star[1] * body[1] + star[2] * body[2];
		double angle = Math.acos(MathHelper.clamp_double(dot, -1.0D, 1.0D));
		double size = MathHelper.clamp_double(planet.apparentSize, 0, SolarSystem.MAX_APPARENT_SIZE_ORBIT);
		double radius = Math.atan(size / SolarSystem.SKY_DISTANCE);

		return angle < radius;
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

	/** Whether this launched station orbits the given body. */
	public boolean orbits(CelestialBody body) {
		return hasStation && orbiting != null && body != null && orbiting.id.equals(body.id);
	}

	public void serialize(ByteBuf buf) {
		buf.writeInt(CelestialRegistry.netIdOf(orbiting));
		buf.writeInt(CelestialRegistry.netIdOf(target));
		buf.writeInt(state.ordinal());
		buf.writeInt(stateTimer);
		buf.writeInt(maxStateTimer);
		buf.writeBoolean(hasEngines);
		buf.writeFloat(gravityMultiplier);
		buf.writeInt(freq);
		buf.writeBoolean(dockOccupied);
		buf.writeBoolean(moduleDocked);

		BufferUtil.writeString(buf, name);

		List<ThreeInts> errors = errorsAt;
		buf.writeInt(errors.size());
		for(ThreeInts error : errors) {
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
		station.freq = buf.readInt();
		station.dockOccupied = buf.readBoolean();
		station.moduleDocked = buf.readBoolean();

		station.name = BufferUtil.readString(buf);

		int count = buf.readInt();
		List<ThreeInts> errors = new ArrayList<ThreeInts>();
		for(int i = 0; i < count; i++) {
			int x = buf.readInt();
			int y = buf.readInt();
			int z = buf.readInt();

			errors.add(new ThreeInts(x, y, z));
		}
		station.errorsAt = errors;
		return station;
	}

	private static CelestialBody readBody(int netId) {
		CelestialBody body = CelestialRegistry.byNetId(netId);
		return body != null ? body : CelestialRegistry.kerbin();
	}

	/** The block position of a command module docked to the station: the station centre, one block below the port core. */
	public static int[] getDockPos(OrbitalStation station) {
		return new int[] {
			station.dX * STATION_SIZE + STATION_SIZE / 2,
			126, // Y of the block a docked command module occupies, directly below the port core at y 127
			station.dZ * STATION_SIZE + STATION_SIZE / 2
		};
	}

	public static void spawn(World world, int x, int z) {
		int y = 127;

		// COMPAT(Hodgepodge): preventEntityChunkLoading hands out an empty chunk for ungenerated chunks during the tick, which swallows the station; loadChunk is not guarded
		for(int cx = (x - 2) >> 4; cx <= (x + 2) >> 4; cx++) {
			for(int cz = (z - 2) >> 4; cz <= (z + 2) >> 4; cz++) {
				world.getChunkProvider().loadChunk(cx, cz);
			}
		}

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

	/** Creates a launched station around a body. Server-side only. */
	public static OrbitalStation create(CelestialBody body, String name, int freq) {
		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return null;

		OrbitalStation station = data.addStation(body);
		station.orbiting = station.target = body;
		station.setState(StationState.ORBIT, 0);
		station.hasStation = true;
		station.name = name;
		station.freq = freq;
		data.markDirty();

		return station;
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
