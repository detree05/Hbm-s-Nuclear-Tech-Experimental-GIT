package com.hbm.items.machine;

import java.util.List;

import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

public class ItemSatChip extends Item implements ISatChip {

	@Override
	public void addInformation(ItemStack itemstack, EntityPlayer player, List list, boolean bool)
	{
		list.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("satchip.frequency") + ": " + getFreq(itemstack));

		String key = this == ModItems.sat_gerald ? "satchip.gerald.desc" : this == ModItems.star_ring_payload ? "satchip.star_ring.desc" : null;
		if(key != null) {
			for(String line : I18nUtil.resolveKeyArray(key)) {
				list.add(line);
			}
		}
	}
}
