package com.hbm.blocks.machine;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockDecoCT;
import com.hbm.render.block.ct.IBlockCT;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

public interface ICleanroomBlock extends IBlockCT {

	public static int renderID = RenderingRegistry.getNextAvailableRenderId();

	@Override
	default IIcon[] getFragments(IBlockAccess world, int x, int y, int z, int side) {
		return ((BlockDecoCT) ModBlocks.cleanroom_plating).rec.fragCache;
	}

	@Override
	default boolean canConnect(IBlockAccess world, int x, int y, int z, Block block) {
		return block == ModBlocks.cleanroom_plating || block instanceof ICleanroomBlock;
	}

	@SideOnly(Side.CLIENT)
	default IIcon getCleanroomOverlay(IBlockAccess world, int x, int y, int z, int side, int metadata) {
		return null;
	}
}
