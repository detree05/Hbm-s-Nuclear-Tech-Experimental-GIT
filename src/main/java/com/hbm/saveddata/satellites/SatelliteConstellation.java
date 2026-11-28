package com.hbm.saveddata.satellites;

import com.hbm.items.ModItems;
import com.hbm.items.special.ItemSatellite.EnumSatType;
import com.hbm.saveddata.SatelliteSavedData;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public abstract class SatelliteConstellation extends SatelliteBase {

	private final Map<String, BodyCounts> bodyCounts = new LinkedHashMap<String, BodyCounts>();

	protected abstract EnumSatType getEnumType();

	@Override
	public boolean needsWorldBelow() {
		return false;
	}

	@Override
	public boolean servesBody(String bodyId) {
		return this.bodyCounts.containsKey(bodyId);
	}

	public void addUnit(String bodyId, int type) {
		BodyCounts counts = this.bodyCounts.get(bodyId);
		if(counts == null) {
			counts = new BodyCounts();
		}

		if(type == SatelliteSavedData.SLOT_DATA_RELAY) {
			counts.dataRelayCount++;
		} else if(type == SatelliteSavedData.SLOT_KERBONET) {
			counts.kerboNetCount++;
		} else {
			return;
		}

		this.bodyCounts.put(bodyId, counts);
		this.markDirty();
	}

	public Map<String, BodyCounts> getBodyCounts() {
		return this.bodyCounts;
	}

	public int getDataRelayCount(String bodyId) {
		BodyCounts counts = this.bodyCounts.get(bodyId);
		return counts != null ? counts.dataRelayCount : 0;
	}

	public int getKerboNetCount(String bodyId) {
		BodyCounts counts = this.bodyCounts.get(bodyId);
		return counts != null ? counts.kerboNetCount : 0;
	}

	@Override
	public IChatComponent[] getInfo(World world) {
		ItemStack stack = new ItemStack(ModItems.satellite, 1, getEnumType().ordinal());
		List<IChatComponent> info = new ArrayList<IChatComponent>();

		info.add(new ChatComponentTranslation(ModItems.satellite.getUnlocalizedName(stack) + ".name"));

		for(Map.Entry<String, BodyCounts> entry : this.bodyCounts.entrySet()) {
			BodyCounts counts = entry.getValue();
			info.add(new ChatComponentTranslation("body." + entry.getKey()));
			info.add(new ChatComponentTranslation("satellite.constellation.data_relay", counts.dataRelayCount));
			info.add(new ChatComponentTranslation("satellite.constellation.kerbonet", counts.kerboNetCount));
		}

		return info.toArray(new IChatComponent[0]);
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);

		NBTTagList bodyList = new NBTTagList();
		for(Map.Entry<String, BodyCounts> entry : this.bodyCounts.entrySet()) {
			NBTTagCompound bodyTag = new NBTTagCompound();
			bodyTag.setString("body", entry.getKey());
			bodyTag.setInteger("dataRelayCount", entry.getValue().dataRelayCount);
			bodyTag.setInteger("kerboNetCount", entry.getValue().kerboNetCount);
			bodyList.appendTag(bodyTag);
		}
		nbt.setTag("bodies", bodyList);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		this.bodyCounts.clear();
		NBTTagList bodyList = nbt.getTagList("bodies", 10);
		for(int i = 0; i < bodyList.tagCount(); i++) {
			NBTTagCompound bodyTag = bodyList.getCompoundTagAt(i);
			BodyCounts counts = new BodyCounts();
			counts.dataRelayCount = bodyTag.getInteger("dataRelayCount");
			counts.kerboNetCount = bodyTag.getInteger("kerboNetCount");
			this.bodyCounts.put(bodyTag.getString("body"), counts);
		}
	}

	public static class BodyCounts {

		public int dataRelayCount;
		public int kerboNetCount;
	}
}
