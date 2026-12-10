package com.hbm.saveddata.satellites;

import com.hbm.util.AstronomyUtil;

import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public class SatelliteOrbit {

	public static final float DEFAULT_INCLINATION = 0F;
	public static final float MIN_INCLINATION = -180F;
	public static final float MAX_INCLINATION = 180F;
	public static final float MIN_ORBIT_SPEED = 18.8F;
	public static final float MAX_ORBIT_SPEED = 23.4F;
	public static final float DEFAULT_ORBIT_SPEED = 20.9F;
	public static final float REFERENCE_SPEED = (float) (2.0D * Math.PI * AstronomyUtil.DEFAULT_ALTITUDE_KM * 20.0D / 600.0D);
	public static final float MIN_BLINK_PERIOD = 0.3F;
	public static final float MAX_BLINK_PERIOD = 1.0F;
	public static final boolean DEFAULT_IS_BLINKING = false;
	public static final float DEFAULT_BLINK_PERIOD = MIN_BLINK_PERIOD;
	public static final float DEFAULT_PHASE_OFFSET = 0F;
	public static final double FREQUENCY_ANGLE_STEP = 137.508D;

	/** Shared client-side render orbit for orbital stations. */
	public static final SatelliteOrbit STATION_ORBIT = new SatelliteOrbit();

	static {
		STATION_ORBIT.color = 0xFFFFFF;
		STATION_ORBIT.inclination = 67F;
	}

	public float inclination = DEFAULT_INCLINATION;
	public float orbitSpeed = DEFAULT_ORBIT_SPEED;
	public float phaseOffset = DEFAULT_PHASE_OFFSET;
	public boolean isBlinking = DEFAULT_IS_BLINKING;
	public float blinkPeriod = DEFAULT_BLINK_PERIOD;
	public int color = 0xFFFFFF;
	// Client-side sync only, set by PermaSyncHandler; not written to NBT and not part of serialize/deserialize.
	public int typeId = -1;

	public void readFromNBT(NBTTagCompound nbt, int defaultColor) {
		if(nbt == null) nbt = new NBTTagCompound();

		inclination = clamp(nbt.hasKey("satInclination") ? nbt.getFloat("satInclination") : DEFAULT_INCLINATION, MIN_INCLINATION, MAX_INCLINATION, DEFAULT_INCLINATION);
		orbitSpeed = clamp(nbt.hasKey("satSpeed") ? nbt.getFloat("satSpeed") : DEFAULT_ORBIT_SPEED, MIN_ORBIT_SPEED, MAX_ORBIT_SPEED, DEFAULT_ORBIT_SPEED);
		float phase = nbt.hasKey("satPhaseOffset") ? nbt.getFloat("satPhaseOffset") : DEFAULT_PHASE_OFFSET;
		if(Float.isNaN(phase) || Float.isInfinite(phase)) phase = DEFAULT_PHASE_OFFSET;
		phaseOffset = wrapDegrees(phase);
		isBlinking = nbt.hasKey("satIsBlinking") ? nbt.getBoolean("satIsBlinking") : DEFAULT_IS_BLINKING;
		blinkPeriod = clamp(nbt.hasKey("satBlink") ? nbt.getFloat("satBlink") : DEFAULT_BLINK_PERIOD, MIN_BLINK_PERIOD, MAX_BLINK_PERIOD, DEFAULT_BLINK_PERIOD);
		color = (nbt.hasKey("satColor") ? nbt.getInteger("satColor") : defaultColor) & 0xFFFFFF;
	}

	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setFloat("satInclination", inclination);
		nbt.setFloat("satSpeed", orbitSpeed);
		nbt.setFloat("satPhaseOffset", phaseOffset);
		nbt.setBoolean("satIsBlinking", isBlinking);
		nbt.setFloat("satBlink", blinkPeriod);
		nbt.setInteger("satColor", color);
	}

	public void serialize(ByteBuf buf) {
		buf.writeFloat(inclination);
		buf.writeFloat(orbitSpeed);
		buf.writeFloat(phaseOffset);
		buf.writeBoolean(isBlinking);
		buf.writeFloat(blinkPeriod);
		buf.writeInt(color);
	}

	public void deserialize(ByteBuf buf) {
		inclination = buf.readFloat();
		orbitSpeed = buf.readFloat();
		phaseOffset = buf.readFloat();
		isBlinking = buf.readBoolean();
		blinkPeriod = buf.readFloat();
		color = buf.readInt();
	}

	public static SatelliteOrbit fromStack(ItemStack stack) {
		SatelliteOrbit orbit = new SatelliteOrbit();
		orbit.readFromNBT(stack == null ? null : stack.stackTagCompound, XSatelliteRegistry.getDefaultColor(stack));
		return orbit;
	}

	public void writeToStack(ItemStack stack) {
		if(stack == null) return;
		if(stack.stackTagCompound == null) stack.stackTagCompound = new NBTTagCompound();
		writeToNBT(stack.stackTagCompound);
	}

	public float getRadius() {
		return (float) (AstronomyUtil.DEFAULT_ALTITUDE_KM * Math.pow(REFERENCE_SPEED / orbitSpeed, 2.0D));
	}

	public static double getPeriodTicks(float orbitSpeed) {
		return 600.0D * Math.pow(REFERENCE_SPEED / orbitSpeed, 3.0D);
	}

	public float getAngle(double worldTicks, int freq) {
		double periodTicks = getPeriodTicks(orbitSpeed);
		double angle = -worldTicks * (360.0D / periodTicks) + phaseOffset + freq * FREQUENCY_ANGLE_STEP;
		return wrapDegrees(angle);
	}

	public float getBlinkAlpha(double worldTicks) {
		if(!isBlinking) return 1F;

		double cycleTicks = Math.max(1.0D, blinkPeriod * 20.0D);
		float alpha = 1F - (float) (worldTicks % cycleTicks) / (float) cycleTicks;
		return Math.max(0F, Math.min(1F, alpha));
	}

	private static float clamp(float value, float min, float max, float defaultValue) {
		if(Float.isNaN(value) || Float.isInfinite(value)) return defaultValue;
		return Math.max(min, Math.min(max, value));
	}

	private static float wrapDegrees(double angle) {
		float wrapped = (float) (angle % 360.0D);
		if(wrapped < 0F) wrapped += 360F;
		return wrapped;
	}
}
