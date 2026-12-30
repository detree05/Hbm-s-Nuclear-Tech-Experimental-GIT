package com.hbm.inventory;

import com.hbm.items.machine.ItemMachineUpgrade;
import com.hbm.main.NTMSounds;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

/** Slot for machine upgrades, plays the plug sound at the machine whenever an upgrade is put in */
public class SlotUpgrade extends Slot {

	private ItemStack lastStack;

	public SlotUpgrade(IInventory inventory, int i, int j, int k) {
		super(inventory, i, j, k);
		this.lastStack = ItemStack.copyItemStack(this.getStack());
	}

	@Override
	public boolean isItemValid(ItemStack stack) {
		return stack != null && stack.getItem() instanceof ItemMachineUpgrade;
	}

	/** Not in putStack, because vanilla grows an existing stack in place and only calls this */
	@Override
	public void onSlotChanged() {
		super.onSlotChanged();

		ItemStack stack = this.getStack();
		if(this.isItemValid(stack) && (lastStack == null || !stack.isItemEqual(lastStack) || stack.stackSize > lastStack.stackSize)) {
			TileEntity te = (TileEntity) this.inventory;
			te.getWorldObj().playSoundEffect(te.xCoord + 0.5, te.yCoord + 0.5, te.zCoord + 0.5, NTMSounds.UPGRADE_PLUG, 1.0F, 1.0F);
		}
		this.lastStack = ItemStack.copyItemStack(stack);
	}
}
