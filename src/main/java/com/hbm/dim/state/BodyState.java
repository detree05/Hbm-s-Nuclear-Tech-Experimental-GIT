package com.hbm.dim.state;

import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.trait.CelestialBodyTrait;

/**
 * Per-world state of a single celestial body.
 *
 * {@link #overrides} is null while the body still uses its immutable defaults. The map is
 * copy-on-write: a published map is never changed again, edits replace it with a modified copy
 * of the current traits, so a body never observes a half updated trait set.
 */
public class BodyState {

	public final CelestialBody body;

	/**
	 * Complete trait set for this body, or {@code null} to use {@link CelestialBody#getDefaultTraits()}.
	 * Volatile and copy-on-write: a published map is never changed again, so readers on other
	 * dimension threads can use it without taking the save data lock.
	 */
	public volatile Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides;

	/** Pollution-made CO2 currently present in the body's atmosphere, in atm. */
	public volatile double pollutionCO2;

	/** Read without the save data lock, so it has to be volatile. */
	public volatile int revision;
	public boolean dirty;

	public BodyState(CelestialBody body) {
		this.body = body;
	}

	public boolean hasOverride() {
		return overrides != null;
	}
}
