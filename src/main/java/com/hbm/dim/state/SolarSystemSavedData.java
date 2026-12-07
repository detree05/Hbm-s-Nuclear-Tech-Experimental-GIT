package com.hbm.dim.state;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.trait.CBT_Liquid;
import com.hbm.dim.trait.CelestialBodyTrait;
import com.hbm.dim.trait.CelestialTraitRegistry;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.SavedDataUtil;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

/**
 * Server-side storage for all mutable celestial body state.
 *
 * The data always lives in the overworld map storage so that it is shared by every
 * dimension and survives restarts. It must never be looked up through
 * {@code DimensionManager.getWorlds()[0]}, which is not reliable while the server starts.
 */
public class SolarSystemSavedData extends WorldSavedData {

	public static final String DATA_NAME = "hbm_solarsystem";

	private static final int VERSION = 2;
	private static final String TAG_VERSION = "v";
	private static final String TAG_BODIES = "bodies";
	private static final String TAG_POLLUTION_CO2 = "pollutionCO2";
	private static final String TAG_OVERRIDDEN = "overridden";

	private final Map<String, BodyState> bodyStates = new LinkedHashMap<String, BodyState>();

	/**
	 * Guards bodyStates. Dimensions tick on separate threads under Spool and share this one
	 * instance, so the map must never be touched without the lock. Trait maps use copy-on-write
	 * so readers do not need it.
	 */
	private final Object lock = new Object();

	public volatile long celestialTicks = -1;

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

		return SavedDataUtil.getOrCreate(overworld, SolarSystemSavedData.class, DATA_NAME, () -> new SolarSystemSavedData(DATA_NAME));
	}

	public BodyState getState(CelestialBody body) {
		if(body == null) return null;
		synchronized(lock) {
			return bodyStates.get(body.id);
		}
	}

	/**
	 * Runs a mutation of one body's state under the lock. The mutation must return true when it
	 * changed the state; only then is the body marked dirty and its revision bumped.
	 */
	public void mutateState(CelestialBody body, Predicate<BodyState> mutation) {
		if(body == null) throw new IllegalArgumentException("Cannot mutate the state of a null body");

		synchronized(lock) {
			BodyState state = bodyStates.get(body.id);
			boolean created = state == null;
			if(created) {
				state = new BodyState(body);
				bodyStates.put(body.id, state);
			}

			if(!mutation.test(state)) {
				if(created) bodyStates.remove(body.id);
				return;
			}

			state.revision++;
			state.dirty = true;
			markDirty();
		}
	}

	/** Stores the pollution-made CO2 for a body and makes sure the save data is rewritten. */
	public void setPollutionCO2(CelestialBody body, double amount) {
		synchronized(lock) {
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
	}

	public Collection<BodyState> getStates() {
		synchronized(lock) {
			return new ArrayList<BodyState>(bodyStates.values());
		}
	}

	/**
	 * Collects the states that need syncing and clears their dirty flag in one locked step, so
	 * a change made while the packet is built is not lost.
	 */
	public List<BodyState> clearDirty() {
		synchronized(lock) {
			List<BodyState> dirty = new ArrayList<BodyState>();
			for(BodyState state : bodyStates.values()) {
				if(state.dirty) {
					dirty.add(state);
					state.dirty = false;
				}
			}
			return dirty;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		synchronized(lock) {
			readFromNBTLocked(nbt);
		}
	}

	private void readFromNBTLocked(NBTTagCompound nbt) {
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
		synchronized(lock) {
			writeToNBTLocked(nbt);
		}
	}

	private void writeToNBTLocked(NBTTagCompound nbt) {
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
