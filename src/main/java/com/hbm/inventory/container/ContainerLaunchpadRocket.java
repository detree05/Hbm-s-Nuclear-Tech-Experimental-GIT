package com.hbm.inventory.container;

import com.hbm.inventory.SlotNonRetarded;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;

public class ContainerLaunchpadRocket extends ContainerBase {
	
	public ContainerLaunchpadRocket(InventoryPlayer invPlayer, IInventory tedf) {
		super(invPlayer, tedf);
		
		//Rocket
		this.addSlotToContainer(new SlotNonRetarded(tedf, 0, 97, 99));
		//Designator
		this.addSlotToContainer(new SlotNonRetarded(tedf, 1, 79, 99));
		//Satellite 1
		this.addSlotToContainer(new SlotNonRetarded(tedf, 2, 87, 40));
		//Orbital module
		this.addSlotToContainer(new SlotNonRetarded(tedf, 3, 97, 22));
		//Kerosene IN
		this.addSlotToContainer(new SlotNonRetarded(tedf, 4, 170, 98));
		//Kerosene OUT
		this.addSlotToContainer(new SlotNonRetarded(tedf, 5, 170, 116));
		//Oxyden IN
		this.addSlotToContainer(new SlotNonRetarded(tedf, 6, 188, 98));
		//Oxyden OUT
		this.addSlotToContainer(new SlotNonRetarded(tedf, 7, 188, 116));
		//Battery
		this.addSlotToContainer(new SlotNonRetarded(tedf, 8, 152, 98));
		
		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 6; j++) {
				this.addSlotToContainer(new SlotNonRetarded(tedf, j + i * 6 + 9, 44 - i * 18, 26 + j * 18));
			}
		}

		//Route plate, container index must equal the inventory index
		this.addSlotToContainer(new SlotNonRetarded(tedf, 27, 152, 116));
		//Satellite 2
		this.addSlotToContainer(new SlotNonRetarded(tedf, 28, 109, 40));
		//Satellite 3
		this.addSlotToContainer(new SlotNonRetarded(tedf, 29, 87, 58));
		//Satellite 4
		this.addSlotToContainer(new SlotNonRetarded(tedf, 30, 109, 58));

		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				this.addSlotToContainer(new Slot(invPlayer, j + i * 9 + 9, 26 + j * 18, 162 + i * 18));
			}
		}

		for(int i = 0; i < 9; i++) {
			this.addSlotToContainer(new Slot(invPlayer, i, 26 + i * 18, 220));
		}
	}
}
