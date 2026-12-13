package com.hbm.dim.route;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.machine.ItemStarFuelPayload;
import com.hbm.saveddata.LagrangeLaserSavedData;
import com.hbm.saveddata.RouteTransitSavedData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.StarRingsSavedData;
import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.saveddata.satellites.SatelliteConstellation;
import com.hbm.saveddata.satellites.SatelliteLunarMiner;
import com.hbm.saveddata.satellites.XSatelliteRegistry;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

/**
 * Server-side glue between a written route plate and a launch. Shared by every pad
 * and rocket that can carry a satellite.
 */
public final class RouteLaunch {

	public static final String ERROR_PLATE = "route.error.plate";
	private static final String ERROR_PLATE_START = "route.error.plate_start";
	private static final String ERROR_DELTA_V = "route.error.delta_v";
	private static final String ERROR_WORLD_BELOW = "route.error.world_below";
	public static final String ERROR_LUNAR_MINER = "route.error.lunar_miner";
	private static final String ERROR_GERALD_TARGET = "route.error.gerald_target";
	private static final String ERROR_LAGRANGE_TAKEN = "route.error.lagrange_taken";
	private static final String ERROR_STAR_ROCKET = "route.error.star_rocket";
	private static final String ERROR_STAR_PAYLOAD = "route.error.star_payload";
	private static final String ERROR_STAR_ONLY = "route.error.star_only";
	private static final String ERROR_STAR_TAKEN = "route.error.star_taken";
	private static final String ERROR_STAR_COMPLETE = "route.error.star_complete";
	private static final String ERROR_STAR_UNFINISHED = "route.error.star_unfinished";
	private static final String ERROR_STAR_FUEL = "route.error.star_fuel";
	private static final String ERROR_STAR_NEW = "route.error.star_new";
	private static final String ERROR_STAR_LIT = "route.error.star_lit";
	private static final String ERROR_FREQUENCY = "route.error.frequency";
	public static final String ERROR_NO_SURFACE = "route.error.no_surface";
	public static final String ERROR_STATION_ORBIT = "route.error.station_orbit";
	private static final String ERROR_STATION_MISSING = "route.error.station_missing";
	private static final String ERROR_STATION_OCCUPIED = "route.error.station_occupied";

	private RouteLaunch() { }

	/**
	 * Validates a plate before launch.
	 * @return {@code null} when the route can be flown, otherwise a lang key describing why not.
	 */
	public static String check(World padWorld, ItemStack plate, ItemStack satellite, int maxDeltaV, boolean starRocket) {
		return check(padWorld, plate, new ItemStack[] { satellite }, maxDeltaV, starRocket);
	}

	/**
	 * Validates a plate for a whole batch. Every satellite is checked against the
	 * destination's orbiting satellites independently.
	 */
	public static String check(World padWorld, ItemStack plate, ItemStack[] satellites, int maxDeltaV, boolean starRocket) {
		String error = checkPlate(padWorld, plate);
		if(error != null) return error;

		if(ItemRoutePlate.getDeltaV(plate) > maxDeltaV) return ERROR_DELTA_V;

		CelestialBody target = ItemRoutePlate.getTarget(plate);
		String starKey = ItemRoutePlate.getStarKey(plate);

		// an artificial sun and Kerbol are star routes as well, and only the Lambda-98F flies there with star payloads
		if(ItemRoutePlate.isArtificial(plate) || target.parent == null) {
			if(!starRocket) return ERROR_STAR_ROCKET;

			List<ItemStack> inFlight = RouteTransitSavedData.get().starPayloads(starKey);

			if(StarRingsSavedData.NEW_ARTIFICIAL.equals(starKey)) {
				StarRingsSavedData data = StarRingsSavedData.get();

				for(ItemStack satellite : satellites) {
					if(satellite == null) continue;
					if(satellite.getItem() != ModItems.dfc_core) return ERROR_STAR_NEW;
					int frequency = ISatChip.getFreqS(satellite);
					if(!data.canLight(frequency)) return ERROR_STAR_LIT;
					if(hasInFlight(inFlight, ModItems.dfc_core, frequency)) return ERROR_STAR_LIT;
				}

				return null;
			}

			for(ItemStack satellite : satellites) {
				if(satellite == null) continue;
				String starError = checkStarPayload(starKey, satellite, inFlight);
				if(starError != null) return starError;
			}

			return null;
		}

		// only an already loaded destination is checked: this runs every tick and must not keep the target dimension loaded
		World destination = target.dimensionId == CelestialBody.NO_DIMENSION ? padWorld : DimensionManager.getWorld(target.dimensionId);
		SatelliteSavedData destinationData = destination == null ? null : SatelliteSavedData.getData(destination);

		for(ItemStack satellite : satellites) {
			if(satellite == null) continue;

			// star payloads only fly to a star
			if(satellite.getItem() == ModItems.star_ring_payload || satellite.getItem() == ModItems.star_fuel_payload || satellite.getItem() == ModItems.dfc_core) return ERROR_STAR_ONLY;

			// an orbital station module can only be deployed into Kerbin or Mun orbit, from any departure body
			if(satellite.getItem() == ModItems.orbital_station_module) {
				if(!"kerbin".equals(target.id) && !"mun".equals(target.id)) return ERROR_STATION_ORBIT;
				continue;
			}

			// Gerald builds a Lagrange laser at a valid point instead of orbiting
			if(satellite.getItem() == ModItems.sat_gerald) {
				if(!LagrangeLaserSavedData.isPoint(target.id)) return ERROR_GERALD_TARGET;
				if(LagrangeLaserSavedData.get().has(ISatChip.getFreqS(satellite), target.id)) return ERROR_LAGRANGE_TAKEN;
				continue;
			}

			SatelliteBase sat = XSatelliteRegistry.createFromItem(satellite);

			if(sat instanceof SatelliteLunarMiner && !"mun".equals(target.id)) return ERROR_LUNAR_MINER;

			if(target.dimensionId == CelestialBody.NO_DIMENSION) {
				if(sat != null && sat.needsWorldBelow()) return ERROR_WORLD_BELOW;
			}

			int frequency = ISatChip.getFreqS(satellite);
			SatelliteBase existing = destinationData == null ? null : destinationData.getSatFromFreq(frequency);

			if(existing != null && !existing.servesBody(target.id)) {
				boolean relayJoinsConstellation = existing instanceof SatelliteConstellation && XSatelliteRegistry.getRelayType(satellite) != SatelliteSavedData.SLOT_EMPTY;
				if(!relayJoinsConstellation) return ERROR_FREQUENCY;
			}
		}

		return null;
	}

	private static boolean hasInFlight(List<ItemStack> payloads, Item item, int frequency) {
		for(ItemStack payload : payloads) {
			if(payload.getItem() == item && ISatChip.getFreqS(payload) == frequency) return true;
		}
		return false;
	}

	/** Validates one payload for a star target. @return {@code null} when it can be delivered, otherwise a lang key. */
	private static String checkStarPayload(String key, ItemStack payload, List<ItemStack> inFlight) {
		StarRingsSavedData data = StarRingsSavedData.get();
		int frequency = ISatChip.getFreqS(payload);

		if(payload.getItem() != ModItems.star_ring_payload && payload.getItem() != ModItems.star_fuel_payload) return ERROR_STAR_PAYLOAD;

		// a frequency that lit its own sun cannot also start building Kerbol's rings
		if(StarRingsSavedData.KERBOL.equals(key) && payload.getItem() == ModItems.star_ring_payload) {
			String owner = data.getOwnedKey(frequency);
			if(owner != null && StarRingsSavedData.isArtificial(owner)) return ERROR_STAR_LIT;
			if(hasInFlight(RouteTransitSavedData.get().starPayloads(StarRingsSavedData.NEW_ARTIFICIAL), ModItems.dfc_core, frequency)) return ERROR_STAR_LIT;
		}

		if(!data.canUse(key, frequency)) return ERROR_STAR_TAKEN;

		StarRingsSavedData.Star existing = data.get(key);
		if(payload.getItem() == ModItems.star_ring_payload) {
			int pending = 0;
			for(ItemStack queued : inFlight) {
				if(queued.getItem() != ModItems.star_ring_payload) continue;
				if(ISatChip.getFreqS(queued) != frequency) {
					if(existing == null) return ERROR_STAR_TAKEN;
					continue;
				}
				pending += StarRingsSavedData.SECTIONS_PER_PAYLOAD;
			}

			int sections = existing == null ? 0 : existing.sections;
			if(sections + pending >= StarRingsSavedData.SECTIONS) return ERROR_STAR_COMPLETE;
			return null;
		}

		if(existing == null || !existing.isComplete()) return ERROR_STAR_UNFINISHED;

		List<FluidType> pending = new ArrayList<FluidType>();
		for(ItemStack queued : inFlight) {
			if(queued.getItem() == ModItems.star_fuel_payload && ISatChip.getFreqS(queued) == frequency) {
				pending.add(ItemStarFuelPayload.getFuel(queued));
			}
		}
		if(!data.canAcceptFuel(key, frequency, ItemStarFuelPayload.getFuel(payload), pending)) return ERROR_STAR_FUEL;
		return null;
	}

	/**
	 * Validates a plate for a crew flight: the plate itself, a target the crew can land on and the route plus
	 * the capsule descent within the rocket's delta-v. There are no satellites to check.
	 * @return {@code null} when the route can be flown, otherwise a lang key describing why not.
	 */
	public static String checkCrew(World padWorld, ItemStack plate, int maxDeltaV) {
		String error = checkPlate(padWorld, plate);
		if(error != null) return error;

		CelestialBody target = ItemRoutePlate.getTarget(plate);
		boolean stationTarget = ItemRoutePlate.hasStation(plate);

		if(stationTarget) {
			OrbitalStationSavedData data = OrbitalStationSavedData.get();
			OrbitalStation station = data == null ? null : data.getStationAt(ItemRoutePlate.getStationX(plate), ItemRoutePlate.getStationZ(plate));

			if(station == null || !station.orbits(target)) {
				return ERROR_STATION_MISSING;
			}

			if(station.dockOccupied) return ERROR_STATION_OCCUPIED;
		} else if(target.gasGiant || target.blackHole || target.asteroid || target.dimensionId == CelestialBody.NO_DIMENSION || ItemRoutePlate.isSameBody(plate)) {
			return ERROR_NO_SURFACE;
		}

		if(crewDeltaV(plate) > maxDeltaV) return ERROR_DELTA_V;

		return null;
	}

	/** Validates the plate itself. @return {@code null} when usable, otherwise a lang key. */
	private static String checkPlate(World padWorld, ItemStack plate) {
		if(plate == null || !(plate.getItem() instanceof ItemRoutePlate) || !ItemRoutePlate.isWritten(plate)) {
			return ERROR_PLATE;
		}

		CelestialBody padBody = CelestialRegistry.getBody(padWorld);
		CelestialBody from = ItemRoutePlate.getFrom(plate);
		if(padBody == null || from == null || !from.id.equals(padBody.id)) {
			return ERROR_PLATE_START;
		}

		if(ItemRoutePlate.getTarget(plate) == null) return ERROR_PLATE;

		return null;
	}

	/** Current pressure of a body's atmosphere in atm; the default trait is used while its world is not loaded. */
	private static double getTargetPressure(CelestialBody target) {
		World world = target.dimensionId == CelestialBody.NO_DIMENSION ? null : DimensionManager.getWorld(target.dimensionId);

		CBT_Atmosphere atmosphere = world != null
			? CelestialState.getTrait(world, target, CBT_Atmosphere.class)
			: target.getDefaultTrait(CBT_Atmosphere.class);

		return atmosphere == null ? 0 : atmosphere.getPressure();
	}

	/** Route delta-v plus the capsule descent at the target, in m/s. */
	private static double crewDeltaV(ItemStack plate) {
		CelestialBody target = ItemRoutePlate.getTarget(plate);
		double deltaV = ItemRoutePlate.getDeltaV(plate);

		// a station docking only flies the route, there is no descent to budget for
		if(ItemRoutePlate.hasStation(plate)) return deltaV;

		return target == null ? deltaV : deltaV + RouteMath.landingDeltaV(target, getTargetPressure(target));
	}

	/** Full fuel requirement for the route, in mB. */
	public static int routeFuel(ItemStack plate, int tank, int maxDeltaV) {
		return fuelForDeltaV(ItemRoutePlate.getDeltaV(plate), tank, maxDeltaV);
	}

	/** Full fuel requirement for a crew route including the capsule descent, in mB. */
	public static int crewRouteFuel(ItemStack plate, int tank, int maxDeltaV) {
		return fuelForDeltaV(crewDeltaV(plate), tank, maxDeltaV);
	}

	private static int fuelForDeltaV(double deltaV, int tank, int maxDeltaV) {
		return Math.min((int) Math.round(deltaV * tank / maxDeltaV), tank);
	}

	/** Turns a launched batch of satellites into orbiting ones, or queues them for their arrival tick. */
	public static void deliver(World launchWorld, List<ItemStack> satellites, ItemStack rocket, ItemStack plate, double x, double y, double z) {
		if(launchWorld == null || launchWorld.isRemote || satellites.isEmpty()) return;
		if(plate == null || !(plate.getItem() instanceof ItemRoutePlate) || !ItemRoutePlate.isWritten(plate)) return;

		CelestialBody target = ItemRoutePlate.getTarget(plate);
		if(target == null) return;

		long flight = ItemRoutePlate.getFlightTicks(plate);

		long launchTick = nowTick(launchWorld);
		long arrivalTick = launchTick + flight;
		RouteTransitSavedData.get().addFlight(satellites, rocket, plate, launchTick, launchWorld.provider.dimensionId, target.id, arrivalTick, x, y, z);
	}

	/** Puts an arrived satellite into the target body's world, or into the launch world when the body has no dimension. */
	public static void arrive(World launchWorld, ItemStack satellite, CelestialBody target, String starKey, double x, double y, double z) {
		if(satellite.getItem() == ModItems.dfc_core) {
			StarRingsSavedData.get().light(ISatChip.getFreqS(satellite));
			return;
		}

		if(satellite.getItem() == ModItems.star_ring_payload) {
			StarRingsSavedData.get().addSections(starKey, ISatChip.getFreqS(satellite), StarRingsSavedData.SECTIONS_PER_PAYLOAD);
			return;
		}

		if(satellite.getItem() == ModItems.star_fuel_payload) {
			StarRingsSavedData.get().addFuel(starKey, ISatChip.getFreqS(satellite), ItemStarFuelPayload.getFuel(satellite), StarRingsSavedData.FUEL_PER_PAYLOAD);
			return;
		}

		if(satellite.getItem() == ModItems.sat_gerald) {
			LagrangeLaserSavedData.get().startBuild(ISatChip.getFreqS(satellite), target.id);
			return;
		}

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
