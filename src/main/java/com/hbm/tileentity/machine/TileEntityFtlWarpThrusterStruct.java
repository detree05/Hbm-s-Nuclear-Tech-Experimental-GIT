package com.hbm.tileentity.machine;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.MachineFtlWarpThruster;
import com.hbm.main.MainRegistry;
import com.hbm.util.AchievementHandler;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityFtlWarpThrusterStruct extends TileEntity {

	@Override
	public void updateEntity() {
		
		if(worldObj.isRemote) return;
		if(worldObj.getTotalWorldTime() % 20 != 0) return;
		
		for(int dx = -10; dx <= 8; dx++) {
			for(int y = 0; y <= 4; y++) {
				for(int dz = -2; dz <= 2; dz++) {
					
					int meta = MachineFtlWarpThruster.getLayoutMeta(dx, y, dz);
					
					if(meta < 0) continue;
					if(!cbr(ModBlocks.ftl_component, meta, dx, y, dz)) return;
				}
			}
		}
		
		// space for the back cap on the side opposite the nozzle
		for(int y = 0; y <= 4; y++) {
			for(int dz = -2; dz <= 2; dz++) {
				if(!gbr(9, y, dz).isReplaceable(worldObj, xCoord + 9, yCoord + y, zCoord + dz)) return;
			}
		}
		
		MachineFtlWarpThruster block = (MachineFtlWarpThruster) ModBlocks.machine_ftl_warp_thruster;
		BlockDummyable.safeRem = true;
		worldObj.setBlock(xCoord, yCoord, zCoord, ModBlocks.machine_ftl_warp_thruster, BlockDummyable.offset + ForgeDirection.EAST.ordinal(), 3);
		block.fillSpace(worldObj, xCoord + block.getOffset(), yCoord, zCoord, ForgeDirection.EAST, -block.getOffset());
		BlockDummyable.safeRem = false;
		
		AchievementHandler.triggerNear(worldObj, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, 32, MainRegistry.achFtlCore);
	}
	
	/** [G]et [B]lock at [R]elative position */
	private Block gbr(int x, int y, int z) {
		return worldObj.getBlock(xCoord + x, yCoord + y, zCoord + z);
	}
	
	/** [G]et [M]eta at [R]elative position */
	private int gmr(int x, int y, int z) {
		return worldObj.getBlockMetadata(xCoord + x, yCoord + y, zCoord + z);
	}
	
	/** [C]heck [B]lock at [R]elative position */
	private boolean cbr(Block b, int meta, int x, int y, int z) {
		return b == gbr(x, y, z) && meta == gmr(x, y, z);
	}

	AxisAlignedBB bb = null;
	
	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
					xCoord - 10,
					yCoord,
					zCoord - 2,
					xCoord + 9,
					yCoord + 5,
					zCoord + 3
					);
		}
		
		return bb;
	}
	
	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
