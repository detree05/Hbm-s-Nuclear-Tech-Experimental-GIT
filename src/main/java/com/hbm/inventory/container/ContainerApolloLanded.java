package com.hbm.inventory.container;

import com.hbm.tileentity.machine.storage.TileEntityApolloLanded;

import net.minecraft.entity.player.InventoryPlayer;

public class ContainerApolloLanded extends ContainerBase {

	public ContainerApolloLanded(InventoryPlayer invPlayer, TileEntityApolloLanded tile) {
		super(invPlayer, tile);

		addTakeOnlySlots(tile, 0, 62, 18, 3, 6);
		playerInv(invPlayer, 104);
	}
}
