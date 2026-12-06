package com.hbm.inventory.container;

import com.hbm.inventory.SlotNonRetarded;
import com.hbm.inventory.SlotTakeOnly;
import com.hbm.tileentity.machine.TileEntityMachineSpaceElevator;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

public class ContainerMachineSpaceElevator extends Container {

	protected TileEntityMachineSpaceElevator elevator;

	public ContainerMachineSpaceElevator(InventoryPlayer invPlayer, TileEntityMachineSpaceElevator tedf) {
		this.elevator = tedf;

		for(int r = 0; r < 4; r++) {
			for(int c = 0; c < 4; c++) {
				this.addSlotToContainer(new SlotNonRetarded(elevator, r * 4 + c, 9 + 18 * c, 56 + 18 * r));
			}
		}

		for(int r = 0; r < 4; r++) {
			for(int c = 0; c < 4; c++) {
				this.addSlotToContainer(new SlotTakeOnly(elevator, 16 + r * 4 + c, 137 + 18 * c, 56 + 18 * r));
			}
		}

		this.addSlotToContainer(new SlotNonRetarded(elevator, 32, 100, 111));

		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				this.addSlotToContainer(new Slot(invPlayer, j + i * 9 + 9, 29 + j * 18, 155 + i * 18));
			}
		}

		for(int i = 0; i < 9; i++) {
			this.addSlotToContainer(new Slot(invPlayer, i, 29 + i * 18, 213));
		}
	}

	@Override
	public boolean canInteractWith(EntityPlayer player) {
		return elevator.isUseableByPlayer(player);
	}

	@Override
	public ItemStack transferStackInSlot(EntityPlayer player, int index) {
		ItemStack copy = null;
		Slot slot = (Slot) this.inventorySlots.get(index);

		if(slot != null && slot.getHasStack()) {
			ItemStack stack = slot.getStack();
			copy = stack.copy();

			if(index < 33) {
				if(!this.mergeItemStack(stack, 33, this.inventorySlots.size(), true)) return null;
			} else {
				if(elevator.isItemValidForSlot(32, copy)) {
					if(!this.mergeItemStack(stack, 32, 33, false)) return null;
				} else if(!this.mergeItemStack(stack, 0, 16, false)) {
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
