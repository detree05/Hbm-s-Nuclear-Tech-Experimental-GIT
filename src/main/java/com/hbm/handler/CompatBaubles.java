package com.hbm.handler;

import java.util.List;

import com.hbm.util.Compat;

import baubles.api.BaublesApi;
import baubles.common.event.EventHandlerNetwork;
import cpw.mods.fml.common.Optional;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

// COMPAT(Baubles Expanded): access to the player's bauble slots
public class CompatBaubles {

	private static final boolean LOADED = Compat.isModLoaded(Compat.MOD_BAUBLES);

	/** Adds the stacks in the player's bauble slots to the list */
	public static void addBaubles(EntityPlayer player, List<ItemStack> stacks) {
		if(LOADED) doAddBaubles(player, stacks);
	}

	/** Sends the bauble slots to the clients, Baubles doesn't notice NBT changes by itself */
	public static void syncBaubles(EntityPlayer player) {
		if(LOADED) doSyncBaubles(player);
	}

	@Optional.Method(modid = Compat.MOD_BAUBLES)
	private static void doAddBaubles(EntityPlayer player, List<ItemStack> stacks) {
		IInventory baubles = BaublesApi.getBaubles(player);
		for(int i = 0; i < baubles.getSizeInventory(); i++) {
			ItemStack stack = baubles.getStackInSlot(i);
			if(stack != null) stacks.add(stack);
		}
	}

	@Optional.Method(modid = Compat.MOD_BAUBLES)
	private static void doSyncBaubles(EntityPlayer player) {
		EventHandlerNetwork.syncBaubles(player);
	}
}
