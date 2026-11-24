package com.hbm.inventory.container;

import com.hbm.items.machine.PlanetaryData;
import com.hbm.tileentity.machine.TileEntityDishController;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public class ContainerDishController extends ContainerBase {

	private final TileEntityDishController controller;

	public ContainerDishController(InventoryPlayer inv, TileEntityDishController te) {
		super(inv, te);
		this.controller = te;

		addSlotToContainer(new Slot(te, 0, 16, 92) {
			@Override
			public boolean isItemValid(ItemStack stack) {
				return PlanetaryData.isPlanetFlash(stack);
			}

			@Override
			public boolean canTakeStack(EntityPlayer player) {
				return !controller.isBusy();
			}
		});

		playerInv(inv, 8, 140);
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		if(index == 0 && controller.isBusy()) return null;
		return super.transferStackInSlot(player, index);
	}
}
