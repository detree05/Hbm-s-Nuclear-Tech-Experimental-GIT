package com.hbm.dim;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.trait.CBT_Atmosphere;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Per-frame memoised celestial sky data.
 *
 * <p>The sky renderer and the world provider both need the same orbital calculations several
 * times per frame. Everything is computed once for a given (world, total world time, partial
 * ticks) key and reused until that key changes. The metric list is kept allocated and refilled,
 * so steady-state rendering does not create per-body objects.</p>
 */
@SideOnly(Side.CLIENT)
public final class SkyFrameState {

	private static final SkyFrameState INSTANCE = new SkyFrameState();

	private final List<OrbitalMechanics.AstroMetric> metrics = new ArrayList<OrbitalMechanics.AstroMetric>();

	private World world;
	private long worldTime;
	private float partialTicks;
	private boolean valid;

	private CelestialBody body;
	private float solarAngle;
	private double sunSize;
	private double eclipseAmount;
	private CBT_Atmosphere atmosphere;

	private SkyFrameState() { }

	/** Returns the cached state, recomputing it only when the frame key changed. */
	public static SkyFrameState get(World world, float partialTicks) {
		if(world == null) throw new IllegalArgumentException("Sky frame state needs a world");

		if(!INSTANCE.valid || INSTANCE.world != world || INSTANCE.worldTime != world.getTotalWorldTime()
			|| Float.compare(INSTANCE.partialTicks, partialTicks) != 0) {
			INSTANCE.update(world, partialTicks);
		}

		return INSTANCE;
	}

	private void update(World world, float partialTicks) {
		this.world = world;
		this.worldTime = world.getTotalWorldTime();
		this.partialTicks = partialTicks;
		this.valid = true;

		this.body = CelestialRegistry.getBody(world);
		this.solarAngle = world.getCelestialAngle(partialTicks);

		if(this.body == null) {
			metrics.clear();
			sunSize = 0;
			eclipseAmount = 0;
			atmosphere = null;
			return;
		}

		sunSize = OrbitalMechanics.calculateSunSize(body);

		OrbitalMechanics.calculateMetricsFromBody(world, partialTicks, body, solarAngle, metrics);
		eclipseAmount = getEclipseFactor(metrics, sunSize, SolarSystem.MAX_APPARENT_SIZE_SURFACE);

		atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
	}

	public CelestialBody getBody() {
		return body;
	}

	/** Read-only, far-to-near metrics for the current observer body. */
	public List<OrbitalMechanics.AstroMetric> getMetrics() {
		return metrics;
	}

	public float getSolarAngle() {
		return solarAngle;
	}

	public double getSunSize() {
		return sunSize;
	}

	public double getEclipseAmount() {
		return eclipseAmount;
	}

	/** Effective atmosphere of the current body, or {@code null} when it has none. */
	public CBT_Atmosphere getAtmosphere() {
		return atmosphere;
	}

	/** Ported from the space fork: how much of the sun is obscured by other bodies. */
	public static double getEclipseFactor(List<OrbitalMechanics.AstroMetric> metrics, double sunSize, double maxSize) {
		double factor = 0;
		double sunArc = getArc(sunSize);

		for(OrbitalMechanics.AstroMetric metric : metrics) {
			if(metric.apparentSize < 1) continue;

			double planetArc = getArc(MathHelper.clamp_double(metric.apparentSize, 0, maxSize));
			double minPhase = 1 - (planetArc + sunArc);
			double maxPhase = 1 - (planetArc - sunArc);
			if(metric.phaseObscure < minPhase) continue;

			double thisFactor = 1 - (metric.phaseObscure - maxPhase) / (minPhase - maxPhase);

			factor = Math.min(Math.max(factor, thisFactor), 1.0);
		}

		return factor;
	}

	// Rendering uses flat quads, so the on-screen arc is not exactly the apparent size.
	private static double getArc(double apparentSize) {
		return apparentSize * 0.0017D + Math.sqrt(apparentSize * 0.00003D);
	}
}
