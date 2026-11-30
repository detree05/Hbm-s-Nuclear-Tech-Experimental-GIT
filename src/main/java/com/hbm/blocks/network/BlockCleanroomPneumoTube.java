package com.hbm.blocks.network;

import com.hbm.blocks.machine.ICleanroomBlock;
import com.hbm.blocks.network.pneumatic.PneumoTubePaintableBlock;
import com.hbm.handler.atmosphere.IBlockSealable;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.network.pneumatic.TileEntityPneumoTube;

import api.hbm.block.IToolable.ToolType;
import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockCleanroomPneumoTube extends PneumoTubePaintableBlock implements IBlockSealable, ICleanroomBlock {

	@Override
	public int getRenderType() {
		return ICleanroomBlock.renderID;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.blockIcon = reg.registerIcon(RefStrings.MODID + ":cleanroom_plating");
		this.overlay = reg.registerIcon(RefStrings.MODID + ":pneumatic_tube_paintable_overlay");
		this.overlayIn = reg.registerIcon(RefStrings.MODID + ":pneumatic_tube_paintable_overlay_in");
		this.overlayOut = reg.registerIcon(RefStrings.MODID + ":pneumatic_tube_paintable_overlay_out");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getCleanroomOverlay(IBlockAccess world, int x, int y, int z, int side, int metadata) {
		if(metadata != 0) return null;

		if(world != null) {
			TileEntity tile = world.getTileEntity(x, y, z);

			if(tile instanceof TileEntityPneumoTube) {
				TileEntityPneumoTube tube = (TileEntityPneumoTube) tile;
				if(tube.ejectionDir.ordinal() == side) return this.overlayIn;
				if(tube.insertionDir.ordinal() == side) return this.overlayOut;
			}
		}

		return this.overlay;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float fX, float fY, float fZ) {
		ItemStack stack = player.getHeldItem();

		if(stack != null && stack.getItem() instanceof ItemBlock) return false;
		if(ToolType.getType(stack) == ToolType.SCREWDRIVER || ToolType.getType(stack) == ToolType.HAND_DRILL || ToolType.getType(stack) == ToolType.DEFUSER) return false;

		if(!player.isSneaking()) {
			TileEntity tile = world.getTileEntity(x, y, z);

			if(tile instanceof TileEntityPneumoTube) {
				TileEntityPneumoTube tube = (TileEntityPneumoTube) tile;

				if(tube.isCompressor()) {
					FMLNetworkHandler.openGui(player, MainRegistry.instance, 0, world, x, y, z);
					return true;
				} else if(tube.isEndpoint()) {
					FMLNetworkHandler.openGui(player, MainRegistry.instance, 1, world, x, y, z);
					return true;
				}
			}
		}

		return false;
	}

	@Override
	public boolean isSealed(World world, int x, int y, int z) {
		return true;
	}
}
