package com.hbm.dim;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.state.BodyState;
import com.hbm.dim.state.ClientCelestialState;
import com.hbm.dim.state.SolarSystemSavedData;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CelestialBodyTrait;
import com.hbm.dim.trait.CelestialTraitRegistry;

import net.minecraft.world.World;

/**
 * Read/write facade for mutable celestial body state.
 *
 * Reads pick the client mirror on a remote world and the overworld save data on the
 * server. Mutators only work on the server and bump the body's revision so the sync handler
 * can send the change to clients.
 */
public final class CelestialState {

	private CelestialState() { }

	@SuppressWarnings("unchecked")
	public static <T extends CelestialBodyTrait> T getTrait(World world, CelestialBody body, Class<T> type) {
		if(body == null || type == null) return null;
		return (T) getTraits(world, body).get(type);
	}

	public static boolean hasTrait(World world, CelestialBody body, Class<? extends CelestialBodyTrait> type) {
		return getTrait(world, body, type) != null;
	}

	/** Outdoor air of a world, shared: copy before changing it. */
	public static CBT_Atmosphere getAtmosphere(World world) {
		if(SpaceConfig.inOrbit(world)) return null;
		CelestialBody body = CelestialRegistry.getBody(world);
		if(body == null) return CelestialRegistry.defaultAir();
		return getTrait(world, body, CBT_Atmosphere.class);
	}

	/** Read-only view of the effective trait set for a body. */
	public static Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> getTraits(World world, CelestialBody body) {
		if(body == null) return Collections.emptyMap();

		if(world != null && world.isRemote) {
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> client = ClientCelestialState.getOverrides(body);
			return client != null ? Collections.unmodifiableMap(client) : body.getDefaultTraits();
		}

		SolarSystemSavedData data = SolarSystemSavedData.get();
		if(data != null) {
			BodyState state = data.getState(body);
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides = state != null ? state.overrides : null;
			if(overrides != null) return Collections.unmodifiableMap(overrides);
		}

		return body.getDefaultTraits();
	}

	/** Whether a body currently has server or client overrides instead of its defaults. */
	public static boolean hasOverride(World world, CelestialBody body) {
		if(body == null) return false;

		if(world != null && world.isRemote) return ClientCelestialState.hasOverride(body);

		SolarSystemSavedData data = SolarSystemSavedData.get();
		if(data == null) return false;
		BodyState state = data.getState(body);
		return state != null && state.overrides != null;
	}

	public static int getRevision(World world, CelestialBody body) {
		if(body == null) return 0;

		if(world != null && world.isRemote) return ClientCelestialState.getRevision();

		SolarSystemSavedData data = SolarSystemSavedData.get();
		if(data == null) return 0;
		BodyState state = data.getState(body);
		return state != null ? state.revision : 0;
	}

	public static void setTrait(World world, CelestialBody body, CelestialBodyTrait trait) {
		requireServer(world);
		if(body == null || trait == null) throw new IllegalArgumentException("Celestial trait needs a body and a trait");

		SolarSystemSavedData data = requireData();
		data.mutateState(body, state -> {
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides = copyOverrides(state);
			overrides.put(trait.getClass(), trait);
			state.overrides = overrides;
			return true;
		});
	}

	public static void removeTrait(World world, CelestialBody body, Class<? extends CelestialBodyTrait> type) {
		requireServer(world);
		if(body == null || type == null) return;

		SolarSystemSavedData data = requireData();
		data.mutateState(body, state -> {
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> current =
				state.overrides != null ? state.overrides : body.getDefaultTraits();
			if(!current.containsKey(type)) return false;

			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides = copyOverrides(state);
			overrides.remove(type);
			state.overrides = overrides;
			return true;
		});
	}

	/**
	 * Creates the trait from the registry when the body does not have it yet, then hands a copy
	 * to the consumer for mutation before publishing the new map.
	 */
	@SuppressWarnings("unchecked")
	public static <T extends CelestialBodyTrait> void edit(World world, CelestialBody body, Class<T> type, Consumer<T> consumer) {
		requireServer(world);
		if(body == null || type == null || consumer == null) throw new IllegalArgumentException("Celestial trait edit needs a body, a type and a consumer");

		SolarSystemSavedData data = requireData();
		data.mutateState(body, state -> {
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides = copyOverrides(state);

			T trait = (T) overrides.get(type);
			if(trait == null) {
				CelestialTraitRegistry.TraitEntry<T> entry = CelestialTraitRegistry.byClass(type);
				if(entry == null) throw new IllegalArgumentException("Celestial trait " + type.getName() + " is not registered");
				trait = entry.create();
			} else {
				// Never mutate a trait that may already be published to readers.
				trait = (T) trait.copy();
			}

			consumer.accept(trait);
			overrides.put(type, trait);
			state.overrides = overrides;
			return true;
		});
	}

	/** Drops all overrides for a body, returning it to its immutable defaults. */
	public static void reset(World world, CelestialBody body) {
		requireServer(world);
		if(body == null) return;

		SolarSystemSavedData data = requireData();
		data.mutateState(body, state -> {
			if(state.overrides == null) return false;
			state.overrides = null;
			return true;
		});
	}

	private static Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> copyOverrides(BodyState state) {
		return state.overrides != null
			? new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>(state.overrides)
			: state.body.copyDefaultTraits();
	}

	private static void requireServer(World world) {
		if(world == null) throw new IllegalArgumentException("Celestial state mutation needs a world");
		if(world.isRemote) throw new IllegalStateException("Celestial state may only be mutated on the server");
	}

	private static SolarSystemSavedData requireData() {
		SolarSystemSavedData data = SolarSystemSavedData.get();
		if(data == null) throw new IllegalStateException("Celestial state is not available outside a running server");
		return data;
	}
}
