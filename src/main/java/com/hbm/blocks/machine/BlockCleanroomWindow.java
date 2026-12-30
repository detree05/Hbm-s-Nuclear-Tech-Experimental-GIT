package com.hbm.blocks.machine;

import com.hbm.blocks.generic.BlockNTMGlassCT;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.IBlockAccess;

public class BlockCleanroomWindow extends BlockNTMGlassCT implements ICleanroomBlock {

	public BlockCleanroomWindow(String name) {
		super(1, name, Material.iron, true);
	}

	// The frame stays where the window meets the plating
	@Override
	public boolean canConnect(IBlockAccess world, int x, int y, int z, Block block) {
		return this == block;
	}
}
