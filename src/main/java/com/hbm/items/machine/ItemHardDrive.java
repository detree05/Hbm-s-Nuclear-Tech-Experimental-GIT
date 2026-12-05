package com.hbm.items.machine;

import java.util.List;

import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

public class ItemHardDrive extends Item {

	public ItemHardDrive() {
		this.setMaxStackSize(1);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		List<String> bodies = PlanetaryData.getDiskBodies(stack);
		List<Integer> satIds = PlanetaryData.getDiskSatIds(stack);

		if(!satIds.isEmpty()) list.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("desc.hard_drive.sat_count", satIds.size()));

		if(bodies.isEmpty()) {
			list.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("desc.hard_drive.empty"));
			return;
		}

		list.add(I18nUtil.resolveKey("desc.hard_drive.count", bodies.size()));
	}
}
