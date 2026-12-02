package com.hbm.saveddata.satellites;

import com.hbm.items.ModItems;

import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

public class SatelliteHorizons extends SatelliteBase {
	
	public SatelliteHorizons() { }

	@Override public String getType() { return "PAYLOAD_UNKNOWN"; }
	
	@Override public boolean isTrackable() { return false; }
	
	@Override
	public IChatComponent[] getInfo(World world) {
		return new IChatComponent[] {
				new ChatComponentTranslation(ModItems.sat_gerald.getUnlocalizedName() + ".name")
		};
	}
}
