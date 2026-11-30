package com.hbm.blocks.network;

import com.hbm.blocks.machine.ICleanroomBlock;
import com.hbm.handler.atmosphere.IBlockSealable;
import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockCleanroomPipe extends FluidDuctPaintable implements IBlockSealable, ICleanroomBlock {

	@Override
	public int getRenderType() {
		return ICleanroomBlock.renderID;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.blockIcon = reg.registerIcon(RefStrings.MODID + ":cleanroom_plating");
		this.overlay = reg.registerIcon(RefStrings.MODID + ":fluid_duct_paintable_overlay");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
		return this.blockIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int metadata) {
		return this.blockIcon;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getCleanroomOverlay(IBlockAccess world, int x, int y, int z, int side, int metadata) {
		return this.overlay;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float fX, float fY, float fZ) {
		return handleActivation(world, x, y, z, player, this);
	}

	@Override
	public boolean isSealed(World world, int x, int y, int z) {
		return true;
	}
}
