package com.hbm.blocks;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockArchaicVine extends Block {

	public BlockArchaicVine() {
		super(Material.vine);
		this.setStepSound(Block.soundTypeGrass);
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
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		return null;
	}

	@Override
	public boolean isCollidable() {
		return false;
	}

	@Override
	public boolean canPlaceBlockAt(World world, int x, int y, int z) {
		return this.canBlockStay(world, x, y, z);
	}

	@Override
	public boolean canBlockStay(World world, int x, int y, int z) {
		Block above = world.getBlock(x, y + 1, z);
		return above.isSideSolid(world, x, y + 1, z, ForgeDirection.DOWN)
			|| above == ModBlocks.archaic_vine || above == ModBlocks.archaic_vine_plant;
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
		if(!this.canBlockStay(world, x, y, z)) {
			world.setBlockToAir(x, y, z);
		}
	}

}
