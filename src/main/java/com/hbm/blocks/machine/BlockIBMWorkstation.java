package com.hbm.blocks.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityIBMWorkstation;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockIBMWorkstation extends BlockDummyable {

	public BlockIBMWorkstation() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityIBMWorkstation();
		return null;
	}

	@Override
	public int[] getDimensions() {
		return new int[] {0, 0, 0, 0, 0, 0};
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		setBlockBounds(0F, 0F, 0F, 1F, 1F, 1F);

		switch(world.getBlockMetadata(x, y, z) - offset) {
		case 3: setBlockBounds(0.125F, 0F, 0F, 0.875F, 0.875F, 0.625F); break;
		case 2: setBlockBounds(0.125F, 0F, 0.375F, 0.875F, 0.875F, 1F); break;
		case 5: setBlockBounds(0F, 0F, 0.125F, 0.625F, 0.875F, 0.875F); break;
		case 4: setBlockBounds(0.375F, 0F, 0.125F, 1F, 0.875F, 0.875F); break;
		}
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		this.setBlockBoundsBasedOnState(world, x, y, z);
		return AxisAlignedBB.getBoundingBox(x + this.minX, y + this.minY, z + this.minZ, x + this.maxX, y + this.maxY, z + this.maxZ);
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		// single block: dimensions are all 0, so the clicked block is always the core
		TileEntity tile = world.getTileEntity(x, y, z);
		if(!(tile instanceof TileEntityIBMWorkstation)) return false;

		TileEntityIBMWorkstation te = (TileEntityIBMWorkstation) tile;
		ItemStack held = player.getHeldItem();

		if(held != null) {
			if(PlanetaryData.isDisk(held) || PlanetaryData.isPlanetFlash(held)) {
				if(!world.isRemote) te.insert(player);
				return true;
			}
			return false;
		}

		if(player.isSneaking()) {
			if(!world.isRemote) te.extractLast(player);
			return true;
		}

		if(world.isRemote) {
			FMLNetworkHandler.openGui(player, MainRegistry.instance, 0, world, x, y, z);
		}
		return true;
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block b, int meta) {
		TileEntity tile = world.getTileEntity(x, y, z);

		if(!world.isRemote && tile instanceof TileEntityIBMWorkstation) {
			for(ItemStack stack : ((TileEntityIBMWorkstation) tile).dock) {
				if(stack == null) continue;

				float f = world.rand.nextFloat() * 0.8F + 0.1F;
				float f1 = world.rand.nextFloat() * 0.8F + 0.1F;
				float f2 = world.rand.nextFloat() * 0.8F + 0.1F;
				world.spawnEntityInWorld(new EntityItem(world, x + f, y + f1, z + f2, stack));
			}
		}

		super.breakBlock(world, x, y, z, b, meta);
	}
}
