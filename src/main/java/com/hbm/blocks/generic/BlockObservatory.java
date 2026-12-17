package com.hbm.blocks.generic;

import com.hbm.blocks.BlockDummyable;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.deco.TileEntityObservatory;

import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockObservatory extends BlockDummyable {

	public BlockObservatory() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityObservatory();
		if(meta >= 6) return new TileEntityProxyCombo(false, true, false);
		return null;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;

		TileEntity tile = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(tile instanceof TileEntityObservatory)) return false;

		TileEntityObservatory te = (TileEntityObservatory) tile;
		ItemStack held = player.getHeldItem();

		if(held != null) {
			if(PlanetaryData.isEmptyFlash(held)) {
				if(!world.isRemote) te.insert(player);
				return true;
			}
			if(player.isSneaking()) return false;
		} else if(player.isSneaking()) {
			if(!world.isRemote) te.extract(player);
			return true;
		}

		if(world.isRemote) FMLNetworkHandler.openGui(player, MainRegistry.instance, 0, world, pos[0], pos[1], pos[2]);
		return true;
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		// breaking any block of the multiblock removes the core too, whose tile entity still exists at this point
		if(meta >= 12 && !world.isRemote) {
			TileEntity tile = world.getTileEntity(x, y, z);

			if(tile instanceof TileEntityObservatory) {
				ItemStack flash = ((TileEntityObservatory) tile).takeFlash();

				if(flash != null) {
					world.spawnEntityInWorld(new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, flash));
				}
			}
		}

		super.breakBlock(world, x, y, z, block, meta);
	}

	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int coreX = x + dir.offsetX * o;
		int coreY = y + dir.offsetY * o;
		int coreZ = z + dir.offsetZ * o;

		for(int[] dim : this.getAllDimensions()) if(!MultiblockHandlerXR.checkSpace(world, coreX, coreY, coreZ, dim, x, y, z, dir)) return false;
		return true;
	}

	@Override
	public int[] getDimensions() {
		return new int[] {0, 0, 3, 3, 3, 3};
	}

	@Override
	public int getOffset() {
		return 3;
	}

	/** Full blocks wherever the round model is, columns from the ground: plinth 7x7, drum 7x7 without corners to y 6, dome cross 7x3 to y 8, top 5x5 to y 9. */
	@Override
	public int[][] getAllDimensions() {
		return new int[][] {
			new int[] {0, 0, 3, 3, 3, 3},
			new int[] {6, 0, 3, 3, 2, 2},
			new int[] {6, 0, 2, 2, 3, 3},
			new int[] {8, 0, 3, 3, 1, 1},
			new int[] {8, 0, 1, 1, 3, 3},
			new int[] {9, 0, 2, 2, 2, 2}
		};
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{0, 0, -3, ForgeDirection.NORTH.ordinal()}
		}, dir);
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int coreX = x + dir.offsetX * o;
		int coreY = y + dir.offsetY * o;
		int coreZ = z + dir.offsetZ * o;

		for(int[] dim : this.getAllDimensions()) MultiblockHandlerXR.fillSpace(world, coreX, coreY, coreZ, dim, this, dir);
		for(int[] port : getAllPorts(dir)) {
			this.makeExtra(world, x + port[0], y + port[1], z + port[2]);
		}
	}
}
