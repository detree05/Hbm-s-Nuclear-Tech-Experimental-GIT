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

		if(bodies.isEmpty()) {
			list.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("desc.hard_drive.empty"));
			return;
		}

		list.add(I18nUtil.resolveKey("desc.hard_drive.count", bodies.size()));

		int shown = Math.min(8, bodies.size());
		for(int i = 0; i < shown; i++) list.add(I18nUtil.resolveKey("body." + bodies.get(i)));

		if(bodies.size() > shown) list.add(I18nUtil.resolveKey("desc.hard_drive.more", bodies.size() - shown));
	}
}
