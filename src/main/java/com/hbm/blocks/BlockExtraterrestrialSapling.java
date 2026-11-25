package com.hbm.blocks;

import java.util.List;
import java.util.Random;

import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTG;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGCeibaPentandra;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGCeibaRosea;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGRhizophoraMucronata;
import com.hbm.dim.noise.RandomUtil;
import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockSapling;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

public class BlockExtraterrestrialSapling extends BlockSapling {

	private IIcon texture;

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		texture = reg.registerIcon(RefStrings.MODID + ":extraterrestrial_sapling");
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
	public void func_149878_d(World world, int x, int y, int z, Random rand) {
		// The Grove trio, sized as BiomeGenBaseGrav plants them
		TreeRTG tree;
		int minTrunk;
		int maxTrunk;

		switch(rand.nextInt(3)) {
		case 0: tree = new TreeRTGCeibaPentandra(); minTrunk = 9; maxTrunk = 16; break;
		case 1: tree = new TreeRTGCeibaRosea(); minTrunk = 8; maxTrunk = 14; break;
		default: tree = new TreeRTGRhizophoraMucronata(); minTrunk = 6; maxTrunk = 11; break;
		}

		tree.setLogBlock(ModBlocks.extraterrestrial_stem);
		tree.rootLogBlock = ModBlocks.extraterrestrial_glowing_stem;
		tree.setLeavesBlock(ModBlocks.extraterrestrial_leaves);
		tree.setTrunkSize(RandomUtil.getRandomInt(rand, minTrunk, maxTrunk));
		tree.setCrownSize(RandomUtil.getRandomInt(rand, minTrunk, maxTrunk));

		world.setBlock(x, y, z, Blocks.air, 0, 4);

		if(!tree.generate(world, rand, x, y, z)) {
			world.setBlock(x, y, z, this, 0, 4);
		}
	}

	@Override
	public void func_149853_b(World world, Random rand, int x, int y, int z) {
		this.func_149878_d(world, x, y, z, rand);
	}

}
