package com.hbm.dim.trait;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Defines a liquid table / fluid cycle of a body. It doesn't have to be water.
 */
public class CBT_Liquid extends CelestialBodyTrait {

	public FluidType fluid;

	public CBT_Liquid() {
		this(Fluids.WATER);
	}

	public CBT_Liquid(FluidType fluid) {
		this.fluid = fluid;
	}

	@Override
	public CBT_Liquid copy() {
		return new CBT_Liquid(fluid);
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setInteger("fluid", fluid.getID());
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		FluidType read = Fluids.fromID(nbt.getInteger("fluid"));
		fluid = read == Fluids.NONE ? Fluids.WATER : read;
	}

	@Override
	public void writeToBytes(ByteBuf buf) {
		buf.writeInt(fluid.getID());
	}

	@Override
	public void readFromBytes(ByteBuf buf) {
		FluidType read = Fluids.fromID(buf.readInt());
		fluid = read == Fluids.NONE ? Fluids.WATER : read;
	}
}
