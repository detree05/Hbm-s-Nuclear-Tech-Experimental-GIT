package com.hbm.dim;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.main.MainRegistry;

import net.minecraft.world.World;

/**
 * Registry of all defined celestial bodies.
 *
 * Bodies are ordered by registration (depth first, starting at the star), and the index in
 * that order is the body's network id. New bodies may only be appended in later stages.
 */
public class CelestialRegistry {

	private static final LinkedHashMap<String, CelestialBody> bodies = new LinkedHashMap<String, CelestialBody>();
	private static final List<CelestialBody> order = new ArrayList<CelestialBody>();
	private static final Map<Integer, CelestialBody> byNetId = new HashMap<Integer, CelestialBody>();
	private static final Map<CelestialBody, Integer> netIds = new IdentityHashMap<CelestialBody, Integer>();
	private static final Map<Integer, CelestialBody> byDimension = new HashMap<Integer, CelestialBody>();

	private CelestialRegistry() { }

	public static void register(CelestialBody root) {
		if(root == null) throw new IllegalArgumentException("Cannot register a null celestial body");

		registerRecursive(root);

		for(CelestialBody body : order) {
			if(body.getTidalLockId() == null) continue;
			if(!bodies.containsKey(body.getTidalLockId())) {
				MainRegistry.logger.warn("Celestial body '" + body.id + "' is tidally locked to unknown body '" + body.getTidalLockId() + "'");
			}
			body.resolveTidalLock(bodies);
		}
	}

	private static void registerRecursive(CelestialBody body) {
		if(bodies.containsKey(body.id)) throw new IllegalStateException("Duplicate celestial body id '" + body.id + "'");

		int netId = order.size();
		bodies.put(body.id, body);
		order.add(body);
		byNetId.put(netId, body);
		netIds.put(body, netId);

		if(body.dimensionId != CelestialBody.NO_DIMENSION) {
			CelestialBody existing = byDimension.put(body.dimensionId, body);
			if(existing != null) throw new IllegalStateException("Dimension " + body.dimensionId + " is used by both '" + existing.id + "' and '" + body.id + "'");
		}

		for(CelestialBody satellite : body.satellites) {
			registerRecursive(satellite);
		}
	}

	public static CelestialBody byId(String id) {
		return bodies.get(id);
	}

	public static CelestialBody byNetId(int netId) {
		return byNetId.get(netId);
	}

	public static int netIdOf(CelestialBody body) {
		Integer netId = netIds.get(body);
		return netId != null ? netId : -1;
	}

	public static List<CelestialBody> all() {
		return Collections.unmodifiableList(order);
	}

	/** Returns the body for this world's dimension, or {@code null} for unknown dimensions. */
	public static CelestialBody getBody(World world) {
		if(world == null || world.provider == null) return null;
		return byDimension.get(world.provider.dimensionId);
	}

	public static String getBodyId(World world) {
		CelestialBody body = getBody(world);
		return body != null ? body.id : "";
	}

	public static CelestialBody getBody(int dimensionId) {
		return byDimension.get(dimensionId);
	}

	/** Air of dimensions without a body (other mods, the Nether, the End), shared, copy before changing it. */
	public static CBT_Atmosphere defaultAir() {
		return kerbin().getDefaultTrait(CBT_Atmosphere.class);
	}

	/** Whether satellites may go up from this world: only on a known body or in NTM's own orbit. */
	public static boolean canHoldSatellites(World world) {
		return getBody(world) != null || SpaceConfig.inOrbit(world);
	}

	public static CelestialBody kerbin() {
		return bodies.get("kerbin");
	}

	public static CelestialBody kerbol() {
		return bodies.get("kerbol");
	}

	public static Collection<CelestialBody> dimensions() {
		return Collections.unmodifiableCollection(byDimension.values());
	}
}
