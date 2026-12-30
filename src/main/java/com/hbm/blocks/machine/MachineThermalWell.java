package com.hbm.blocks.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.oil.TileEntityMachineThermalWell;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineThermalWell extends BlockDummyable {

	public MachineThermalWell(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityMachineThermalWell();
		if(meta >= 6) return new TileEntityProxyCombo().fluid().power();
		return null;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		return standardOpenBehavior(world, x, y, z, player, side);
	}
	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{1, 0, 1, ForgeDirection.EAST.ordinal()},
			{1, 0, 1, ForgeDirection.SOUTH.ordinal()},
			{1, 0, -1, ForgeDirection.EAST.ordinal()},
			{1, 0, -1, ForgeDirection.NORTH.ordinal()},
			{-1, 0, 1, ForgeDirection.WEST.ordinal()},
			{-1, 0, 1, ForgeDirection.SOUTH.ordinal()},
			{-1, 0, -1, ForgeDirection.WEST.ordinal()},
			{-1, 0, -1, ForgeDirection.NORTH.ordinal()}
		}, dir);
	}
	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		for(int[] dim : this.getAllDimensions()) if(!MultiblockHandlerXR.checkSpace(world, x + dir.offsetX * o, y + dir.offsetY * o, z + dir.offsetZ * o, dim, x, y, z, dir)) return false;
		return true;
	}
	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int cx = x + dir.offsetX * o;
		int cy = y + dir.offsetY * o;
		int cz = z + dir.offsetZ * o;

		MultiblockHandlerXR.fillSpace(world, cx, cy, cz, new int[] {1, 0, 1, 1, 1, 1}, this, dir);
		MultiblockHandlerXR.fillSpace(world, cx, cy, cz, new int[] {2, -2, 0, 0, 0, 0}, this, dir);
		MultiblockHandlerXR.fillSpace(world, cx, cy + 2, cz, new int[] {1, 0, 3, 3, 3, 3}, this, dir);

		// pillars from the platform above them (fracking tower style); NORTH mirrors x/z, so the origins are -2 / +3 for cells -3..-2 / 2..3
		MultiblockHandlerXR.fillSpace(world, cx - 2, cy + 2, cz - 2, new int[] {-1, 2, 0, 1, 0, 1}, this, ForgeDirection.NORTH);
		MultiblockHandlerXR.fillSpace(world, cx - 2, cy + 2, cz + 3, new int[] {-1, 2, 0, 1, 0, 1}, this, ForgeDirection.NORTH);
		MultiblockHandlerXR.fillSpace(world, cx + 3, cy + 2, cz - 2, new int[] {-1, 2, 0, 1, 0, 1}, this, ForgeDirection.NORTH);
		MultiblockHandlerXR.fillSpace(world, cx + 3, cy + 2, cz + 3, new int[] {-1, 2, 0, 1, 0, 1}, this, ForgeDirection.NORTH);

		MultiblockHandlerXR.fillSpace(world, cx, cy, cz, new int[] {8, -4, 2, 2, 2, 2}, this, dir);
		MultiblockHandlerXR.fillSpace(world, cx, cy, cz, new int[] {19, -9, 1, 1, 1, 1}, this, dir);

		for(int[] offset : getAllPorts(dir)) {
			this.makeExtra(world, x + offset[0], y + offset[1], z + offset[2]);
		}
	}

	@Override
	public int[] getDimensions() {
		return new int[] {1, 0, 1, 1, 1, 1};
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	public int[][] getAllDimensions() {
		return new int[][] {
			new int[] {1, 0, 1, 1, 1, 1},
			new int[] {3, -2, 3, 3, 3, 3},
			new int[] {1, 0, 3, -2, 3, -2},
			new int[] {1, 0, 3, -2, -2, 3},
			new int[] {1, 0, -2, 3, 3, -2},
			new int[] {1, 0, -2, 3, -2, 3},
			new int[] {8, -4, 2, 2, 2, 2},
			new int[] {19, -9, 1, 1, 1, 1}
		};
	}
}
