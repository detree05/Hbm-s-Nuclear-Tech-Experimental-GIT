package com.hbm.tileentity.machine;

import java.util.List;

import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereHandler;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePortShapes;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;

public class TileEntityMachineThermalRegulator extends TileEntityMachineBase implements IEnergyReceiverMK2, IFluidStandardTransceiverMK2 {

	public long power;
	public static final long maxPower = 1_000_000;

	public FluidTank water;
	public FluidTank steam;

	public float targetTemperature = 20F;
	public static final float MIN_TEMPERATURE = -273.15F;
	public static final float MAX_TEMPERATURE = 100F;

	public long consumption;
	public boolean stabilizing;
	public boolean sealed;
	public boolean missingPower;
	public boolean missingWater;

	public static final long BASE_CONSUMPTION = 100_000;
	private static final double CONSUMPTION_NORM = 960_000D;
	private static final double WATER_NORM = 9_600D;

	public TileEntityMachineThermalRegulator() {
		super(0);
		water = new FluidTank(Fluids.WATER, 32_000);
		steam = new FluidTank(Fluids.SPENTSTEAM, 32_000);
	}

	protected PortDef[] cachedPorts;
	public PortDef[] getPorts() { if(cachedPorts == null) cachedPorts = TilePortShapes.around(xCoord, yCoord, zCoord); return cachedPorts; }

	// Geometric step by magnitude: 5 below 50, 25 below 200, 100 above; negatives never exceed 25
	public static float getStep(float temperature) {
		float mag = Math.abs(temperature);
		if(mag < 50F) return 5F;
		if(mag < 200F || temperature < 0F) return 25F;
		return 100F;
	}

	public void adjustTarget(boolean decrease) {
		float step = getStep(targetTemperature);
		float raw = targetTemperature + (decrease ? -step : step);

		if(raw <= MIN_TEMPERATURE) {
			targetTemperature = MIN_TEMPERATURE;
		} else {
			// Snap onto the step grid so leaving the off-grid absolute-zero floor lands on clean multiples
			targetTemperature = MathHelper.clamp_float(Math.round(raw / step) * step, MIN_TEMPERATURE, MAX_TEMPERATURE);
		}

		markDirty();
	}

	@Override
	public String getName() {
		return "container.machineThermalRegulator";
	}

	@Override
	public void updateEntity() {

		if(!worldObj.isRemote) {

			this.setupAllPorts(getPorts());
			this.updatePortPIFIFO();

			this.consumption = 0;
			this.stabilizing = false;
			this.missingPower = false;
			this.missingWater = false;

			AtmosphereBlob blob = getBlob();
			this.sealed = blob != null && blob.getBlobSize() > 0;

			if(this.sealed) {
				float outside = blob.getOutsideTemperature();

				if(Math.abs(targetTemperature - outside) >= 0.05F) {
					double required = blob.getThermalPowerForTarget(targetTemperature) / ChunkAtmosphereHandler.TEMPERATURE_INTERVAL;
					double watts = required - blob.getThermalPowerThisTick();

					// Another regulator already holds this target - stand by as a backup
					if(required > 0 ? watts <= 0 : watts >= 0) {
						this.stabilizing = true;
					} else {
						int size = blob.getBlobSize();
						boolean heating = watts > 0;

						float share = Math.abs(blob.getDegreesForPower(watts));

						long draw = (long) Math.ceil(BASE_CONSUMPTION * share * size / CONSUMPTION_NORM);
						if(heating) draw *= 2;
						this.consumption = draw;

						int waterNeed = heating ? 0 : (int) Math.ceil(share * size / WATER_NORM);

						boolean hasPower = power >= draw;
						boolean hasWater = heating || (water.getFill() >= waterNeed && steam.getMaxFill() - steam.getFill() >= waterNeed);

						this.missingPower = !hasPower;
						this.missingWater = !hasWater;

						if(hasPower && hasWater) {
							power -= draw;

							if(!heating) {
								water.setFill(water.getFill() - waterNeed);
								steam.setFill(steam.getFill() + waterNeed);
							}

							blob.addThermalPower(watts);
							this.stabilizing = true;
						}
					}
				}
			}

			this.networkPackNT(25);
		}
	}

	private AtmosphereBlob getBlob() {
		List<AtmosphereBlob> blobs = ChunkAtmosphereManager.proxy.getBlobs(worldObj, xCoord, yCoord, zCoord);
		return blobs.isEmpty() ? null : blobs.get(0);
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(power);
		buf.writeLong(consumption);
		buf.writeFloat(targetTemperature);
		buf.writeBoolean(stabilizing);
		buf.writeBoolean(sealed);
		buf.writeBoolean(missingPower);
		buf.writeBoolean(missingWater);
		water.serialize(buf);
		steam.serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		power = buf.readLong();
		consumption = buf.readLong();
		targetTemperature = buf.readFloat();
		stabilizing = buf.readBoolean();
		sealed = buf.readBoolean();
		missingPower = buf.readBoolean();
		missingWater = buf.readBoolean();
		water.deserialize(buf);
		steam.deserialize(buf);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.targetTemperature = nbt.getFloat("targetTemperature");
		water.readFromNBT(nbt, "water");
		steam.readFromNBT(nbt, "steam");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		nbt.setFloat("targetTemperature", targetTemperature);
		water.writeToNBT(nbt, "water");
		steam.writeToNBT(nbt, "steam");
	}

	@Override
	public long getPower() {
		return power;
	}

	@Override
	public void setPower(long power) {
		this.power = power;
	}

	@Override
	public long getMaxPower() {
		return maxPower;
	}

	@Override
	public FluidTank[] getAllTanks() {
		return new FluidTank[] {water, steam};
	}

	@Override
	public FluidTank[] getSendingTanks() {
		return new FluidTank[] {steam};
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return new FluidTank[] {water};
	}

}
