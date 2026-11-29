package com.hbm.blocks.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.items.machine.ItemSatChip;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.items.tool.ItemDishLinker;
import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.tileentity.machine.TileEntityDishController;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineDishController extends BlockDummyable {

	public MachineDishController() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityDishController();
		return null;
	}

	@Override
	public int[] getDimensions() {
		// 3 wide, 3 tall back row with the core; the desk row towards the player is only 1 tall
		return new int[] {2, 0, 0, 0, 1, 1};
	}

	@Override
	public int getOffset() {
		return 1;
	}

	@Override
	public int[][] getAllDimensions() {
		final int[] dimensionsDesk = new int[] {0, 0, -1, 1, 1, 1};
		return new int[][] {
			getDimensions(),
			dimensionsDesk
		};
	}

	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		final int[] dimensionsDesk = new int[] {0, 0, -1, 1, 1, 1};
		return super.checkRequirement(world, x, y, z, dir, o) &&
				MultiblockHandlerXR.checkSpace(world, x + dir.offsetX * o, y + dir.offsetY * o, z + dir.offsetZ * o, dimensionsDesk, x, y, z, dir);
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		final int[] dimensionsDesk = new int[] {0, 0, -1, 1, 1, 1};
		MultiblockHandlerXR.fillSpace(world, x + dir.offsetX * o, y + dir.offsetY * o, z + dir.offsetZ * o, dimensionsDesk, this, dir);
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;

		TileEntity tile = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(tile instanceof TileEntityDishController)) return false;

		TileEntityDishController te = (TileEntityDishController) tile;
		ItemStack held = player.getHeldItem();

		if(held != null) {
			if(held.getItem() instanceof ItemDishLinker) return false;
			if(PlanetaryData.isPlanetFlash(held)) {
				if(!world.isRemote) te.insert(player, 0);
				return true;
			}
			if(held.getItem() instanceof ItemSatChip) {
				if(!world.isRemote) te.insert(player, 1);
				return true;
			}
			if(player.isSneaking()) return false;
		} else if(player.isSneaking()) {
			if(!world.isRemote) te.extract(player);
			return true;
		}

		return this.standardOpenBehavior(world, pos[0], pos[1], pos[2], player, 0);
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		TileEntity tile = world.getTileEntity(x, y, z);

		if(!world.isRemote && tile instanceof TileEntityDishController) {
			TriangulationSavedData.get().removeJob(TriangulationSavedData.key(world.provider.dimensionId, x, y, z));
		}

		super.breakBlock(world, x, y, z, block, meta);
	}
}
