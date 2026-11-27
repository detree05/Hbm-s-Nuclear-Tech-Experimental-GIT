package com.hbm.blocks.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.items.machine.ItemSatChip;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityHubbleTerminal;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class MachineHubbleTerminal extends BlockDummyable {

	public MachineHubbleTerminal() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityHubbleTerminal();
		return null;
	}

	@Override
	public int[] getDimensions() {
		// 2 wide (core plus one to the right), 2 tall, 1 deep
		return new int[] {1, 0, 0, 0, 0, 1};
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;

		TileEntity tile = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(tile instanceof TileEntityHubbleTerminal)) return false;

		TileEntityHubbleTerminal te = (TileEntityHubbleTerminal) tile;
		ItemStack held = player.getHeldItem();

		if(held != null) {
			if(PlanetaryData.isEmptyFlash(held)) {
				if(!world.isRemote) te.insert(player, TileEntityHubbleTerminal.SLOT_FLASH);
				return true;
			}
			if(held.getItem() instanceof ItemSatChip) {
				if(!world.isRemote) te.insert(player, TileEntityHubbleTerminal.SLOT_CHIP);
				return true;
			}
			return false;
		} else if(player.isSneaking()) {
			if(!world.isRemote) te.extract(player);
			return true;
		}

		if(world.isRemote) FMLNetworkHandler.openGui(player, MainRegistry.instance, 0, world, pos[0], pos[1], pos[2]);
		return true;
	}
}
