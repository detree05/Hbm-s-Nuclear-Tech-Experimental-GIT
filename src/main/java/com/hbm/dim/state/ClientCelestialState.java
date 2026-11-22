package com.hbm.dim.state;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.trait.CelestialBodyTrait;

/**
 * Client-side mirror of the mutable celestial body state.
 *
 * <p>This is a plain data holder on purpose: it has no client-only imports and is not
 * {@code @SideOnly}, so common code can safely reference it. A body without an entry uses
 * its immutable defaults.</p>
 *
 * <p>The override map is copy-on-write: writers replace the whole map with a new
 * unmodifiable one, so readers on other threads only ever see fully built snapshots.</p>
 */
public class ClientCelestialState {

	private static final Object WRITE_LOCK = new Object();

	private static volatile Map<CelestialBody, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>> overrides =
		Collections.emptyMap();

	private static volatile int revision;

	private ClientCelestialState() { }

	/** One body update, matching the fields carried by the sync packet. */
	public static class BodyUpdate {

		public final CelestialBody body;
		public final int revision;
		public final boolean hasOverride;
		public final Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits;

		public BodyUpdate(CelestialBody body, int revision, boolean hasOverride, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits) {
			this.body = body;
			this.revision = revision;
			this.hasOverride = hasOverride;
			this.traits = traits;
		}
	}

	/**
	 * Applies a sync payload. A full update replaces everything, a delta only touches the
	 * bodies it contains.
	 */
	public static void apply(boolean full, List<BodyUpdate> entries) {
		synchronized(WRITE_LOCK) {
			Map<CelestialBody, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>> next =
				full
					? new LinkedHashMap<CelestialBody, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>>()
					: new LinkedHashMap<CelestialBody, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>>(overrides);
			int nextRevision = full ? 0 : revision;

			if(entries != null) {
				for(BodyUpdate entry : entries) {
					if(entry == null || entry.body == null) continue;

					if(entry.hasOverride) {
						Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits =
							new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>();
						if(entry.traits != null) traits.putAll(entry.traits);
						next.put(entry.body, Collections.unmodifiableMap(traits));
					} else {
						next.remove(entry.body);
					}

					if(entry.revision > nextRevision) nextRevision = entry.revision;
				}
			}

			overrides = Collections.unmodifiableMap(next);
			revision = nextRevision;
		}
	}

	/** Returns the complete override set for a body, or {@code null} when it uses its defaults. */
	public static Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> getOverrides(CelestialBody body) {
		Map<CelestialBody, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>> snapshot = overrides;
		return snapshot.get(body);
	}

	public static boolean hasOverride(CelestialBody body) {
		Map<CelestialBody, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>> snapshot = overrides;
		return snapshot.containsKey(body);
	}

	public static int getRevision() {
		return revision;
	}

	public static void clear() {
		synchronized(WRITE_LOCK) {
			overrides = Collections.emptyMap();
			revision = 0;
		}
	}
}
