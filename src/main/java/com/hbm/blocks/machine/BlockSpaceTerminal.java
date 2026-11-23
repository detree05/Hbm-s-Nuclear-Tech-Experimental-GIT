package com.hbm.blocks.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.tileentity.machine.TileEntitySpaceTerminal;

import net.minecraft.block.material.Material;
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
	public int[] getDimensions() {
		return new int[] {0, 0, 2, 2, 2, 2};
	}

	@Override
	public int getOffset() {
		return 2;
	}
}
