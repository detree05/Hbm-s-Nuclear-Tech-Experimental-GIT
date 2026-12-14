package com.hbm.inventory.container;

import com.hbm.inventory.SlotNonRetarded;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;

public class ContainerSpaceTerminal extends ContainerBase {

	public ContainerSpaceTerminal(InventoryPlayer invPlayer, IInventory terminal) {
		super(invPlayer, terminal);

		this.addSlotToContainer(new SlotNonRetarded(terminal, 0, 8, 140));
		this.addSlotToContainer(new SlotNonRetarded(terminal, 1, 26, 140));

		playerInv(invPlayer, 48, 174);
	}
}
