package com.hbm.items.armor;

import java.util.List;

import com.hbm.handler.ArmorModHandler;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

public class ItemModHeadset extends ItemArmorMod {

	public ItemModHeadset() {
		super(ArmorModHandler.helmet_only, true, false, false, false);
	}

	@Override
	public void addInformation(ItemStack itemstack, EntityPlayer player, List list, boolean bool) {
		list.add(EnumChatFormatting.AQUA + I18nUtil.format("item.hyperx_headset.description.item"));
		list.add("");
		super.addInformation(itemstack, player, list, bool);
	}

	@Override
	public void addDesc(List list, ItemStack stack, ItemStack armor) {
		list.add(EnumChatFormatting.YELLOW + I18nUtil.format("item.hyperx_headset.description.in_armor", stack.getDisplayName()));
	}

	/** Whether the worn helmet has a headset installed, letting the wearer hear in vacuum */
	public static boolean hasHeadset(EntityLivingBase entity) {

		ItemStack helmet = entity.getEquipmentInSlot(4);

		if(helmet == null)
			return false;

		ItemStack mod = ArmorModHandler.pryMod(helmet, ArmorModHandler.helmet_only);

		return mod != null && mod.getItem() instanceof ItemModHeadset;
	}
}
