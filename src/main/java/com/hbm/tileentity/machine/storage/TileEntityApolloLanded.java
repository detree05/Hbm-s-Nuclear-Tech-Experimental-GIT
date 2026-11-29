package com.hbm.tileentity.machine.storage;

import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.container.ContainerApolloLanded;
import com.hbm.inventory.gui.GUIApolloLanded;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityInventoryBase;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

/** Core of a landed command or lunar module (which one is told by the block): the cargo the crew brought. */
public class TileEntityApolloLanded extends TileEntityInventoryBase implements IGUIProvider {

	public static final int SLOTS = 18;
	private static final int[] ALL_SLOTS = new int[SLOTS];

	static {
		for(int i = 0; i < SLOTS; i++) ALL_SLOTS[i] = i;
	}

	public TileEntityApolloLanded() {
		super(SLOTS);
	}

	public boolean isLunar() {
		return getBlockType() == ModBlocks.apollo_lunar_module;
	}

	@Override
	public String getName() {
		return isLunar() ? "container.apolloLunarModule" : "container.apolloCommandModule";
	}

	@Override
	public boolean canExtractItem(int i, ItemStack itemStack, int j) {
		return true;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return ALL_SLOTS;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getRenderBoundingBox() {
		if(isLunar()) {
			return AxisAlignedBB.getBoundingBox(xCoord - 5, yCoord, zCoord - 5, xCoord + 6, yCoord + 7, zCoord + 6);
		}

		return AxisAlignedBB.getBoundingBox(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 2, yCoord + 3, zCoord + 2);
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerApolloLanded(player.inventory, this);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIApolloLanded(player.inventory, this);
	}
}
