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
			for(int c = 0; c < 2; c++) {
				this.addSlotToContainer(new SlotNonRetarded(elevator, r * 2 + c, 89 + 18 * c, 56 + 18 * r));
			}
		}

		for(int r = 0; r < 4; r++) {
			for(int c = 0; c < 2; c++) {
				this.addSlotToContainer(new SlotTakeOnly(elevator, 8 + r * 2 + c, 261 + 18 * c, 56 + 18 * r));
			}
		}

		this.addSlotToContainer(new SlotNonRetarded(elevator, 16, 144, 113));

		for(int k = 0; k < 4; k++) this.addSlotToContainer(new SlotNonRetarded(elevator, 17 + k, 9 + 18 * k, 37));
		for(int k = 0; k < 4; k++) this.addSlotToContainer(new SlotNonRetarded(elevator, 21 + k, 9 + 18 * k, 98));
		for(int k = 0; k < 4; k++) this.addSlotToContainer(new SlotTakeOnly(elevator, 25 + k, 9 + 18 * k, 116));
		for(int k = 0; k < 4; k++) this.addSlotToContainer(new SlotNonRetarded(elevator, 29 + k, 181 + 18 * k, 98));
		for(int k = 0; k < 4; k++) this.addSlotToContainer(new SlotTakeOnly(elevator, 33 + k, 181 + 18 * k, 116));

		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				this.addSlotToContainer(new Slot(invPlayer, j + i * 9 + 9, 73 + j * 18, 161 + i * 18));
			}
		}

		for(int i = 0; i < 9; i++) {
			this.addSlotToContainer(new Slot(invPlayer, i, 73 + i * 18, 219));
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

			if(index < 37) {
				if(!this.mergeItemStack(stack, 37, this.inventorySlots.size(), true)) return null;
			} else {
				if(elevator.isItemValidForSlot(16, copy)) {
					if(!this.mergeItemStack(stack, 16, 17, false)) return null;
				} else if(elevator.isItemValidForSlot(17, copy)) {
					if(!this.mergeItemStack(stack, 17, 21, false)) return null;
				} else if(!this.mergeItemStack(stack, 0, 8, false)) {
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
