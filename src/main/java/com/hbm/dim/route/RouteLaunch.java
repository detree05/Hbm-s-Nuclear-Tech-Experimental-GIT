package com.hbm.dim.route;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.items.ISatChip;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.saveddata.RouteTransitSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.saveddata.satellites.SatelliteLunarMiner;
import com.hbm.saveddata.satellites.XSatelliteRegistry;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

/**
 * Server-side glue between a written route plate and a launch. Shared by every pad
 * and rocket that can carry a satellite.
 */
public final class RouteLaunch {

	private static final String ERROR_PLATE = "route.error.plate";
	private static final String ERROR_PLATE_START = "route.error.plate_start";
	private static final String ERROR_PLATE_EXPIRED = "route.error.plate_expired";
	private static final String ERROR_PLATE_WAITING = "route.error.plate_waiting";
	private static final String ERROR_DELTA_V = "route.error.delta_v";
	private static final String ERROR_WORLD_BELOW = "route.error.world_below";
	private static final String ERROR_LUNAR_MINER = "route.error.lunar_miner";
	private static final String ERROR_FREQUENCY = "route.error.frequency";

	private RouteLaunch() { }

	/**
	 * Validates a plate before launch.
	 * @return {@code null} when the route can be flown, otherwise a lang key describing why not.
	 */
	public static String check(World padWorld, ItemStack plate, ItemStack satellite, int maxDeltaV) {
		if(plate == null || !(plate.getItem() instanceof ItemRoutePlate) || !ItemRoutePlate.isWritten(plate)) {
			return ERROR_PLATE;
		}

		long nowTick = nowTick(padWorld);

		CelestialBody padBody = CelestialRegistry.getBody(padWorld);
		CelestialBody from = ItemRoutePlate.getFrom(plate);
		if(padBody == null || from == null || !from.id.equals(padBody.id)) {
			return ERROR_PLATE_START;
		}

		if(!ItemRoutePlate.isSameBody(plate)) {
			if(ItemRoutePlate.isExpired(plate, nowTick)) return ERROR_PLATE_EXPIRED;
			if(nowTick < ItemRoutePlate.getDepartTick(plate)) return ERROR_PLATE_WAITING;
		}

		if(ItemRoutePlate.getDeltaV(plate) > maxDeltaV) return ERROR_DELTA_V;

		CelestialBody target = ItemRoutePlate.getTarget(plate);
		if(target == null) return ERROR_PLATE;

		SatelliteBase sat = XSatelliteRegistry.createFromItem(satellite);

		if(sat instanceof SatelliteLunarMiner && !"mun".equals(target.id)) return ERROR_LUNAR_MINER;

		if(target.dimensionId == CelestialBody.NO_DIMENSION) {
			if(sat != null && sat.needsWorldBelow()) return ERROR_WORLD_BELOW;
		}

		// only an already loaded destination is checked: this runs every tick and must not keep the target dimension loaded
		World destination = target.dimensionId == CelestialBody.NO_DIMENSION ? padWorld : DimensionManager.getWorld(target.dimensionId);
		if(destination != null) {
			SatelliteBase existing = SatelliteSavedData.getData(destination).getSatFromFreq(ISatChip.getFreqS(satellite));
			if(existing != null && !existing.servesBody(target.id)) return ERROR_FREQUENCY;
		}

		return null;
	}

	/** Full fuel requirement for the route, in mB. */
	public static int routeFuel(ItemStack plate, int tank, int maxDeltaV) {
		double deltaV = ItemRoutePlate.getDeltaV(plate);
		int fuel = (int) Math.round(deltaV * tank / maxDeltaV);
		return Math.min(fuel, tank);
	}

	/** Turns a launched satellite into an orbiting one, or queues it for its arrival tick. */
	public static void deliver(World launchWorld, ItemStack satellite, ItemStack plate, double x, double y, double z) {
		if(launchWorld == null || launchWorld.isRemote || satellite == null) return;
		if(plate == null || !(plate.getItem() instanceof ItemRoutePlate) || !ItemRoutePlate.isWritten(plate)) return;

		CelestialBody target = ItemRoutePlate.getTarget(plate);
		if(target == null) return;

		long flight = ItemRoutePlate.getFlightTicks(plate);

		// a pad may launch up to the plate's tolerance after the departure moment
		long arrivalTick = Math.max(nowTick(launchWorld), ItemRoutePlate.getDepartTick(plate)) + flight;
		RouteTransitSavedData.get().addFlight(satellite, launchWorld.provider.dimensionId, target.id, arrivalTick, x, y, z);
	}

	/** Puts an arrived satellite into the target body's world, or into the launch world when the body has no dimension. */
	public static void arrive(World launchWorld, ItemStack satellite, CelestialBody target, double x, double y, double z) {
		World orbitWorld = destinationWorld(launchWorld, target);
		if(orbitWorld == null) return;

		XSatelliteRegistry.orbit(orbitWorld, satellite, ISatChip.getFreqS(satellite), x, y, z, target.id);
	}

	private static World destinationWorld(World launchWorld, CelestialBody target) {
		if(target.dimensionId == CelestialBody.NO_DIMENSION) return launchWorld;

		WorldServer targetWorld = DimensionManager.getWorld(target.dimensionId);

		if(targetWorld == null) {
			DimensionManager.initDimension(target.dimensionId);
			targetWorld = DimensionManager.getWorld(target.dimensionId);
		}

		return targetWorld;
	}

	/** Current celestial tick of the server clock. */
	public static long nowTick(World world) {
		return (long)OrbitalMechanics.getCelestialTicks(world, 0F);
	}
}
