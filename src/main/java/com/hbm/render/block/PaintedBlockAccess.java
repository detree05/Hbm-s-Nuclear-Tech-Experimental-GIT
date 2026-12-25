package com.hbm.render.block;

import com.hbm.blocks.IBlockPaintable;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * The world with painted cables and pipes replaced by the blocks they are painted as, for rendering connected textures.
 */
@SideOnly(Side.CLIENT)
public class PaintedBlockAccess implements IBlockAccess {

	private final IBlockAccess world;

	public PaintedBlockAccess(IBlockAccess world) {
		this.world = world;
	}

	@Override
	public Block getBlock(int x, int y, int z) {
		Block block = world.getBlock(x, y, z);
		return block instanceof IBlockPaintable ? ((IBlockPaintable) block).getFacade(world, x, y, z, 0) : block;
	}

	@Override
	public int getBlockMetadata(int x, int y, int z) {
		Block block = world.getBlock(x, y, z);
		return block instanceof IBlockPaintable ? ((IBlockPaintable) block).getFacadeMetadata(world, x, y, z, 0) : world.getBlockMetadata(x, y, z);
	}

	@Override public TileEntity getTileEntity(int x, int y, int z) { return world.getTileEntity(x, y, z); }
	@Override public int getLightBrightnessForSkyBlocks(int x, int y, int z, int blockLight) { return world.getLightBrightnessForSkyBlocks(x, y, z, blockLight); }
	@Override public int isBlockProvidingPowerTo(int x, int y, int z, int side) { return world.isBlockProvidingPowerTo(x, y, z, side); }
	@Override public boolean isAirBlock(int x, int y, int z) { return world.isAirBlock(x, y, z); }
	@Override public BiomeGenBase getBiomeGenForCoords(int x, int z) { return world.getBiomeGenForCoords(x, z); }
	@Override public int getHeight() { return world.getHeight(); }
	@Override public boolean extendedLevelsInChunkCache() { return world.extendedLevelsInChunkCache(); }
	@Override public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean _default) { return world.isSideSolid(x, y, z, side, _default); }
}
