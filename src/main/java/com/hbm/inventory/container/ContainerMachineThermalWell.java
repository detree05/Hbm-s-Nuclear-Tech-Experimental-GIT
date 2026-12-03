package com.hbm.inventory.container;

import com.hbm.inventory.SlotTakeOnly;
import com.hbm.tileentity.machine.oil.TileEntityMachineThermalWell;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public class ContainerMachineThermalWell extends Container {

	private TileEntityMachineThermalWell well;

	public ContainerMachineThermalWell(InventoryPlayer invPlayer, TileEntityMachineThermalWell tedf) {

		well = tedf;

		// Battery
		this.addSlotToContainer(new Slot(tedf, 0, 8, 58));
		// Canister Input
		this.addSlotToContainer(new Slot(tedf, 1, 94, 22));
		// Canister Output
		this.addSlotToContainer(new SlotTakeOnly(tedf, 2, 94, 58));
		// Gas Input
		this.addSlotToContainer(new Slot(tedf, 3, 130, 22));
		// Gas Output
		this.addSlotToContainer(new SlotTakeOnly(tedf, 4, 130, 58));
		// Fluid Identifier
		this.addSlotToContainer(new Slot(tedf, 5, 49, 25));

		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				this.addSlotToContainer(new Slot(invPlayer, j + i * 9 + 9, 12 + j * 18, 108 + i * 18));
			}
		}

		for(int i = 0; i < 9; i++) {
			this.addSlotToContainer(new Slot(invPlayer, i, 12 + i * 18, 166));
		}
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer p_82846_1_, int par2) {
		ItemStack var3 = null;
		Slot var4 = (Slot) this.inventorySlots.get(par2);

		if(var4 != null && var4.getHasStack()) {
			ItemStack var5 = var4.getStack();
			var3 = var5.copy();

			if(par2 <= 5) {
				if(!this.mergeItemStack(var5, 6, this.inventorySlots.size(), true)) {
					return null;
				}
			} else {

				if(!this.mergeItemStack(var5, 0, 2, false)) {
					if(!this.mergeItemStack(var5, 3, 4, false)) {
						if(!this.mergeItemStack(var5, 5, 6, false)) {
							return null;
						}
					}
				}
			}

			if(var5.stackSize == 0) {
				var4.putStack((ItemStack) null);
			} else {
				var4.onSlotChanged();
			}
		}

		return var3;
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return well.isUseableByPlayer(player);
	}
}
