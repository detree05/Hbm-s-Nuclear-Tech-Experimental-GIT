package com.hbm.saveddata.satellites;

import com.hbm.items.ModItems;
import com.hbm.items.special.ItemSatellite.EnumSatType;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

public class SatelliteHubble extends SatelliteBase {

	@Override
	public String getType() {
		return "HUBBLE";
	}

	@Override
	public boolean needsWorldBelow() {
		return false;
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
}
