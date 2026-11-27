package com.hbm.blocks;

import java.util.Random;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockGrass;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Turf on top of cave loam. The pre-coloured top and side fringe are left untinted so they match exactly.
 */
public class BlockCaveLoamGrass extends BlockGrass {

	@SideOnly(Side.CLIENT)
	private IIcon iconTop;
	@SideOnly(Side.CLIENT)
	private IIcon iconSide;
	@SideOnly(Side.CLIENT)
	private IIcon iconBottom;

	@Override
	public int getRenderType() {
		return BlockGravGrass.renderID;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		return side == 1 ? this.iconTop : (side == 0 ? this.iconBottom : this.iconSide);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
		return this.getIcon(side, world.getBlockMetadata(x, y, z));
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.iconTop = reg.registerIcon(RefStrings.MODID + ":grav_cave_loam_grass_top");
		this.iconSide = reg.registerIcon(RefStrings.MODID + ":grav_cave_loam_grass_side");
		this.iconBottom = reg.registerIcon(RefStrings.MODID + ":grav_cave_loam");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
		return 0xFFFFFF;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getBlockColor() {
		return 0xFFFFFF;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderColor(int meta) {
		return 0xFFFFFF;
	}

	@Override
	public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection dir, IPlantable plantable) {
		EnumPlantType type = plantable.getPlantType(world, x, y + 1, z);

		if(type == EnumPlantType.Plains) return true;

		if(type == EnumPlantType.Beach) {
			return world.getBlock(x - 1, y, z).getMaterial() == Material.water
				|| world.getBlock(x + 1, y, z).getMaterial() == Material.water
				|| world.getBlock(x, y, z - 1).getMaterial() == Material.water
				|| world.getBlock(x, y, z + 1).getMaterial() == Material.water;
		}

		return super.canSustainPlant(world, x, y, z, dir, plantable);
	}

	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		if(world.isRemote) return;

		if(world.getBlockLightValue(x, y + 1, z) < 4 && world.getBlockLightOpacity(x, y + 1, z) > 2) {
			world.setBlock(x, y, z, ModBlocks.grav_cave_loam);
			return;
		}

		if(world.getBlockLightValue(x, y + 1, z) < 9) return;

		for(int i = 0; i < 4; i++) {
			int tx = x + rand.nextInt(3) - 1;
			int ty = y + rand.nextInt(5) - 3;
			int tz = z + rand.nextInt(3) - 1;

			if(world.getBlock(tx, ty, tz) == ModBlocks.grav_cave_loam && world.getBlockMetadata(tx, ty, tz) == 0
				&& world.getBlockLightValue(tx, ty + 1, tz) >= 4 && world.getBlockLightOpacity(tx, ty + 1, tz) <= 2) {
				world.setBlock(tx, ty, tz, this, 0, 2);
			}
		}
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return Item.getItemFromBlock(ModBlocks.grav_cave_loam);
	}
}
