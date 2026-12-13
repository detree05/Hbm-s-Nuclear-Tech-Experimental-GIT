package com.hbm.items.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

public class ItemFtlDrive extends Item {

	public ItemFtlDrive() {
		this.setMaxStackSize(1);
	}

	@Override
	public EnumRarity getRarity(ItemStack stack) {
		return EnumRarity.epic;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		List<String> stars = PlanetaryData.getFtlStars(stack);

		if(stars.isEmpty()) {
			list.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("desc.ftl_drive.empty"));
			return;
		}

		list.add(I18nUtil.resolveKey("desc.ftl_drive.count", stars.size()));

		List<String> names = new ArrayList<String>();
		for(String star : stars) names.add(I18nUtil.resolveKey("body." + star));
		ItemHardDrive.addNameLines(list, names);
	}
}
