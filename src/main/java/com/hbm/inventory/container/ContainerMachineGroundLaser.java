package com.hbm.inventory.container;

import com.hbm.inventory.SlotNonRetarded;
import com.hbm.tileentity.machine.TileEntityMachineGroundLaser;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public class ContainerMachineGroundLaser extends Container {
	
	protected TileEntityMachineGroundLaser laser;
	
	public ContainerMachineGroundLaser(InventoryPlayer invPlayer, TileEntityMachineGroundLaser tedf) {
		this.laser = tedf;

		this.addSlotToContainer(new SlotNonRetarded(laser, 0, 61, 82));
		this.addSlotToContainer(new SlotNonRetarded(laser, 1, 26, 82));
		
		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				this.addSlotToContainer(new Slot(invPlayer, j + i * 9 + 9, 39 + j * 18, 126 + i * 18));
			}
		}

		for(int i = 0; i < 9; i++) {
			this.addSlotToContainer(new Slot(invPlayer, i, 39 + i * 18, 184));
		}
	}
	
	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return laser.isUseableByPlayer(player);
	}
	
	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		ItemStack copy = null;
		Slot slot = (Slot) this.inventorySlots.get(index);

		if(slot != null && slot.getHasStack()) {
			ItemStack stack = slot.getStack();
			copy = stack.copy();

			if(index <= 1) {
				if(!this.mergeItemStack(stack, 2, this.inventorySlots.size(), true)) return null;
			} else {
				
				if(laser.isItemValidForSlot(0, copy)) {
					if(!this.mergeItemStack(stack, 0, 1, false)) return null;
				} else if(laser.isItemValidForSlot(1, copy)) {
					if(!this.mergeItemStack(stack, 1, 2, false)) return null;
				} else {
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
