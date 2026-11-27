package com.hbm.blocks;

import java.util.Random;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockLeaves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

public class BlockAncientLeaves extends BlockLeaves {

	public static final int COLOR = 0xFFFFFF;

	public BlockAncientLeaves() {
		this.field_150121_P = true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getBlockColor() {
		return COLOR;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderColor(int meta) {
		return COLOR;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
		return COLOR;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.field_150129_M[0] = new IIcon[] { reg.registerIcon(RefStrings.MODID + ":ancient_leaves") };
		this.field_150129_M[1] = new IIcon[] { reg.registerIcon(RefStrings.MODID + ":ancient_leaves_opaque") };
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		// Vanilla only drives setGraphicsLevel for the two vanilla leaves blocks, so pick the icon ourselves.
		return this.field_150129_M[Minecraft.getMinecraft().gameSettings.fancyGraphics ? 0 : 1][0];
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return Item.getItemFromBlock(ModBlocks.ancient_sapling);
	}

	@Override
	public int damageDropped(int meta) {
		return 0;
	}

	@Override
	public String[] func_150125_e() {
		// We don't use ItemLeaves, so just give nothing.
		return null;
	}

}
