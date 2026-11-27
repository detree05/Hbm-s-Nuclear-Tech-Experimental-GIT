package com.hbm.saveddata.satellites;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ModItems;
import com.hbm.items.special.ItemSatellite.EnumSatType;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

public class SatelliteHubble extends SatelliteBase {

	public String body = "";

	@Override
	public String getType() {
		return "HUBBLE";
	}

	@Override
	public void onOrbit(World world, double x, double y, double z) {
		CelestialBody body = CelestialRegistry.getBody(world);
		if(body != null) this.body = body.id;
		super.onOrbit(world, x, y, z);
	}

	@Override
	public IChatComponent[] getInfo(World world) {
		IChatComponent name = new ChatComponentTranslation(ModItems.satellite.getUnlocalizedName(new ItemStack(ModItems.satellite, 1, EnumSatType.HUBBLE.ordinal())) + ".name");

		if(this.body.isEmpty()) {
			return new IChatComponent[] { name };
		}

		return new IChatComponent[] {
				name,
				new ChatComponentTranslation("satellite.hubble.body", new ChatComponentTranslation("body." + this.body))
		};
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setString("body", this.body);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.body = nbt.getString("body");
	}
}
