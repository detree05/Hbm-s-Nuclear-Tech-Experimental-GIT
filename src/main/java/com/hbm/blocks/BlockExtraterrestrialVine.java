package com.hbm.blocks;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockVine;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.world.IBlockAccess;

public class BlockExtraterrestrialVine extends BlockVine {

	/** True for the blocks an extraterrestrial tree is made of, i.e. the ones these vines belong on. */
	public static boolean growsOn(Block block) {
		return block == ModBlocks.extraterrestrial_leaves
			|| block == ModBlocks.extraterrestrial_stem
			|| block == ModBlocks.extraterrestrial_glowing_stem;
	}

	// Flat tint instead of the biome foliage colour, matching the leaves these hang from
	@Override
	@SideOnly(Side.CLIENT)
	public int getBlockColor() {
		return BlockExtraterrestrialLeaves.COLOR;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderColor(int meta) {
		return BlockExtraterrestrialLeaves.COLOR;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
		return BlockExtraterrestrialLeaves.foliageTint(world, x, y, z);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		// Vanilla's vine texture is greyscale and takes the tint above cleanly
		this.blockIcon = reg.registerIcon("vine");
	}

}
