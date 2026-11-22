package com.hbm.dim.trait;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

public class CBT_Lights extends CelestialBodyTrait {

	public int lights;

	public CBT_Lights() { }

	public CBT_Lights(int lights) {
		this.lights = lights;
	}

	@Override
	public CBT_Lights copy() {
		CBT_Lights copy = new CBT_Lights(lights);
		return copy;
	}

	public int getIntensity() {
		if(lights > 10000) return 3;
		if(lights > 2000) return 2;
		if(lights > 400) return 1;
		return 0;
	}

	// Place, break and repair must all use the same rule so the count stays symmetric
	public static boolean isCountedLight(World world, Block block, int y) {
		return block.getLightValue() > 10 && y >= world.provider.getHorizon();
	}

	public void addLight(Block block, int x, int y, int z) {
		lights += block.getLightValue();
	}

	public void removeLight(Block block, int x, int y, int z) {
		lights -= block.getLightValue();
		if(lights < 0) lights = 0;
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setInteger("lights", lights);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		lights = nbt.getInteger("lights");
	}

	@Override
	public void writeToBytes(ByteBuf buf) {
		buf.writeInt(lights);
	}

	@Override
	public void readFromBytes(ByteBuf buf) {
		lights = buf.readInt();
	}
}
