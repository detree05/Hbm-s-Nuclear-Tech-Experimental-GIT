package com.hbm.dim.state;

import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.trait.CelestialBodyTrait;

/**
 * Mutable, per-world state of a single celestial body.
 *
 * <p>{@link #overrides} is {@code null} while the body still uses its immutable defaults.
 * The first mutation copies the defaults with {@link CelestialBody#copyDefaultTraits()} and
 * stores the complete trait set here, so a body never observes a half copied default map.</p>
 */
public class BodyState {

	public final CelestialBody body;

	/** Complete trait set for this body, or {@code null} to use {@link CelestialBody#getDefaultTraits()}. */
	public Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> overrides;

	/** Pollution-made CO2 currently present in the body's atmosphere, in atm. */
	public double pollutionCO2;

	public int revision;
	public boolean dirty;

	public BodyState(CelestialBody body) {
		this.body = body;
	}

	public boolean hasOverride() {
		return overrides != null;
	}
}
