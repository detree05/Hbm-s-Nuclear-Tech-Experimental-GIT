package com.hbm.blocks.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityMachineTerraformer;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineTerraformer extends BlockDummyable {

	public MachineTerraformer(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityMachineTerraformer();
		if(meta >= 6) return new TileEntityProxyCombo(true, true, true);
		return null;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		return this.standardOpenBehavior(world, x, y, z, player, 0);
	}

	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		for(int[] port : this.getAllPorts(dir)) {
			this.makeExtra(world, x + port[0], y + port[1], z + port[2]);
		}
	}

	@Override
	public int[] getDimensions() {
		return new int[] { 2, 0, 5, 5, 1, 1 };
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{ -1, 0, 5, ForgeDirection.SOUTH.ordinal() },
			{ 0, 0, 5, ForgeDirection.SOUTH.ordinal() },
			{ 1, 0, 5, ForgeDirection.SOUTH.ordinal() },
			{ -1, 0, -5, ForgeDirection.NORTH.ordinal() },
			{ 0, 0, -5, ForgeDirection.NORTH.ordinal() },
			{ 1, 0, -5, ForgeDirection.NORTH.ordinal() }
		}, dir);
	}

	@Override
	public int getOffset() {
		return 5;
	}
}
