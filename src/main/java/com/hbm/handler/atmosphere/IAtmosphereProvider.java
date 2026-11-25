package com.hbm.handler.atmosphere;

import com.hbm.handler.ThreeInts;
import com.hbm.inventory.fluid.FluidType;

import net.minecraft.world.World;

public interface IAtmosphereProvider {

	World getWorld();

	// the maximum distance an object can maintain a blob
	int getMaxBlobRadius();

	// the position to use as root, if it can't be pathed to, the bubble is popped
	ThreeInts getRootPosition();

	// Get atmospheric information
	FluidType getFluidType();
	double getFluidPressure();

	void consume(int amount);
	void produce(int amount);

	/** Adds CO2 to the sealed room, in blob units (1 unit per block = 0.2 atm). */
	void addCO2(double units);
	/** Current CO2 pressure of the sealed room, in atm. */
	double getCO2Pressure();
	/** Removes CO2 from the sealed room, in blob units, and returns the amount actually removed. */
	double absorbCO2(double units);

	void onBlobCreated(AtmosphereBlob blob);

}
