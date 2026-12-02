package com.hbm.blocks.machine;

import com.hbm.tileentity.machine.TileEntityFtlWarpThrusterStruct;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

public class BlockFtlWarpThrusterStruct extends BlockContainer {

	public BlockFtlWarpThrusterStruct(Material mat) { super(mat); }

	@Override public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityFtlWarpThrusterStruct(); }
	@Override public boolean isOpaqueCube() { return false; }
}
