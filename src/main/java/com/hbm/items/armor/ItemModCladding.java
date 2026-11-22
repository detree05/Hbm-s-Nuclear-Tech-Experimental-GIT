package com.hbm.items.armor;

import java.util.List;

import com.hbm.handler.ArmorModHandler;
import com.hbm.items.armor.ItemArmorMod;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

public class ItemModCladding extends ItemArmorMod {
	
	public double rad;
	public double temp;

	public ItemModCladding(double rad) {
		this(rad, rad);
	}

	public ItemModCladding(double rad, double temp) {
		super(ArmorModHandler.cladding, true, true, true, true);
		this.rad = rad;
		this.temp = temp;
	}
	
	@Override
	public void addInformation(ItemStack itemstack, EntityPlayer player, List list, boolean bool) {
		list.add(EnumChatFormatting.YELLOW + "+" + rad + " rad-resistance");
		if(temp > 0) list.add(EnumChatFormatting.YELLOW + "+" + temp + " thermal resistance");
		list.add("");
		super.addInformation(itemstack, player, list, bool);
	}

	@Override
	public void addDesc(List list, ItemStack stack, ItemStack armor) {
		if(temp > 0) {
			list.add(EnumChatFormatting.YELLOW + "  " + stack.getDisplayName() + " (+" + rad + " radiation & +" + temp + " thermal resistance)");
		} else {
			list.add(EnumChatFormatting.YELLOW + "  " + stack.getDisplayName() + " (+" + rad + " radiation resistance)");
		}
	}
}
