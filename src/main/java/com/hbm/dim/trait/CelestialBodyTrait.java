package com.hbm.dim.trait;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

public abstract class CelestialBodyTrait {

	/** Must return a deep copy. State code relies on defaults never being handed out for mutation. */
	public abstract CelestialBodyTrait copy();

	public void readFromNBT(NBTTagCompound nbt) { }
	public void writeToNBT(NBTTagCompound nbt) { }

	public void readFromBytes(ByteBuf buf) { }
	public void writeToBytes(ByteBuf buf) { }
}
