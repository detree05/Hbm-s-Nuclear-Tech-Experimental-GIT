package com.hbm.dim;

import java.util.Random;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Liquid;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.lib.RefStrings;
import com.hbm.util.AstronomyUtil;

import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/**
 * The Kerbol system and the Kerr black hole system, defined in code.
 *
 * All orbital values are pulled directly from KSP and converted to Minecraft friendly units
 * where needed. Only atmosphere, temperature, liquid and impact traits exist in this stage;
 * processing levels, block textures and rendering shaders are intentionally absent.
 */
public class SolarSystem {

	public static CelestialBody kerbol;
	public static CelestialBody kerr;

	// Sky quads are drawn at this distance; apparent sizes are quad half-extents at this depth
	public static final double SKY_DISTANCE = 100;
	public static final double SUN_RENDER_SCALE = 4; // sun texture is 4x larger than the real disk, for glow

	// Kerbol and Kerr are two star systems separated by this distance, each seeing the other in its sky
	public static final double INTERSTELLAR_DISTANCE_LY = 4.2;

	/** The other star system as seen from this one: a fixed sky direction, brightness and point colour. */
	public static final class DistantStar {
		public final double pitch;
		public final double roll;
		public final double magnitude;
		public final float[] color;
		public final double lightYears;

		private DistantStar(double pitch, double roll, double magnitude, float[] color, double lightYears) {
			this.pitch = pitch;
			this.roll = roll;
			this.magnitude = magnitude;
			this.color = color;
			this.lightYears = lightYears;
		}
	}

	/** Returns the other star system's star as seen from the given one, or null for any other body. */
	public static DistantStar getDistantStar(CelestialBody star) {
		if(star == kerbol) return new DistantStar(140.0D, -40.0D, -1.5D, new float[] { 0.25F, 0.55F, 1.0F }, INTERSTELLAR_DISTANCE_LY);
		if(star == kerr) return new DistantStar(140.0D, 140.0D, -1.0D, new float[] { 1.0F, 0.75F, 0.42F }, INTERSTELLAR_DISTANCE_LY);
		return null;
	}

	/** The place of an artificial sun in the sky depends only on the frequency that lit it. */
	public static DistantStar getArtificialStar(int freq) {
		Random random = new Random(freq);
		double roll = Math.toDegrees(Math.asin(2.0D * random.nextDouble() - 1.0D));
		double pitch = 360.0D * random.nextDouble();
		double lightYears = 0.5D + 0.5D * random.nextDouble();
		return new DistantStar(pitch, roll, getArtificialMagnitude(lightYears), new float[] { 1.0F, 0.75F, 0.42F }, lightYears);
	}

	/** The same artificial sun as seen from the given star system: Kerbol-relative for Kerbol, Kerr-relative for Kerr, null for any other body. */
	public static DistantStar getArtificialStar(int freq, CelestialBody star) {
		if(star == kerbol) return getArtificialStar(freq);
		if(star != kerr) return null;

		DistantStar sun = getArtificialStar(freq);
		DistantStar kerrStar = getDistantStar(kerbol);

		double[] sunDirection = direction(sun);
		double[] kerrDirection = direction(kerrStar);

		double x = sunDirection[0] * sun.lightYears - kerrDirection[0] * kerrStar.lightYears;
		double y = sunDirection[1] * sun.lightYears - kerrDirection[1] * kerrStar.lightYears;
		double z = sunDirection[2] * sun.lightYears - kerrDirection[2] * kerrStar.lightYears;
		double lightYears = Math.sqrt(x * x + y * y + z * z);
		double roll = -Math.toDegrees(Math.asin(x / lightYears));
		double pitch = Math.toDegrees(Math.atan2(z, y));
		return new DistantStar(pitch, roll, getArtificialMagnitude(lightYears), sun.color, lightYears);
	}

	private static double getArtificialMagnitude(double lightYears) {
		return -1.0D + 5.0D * Math.log10(lightYears / INTERSTELLAR_DISTANCE_LY);
	}

	/** World-space unit direction of a distant star as the sky draws it from the given body's surface. */
	public static double[] getDistantStarDirection(World world, float partialTicks, CelestialBody body, DistantStar distant) {
		double sidereal = world.getCelestialAngle(partialTicks) + OrbitalMechanics.calculateSiderealAngle(world, partialTicks, body);

		double[] direction = direction(distant);
		rotateX(direction, sidereal * 360.0D);
		rotateY(direction, -90.0D);
		rotateX(direction, body.axialTilt);
		return direction;
	}

	private static double[] direction(DistantStar d) {
		double[] direction = { 0.0D, 1.0D, 0.0D };
		rotateZ(direction, d.roll);
		rotateX(direction, d.pitch);
		return direction;
	}

	public static void rotateX(double[] v, double degrees) {
		double radians = Math.toRadians(degrees);
		double cos = Math.cos(radians);
		double sin = Math.sin(radians);
		double y = v[1] * cos - v[2] * sin;
		double z = v[1] * sin + v[2] * cos;
		v[1] = y;
		v[2] = z;
	}

	public static void rotateY(double[] v, double degrees) {
		double radians = Math.toRadians(degrees);
		double cos = Math.cos(radians);
		double sin = Math.sin(radians);
		double x = v[0] * cos + v[2] * sin;
		double z = -v[0] * sin + v[2] * cos;
		v[0] = x;
		v[2] = z;
	}

	public static void rotateZ(double[] v, double degrees) {
		double radians = Math.toRadians(degrees);
		double cos = Math.cos(radians);
		double sin = Math.sin(radians);
		double x = v[0] * cos - v[1] * sin;
		double y = v[0] * sin + v[1] * cos;
		v[0] = x;
		v[1] = y;
	}

	/** Returns the star of the other system for Kerbol or Kerr, or null for any other body. */
	public static CelestialBody getOtherStar(CelestialBody star) {
		if(star == kerbol) return kerr;
		if(star == kerr) return kerbol;
		return null;
	}

	/** The body a station orbits after an FTL jump to this star: Kerbin for Kerbol, Grav for Kerr; null for any other body. */
	public static CelestialBody getFtlArrival(CelestialBody star) {
		if(star == kerbol) return CelestialRegistry.kerbin();
		if(star == kerr) return CelestialRegistry.byId("grav");
		return null;
	}

	/** Distance in light years between the systems of the two bodies; 0 when they share a star. */
	public static double getLightYearsBetweenSystems(CelestialBody from, CelestialBody to) {
		if(from.getStar() == to.getStar()) return 0;
		return INTERSTELLAR_DISTANCE_LY;
	}

	public static int getLiftoffFuelCost(CelestialBody body, int mass, int thrust, int isp) {
		CBT_Atmosphere atm = body.getDefaultTrait(CBT_Atmosphere.class);
		double drag = atm == null ? 0 : Math.log(atm.getPressure() + 1.0D) / 10.0D;
		double gravity = body.getSurfaceGravity();
		double orbitalDeltaV = Math.sqrt(AstronomyUtil.GRAVITATIONAL_CONSTANT * body.massKg / (body.radiusKm * 1000D));
		double twr = (double) thrust / (mass * gravity);

		double deltaV;
		if(twr < 1) {
			deltaV = Double.MAX_VALUE;
		} else {
			double acceleration = (twr - 1) * gravity;
			double timeToOrbit = orbitalDeltaV / acceleration;
			double gravityLosses = gravity * timeToOrbit * 2D;
			deltaV = orbitalDeltaV + gravityLosses * (1 + drag);
		}

		double g0 = 9.81D;
		double exhaustVelocity = isp * g0;
		double massFraction = 1 - Math.exp(-(deltaV / exhaustVelocity));
		double totalMass = mass / (1 - massFraction);
		double propellantVolume = (totalMass - mass) / 2D;
		return propellantVolume + 100 > Integer.MAX_VALUE ? Integer.MAX_VALUE : MathHelper.ceiling_double_int(propellantVolume * 0.01D) * 100;
	}

	// Kerbin's orbit is the 1 AU reference, so it receives one solar constant of sunlight
	public static final double AU_KM = 13_599_840.256;

	public static final float MAX_APPARENT_SIZE_SURFACE = 24;
	public static final float MAX_APPARENT_SIZE_ORBIT = 160;

	private static boolean initialized = false;

	public static synchronized void init() {
		if(initialized) return;
		initialized = true;

		kerbol = CelestialBody.builder("kerbol")
			.massRadius(1.757e28D, 261_600D)
			.rotationalPeriod(432_000D)
			.color(1.0F, 0.75F, 0.42F)
			.satellites(

				CelestialBody.builder("moho")
					.massRadius(2.526e21D, 250D)
					.orbitalParameters(5_263_138D, 0.2D, 15.0D, 7.0D, 70.0D)
					.rotationalPeriod(1_210_000D)
					.color(0.4863F, 0.4F, 0.3456F)
					.albedo(0.14D),

				CelestialBody.builder("eve")
					.massRadius(1.224e23D, 700D)
					.orbitalParameters(9_832_684D, 0.01D, 0.0D, 2.1D, 15.0D)
					.rotationalPeriod(80_500D)
					.color(0.408F, 0.298F, 0.553F)
					.albedo(0.45D)
					.phaseCurve(PhaseCurve.CLOUDY)
					.traits(new CBT_Atmosphere(Fluids.POTASSIUMPERMANGANATE, 2.0D).and(Fluids.MERCURY, 1.75D).and(Fluids.XENON, 0.75D).and(Fluids.AMMONIA, 0.5D))
					.traits(new CBT_Temperature(146.85F))
					.traits(new CBT_Liquid(Fluids.MERCURY))
					.satellites(

						CelestialBody.builder("gilly")
							.massRadius(1.242e17D, 13D)
							.orbitalParameters(31_500D, 0.55D, 10.0D, 12.0D, 80.0D)
							.rotationalPeriod(28_255D)
							.color(0.612F, 0.494F, 0.439F)
							.albedo(0.10D)
							.asteroid()

					),

				CelestialBody.builder("kerbin") // overworld
					.massRadius(5.292e22D, 600D)
					.orbitalParameters(13_599_840D, 0.0D, 0.0D, 0.0D, 0.0D)
					.rotationalPeriod(21_549D)
					.color(0.608F, 0.914F, 1.0F)
					.albedo(0.31D)
					.cityMask(new ResourceLocation(RefStrings.MODID, "textures/misc/space/kerbin_mask.png"))
					.dimensionId(0)
					.traits(new CBT_Atmosphere(Fluids.NITROGEN, 0.60D).and(Fluids.OXYGEN, 0.25D).and(Fluids.KRYPTON, 0.10D).and(Fluids.CARBONDIOXIDE, 0.05D))
					.traits(new CBT_Liquid())
					.satellites(

						CelestialBody.builder("mun")
							.massRadius(9.76e20D, 200D)
							.orbitalParameters(12_000D, 0.0D, 0.0D, 0.0D, 0.0D)
							.rotationalPeriod(138_984D)
							.color(0.51F, 0.51F, 0.51F)
							.albedo(0.12D)
							.dimensionId(SpaceConfig.moonDimension)
							.tidalLockingTo("kerbin"),

						CelestialBody.builder("minmus")
							.massRadius(2.646e19D, 60D)
							.orbitalParameters(47_000D, 0D, 38.0D, 6.0D, 78.0D)
							.rotationalPeriod(40_400D)
							.color(0.6F, 0.882F, 0.764F)
							.albedo(0.60D)

					),

				CelestialBody.builder("duna")
					.massRadius(4.515e21D, 320D)
					.orbitalParameters(20_726_155D, 0.051D, 0.0D, 0.06D, 135.5D)
					.rotationalPeriod(65_518D)
					.tidalLockingTo("ike")
					.color(0.6471F, 0.2824F, 0.1608F)
					.albedo(0.25D)
					.cityMask(new ResourceLocation(RefStrings.MODID, "textures/misc/space/duna_mask.png"))
					.traits(new CBT_Atmosphere(Fluids.CARBONDIOXIDE, 0.0466D).and(Fluids.NITROGEN, 0.01D).and(Fluids.ARGON, 0.0067D).and(Fluids.OXYGEN, 0.0033D))
					.satellites(

						CelestialBody.builder("ike")
							.massRadius(2.782e20D, 130D)
							.orbitalParameters(3_200D, 0.03D, 0.0D, 0.2D, 0.0D)
							.rotationalPeriod(65_518D)
							.tidalLockingTo("duna")
							.color(0.533F, 0.502F, 0.526F)
							.albedo(0.10D)

					),

				CelestialBody.builder("dres")
					.massRadius(3.219e20D, 138D)
					.orbitalParameters(40_839_348D, 0.145D, 90.0D, 5.0D, 280.0D)
					.rotationalPeriod(34_800D)
					.color(0.318F, 0.306F, 0.318F)
					.albedo(0.10D),

				CelestialBody.builder("jool")
					.massRadius(4.233e24D, 6_000D)
					.orbitalParameters(68_773_560D, 0.05D, 0.0D, 1.304D, 52.0D)
					.rotationalPeriod(36_000D)
					.color(0.4588F, 0.6784F, 0.3059F)
					.albedo(0.52D)
					.gasGiant()
					.traits(new CBT_Atmosphere(Fluids.HELIUM3, 6.0D).and(Fluids.HYDROGEN, 4.5D).and(Fluids.CHLORINE, 3.0D).and(Fluids.NEON, 1.5D))
					.atmosphereTint(120F / 255F, 178F / 255F, 72F / 255F)
					.satellites(

						CelestialBody.builder("laythe")
							.massRadius(2.94e22D, 500D)
							.orbitalParameters(27_184D, 0.0D, 0.0D, 0.0D, 0.0D)
							.rotationalPeriod(52_981D)
							.tidalLockingTo("jool")
							.color(0.388F, 0.384F, 0.851F)
							.albedo(0.30D)
							.cityMask(new ResourceLocation(RefStrings.MODID, "textures/misc/space/laythe_mask.png"))
							.traits(new CBT_Atmosphere(Fluids.NITROGEN, 0.27D).and(Fluids.OXYGEN, 0.1125D).and(Fluids.KRYPTON, 0.045D).and(Fluids.CARBONDIOXIDE, 0.0225D).and(Fluids.XENON, 0.15D))
							.traits(new CBT_Temperature(4F))
							.traits(new CBT_Liquid()),

						CelestialBody.builder("vall")
							.massRadius(3.109e21D, 300D)
							.orbitalParameters(43_152D, 0.0D, 0.0D, 0.0D, 0.0D)
							.rotationalPeriod(105_962D)
							.tidalLockingTo("jool")
							.color(0.773F, 0.843F, 0.855F)
							.albedo(0.60D),

						CelestialBody.builder("tylo")
							.massRadius(4.233e22D, 600D)
							.orbitalParameters(68_500D, 0.0D, 0.0D, 0.025D, 0.0D)
							.rotationalPeriod(211_926D)
							.tidalLockingTo("jool")
							.color(0.875F, 0.863F, 0.851F)
							.albedo(0.40D),

						CelestialBody.builder("bop")
							.massRadius(3.726e19D, 65D)
							.orbitalParameters(128_500D, 0.235D, 25.0D, 15D, 10.0D)
							.rotationalPeriod(544_507D)
							.tidalLockingTo("jool")
							.color(0.329F, 0.302F, 0.263F)
							.albedo(0.10D)
							.asteroid(),

						CelestialBody.builder("pol")
							.massRadius(1.081e19D, 44D)
							.orbitalParameters(179_890D, 0.171D, 15.0D, 4.25D, 2.0D)
							.rotationalPeriod(901_902D)
							.tidalLockingTo("jool")
							.color(0.541F, 0.478F, 0.373F)
							.albedo(0.40D)
							.asteroid()

					),

				CelestialBody.builder("sarnus")
					.massRadius(1.2299e24D, 5_300D)
					.orbitalParameters(125_798_522D, 0.0534D, 0.0D, 2.02D, 184.0D)
					.rotationalPeriod(28_500D)
					.color(1F, 0.6862F, 0.5882F)
					.albedo(0.50D)
					.rings(10.0D, 3D, 0.6F, 0.4F, 0.3F)
					.gasGiant()
					.traits(new CBT_Atmosphere(Fluids.HYDROGEN, 6.3D).and(Fluids.HELIUM3, 4.9D).and(Fluids.GAS, 2.1D).and(Fluids.NITROGEN, 0.7D))
					.atmosphereTint(228F / 255F, 125F / 255F, 92F / 255F)
					.satellites(

						CelestialBody.builder("hale")
							.massRadius(1.2166e16D, 6D)
							.orbitalParameters(10_488D, 0D, 0.0D, 1.0D, 55.0D)
							.rotationalPeriod(23_555D)
							.tidalLockingTo("sarnus")
							.color(0.306F, 0.259F, 0.235F)
							.albedo(0.20D)
							.asteroid(),

						CelestialBody.builder("ovok")
							.massRadius(1.9865e17D, 26D)
							.orbitalParameters(12_169D, 0.01D, 0.0D, 1.5D, 55.0D)
							.rotationalPeriod(29_440D)
							.tidalLockingTo("sarnus")
							.color(0.361F, 0.361F, 0.361F)
							.albedo(0.50D)
							.asteroid(),

						CelestialBody.builder("eeloo")
							.massRadius(1.115e21D, 210D)
							.orbitalParameters(19_106D, 0.0034D, 260.0D, 2.3D, 55.0D)
							.rotationalPeriod(57_915D)
							.tidalLockingTo("sarnus")
							.color(0.62F, 0.647F, 0.655F)
							.albedo(0.60D),

						CelestialBody.builder("slate")
							.massRadius(2.965e22D, 540D)
							.orbitalParameters(42_593D, 0.04D, 0.0D, 2.3D, 55.0D)
							.rotationalPeriod(192_771D)
							.tidalLockingTo("sarnus")
							.color(0.81F, 0.62F, 0.483F)
							.albedo(0.30D),

						CelestialBody.builder("tekto")
							.massRadius(2.883e21D, 280D)
							.orbitalParameters(97_355D, 0.028D, 0.0D, 9.4D, 55.0D)
							.rotationalPeriod(666_154D)
							.tidalLockingTo("sarnus")
							.color(0.357F, 0.47F, 0.313F)
							.albedo(0.22D)
							.phaseCurve(PhaseCurve.CLOUDY)
							.traits(new CBT_Atmosphere(Fluids.NITROGEN, 1.17D).and(Fluids.GAS, 0.06D))

					),

				CelestialBody.builder("urlum")
					.massRadius(1.7896e23D, 2_177D)
					.orbitalParameters(254_317_012D, 0.045D, 0.0D, 0.64D, 61.0D)
					.rotationalPeriod(41_000D)
					.color(0.67F, 0.86F, 0.922F)
					.albedo(0.50D)
					.rings(6.0D, 3D, 0.6F, 0.8F, 0.9F)
					.gasGiant()
					.traits(new CBT_Atmosphere(Fluids.HYDROGEN, 5.81D).and(Fluids.HELIUM4, 1.05D).and(Fluids.GAS, 0.14D))
					.atmosphereTint(118F / 255F, 158F / 255F, 165F / 255F)
					.satellites(

						CelestialBody.builder("polta")
							.massRadius(1.3512e21D, 220D)
							.orbitalParameters(11_728D, 0.002D, 60.0D, 2.45D, 40.0D)
							.rotationalPeriod(73_017D)
							.tidalLockingTo("urlum")
							.color(0.31F, 0.377F, 0.33F)
							.albedo(0.30D),

						CelestialBody.builder("priax")
							.massRadius(5.0691e19D, 74D)
							.orbitalParameters(11_728D, 0.002D, 0.0D, 2.5D, 40.0D)
							.rotationalPeriod(73_017D)
							.tidalLockingTo("urlum")
							.color(0.251F, 0.24F, 0.212F)
							.albedo(0.20D)
							.asteroid(),

						CelestialBody.builder("wal")
							.massRadius(7.4427e21D, 370D)
							.orbitalParameters(67_553D, 0.023D, 0.0D, 1.9D, 40.0D)
							.rotationalPeriod(1_009_410D)
							.tidalLockingTo("urlum")
							.color(0.502F, 0.42F, 0.224F)
							.albedo(0.20D)
							.satellites(

								CelestialBody.builder("tal")
									.massRadius(3.2e18D, 22D)
									.orbitalParameters(3_109D, 0.0D, 0.0D, 1.9D, 40.0D)
									.rotationalPeriod(48_874D)
									.tidalLockingTo("wal")
									.color(0.596F, 0.51F, 0.416F)
									.albedo(0.20D)
									.asteroid()

							)

					),

				CelestialBody.builder("neidon")
					.massRadius(2.1228e23D, 2_145D)
					.orbitalParameters(409_355_192D, 0.01276D, 0.0D, 1.27D, 259.0D)
					.rotationalPeriod(40_250D)
					.color(0.424F, 0.298F, 0.659F)
					.albedo(0.44D)
					.gasGiant()
					.traits(new CBT_Atmosphere(Fluids.HYDROGEN, 4.98D).and(Fluids.HELIUM4, 0.9D).and(Fluids.GAS, 0.12D))
					.atmosphereTint(0.424F, 0.298F, 0.659F)
					.satellites(

						CelestialBody.builder("thatmo")
							.massRadius(2.788e21D, 286D)
							.orbitalParameters(32_301D, 0.00043D, 0.0D, 161.1D, 66.0D)
							.rotationalPeriod(306_443D)
							.tidalLockingTo("neidon")
							.color(0.757F, 0.765F, 0.773F)
							.albedo(0.60D)
							.traits(new CBT_Atmosphere(Fluids.NITROGEN, 0.01D)),

						CelestialBody.builder("nissee")
							.massRadius(5.951e18D, 30D)
							.orbitalParameters(487_744D, 0.72D, 0.0D, 29.56D, 66.0D)
							.rotationalPeriod(27_924D)
							.color(0.173F, 0.149F, 0.118F)
							.albedo(0.30D)

					),

				CelestialBody.builder("plock")
					.massRadius(7.768e20D, 189D)
					.orbitalParameters(535_833_706D, 0.26D, 50.0D, 6.15D, 260.0D)
					.rotationalPeriod(106_309D)
					.color(0.737F, 0.592F, 0.443F)
					.albedo(0.50D)
					.satellites(

						CelestialBody.builder("karen")
							.massRadius(7.014e19D, 85D)
							.orbitalParameters(2_458D, 0.0D, 50.0D, 0.0D, 260.0D)
							.rotationalPeriod(106_327D)
							.tidalLockingTo("plock")
							.color(0.483F, 0.392F, 0.341F)
							.albedo(0.38D)

					)

			)
			.build();

		CelestialRegistry.register(kerbol);

		// Kerr black hole system (KSS2): a second star system, registered right after Kerbol
		kerr = CelestialBody.builder("kerr") // intermediate-mass black hole
			.massRadius(8.54e34D, 1_269_012D)
			.rotationalPeriod(200D)
			.color(0.608F, 0.741F, 1.0F)
			.blackHole()
			.satellites(

				CelestialBody.builder("theall") // dark star
					.massRadius(3.622e28D, 15_708D)
					.orbitalParameters(4_487_936D, 0.1D, 0.0D, 210.0D, 180.0D)
					.rotationalPeriod(999D)
					.color(0.0F, 0.046F, 0.158F)
					.albedo(0.05D)
					.universe(),

				CelestialBody.builder("thehub") // artificial sphere
					.massRadius(4.761e23D, 1_800D)
					.orbitalParameters(10_471_851D, 0.3D, 0.0D, 90.0D, 0.0D)
					.rotationalPeriod(10_810D)
					.color(0.966F, 0.966F, 0.966F)
					.albedo(0.75D),

				CelestialBody.builder("grav") // ocean world, tidally locked to Kerr
					.massRadius(1.31e23D, 828D)
					.orbitalParameters(12_396_548D, 0.133D, 164.0D, 9.66D, 0.0D)
					.rotationalPeriod(3_632D)
					.tidalLockingTo("kerr")
					.color(0.251F, 0.4039F, 0.2941F)
					.cityMask(new ResourceLocation(RefStrings.MODID, "textures/misc/space/grav_mask.png"))
					.dimensionId(SpaceConfig.gravDimension)
					.albedo(0.10D)
					.phaseCurve(PhaseCurve.CLOUDY)
					.traits(new CBT_Atmosphere(Fluids.CARBONDIOXIDE, 2.75D).and(Fluids.NITROGEN, 1.25D).and(Fluids.OXYGEN, 0.55D).and(Fluids.CHLORINE, 0.1D).and(Fluids.ARGON, 0.05D))
					.traits(new CBT_Temperature(67.85F))
					.traits(new CBT_Liquid(Fluids.GRAV_BRINE))
					.atmosphereTint(0.565F, 0.796F, 1.0F)

			)
			.build();

		CelestialRegistry.register(kerr);

		// Dimensions outside any star system: always registered last, after every real star system
		CelestialRegistry.register(CelestialBody.builder("nether")
			.massRadius(5.0e22D, 600D)
			.standalone()
			.dimensionId(-1)
			.color(0.55F, 0.12F, 0.12F)
			.traits(new CBT_Atmosphere(Fluids.OXYGEN, 1.0D), new CBT_Temperature(30F))
			.build());

		CelestialRegistry.register(CelestialBody.builder("end")
			.massRadius(3.0e22D, 300D)
			.standalone()
			.dimensionId(1)
			.color(0.91F, 0.87F, 0.68F)
			.traits(new CBT_Atmosphere(Fluids.OXYGEN, 1.0D), new CBT_Temperature(-20F))
			.build());
	}
}
