package com.hbm.blocks;

import com.cricketcraft.chisel.api.IFacade;

import cpw.mods.fml.common.Optional;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;

/**
 * Cable, pipe or tube that can be covered with the texture of another block.
 */
// COMPAT(Chisel): connected textures ask IFacade what a neighbour looks like
@Optional.Interface(iface = "com.cricketcraft.chisel.api.IFacade", modid = "chisel")
public interface IBlockPaintable extends IBlockMultiPass, IFacade {

	/** @return the block this one looks like, itself if unpainted */
	default Block getFacade(IBlockAccess world, int x, int y, int z, int side) {
		IPaintedTile tile = getPaintedTile(world, x, y, z);
		return tile != null ? tile.getPaint() : (Block) this;
	}

	default int getFacadeMetadata(IBlockAccess world, int x, int y, int z, int side) {
		IPaintedTile tile = getPaintedTile(world, x, y, z);
		return tile != null ? tile.getPaintMeta() : world.getBlockMetadata(x, y, z);
	}

	/** Paints with a tile entity don't count: their renderers and icons would look for it and find the cable's one. */
	static IPaintedTile getPaintedTile(IBlockAccess world, int x, int y, int z) {
		TileEntity tile = world.getTileEntity(x, y, z);
		if(!(tile instanceof IPaintedTile)) return null;
		IPaintedTile painted = (IPaintedTile) tile;
		Block paint = painted.getPaint();
		return paint != null && !paint.hasTileEntity(painted.getPaintMeta()) ? painted : null;
	}

	public static interface IPaintedTile {
		/** @return null if unpainted */
		public Block getPaint();
		public int getPaintMeta();
	}
}
