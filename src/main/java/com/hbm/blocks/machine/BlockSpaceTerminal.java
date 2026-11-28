package com.hbm.blocks.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntitySpaceTerminal;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockSpaceTerminal extends BlockDummyable {

	public BlockSpaceTerminal(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntitySpaceTerminal();
		return null;
	}

	@Override
	public int getLightValue(IBlockAccess world, int x, int y, int z) {
		return world.getBlockMetadata(x, y, z) >= 12 ? 13 : 0;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;

		TileEntity tile = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(tile instanceof TileEntitySpaceTerminal)) return false;

		TileEntitySpaceTerminal te = (TileEntitySpaceTerminal) tile;
		ItemStack held = player.getHeldItem();

		if(held != null) {
			if(held.getItem() instanceof ItemRoutePlate) {
				if(!world.isRemote) te.insertPlate(player);
				return true;
			}
			if(PlanetaryData.isDisk(held)) {
				if(!world.isRemote) te.insert(player);
				return true;
			}
			return false;
		}

		if(player.isSneaking()) {
			if(!world.isRemote) te.extract(player);
			return true;
		}

		if(world.isRemote) FMLNetworkHandler.openGui(player, MainRegistry.instance, 0, world, pos[0], pos[1], pos[2]);
		return true;
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block b, int meta) {
		TileEntity tile = world.getTileEntity(x, y, z);

		if(!world.isRemote && tile instanceof TileEntitySpaceTerminal) {
			TileEntitySpaceTerminal terminal = (TileEntitySpaceTerminal) tile;
			dropStack(world, x, y, z, terminal.plate);
			dropStack(world, x, y, z, terminal.disk);
		}

		super.breakBlock(world, x, y, z, b, meta);
	}

	private static void dropStack(World world, int x, int y, int z, ItemStack stack) {
		if(stack == null) return;

		float f = world.rand.nextFloat() * 0.8F + 0.1F;
		float f1 = world.rand.nextFloat() * 0.8F + 0.1F;
		float f2 = world.rand.nextFloat() * 0.8F + 0.1F;
		world.spawnEntityInWorld(new EntityItem(world, x + f, y + f1, z + f2, stack));
	}

	@Override
	public int[] getDimensions() {
		return new int[] {0, 0, 2, 2, 2, 2};
	}

	@Override
	public int getOffset() {
		return 2;
	}
}
