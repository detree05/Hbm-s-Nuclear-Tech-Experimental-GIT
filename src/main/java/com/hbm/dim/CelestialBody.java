package com.hbm.dim;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import com.hbm.dim.trait.CelestialBodyTrait;

import com.hbm.lib.RefStrings;
import com.hbm.util.AstronomyUtil;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/**
 * Immutable definition of a celestial body.
 *
 * Everything needed to describe a body lives here and never changes at runtime. Mutable
 * per-world state (atmospheres, impacts, ...) belongs to {@code com.hbm.dim.state} instead.
 */
public class CelestialBody {

	/** Dimension sentinel for a body that is not tied to any world. */
	public static final int NO_DIMENSION = Integer.MIN_VALUE;

	public final String id;

	/** Parent body in the orbital tree, {@code null} for the star. Resolved while the tree is built. */
	public final CelestialBody parent;
	/** Unmodifiable list of direct satellites, in definition order. */
	public final List<CelestialBody> satellites;

	// Orbital elements
	public final double massKg;
	public final double radiusKm;
	public final double semiMajorAxisKm; // Distance to the parent body
	public final double eccentricity;
	public final double inclination; // radians
	public final double ascendingNode; // radians
	public final double argumentPeriapsis; // radians

	/** Sidereal rotation period in seconds. */
	public final double rotationalPeriod;
	/** Axial tilt in degrees. */
	public final double axialTilt;

	public final ResourceLocation texture;
	public final ResourceLocation cityMask;
	public final float[] color; // When too small to render the texture

	public final double albedo;
	public final PhaseCurve phaseCurve;

	// Rings
	public final boolean hasRings;
	public final double ringTilt;
	public final double ringSize;
	public final float[] ringColor;

	public final boolean gasGiant;
	/** Rendered with the black hole shader instead of a star texture. */
	public final boolean blackHole;
	/** The All, drawn with shaders/theall.frag in the sky and as a tesseract in the space terminal and body icons; it has no texture. */
	public final boolean universe;
	/** Asteroid bodies rotate instead of scrolling when their icon is animated. */
	public final boolean asteroid;
	/** Alpha mask of the asteroid sprite, null for non-asteroids or when it cannot be loaded. */
	private final boolean[][] spriteMask;
	/** Whether this body sits outside any star system (e.g. the Nether and the End). */
	public final boolean standalone;

	public final int dimensionId;

	/** Optional sky/fog tint override, {@code null} to derive it from the atmosphere. */
	public final float[] atmosphereTint;

	private final String tidallyLockedToId;
	private CelestialBody tidallyLockedTo;

	private final Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> defaultTraits;

	private CelestialBody(Builder builder, CelestialBody parent) {
		this.id = builder.id;
		this.parent = parent;

		this.massKg = builder.massKg;
		this.radiusKm = builder.radiusKm;
		this.semiMajorAxisKm = builder.semiMajorAxisKm;
		this.eccentricity = builder.eccentricity;
		this.inclination = builder.inclination;
		this.ascendingNode = builder.ascendingNode;
		this.argumentPeriapsis = builder.argumentPeriapsis;

		this.rotationalPeriod = builder.rotationalPeriod;
		this.axialTilt = builder.axialTilt;

		this.texture = builder.texture != null ? builder.texture
			: new ResourceLocation(RefStrings.MODID, "textures/misc/space/" + id + ".png");
		this.cityMask = builder.cityMask;
		this.color = builder.color.clone();

		this.albedo = builder.albedo;
		this.phaseCurve = builder.phaseCurve != null ? builder.phaseCurve : (builder.gasGiant ? PhaseCurve.CLOUDY : PhaseCurve.ROCKY);

		this.hasRings = builder.hasRings;
		this.ringTilt = builder.ringTilt;
		this.ringSize = builder.ringSize;
		this.ringColor = builder.ringColor.clone();

		this.gasGiant = builder.gasGiant;
		this.blackHole = builder.blackHole;
		this.universe = builder.universe;
		this.asteroid = builder.asteroid;
		this.spriteMask = this.asteroid ? loadSpriteMask(this.texture) : null;
		this.standalone = builder.standalone;
		this.dimensionId = builder.dimensionId;
		this.atmosphereTint = builder.atmosphereTint != null ? builder.atmosphereTint.clone() : null;

		this.tidallyLockedToId = builder.tidallyLockedToId;

		this.defaultTraits = Collections.unmodifiableMap(
			new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>(builder.traits));

		// Build children last, so that their parent reference is the fully initialised body.
		List<CelestialBody> children = new ArrayList<CelestialBody>(builder.satellites.size());
		for(Builder satellite : builder.satellites) {
			children.add(satellite.build(this));
		}
		this.satellites = Collections.unmodifiableList(children);
	}

	public static Builder builder(String id) {
		return new Builder(id);
	}

	/**
	 * Resolves cross-body references once the whole tree has been built and registered.
	 * Tidal locking can be circular (Duna/Ike), so it cannot be resolved during construction.
	 */
	void resolveTidalLock(Map<String, CelestialBody> bodies) {
		tidallyLockedTo = tidallyLockedToId != null ? bodies.get(tidallyLockedToId) : null;
	}

	public String getTidalLockId() {
		return tidallyLockedToId;
	}

	public CelestialBody getTidallyLockedTo() {
		return tidallyLockedTo;
	}

	public boolean isStandalone() {
		return standalone;
	}

	public boolean hasSpriteMask() {
		return spriteMask != null;
	}

	public boolean isSpriteOpaque(double u, double v) {
		if(!(u >= 0.0D && u < 1.0D && v >= 0.0D && v < 1.0D)) return false;

		int x = (int)(u * spriteMask[0].length);
		int y = (int)(v * spriteMask.length);
		return spriteMask[y][x];
	}

	private static boolean[][] loadSpriteMask(ResourceLocation texture) {
		String path = "/assets/" + texture.getResourceDomain() + "/" + texture.getResourcePath();

		try(InputStream stream = CelestialBody.class.getResourceAsStream(path)) {
			if(stream == null) return null;

			BufferedImage image = ImageIO.read(stream);
			if(image == null) return null;

			boolean[][] mask = new boolean[image.getHeight()][image.getWidth()];
			for(int y = 0; y < image.getHeight(); y++) {
				for(int x = 0; x < image.getWidth(); x++) {
					mask[y][x] = ((image.getRGB(x, y) >>> 24) & 0xFF) >= 128;
				}
			}

			return mask;
		} catch(IOException e) {
			return null;
		}
	}

	public boolean hasPlanetDimension() {
		return dimensionId != NO_DIMENSION && !standalone;
	}

	public String getUnlocalizedName() {
		return id;
	}

	public CelestialBody getStar() {
		CelestialBody body = this;
		while(body.parent != null)
			body = body.parent;

		return body;
	}

	public CelestialBody getPlanet() {
		if(parent == null) return this;
		CelestialBody body = this;
		while(body.parent.parent != null)
			body = body.parent;

		return body;
	}

	/** Returns the day length in ticks, adjusted for the 20 minute minecraft day. */
	public double getRotationalPeriod() {
		return rotationalPeriod * (AstronomyUtil.DAY_FACTOR / (double)AstronomyUtil.TIME_MULTIPLIER) * 20;
	}

	/** Returns the year length in KSP days, derived from the semi-major axis. */
	public double getOrbitalPeriod() {
		if(parent == null) return 0;
		double semiMajorAxis = semiMajorAxisKm * 1_000;
		double orbitalPeriod = 2 * Math.PI * Math.sqrt((semiMajorAxis * semiMajorAxis * semiMajorAxis) / (AstronomyUtil.GRAVITATIONAL_CONSTANT * parent.massKg));
		return orbitalPeriod / (double)AstronomyUtil.SECONDS_IN_KSP_DAY;
	}

	/** Gravitational acceleration at the surface, derived from mass and radius. */
	public float getSurfaceGravity() {
		double radius = radiusKm * 1000;
		return (float)(AstronomyUtil.GRAVITATIONAL_CONSTANT * massKg / (radius * radius));
	}

	/** Power multiplier for sun based machines. */
	public float getSunPower(World world) {
		double distanceKm = OrbitalMechanics.calculateDistanceFromStar(world, this);
		if(distanceKm <= 0) return 0;

		double distanceAU = distanceKm / AstronomyUtil.KM_IN_AU;
		return (float)(1 / (distanceAU * distanceAU));
	}

	public boolean hasDefaultTrait(Class<? extends CelestialBodyTrait> trait) {
		return defaultTraits.containsKey(trait);
	}

	/**
	 * Returns the shared default trait. Callers must not mutate it: state code uses
	 * {@link #copyDefaultTraits()} before changing anything.
	 */
	@SuppressWarnings("unchecked")
	public <T extends CelestialBodyTrait> T getDefaultTrait(Class<? extends T> trait) {
		return (T) defaultTraits.get(trait);
	}

	public Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> getDefaultTraits() {
		return defaultTraits;
	}

	/** Deep copies every default trait, safe for per-world mutation. */
	public Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> copyDefaultTraits() {
		Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> copy =
			new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>();
		for(Map.Entry<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> entry : defaultTraits.entrySet()) {
			copy.put(entry.getKey(), entry.getValue().copy());
		}
		return copy;
	}

	@Override
	public String toString() {
		return id;
	}

	public static class Builder {

		private final String id;

		private final List<Builder> satellites = new ArrayList<Builder>();

		private double massKg = 0;
		private double radiusKm = 0;
		private double semiMajorAxisKm = 0;
		private double eccentricity = 0;
		private double inclination = 0;
		private double ascendingNode = 0;
		private double argumentPeriapsis = 0;

		private double rotationalPeriod = 6 * 60 * 60;
		private double axialTilt = 0;

		private ResourceLocation texture = null;
		private ResourceLocation cityMask = null;
		private float[] color = new float[] { 0.4F, 0.4F, 0.4F };

		private double albedo = 0.3D;
		private PhaseCurve phaseCurve = null;

		private boolean hasRings = false;
		private double ringTilt = 0;
		private double ringSize = 2;
		private float[] ringColor = new float[] { 0.5F, 0.5F, 0.5F };

		private boolean gasGiant = false;
		private boolean blackHole = false;
		private boolean universe = false;
		private boolean asteroid = false;
		private boolean standalone = false;
		private int dimensionId = NO_DIMENSION;
		private float[] atmosphereTint = null;

		private String tidallyLockedToId = null;

		private final Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits =
			new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>();

		private Builder(String id) {
			if(id == null || id.isEmpty()) throw new IllegalArgumentException("Celestial body needs an id");
			this.id = id;
		}

		public Builder massRadius(double kg, double km) {
			this.massKg = kg;
			this.radiusKm = km;
			return this;
		}

		public Builder orbitalParameters(double semiMajorAxisKm, double eccentricity, double argumentPeriapsisDegrees, double inclinationDegrees, double ascendingNodeDegrees) {
			this.semiMajorAxisKm = semiMajorAxisKm;
			this.eccentricity = eccentricity;
			this.argumentPeriapsis = Math.toRadians(argumentPeriapsisDegrees);
			this.inclination = Math.toRadians(inclinationDegrees);
			this.ascendingNode = Math.toRadians(ascendingNodeDegrees);
			return this;
		}

		public Builder rotationalPeriod(double seconds) {
			this.rotationalPeriod = seconds;
			return this;
		}

		public Builder axialTilt(double degrees) {
			this.axialTilt = degrees;
			return this;
		}

		public Builder texture(ResourceLocation location) {
			this.texture = location;
			return this;
		}

		public Builder cityMask(ResourceLocation location) {
			this.cityMask = location;
			return this;
		}

		public Builder color(float... color) {
			this.color = color != null && color.length > 0 ? Arrays.copyOf(color, color.length) : new float[] { 0.4F, 0.4F, 0.4F };
			return this;
		}

		public Builder albedo(double albedo) {
			this.albedo = albedo;
			return this;
		}

		public Builder phaseCurve(PhaseCurve phaseCurve) {
			this.phaseCurve = phaseCurve;
			return this;
		}

		public Builder tidalLockingTo(String bodyId) {
			this.tidallyLockedToId = bodyId;
			return this;
		}

		public Builder rings(double tilt, double size, float... color) {
			this.hasRings = true;
			this.ringTilt = tilt;
			this.ringSize = size;
			this.ringColor = color != null && color.length > 0 ? Arrays.copyOf(color, color.length) : new float[] { 0.5F, 0.5F, 0.5F };
			return this;
		}

		public Builder gasGiant() {
			this.gasGiant = true;
			return this;
		}

		public Builder blackHole() {
			this.blackHole = true;
			return this;
		}

		public Builder universe() {
			this.universe = true;
			return this;
		}

		public Builder asteroid() {
			this.asteroid = true;
			return this;
		}

		public Builder standalone() {
			this.standalone = true;
			return this;
		}

		public Builder dimensionId(int dimensionId) {
			this.dimensionId = dimensionId;
			return this;
		}

		public Builder atmosphereTint(float... tint) {
			this.atmosphereTint = tint != null && tint.length > 0 ? Arrays.copyOf(tint, tint.length) : null;
			return this;
		}

		public Builder satellites(Builder... bodies) {
			if(bodies == null) return this;
			Collections.addAll(satellites, bodies);
			return this;
		}

		public Builder traits(CelestialBodyTrait... traits) {
			if(traits == null) return this;
			for(CelestialBodyTrait trait : traits) {
				if(trait != null) this.traits.put(trait.getClass(), trait);
			}
			return this;
		}

		public CelestialBody build() {
			return build(null);
		}

		private CelestialBody build(CelestialBody parent) {
			return new CelestialBody(this, parent);
		}
	}
}
