package com.hbm.blocks;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockBuddingAmethyst extends BlockAmethyst {

	public BlockBuddingAmethyst() {
		this.setTickRandomly(true);
	}

	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		if(rand.nextInt(5) != 0) return;

		ForgeDirection dir = ForgeDirection.getOrientation(rand.nextInt(6));
		int nx = x + dir.offsetX;
		int ny = y + dir.offsetY;
		int nz = z + dir.offsetZ;
		if(!world.blockExists(nx, ny, nz)) return;

		Block block = world.getBlock(nx, ny, nz);
		if(block.isAir(world, nx, ny, nz)) {
			world.setBlock(nx, ny, nz, ModBlocks.small_amethyst_bud, dir.ordinal(), 3);
		} else if(block == ModBlocks.small_amethyst_bud || block == ModBlocks.medium_amethyst_bud || block == ModBlocks.large_amethyst_bud) {
			if(world.getBlockMetadata(nx, ny, nz) == dir.ordinal()) {
				Block next = block == ModBlocks.small_amethyst_bud ? ModBlocks.medium_amethyst_bud : block == ModBlocks.medium_amethyst_bud ? ModBlocks.large_amethyst_bud : ModBlocks.amethyst_cluster;
				world.setBlock(nx, ny, nz, next, dir.ordinal(), 3);
			}
		}
	}

	@Override
	protected boolean canSilkHarvest() {
		return false;
	}

	@Override
	public int quantityDropped(Random rand) {
		return 0;
	}

	@Override
	public int getMobilityFlag() {
		return 1;
	}
}
