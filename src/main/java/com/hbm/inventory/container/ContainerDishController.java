package com.hbm.inventory.container;

import com.hbm.tileentity.machine.TileEntityDishController;

import net.minecraft.entity.player.InventoryPlayer;

public class ContainerDishController extends ContainerBase {

	public ContainerDishController(InventoryPlayer inv, TileEntityDishController te) {
		super(inv, te);
	}
}
