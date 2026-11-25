package com.hbm.blocks.generic;

import com.hbm.blocks.BlockDummyable;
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
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockObservatory extends BlockDummyable {

	public BlockObservatory() {
		super(Material.iron);

		//two-box cross footprint (5 wide front/back, 3 wide sides), full height
		box(-2.5, 0, -3.5, 2.5, 9, 3.5);
		box(-3.5, 0, -1.5, 3.5, 9, 1.5);
	}

	private void box(double x0, double y0, double z0, double x1, double y1, double z1) {
		this.bounding.add(AxisAlignedBB.getBoundingBox(-z1, y0, x0, -z0, y1, x1));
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
	public int[] getDimensions() {
		return new int[] {8, 0, 3, 3, 3, 3};
	}

	@Override
	public int getOffset() {
		return 3;
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{0, 0, -3, ForgeDirection.NORTH.ordinal()}
		}, dir);
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);
		for(int[] port : getAllPorts(dir)) {
			this.makeExtra(world, x + port[0], y + port[1], z + port[2]);
		}
	}
}
