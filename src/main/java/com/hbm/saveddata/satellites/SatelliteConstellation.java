package com.hbm.saveddata.satellites;

import com.hbm.items.ModItems;
import com.hbm.items.special.ItemSatellite.EnumSatType;
import com.hbm.saveddata.SatelliteSavedData;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

public abstract class SatelliteConstellation extends SatelliteBase {

	public int dataRelayCount = 0;
	public int kerboNetCount = 0;

	protected abstract EnumSatType getEnumType();

	@Override
	public boolean needsWorldBelow() {
		return false;
	}

	public void addUnit(int type) {
		if(type == SatelliteSavedData.SLOT_DATA_RELAY) {
			this.dataRelayCount++;
		} else if(type == SatelliteSavedData.SLOT_KERBONET) {
			this.kerboNetCount++;
		} else {
			return;
		}

		this.markDirty();
	}

	@Override
	public IChatComponent[] getInfo(World world) {
		ItemStack stack = new ItemStack(ModItems.satellite, 1, getEnumType().ordinal());

		return new IChatComponent[] {
				new ChatComponentTranslation(ModItems.satellite.getUnlocalizedName(stack) + ".name"),
				new ChatComponentTranslation("satellite.constellation.data_relay", this.dataRelayCount),
				new ChatComponentTranslation("satellite.constellation.kerbonet", this.kerboNetCount)
		};
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setInteger("dataRelayCount", this.dataRelayCount);
		nbt.setInteger("kerboNetCount", this.kerboNetCount);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.dataRelayCount = nbt.getInteger("dataRelayCount");
		this.kerboNetCount = nbt.getInteger("kerboNetCount");
	}
}
