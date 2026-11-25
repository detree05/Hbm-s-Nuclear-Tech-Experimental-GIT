package com.hbm.dim.state;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.trait.CBT_Liquid;
import com.hbm.dim.trait.CelestialBodyTrait;
import com.hbm.dim.trait.CelestialTraitRegistry;
import com.hbm.main.MainRegistry;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

/**
 * Server-side storage for all mutable celestial body state.
 *
 * <p>The data always lives in the overworld map storage so that it is shared by every
 * dimension and survives restarts. It must never be looked up through
 * {@code DimensionManager.getWorlds()[0]}, which is not reliable while the server starts.</p>
 */
public class SolarSystemSavedData extends WorldSavedData {

	public static final String DATA_NAME = "hbm_solarsystem";

	private static final int VERSION = 2;
	private static final String TAG_VERSION = "v";
	private static final String TAG_BODIES = "bodies";
	private static final String TAG_POLLUTION_CO2 = "pollutionCO2";
	private static final String TAG_OVERRIDDEN = "overridden";

	private final Map<String, BodyState> bodyStates = new LinkedHashMap<String, BodyState>();

	public long celestialTicks = -1;

	public SolarSystemSavedData() {
		super(DATA_NAME);
	}

	public SolarSystemSavedData(String name) {
		super(name);
	}

	public static SolarSystemSavedData get() {
		MinecraftServer server = MinecraftServer.getServer();
		if(server == null) return null;

		WorldServer overworld = server.worldServerForDimension(0);
		if(overworld == null) {
			MainRegistry.logger.warn("Could not access the overworld while loading celestial state");
			return null;
		}

		SolarSystemSavedData data = (SolarSystemSavedData) overworld.mapStorage.loadData(SolarSystemSavedData.class, DATA_NAME);
		if(data == null) {
			data = new SolarSystemSavedData(DATA_NAME);
			overworld.mapStorage.setData(DATA_NAME, data);
		}

		return data;
	}

	public BodyState getState(CelestialBody body) {
		return body != null ? bodyStates.get(body.id) : null;
	}

	/**
	 * Returns the mutable state for a body, copying its default traits the first time it is
	 * touched. The returned map is always a complete trait set.
	 */
	public BodyState getMutableState(CelestialBody body) {
		if(body == null) throw new IllegalArgumentException("Cannot mutate the state of a null body");

		BodyState state = bodyStates.get(body.id);
		if(state == null) {
			state = new BodyState(body);
			bodyStates.put(body.id, state);
		}

		if(state.overrides == null) {
			state.overrides = body.copyDefaultTraits();
		}

		return state;
	}

	/** Bumps the revision of a body and makes sure it is written and synced. */
	public void markChanged(BodyState state) {
		state.revision++;
		state.dirty = true;
		markDirty();
	}

	/** Stores the pollution-made CO2 for a body and makes sure the save data is rewritten. */
	public void setPollutionCO2(CelestialBody body, double amount) {
		BodyState state = bodyStates.get(body.id);
		if(state == null) {
			if(amount == 0D) return;
			state = new BodyState(body);
			bodyStates.put(body.id, state);
		}

		if(state.pollutionCO2 == amount) return;
		state.pollutionCO2 = amount;
		markDirty();
	}

	public Collection<BodyState> getStates() {
		return Collections.unmodifiableCollection(bodyStates.values());
	}

	public void clearDirty() {
		for(BodyState state : bodyStates.values()) {
			state.dirty = false;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		bodyStates.clear();
		celestialTicks = nbt.hasKey("celestialTicks") ? nbt.getLong("celestialTicks") : -1;

		int version = nbt.getInteger(TAG_VERSION);
		if(version > VERSION) {
			MainRegistry.logger.warn("Celestial state was saved with version " + version + ", this build only understands version " + VERSION);
		}

		NBTTagCompound bodies = nbt.getCompoundTag(TAG_BODIES);
		Set<String> bodyIds = bodies.func_150296_c();
		for(String bodyId : bodyIds) {
			CelestialBody body = CelestialRegistry.byId(bodyId);
			if(body == null) {
				MainRegistry.logger.warn("Ignoring unknown celestial body '" + bodyId + "' in solar system save data");
				continue;
			}

			NBTTagCompound bodyTag = bodies.getCompoundTag(bodyId);
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides =
				new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>();

			Set<String> traitNames = bodyTag.func_150296_c();
			for(String traitName : traitNames) {
				if(TAG_POLLUTION_CO2.equals(traitName) || TAG_OVERRIDDEN.equals(traitName)) continue;
				readTrait(overrides, traitName, bodyTag.getCompoundTag(traitName), bodyId);
			}

			// Version 2 added liquid tables. Older saves stored a full trait snapshot without one,
			// so restore the body's default liquid to keep its pumps working.
			if(version < 2 && !overrides.containsKey(CBT_Liquid.class)) {
				CelestialBodyTrait liquid = body.getDefaultTraits().get(CBT_Liquid.class);
				if(liquid != null) {
					overrides.put(CBT_Liquid.class, liquid.copy());
				}
			}

			BodyState state = new BodyState(body);
			state.overrides = bodyTag.getBoolean(TAG_OVERRIDDEN) ? overrides : null;
			state.pollutionCO2 = bodyTag.getDouble(TAG_POLLUTION_CO2);
			state.revision = 0;
			state.dirty = false;
			bodyStates.put(bodyId, state);
		}
	}

	private static void readTrait(Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides, String traitName, NBTTagCompound nbt, String bodyId) {
		CelestialTraitRegistry.TraitEntry<CelestialBodyTrait> entry = CelestialTraitRegistry.byName(traitName);
		if(entry == null) {
			MainRegistry.logger.warn("Ignoring unknown celestial trait '" + traitName + "' for body '" + bodyId + "'");
			return;
		}

		try {
			CelestialBodyTrait trait = entry.create();
			trait.readFromNBT(nbt);
			overrides.put(entry.type, trait);
		} catch(Exception ex) {
			MainRegistry.logger.error("Could not read celestial trait '" + traitName + "' for body '" + bodyId + "'", ex);
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setInteger(TAG_VERSION, VERSION);
		nbt.setLong("celestialTicks", celestialTicks);

		NBTTagCompound bodies = new NBTTagCompound();
		for(BodyState state : bodyStates.values()) {
			if(state.overrides == null && state.pollutionCO2 == 0D) continue;

			NBTTagCompound bodyTag = new NBTTagCompound();
			bodyTag.setDouble(TAG_POLLUTION_CO2, state.pollutionCO2);
			bodyTag.setBoolean(TAG_OVERRIDDEN, state.overrides != null);

			if(state.overrides != null) {
				for(CelestialBodyTrait trait : state.overrides.values()) {
					String name = CelestialTraitRegistry.nameOf(trait.getClass());
					if(name == null) {
						MainRegistry.logger.warn("Not saving unregistered celestial trait " + trait.getClass().getName() + " for body '" + state.body.id + "'");
						continue;
					}

					try {
						NBTTagCompound traitTag = new NBTTagCompound();
						trait.writeToNBT(traitTag);
						bodyTag.setTag(name, traitTag);
					} catch(Exception ex) {
						MainRegistry.logger.error("Could not write celestial trait '" + name + "' for body '" + state.body.id + "'", ex);
					}
				}
			}

			bodies.setTag(state.body.id, bodyTag);
		}

		nbt.setTag(TAG_BODIES, bodies);
	}
}
