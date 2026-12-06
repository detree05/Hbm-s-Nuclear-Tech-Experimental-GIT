package com.hbm.inventory.container;

import com.hbm.inventory.SlotNonRetarded;
import com.hbm.inventory.SlotTakeOnly;
import com.hbm.tileentity.machine.TileEntityMachineTerraformer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public class ContainerMachineTerraformer extends Container {
	
	protected TileEntityMachineTerraformer terraformer;
	
	public ContainerMachineTerraformer(InventoryPlayer invPlayer, TileEntityMachineTerraformer tedf) {
		this.terraformer = tedf;

		this.addSlotToContainer(new SlotNonRetarded(terraformer, 0, 43, 82));
		this.addSlotToContainer(new SlotNonRetarded(terraformer, 1, 61, 82));
		this.addSlotToContainer(new SlotNonRetarded(terraformer, 2, 8, 82));
		
		for(int k = 0; k < 4; k++) {
			this.addSlotToContainer(new SlotNonRetarded(terraformer, 3 + 2 * k, 174 + 18 * k, 66));
			this.addSlotToContainer(new SlotTakeOnly(terraformer, 4 + 2 * k, 174 + 18 * k, 84));
		}
		
		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				this.addSlotToContainer(new Slot(invPlayer, j + i * 9 + 9, 46 + j * 18, 126 + i * 18));
			}
		}

		for(int i = 0; i < 9; i++) {
			this.addSlotToContainer(new Slot(invPlayer, i, 46 + i * 18, 184));
		}
	}
	
	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return terraformer.isUseableByPlayer(player);
	}
	
	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		ItemStack copy = null;
		Slot slot = (Slot) this.inventorySlots.get(index);

		if(slot != null && slot.getHasStack()) {
			ItemStack stack = slot.getStack();
			copy = stack.copy();

			if(index < 11) {
				if(!this.mergeItemStack(stack, 11, this.inventorySlots.size(), true)) return null;
			} else {
				
				if(terraformer.isItemValidForSlot(0, copy)) {
					if(!this.mergeItemStack(stack, 0, 1, false)) return null;
				} else if(terraformer.isItemValidForSlot(1, copy)) {
					if(!this.mergeItemStack(stack, 1, 2, false)) return null;
				} else if(terraformer.isItemValidForSlot(2, copy)) {
					if(!this.mergeItemStack(stack, 2, 3, false)) return null;
				} else if(!this.mergeItemStack(stack, 3, 11, false)) {
					return null;
				}
			}

			if(stack.stackSize == 0) {
				slot.putStack((ItemStack) null);
			} else {
				slot.onSlotChanged();
			}
		}

		return copy;
	}
}
