package com.hbm.blocks;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

public class BlockKelp extends Block {

	private IIcon[] icons = new IIcon[2];
	
	public BlockKelp() {
		super(Material.water);
	}

	@Override
	public IIcon getIcon(int side, int meta) {
		return (meta == 0 && side == 0) ? this.icons[0] : this.icons[1];
	}

	@Override
	public void registerBlockIcons(IIconRegister iconRegister) {
		this.icons[0] = iconRegister.registerIcon(this.getTextureName());
		this.icons[1] = iconRegister.registerIcon(this.getTextureName() + "_top");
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
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		return null;
	}

	@Override
	public int getRenderType() {
		return 1; 
	}
	
	@Override
	public boolean canBlockStay(World world, int x, int y, int z) {
		Block below = world.getBlock(x, y - 1, z);
		return below == this || isSeabed(below);
	}

	@Override
	public boolean canPlaceBlockAt(World world, int x, int y, int z) {
		return this.canBlockStay(world, x, y, z);
	}

	public static boolean isSeabed(Block block) {
		return block == Blocks.sand || block == Blocks.gravel;
	}

	@Override
	public void onBlockAdded(World world, int x, int y, int z) {
		this.updateBlockMeta(world, x, y, z);
	}

	private void updateBlockMeta(World world, int x, int y, int z) {
		Block above = world.getBlock(x, y + 1, z);
		if (above == this) {
			world.setBlockMetadataWithNotify(x, y, z, 0, 2);
		} else {
			world.setBlockMetadataWithNotify(x, y, z, 8, 2);
		}
	}

	// Like vanilla seagrass, it drops nothing
	@Override
	public Item getItemDropped(int parMetadata, Random parRand, int parFortune) {
		return null;
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
		if (!this.canBlockStay(world, x, y, z)) {
			world.setBlock(x, y, z, Blocks.water);
		} else {
			updateBlockMeta(world, x, y, z); 
		}
	}

}