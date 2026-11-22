package com.hbm.dim.trait;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.util.AstronomyUtil;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Surface temperature. The trait value is a pin: a body with an effective temperature trait
 * keeps that value. Bodies without one compute their base equilibrium temperature on the fly
 * from star distance, atmospheric pressure and internal heat.
 */
public class CBT_Temperature extends CelestialBodyTrait {

	public float degrees; // Base equilibrium temperature, in Celsius

	// Airless blackbody equilibrium temperature at 1 AU from Kerbol, in Kelvin. Falls off as
	// 1/sqrt(distance). Lowered from 268 so Kerbin still lands at ~15C once the geothermal term adds
	// its own ~+5C.
	private static final float BASE_TEMPERATURE_AT_1AU_K = 263.0F;

	// Geothermal (internal-heat) offset: large, fast-rotating bodies stay geologically active and warm;
	// small, slow ones froze through and run cold. Activity is measured in log2 steps from a neutral
	// mid-size body.
	private static final float GEO_NEUTRAL_RADIUS_KM = 300.0F;
	private static final float GEO_NEUTRAL_PERIOD_S = 60000.0F;
	private static final float GEO_ROTATION_WEIGHT = 0.5F; // rotation matters half as much as size
	private static final float GEO_SCALE = 3.0F; // Celsius per log2 step of activity
	private static final float GEO_MAX_WARMING = 25.0F;
	private static final float GEO_MAX_COOLING = 15.0F;

	private static final float ABSOLUTE_ZERO = -273.15F;

	private static final float MIN_TEMPERATURE = -268.0F;

	// Above this the body has cooked its air away, and anything vented onto it goes the same way
	public static final float ATMOSPHERE_BOILOFF = 500.0F;

	// Greenhouse warming, applied as GREENHOUSE_PER_ATM * ln(1 + pressure) Kelvin
	private static final float GREENHOUSE_PER_ATM = 30.0F;

	// Day->night cooling on an airless body, before atmospheric attenuation
	public static final float NIGHT_DROP_AIRLESS = 200.0F;

	// How quickly atmosphere suppresses the night drop: drop *= 1 / (1 + p * this)
	private static final float NIGHT_ATMO_INSULATION = 6.0F;

	public static final float ECLIPSE_DROP = 30.0F; // scaled by eclipse coverage

	// In orbit there's no atmosphere or ground to buffer, so an eclipsed station radiates toward
	// deep space. We attenuate the sunlit Kelvin temperature by (1 - coverage)^0.25 (flux^0.25 for a
	// blackbody) down toward this floor, so a full eclipse plunges below zero rather than nudging down.
	private static final float ORBIT_ECLIPSE_FLOOR_K = 60.0F;

	// Altitude affects temperature between these heights, fading atmosphere's warmth to nothing by the top
	public static final int ATMO_ALTITUDE_FLOOR = 300;
	public static final int ATMO_ALTITUDE_CEILING = 1000;

	// Local climate offset: (vanilla biomeTemp - neutral) * scale, in Celsius (~0 icy, ~0.8 temperate, ~2 desert)
	private static final float BIOME_TEMPERATURE_NEUTRAL = 0.8F;
	private static final float BIOME_TEMPERATURE_SCALE = 15.0F;

	// Biome offset is averaged over a (2*radius/step + 1)^2 grid to blend across biome borders (5x5 over ~16 blocks)
	private static final int BIOME_BLEND_RADIUS = 8;
	private static final int BIOME_BLEND_STEP = 4;

	public CBT_Temperature() {
		this.degrees = 20;
	}

	public CBT_Temperature(float degrees) {
		this.degrees = degrees;
	}

	@Override
	public CBT_Temperature copy() {
		return new CBT_Temperature(degrees);
	}

	public static float getBaseTemperature(World world, CelestialBody body) {
		if(body == null) return 20;

		CBT_Temperature pin = CelestialState.getTrait(world, body, CBT_Temperature.class);

		// Standalone bodies live outside any star system: no sun, no orbit, just the pin
		if(body.isStandalone()) return pin != null ? pin.degrees : 20;

		// The star itself has no surface temperature
		if(body.getStar() == body) return Float.NaN;

		// A declared or commanded trait is a hand-authored pin and wins over physics
		if(pin != null) return pin.degrees;

		if(world == null) return 20;

		double distanceKm = OrbitalMechanics.calculateDistanceFromStar(world, body);

		float kelvin = calculateInsolationKelvin(distanceKm);
		kelvin += calculateGreenhouse(world, body);
		kelvin += calculateGeothermalOffset(body);

		float temperature = kelvin + ABSOLUTE_ZERO;
		if(temperature < ABSOLUTE_ZERO) temperature = ABSOLUTE_ZERO;

		return temperature;
	}

	// Bare blackbody equilibrium from star distance, in Kelvin. No atmosphere, no internal heat.
	private static float calculateInsolationKelvin(double distanceKm) {
		double distanceAU = distanceKm / AstronomyUtil.KM_IN_AU;
		if(distanceAU < 1e-4) distanceAU = 1e-4; // guard against divide-by-zero right on the star

		return (float)(BASE_TEMPERATURE_AT_1AU_K / Math.sqrt(distanceAU));
	}

	// A station hangs in vacuum: only insolation and eclipse matter. Hand-authored surface pins,
	// greenhouse and geothermal all belong to the body below, not to the orbit.
	public static float calculateOrbitTemperature(double distanceKm) {
		float temperature = calculateInsolationKelvin(distanceKm) + ABSOLUTE_ZERO;
		return temperature < ABSOLUTE_ZERO ? ABSOLUTE_ZERO : temperature;
	}

	// Greenhouse warming from a body's effective atmosphere, in Kelvin
	public static float calculateGreenhouse(World world, CelestialBody body) {
		CBT_Atmosphere atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
		if(atmosphere == null) return 0;

		double pressure = atmosphere.getPressure();
		if(pressure <= 0) return 0;

		return (float)(GREENHOUSE_PER_ATM * Math.log1p(pressure));
	}

	// See GEO_* constants. Doubling radius or halving rotation period is one log2 step of activity.
	public static float calculateGeothermalOffset(CelestialBody body) {
		if(body.radiusKm <= 0) return 0;

		double periodSeconds = body.rotationalPeriod;
		if(periodSeconds <= 0) return 0;

		float sizeTerm = (float)(Math.log(body.radiusKm / GEO_NEUTRAL_RADIUS_KM) / Math.log(2));
		float spinTerm = (float)(Math.log(GEO_NEUTRAL_PERIOD_S / periodSeconds) / Math.log(2));

		float offset = GEO_SCALE * (sizeTerm + GEO_ROTATION_WEIGHT * spinTerm);

		if(offset > GEO_MAX_WARMING) offset = GEO_MAX_WARMING;
		if(offset < -GEO_MAX_COOLING) offset = -GEO_MAX_COOLING;

		return offset;
	}

	public static float getCurrentTemperature(World world, CelestialBody body, int x, int y, int z) {
		if(body == null) return 20;

		// A station sits in vacuum, so nothing about the body below reaches it - only its distance from the star
		if(world != null && world.provider instanceof WorldProviderOrbit) {
			OrbitalStation station = getStation(world, x, z);

			double distanceKm = OrbitalMechanics.calculateDistanceFromStar(world, station != null ? station.orbiting : body);
			if(station != null && station.target != null) {
				double progress = station.getTransferProgress(0);
				if(progress > 0) {
					double targetKm = OrbitalMechanics.calculateDistanceFromStar(world, station.target);
					distanceKm = distanceKm + (targetKm - distanceKm) * MathHelper.clamp_double(progress, 0, 1);
				}
			}

			float temperature = calculateOrbitTemperature(distanceKm);

			double eclipse = ((WorldProviderOrbit)world.provider).getEclipseAmount(x, z);
			if(eclipse > 0) {
				float sunlitK = temperature - ABSOLUTE_ZERO;
				float attenuation = (float)Math.pow(1.0 - eclipse, 0.25);
				float eclipsedK = ORBIT_ECLIPSE_FLOOR_K + (sunlitK - ORBIT_ECLIPSE_FLOOR_K) * attenuation;
				temperature = eclipsedK + ABSOLUTE_ZERO;
			}

			return temperature < MIN_TEMPERATURE ? MIN_TEMPERATURE : temperature;
		}

		float temperature = getBaseTemperature(world, body);
		if(body.isStandalone()) return temperature;
		if(Float.isNaN(temperature) || world == null) return temperature;

		// A thick atmosphere retains heat overnight; an airless body swings hard
		CBT_Atmosphere atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
		double pressure = atmosphere != null ? atmosphere.getPressure() : 0;
		float nightDrop = NIGHT_DROP_AIRLESS / (1.0F + (float)pressure * NIGHT_ATMO_INSULATION);

		// Climbing out fades the atmosphere's warmth to the airless value, reached at the ceiling
		if(pressure > 0 && y > ATMO_ALTITUDE_FLOOR) {
			float fade = Math.min(1.0F, (float)(y - ATMO_ALTITUDE_FLOOR) / (ATMO_ALTITUDE_CEILING - ATMO_ALTITUDE_FLOOR));
			float greenhouse = (float)(GREENHOUSE_PER_ATM * Math.log1p(pressure));
			temperature -= greenhouse * fade;
			nightDrop += (NIGHT_DROP_AIRLESS - nightDrop) * fade;
		}

		// Vanilla celestial angle: 0 at noon, 0.5 at midnight. cos(angle*2pi) is +1 at noon, -1 at midnight.
		float celestialAngle = world.getCelestialAngle(1.0F);
		float dayFactor = 0.5F + (float)Math.cos(celestialAngle * 2.0F * Math.PI) * 0.5F; // 1 at noon, 0 at midnight
		temperature -= nightDrop * (1.0F - dayFactor);

		double eclipse = OrbitalMechanics.getEclipseAmount(world, body);
		if(eclipse > 0) temperature -= (float)(ECLIPSE_DROP * eclipse);

		// Night/eclipse drops subtract in Celsius, so a cold body can underflow
		if(temperature < MIN_TEMPERATURE) temperature = MIN_TEMPERATURE;

		return temperature;
	}

	// The body a position is exposed to: in orbit that's whatever the local station circles, otherwise
	// the body registered for the world.
	public static CelestialBody getBodyAt(World world, int x, int z) {
		if(world != null && world.provider instanceof WorldProviderOrbit) {
			OrbitalStation station = getStation(world, x, z);
			return station != null ? station.orbiting : null;
		}

		return CelestialRegistry.getBody(world);
	}

	private static OrbitalStation getStation(World world, int x, int z) {
		if(world == null || !(world.provider instanceof WorldProviderOrbit)) return null;
		return world.isRemote ? OrbitalStation.clientStation : OrbitalStation.getStationFromPosition(x, z);
	}

	// Local-only climate delta (never folded into the celestial base). Distance-weighted average so it ramps
	// across biome borders instead of snapping. Standalone bodies have no surface biomes.
	public static float getBiomeOffset(World world, int x, int y, int z) {
		if(world == null) return 0;
		if(world.provider instanceof WorldProviderOrbit) return 0;

		CelestialBody body = CelestialRegistry.getBody(world);
		if(body == null || body.isStandalone()) return 0;

		float weightedSum = 0;
		float totalWeight = 0;

		for(int dx = -BIOME_BLEND_RADIUS; dx <= BIOME_BLEND_RADIUS; dx += BIOME_BLEND_STEP) {
			for(int dz = -BIOME_BLEND_RADIUS; dz <= BIOME_BLEND_RADIUS; dz += BIOME_BLEND_STEP) {
				BiomeGenBase biome = world.getBiomeGenForCoords(x + dx, z + dz);
				if(biome == null) continue;

				// getFloatTemperature already tapers with altitude above y=64
				float offset = (biome.getFloatTemperature(x + dx, y, z + dz) - BIOME_TEMPERATURE_NEUTRAL) * BIOME_TEMPERATURE_SCALE;
				float weight = 1.0F / (1 + MathHelper.sqrt_float(dx * dx + dz * dz));

				weightedSum += offset * weight;
				totalWeight += weight;
			}
		}

		return totalWeight > 0 ? weightedSum / totalWeight : 0;
	}

	// Outdoor temperature + biome offset, unless the position is inside a sealed room
	public static float getLocalTemperature(World world, CelestialBody body, int x, int y, int z) {
		float roomTemperature = ChunkAtmosphereManager.proxy.getRoomTemperature(world, x, y, z);
		if(!Float.isNaN(roomTemperature)) return roomTemperature;

		return getCurrentTemperature(world, body, x, y, z) + getBiomeOffset(world, x, y, z);
	}

	// Called periodically on the server. Pinned bodies boil off too, because the pin wins over physics.
	public static void updateAtmosphereBoiloff(World world) {
		if(world == null || world.isRemote) return;

		for(CelestialBody body : CelestialRegistry.all()) {
			if(body.isStandalone() || body.getStar() == body) continue;
			if(!CelestialState.hasTrait(world, body, CBT_Atmosphere.class)) continue;

			float base = getBaseTemperature(world, body);
			if(Float.isNaN(base) || base <= ATMOSPHERE_BOILOFF) continue;

			CelestialState.removeTrait(world, body, CBT_Atmosphere.class);
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setFloat("c", degrees);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		degrees = nbt.getFloat("c");
	}

	@Override
	public void writeToBytes(ByteBuf buf) {
		buf.writeFloat(degrees);
	}

	@Override
	public void readFromBytes(ByteBuf buf) {
		degrees = buf.readFloat();
	}
}
