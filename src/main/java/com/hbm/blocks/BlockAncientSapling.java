package com.hbm.blocks;

import java.util.List;
import java.util.Random;

import com.hbm.dim.extraterrestrial.hollows.WorldGenAncientTree;
import com.hbm.dim.extraterrestrial.hollows.WorldGenGiantAncientTree;
import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockSapling;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

public class BlockAncientSapling extends BlockSapling {

	private IIcon texture;

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		texture = reg.registerIcon(RefStrings.MODID + ":ancient_sapling");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		return texture;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void getSubBlocks(Item item, CreativeTabs tab, List list) {
		list.add(new ItemStack(item, 1, 0));
	}

	@Override
	public int damageDropped(int meta) {
		return 0;
	}

	@Override
	protected boolean canPlaceBlockOn(Block block) {
		return block == Blocks.grass || block == Blocks.dirt || block == ModBlocks.grav_grass
			|| block == ModBlocks.grav_cave_loam || block == ModBlocks.grav_cave_loam_grass;
	}

	@Override
	public void func_149878_d(World world, int x, int y, int z, Random rand) {
		// Their grower checks every corner of a 3x3 of saplings first; a full 3x3 grows the giant.
		for (int i = 0; i >= -2; i--) {
			for (int j = 0; j >= -2; j--) {
				if (isThreeByThreeSapling(world, x, y, z, i, j)) {
					placeMega(world, rand, x, y, z, i, j);
					return;
				}
			}
		}

		world.setBlock(x, y, z, Blocks.air, 0, 4);

		if (!new WorldGenAncientTree(world.getHeight() - 1).generate(world, rand, x, y, z)) {
			world.setBlock(x, y, z, this, 0, 4);
		}
	}

	// Their placeMega clears the 3x3 saplings and grows the giant at the centre. A failed attempt
	// leaves the saplings cleared, exactly like their method does.
	private boolean placeMega(World world, Random rand, int x, int y, int z, int offsetX, int offsetZ) {
		for (int i = 0; i < 3; i++) {
			for (int j = 0; j < 3; j++) {
				world.setBlock(x + offsetX + i, y, z + offsetZ + j, Blocks.air, 0, 4);
			}
		}

		return new WorldGenGiantAncientTree(world.getHeight() - 1).generate(world, rand,
			x + offsetX + 1, y, z + offsetZ + 1);
	}

	private boolean isThreeByThreeSapling(World world, int x, int y, int z, int offsetX, int offsetZ) {
		for (int i = 0; i < 3; i++) {
			for (int j = 0; j < 3; j++) {
				if (world.getBlock(x + offsetX + i, y, z + offsetZ + j) != this) {
					return false;
				}
			}
		}

		return true;
	}

	@Override
	public void func_149853_b(World world, Random rand, int x, int y, int z) {
		this.func_149878_d(world, x, y, z, rand);
	}

}
