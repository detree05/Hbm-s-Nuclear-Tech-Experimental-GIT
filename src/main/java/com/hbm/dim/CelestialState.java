package com.hbm.dim;

import java.util.Collections;
import java.util.Map;
import java.util.function.Consumer;

import com.hbm.dim.state.BodyState;
import com.hbm.dim.state.ClientCelestialState;
import com.hbm.dim.state.SolarSystemSavedData;
import com.hbm.dim.trait.CelestialBodyTrait;
import com.hbm.dim.trait.CelestialTraitRegistry;

import net.minecraft.world.World;

/**
 * Read/write facade for mutable celestial body state.
 *
 * <p>Reads pick the client mirror on a remote world and the overworld save data on the
 * server. Mutators only work on the server and bump the body's revision so the sync handler
 * can send the change to clients.</p>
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
			if(state != null && state.overrides != null) return Collections.unmodifiableMap(state.overrides);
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
		BodyState state = data.getMutableState(body);
		state.overrides.put(trait.getClass(), trait);
		data.markChanged(state);
	}

	public static void removeTrait(World world, CelestialBody body, Class<? extends CelestialBodyTrait> type) {
		requireServer(world);
		if(body == null || type == null) return;

		SolarSystemSavedData data = requireData();
		BodyState previous = data.getState(body);
		boolean present = previous != null && previous.overrides != null
			? previous.overrides.containsKey(type)
			: body.getDefaultTraits().containsKey(type);
		if(!present) return;

		BodyState state = data.getMutableState(body);
		state.overrides.remove(type);
		data.markChanged(state);
	}

	/**
	 * Creates the trait from the registry when the body does not have it yet, then hands it to
	 * the consumer for mutation.
	 */
	@SuppressWarnings("unchecked")
	public static <T extends CelestialBodyTrait> void edit(World world, CelestialBody body, Class<T> type, Consumer<T> consumer) {
		requireServer(world);
		if(body == null || type == null || consumer == null) throw new IllegalArgumentException("Celestial trait edit needs a body, a type and a consumer");

		SolarSystemSavedData data = requireData();
		BodyState state = data.getMutableState(body);

		T trait = (T) state.overrides.get(type);
		if(trait == null) {
			CelestialTraitRegistry.TraitEntry<T> entry = CelestialTraitRegistry.byClass(type);
			if(entry == null) throw new IllegalArgumentException("Celestial trait " + type.getName() + " is not registered");
			trait = entry.create();
			state.overrides.put(type, trait);
		}

		consumer.accept(trait);
		data.markChanged(state);
	}

	/** Drops all overrides for a body, returning it to its immutable defaults. */
	public static void reset(World world, CelestialBody body) {
		requireServer(world);
		if(body == null) return;

		SolarSystemSavedData data = requireData();
		BodyState state = data.getState(body);
		if(state == null || state.overrides == null) return;

		state.overrides = null;
		data.markChanged(state);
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
