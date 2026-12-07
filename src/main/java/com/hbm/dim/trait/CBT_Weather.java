package com.hbm.dim.trait;

import java.util.Map;
import java.util.Random;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

/**
 * Rain and thunder cycle of a body. Bodies get it automatically while they have a thick enough
 * atmosphere and a liquid ({@link CBT_Liquid}) to rain, and lose it again when they stop qualifying.
 *
 * All times are absolute total world ticks, which every dimension shares with the overworld on
 * both sides. The state only changes when rain or thunder flip, so the trait is edited (and synced)
 * a handful of times per in-game day instead of every tick; rain and thunder strength are derived
 * from the time since the last flip, ramping by {@link #STRENGTH_STEP} per tick like vanilla.
 */
public class CBT_Weather extends CelestialBodyTrait {

	private static final float STRENGTH_STEP = 0.01F;
	private static final double MIN_WEATHER_PRESSURE = 0.5D;

	private static final float LIGHTNING_CLOUD_PRESSURE = 0.5F;
	private static final float LIGHTNING_HAZE_PRESSURE = 3.0F;
	private static final float LIGHTNING_OPAQUE_PRESSURE = 5.0F;
	private static final float CLOUD_LIGHTNING_ACTIVITY = 0.55F;
	private static final float HAZE_LIGHTNING_ACTIVITY = 0.82F;
	private static final int[][] LIGHTNING_BIOME_SAMPLES = new int[][] {
		{0, 0},
		{512, 0},
		{-512, 0},
		{0, 512},
		{0, -512}
	};

	public boolean raining;
	public boolean thundering;
	public boolean canSpawnLightning = true;

	/** Total world tick at which {@link #raining} / {@link #thundering} next flip. */
	public long rainUntil;
	public long thunderUntil;

	/** Total world tick of the last flip and the strength at that moment, the ramp starts from there. */
	public long rainChangedAt;
	public float rainFrom;
	public long thunderChangedAt;
	public float thunderFrom;

	@Override
	public CBT_Weather copy() {
		CBT_Weather copy = new CBT_Weather();
		copy.raining = raining;
		copy.thundering = thundering;
		copy.canSpawnLightning = canSpawnLightning;
		copy.rainUntil = rainUntil;
		copy.thunderUntil = thunderUntil;
		copy.rainChangedAt = rainChangedAt;
		copy.rainFrom = rainFrom;
		copy.thunderChangedAt = thunderChangedAt;
		copy.thunderFrom = thunderFrom;
		return copy;
	}

	public static boolean supportsWeather(World world, CelestialBody body) {
		return body != null && supportsWeather(body, CelestialState.getTraits(world, body));
	}

	private static boolean supportsWeather(CelestialBody body, Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits) {
		if(body.gasGiant) return false;

		CBT_Atmosphere atmosphere = (CBT_Atmosphere) traits.get(CBT_Atmosphere.class);
		if(atmosphere == null || atmosphere.getPressure() <= MIN_WEATHER_PRESSURE) return false;

		CBT_Liquid liquid = (CBT_Liquid) traits.get(CBT_Liquid.class);
		return liquid != null && liquid.fluid != null;
	}

	/**
	 * Called once per server tick. Adds the trait to bodies that gained a weather cycle, removes it
	 * from bodies that lost theirs, and flips rain and thunder whose time has run out.
	 */
	public static void updateGlobalWeather(World world) {
		if(world == null || world.isRemote) return;

		final long time = world.getTotalWorldTime();
		final Random rand = world.rand;

		for(final CelestialBody body : CelestialRegistry.all()) {
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits = CelestialState.getTraits(world, body);
			CBT_Weather weather = (CBT_Weather) traits.get(CBT_Weather.class);

			if(!supportsWeather(body, traits)) {
				if(weather != null) CelestialState.removeTrait(world, body, CBT_Weather.class);
				continue;
			}

			final float severity = getLightningSeverity((CBT_Atmosphere) traits.get(CBT_Atmosphere.class));

			if(weather == null) {
				final boolean canSpawnLightning = sampleCanSpawnLightning(body);
				CelestialState.edit(world, body, CBT_Weather.class, w -> w.start(time, rand, severity, canSpawnLightning));
			} else if(time >= weather.rainUntil || time >= weather.thunderUntil) {
				// Biomes don't change, so it's enough to look whenever a storm could start
				final boolean canSpawnLightning = time >= weather.thunderUntil && sampleCanSpawnLightning(body);
				CelestialState.edit(world, body, CBT_Weather.class, w -> w.advance(time, rand, severity, canSpawnLightning));
			}
		}
	}

	private void start(long time, Random rand, float severity, boolean canSpawnLightning) {
		this.canSpawnLightning = canSpawnLightning;
		raining = false;
		thundering = false;
		rainFrom = 0.0F;
		thunderFrom = 0.0F;
		rainChangedAt = time;
		thunderChangedAt = time;
		rainUntil = time + getClearDuration(rand);
		thunderUntil = time + getThunderClearDuration(rand, severity);
	}

	private void advance(long time, Random rand, float severity, boolean canSpawnLightning) {
		if(time >= thunderUntil) {
			this.canSpawnLightning = canSpawnLightning;
			setThundering(!thundering && canSpawnLightning, time);
			thunderUntil = time + (thundering ? getStormDuration(rand, severity) : getThunderClearDuration(rand, severity));
		}

		if(time >= rainUntil) {
			setRaining(!raining, time);
			if(!raining) {
				setThundering(false, time);
				thunderUntil = time + getThunderClearDuration(rand, severity);
			}
			rainUntil = time + (raining ? getRainDuration(rand) : getClearDuration(rand));
		}
	}

	private void setRaining(boolean raining, long time) {
		if(this.raining == raining) return;
		rainFrom = getRainStrength(time);
		rainChangedAt = time;
		this.raining = raining;
	}

	private void setThundering(boolean thundering, long time) {
		if(this.thundering == thundering) return;
		thunderFrom = getThunderStrength(time);
		thunderChangedAt = time;
		this.thundering = thundering;
	}

	public void forceClear(long time, Random rand, int duration) {
		setRaining(false, time);
		setThundering(false, time);
		rainUntil = time + Math.max(1, duration);
		thunderUntil = time + getClearDuration(rand);
	}

	public void forceRain(long time, Random rand, int duration) {
		setRaining(true, time);
		setThundering(false, time);
		rainUntil = time + Math.max(1, duration);
		thunderUntil = time + getClearDuration(rand);
	}

	/** Without lightning-capable biomes this only rains, the same as a natural storm would. */
	public void forceThunder(long time, int duration) {
		setRaining(true, time);
		setThundering(canSpawnLightning, time);
		rainUntil = time + Math.max(1, duration);
		thunderUntil = time + Math.max(1, duration);
	}

	public void toggleDownfall(long time, Random rand) {
		if(raining) {
			forceClear(time, rand, getClearDuration(rand));
		} else {
			forceRain(time, rand, getRainDuration(rand));
		}
	}

	private static float ramp(boolean rising, float from, long changedAt, double time) {
		float elapsed = (float) Math.max(0.0D, time - changedAt);
		float value = rising ? from + elapsed * STRENGTH_STEP : from - elapsed * STRENGTH_STEP;
		return MathHelper.clamp_float(value, 0.0F, 1.0F);
	}

	/** Rain strength at a total world time, fractional for render interpolation. */
	public float getRainStrength(double time) {
		return ramp(raining, rainFrom, rainChangedAt, time);
	}

	public float getThunderStrength(double time) {
		return ramp(thundering, thunderFrom, thunderChangedAt, time);
	}

	/** Thunder only shows while it is also raining, the same weighting vanilla uses for {@code isThundering}. */
	public float getWeightedThunderStrength(double time) {
		return getRainStrength(time) * getThunderStrength(time);
	}

	private static float getPressure(CBT_Atmosphere atmosphere) {
		return atmosphere != null ? Math.max(0.0F, (float) atmosphere.getPressure()) : 0.0F;
	}

	/** How violent storms are, 0 to 1. Thicker atmospheres storm longer and clear up sooner. */
	public static float getLightningSeverity(CBT_Atmosphere atmosphere) {
		float pressure = getPressure(atmosphere);
		if(pressure > LIGHTNING_HAZE_PRESSURE) {
			float hazeMix = MathHelper.clamp_float((pressure - LIGHTNING_HAZE_PRESSURE) / (LIGHTNING_OPAQUE_PRESSURE - LIGHTNING_HAZE_PRESSURE), 0.0F, 1.0F);
			return 0.65F + hazeMix * 0.35F;
		}

		return MathHelper.clamp_float((pressure - LIGHTNING_CLOUD_PRESSURE) / (LIGHTNING_HAZE_PRESSURE - LIGHTNING_CLOUD_PRESSURE) * 0.65F, 0.0F, 0.65F);
	}

	/** How much lightning is visible from space during a storm, 0 to 1. */
	public static float getLightningActivityFactor(CBT_Atmosphere atmosphere) {
		float pressure = getPressure(atmosphere);
		if(pressure > LIGHTNING_HAZE_PRESSURE) {
			float hazeMix = MathHelper.clamp_float((pressure - LIGHTNING_HAZE_PRESSURE) / (LIGHTNING_OPAQUE_PRESSURE - LIGHTNING_HAZE_PRESSURE), 0.0F, 1.0F);
			return HAZE_LIGHTNING_ACTIVITY + hazeMix * (1.0F - HAZE_LIGHTNING_ACTIVITY);
		}

		float cloudMix = MathHelper.clamp_float((pressure - LIGHTNING_CLOUD_PRESSURE) / (LIGHTNING_HAZE_PRESSURE - LIGHTNING_CLOUD_PRESSURE), 0.0F, 1.0F);
		return CLOUD_LIGHTNING_ACTIVITY + cloudMix * (HAZE_LIGHTNING_ACTIVITY - CLOUD_LIGHTNING_ACTIVITY);
	}

	private static int getStormDuration(Random rand, float severity) {
		int baseDuration = rand.nextInt(12000) + 3600;
		return Math.max(1200, MathHelper.floor_float(baseDuration * (0.95F + severity * 0.45F)));
	}

	private static int getRainDuration(Random rand) {
		return rand.nextInt(12000) + 12000;
	}

	private static int getClearDuration(Random rand) {
		return rand.nextInt(168000) + 12000;
	}

	private static int getThunderClearDuration(Random rand, float severity) {
		int baseDuration = getClearDuration(rand);
		return Math.max(2400, MathHelper.floor_float(baseDuration * (1.05F - severity * 0.45F)));
	}

	// Bodies without a loaded dimension have no biomes to ask, so they are allowed lightning
	private static boolean sampleCanSpawnLightning(CelestialBody body) {
		if(body.dimensionId == CelestialBody.NO_DIMENSION) return true;

		WorldServer world = DimensionManager.getWorld(body.dimensionId);
		if(world == null) return true;

		for(int[] sample : LIGHTNING_BIOME_SAMPLES) {
			if(world.getBiomeGenForCoords(sample[0], sample[1]).canSpawnLightningBolt()) return true;
		}

		return false;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setBoolean("raining", raining);
		nbt.setBoolean("thundering", thundering);
		nbt.setBoolean("canSpawnLightning", canSpawnLightning);
		nbt.setLong("rainUntil", rainUntil);
		nbt.setLong("thunderUntil", thunderUntil);
		nbt.setLong("rainChangedAt", rainChangedAt);
		nbt.setFloat("rainFrom", rainFrom);
		nbt.setLong("thunderChangedAt", thunderChangedAt);
		nbt.setFloat("thunderFrom", thunderFrom);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		raining = nbt.getBoolean("raining");
		thundering = nbt.getBoolean("thundering");
		canSpawnLightning = !nbt.hasKey("canSpawnLightning") || nbt.getBoolean("canSpawnLightning");
		rainUntil = nbt.getLong("rainUntil");
		thunderUntil = nbt.getLong("thunderUntil");
		rainChangedAt = nbt.getLong("rainChangedAt");
		rainFrom = nbt.getFloat("rainFrom");
		thunderChangedAt = nbt.getLong("thunderChangedAt");
		thunderFrom = nbt.getFloat("thunderFrom");
	}

	@Override
	public void writeToBytes(ByteBuf buf) {
		buf.writeBoolean(raining);
		buf.writeBoolean(thundering);
		buf.writeBoolean(canSpawnLightning);
		buf.writeLong(rainUntil);
		buf.writeLong(thunderUntil);
		buf.writeLong(rainChangedAt);
		buf.writeFloat(rainFrom);
		buf.writeLong(thunderChangedAt);
		buf.writeFloat(thunderFrom);
	}

	@Override
	public void readFromBytes(ByteBuf buf) {
		raining = buf.readBoolean();
		thundering = buf.readBoolean();
		canSpawnLightning = buf.readBoolean();
		rainUntil = buf.readLong();
		thunderUntil = buf.readLong();
		rainChangedAt = buf.readLong();
		rainFrom = buf.readFloat();
		thunderChangedAt = buf.readLong();
		thunderFrom = buf.readFloat();
	}
}
