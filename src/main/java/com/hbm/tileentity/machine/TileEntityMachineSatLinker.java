package com.hbm.tileentity.machine;

import com.hbm.inventory.container.ContainerMachineSatLinker;
import com.hbm.inventory.gui.GUIMachineSatLinker;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;

import api.hbm.redstoneoverradio.IRORInteractive;
import api.hbm.redstoneoverradio.IRORValueProvider;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class TileEntityMachineSatLinker extends TileEntityMachineBase implements IGUIProvider, IRORValueProvider, IRORInteractive {
	
	public static final int SAT_ID_RANGE = 10_000_000;
	
	public TileEntityMachineSatLinker() {
		super(3);
	}

	@Override
	public String getName() {
		return "container.satLinker";
	}

	@Override
	public boolean isItemValidForSlot(int i, ItemStack stack) {
		if(i == 1 && stack.getItem() == ModItems.hard_drive) return true;
		return stack.getItem() instanceof ISatChip;
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		if(slot == 1 && stack.getItem() == ModItems.hard_drive) {
			return ISatChip.getFreqS(slots[0]) == PlanetaryData.getDiskSatId(stack);
		}
		return ISatChip.getFreqS(slots[0]) == ISatChip.getFreqS(slots[1]);
	}
	
	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] { 1 };
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			if(slots[0] != null && slots[1] != null && slots[0].getItem() instanceof ISatChip) {
				int freq = ISatChip.getFreqS(slots[0]);
				if(slots[1].getItem() instanceof ISatChip) {
					ISatChip.setFreqS(slots[1], freq);
				} else if(freq != 0 && slots[1].getItem() == ModItems.hard_drive) {
					PlanetaryData.setDiskSatId(slots[1], freq);
				}
			}
			
			if(slots[2] != null && slots[2].getItem() instanceof ISatChip) {
				SatelliteSavedData satelliteData = SatelliteSavedData.getData(worldObj);
				int newId = worldObj.rand.nextInt(SAT_ID_RANGE);
				if(!satelliteData.isFreqTaken(newId)) {
					ISatChip.setFreqS(slots[2], newId);
				}
			}
		}
	}

	@Override
	public String[] getFunctionInfo() {
		return new String[] {
			PREFIX_VALUE + "freq",
			PREFIX_FUNCTION + "setfreq" + NAME_SEPARATOR + "freq"
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "freq").equals(name))	return "" + ISatChip.getFreqS(slots[0]);
		return null;
	}

	@Override
	public String runRORFunction(String name, String[] params) {
		if((PREFIX_FUNCTION + "setfreq").equals(name) && params.length == 1) {
			ISatChip.setFreqS(slots[0], IRORInteractive.parseInt(params[0], 1, SAT_ID_RANGE));
			return null;
		}

		return null;
	}

	@Override public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) { return new ContainerMachineSatLinker(player.inventory, this); }
	@Override public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) { return new GUIMachineSatLinker(player.inventory, this); }
}
