package com.hbm.blocks;

import java.util.Random;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

public class BlockCurlyFern extends Block {

	@SideOnly(Side.CLIENT)
	private IIcon iconBottom;
	@SideOnly(Side.CLIENT)
	private IIcon iconTop;

	public BlockCurlyFern() {
		super(Material.plants);
		this.setStepSound(Block.soundTypeGrass);
		this.setBlockBounds(0.1F, 0.0F, 0.1F, 0.9F, 1.0F, 0.9F);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		return null;
	}

	@Override
	public int getRenderType() {
		return 1;
	}

	@Override
	public boolean isOpaqueCube() {
		return false;
	}

	@Override
	public boolean renderAsNormalBlock() {
		return false;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.iconBottom = reg.registerIcon(RefStrings.MODID + ":curly_fern_bottom");
		this.iconTop = reg.registerIcon(RefStrings.MODID + ":curly_fern_top");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		return (meta & 8) != 0 ? this.iconTop : this.iconBottom;
	}

	@Override
	public boolean canPlaceBlockAt(World world, int x, int y, int z) {
		return this.canBlockStay(world, x, y, z);
	}

	@Override
	public boolean canBlockStay(World world, int x, int y, int z) {
		int meta = world.getBlockMetadata(x, y, z);

		if((meta & 8) != 0) {
			return world.getBlock(x, y - 1, z) == this && (world.getBlockMetadata(x, y - 1, z) & 8) == 0;
		}

		Block below = world.getBlock(x, y - 1, z);
		return below == Blocks.grass || below == Blocks.dirt || below == ModBlocks.grav_grass
			|| below == ModBlocks.grav_cave_loam || below == ModBlocks.grav_cave_loam_grass;
	}

	@Override
	public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase entity, ItemStack stack) {
		super.onBlockPlacedBy(world, x, y, z, entity, stack);

		if((world.getBlockMetadata(x, y, z) & 8) == 0 && y + 1 < world.getHeight() && world.isAirBlock(x, y + 1, z)) {
			world.setBlock(x, y + 1, z, this, 8, 2);
		}
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
		if(!this.canBlockStay(world, x, y, z)) {
			world.setBlockToAir(x, y, z);
		}
	}

	// Only the lower half drops, as with vanilla double plants.
	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return (meta & 8) != 0 ? null : Item.getItemFromBlock(this);
	}

	@Override
	public int damageDropped(int meta) {
		return 0;
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		// The replacing block is already written, so the other half's breakBlock finds this half gone and does not recurse.
		if((meta & 8) == 0) {
			if(world.getBlock(x, y + 1, z) == this && (world.getBlockMetadata(x, y + 1, z) & 8) != 0) {
				world.setBlockToAir(x, y + 1, z);
			}
		} else {
			if(world.getBlock(x, y - 1, z) == this && (world.getBlockMetadata(x, y - 1, z) & 8) == 0) {
				world.setBlockToAir(x, y - 1, z);
			}
		}

		super.breakBlock(world, x, y, z, block, meta);
	}

}
