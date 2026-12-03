package com.hbm.inventory.container;

import com.hbm.inventory.SlotNonRetarded;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;

public class ContainerSpaceTerminal extends ContainerBase {

	public ContainerSpaceTerminal(InventoryPlayer invPlayer, IInventory terminal) {
		super(invPlayer, terminal);

		this.addSlotToContainer(new SlotNonRetarded(terminal, 0, 0, 0));
		this.addSlotToContainer(new SlotNonRetarded(terminal, 1, 0, 0));

		playerInv(invPlayer, 0, 18);
	}
}
