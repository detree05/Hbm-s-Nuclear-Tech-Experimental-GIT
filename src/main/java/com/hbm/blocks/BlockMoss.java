package com.hbm.blocks;

import java.util.Random;

import com.hbm.blocks.generic.BlockFlammable;
import com.hbm.dim.extraterrestrial.hollows.WorldGenMossPatch;

import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockMoss extends BlockFlammable implements IGrowable {

	private static final WorldGenMossPatch BONEMEAL_PATCH = new WorldGenMossPatch(false, 1, 1, 0.6F, 1, 2, 0.75F);

	public BlockMoss() {
		super(Material.grass, 5, 100);
	}

	@Override
	public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection direction, IPlantable plantable) {
		return plantable.getPlantType(world, x, y + 1, z) == EnumPlantType.Plains;
	}

	@Override
	public boolean func_149851_a(World world, int x, int y, int z, boolean isClient) {
		return world.isAirBlock(x, y + 1, z);
	}

	@Override
	public boolean func_149852_a(World world, Random rand, int x, int y, int z) {
		return true;
	}

	@Override
	public void func_149853_b(World world, Random rand, int x, int y, int z) {
		BONEMEAL_PATCH.generate(world, rand, x, y + 1, z);
	}
}
