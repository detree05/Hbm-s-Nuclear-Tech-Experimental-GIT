package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ILookOverlay;
import com.hbm.lib.RefStrings;
import com.hbm.tileentity.machine.TileEntityCleanroomVent;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockCleanroomVent extends BlockContainer implements ILookOverlay {

	@SideOnly(Side.CLIENT)
	private IIcon iconFront;
	@SideOnly(Side.CLIENT)
	private IIcon iconBack;

	public BlockCleanroomVent(Material mat) {
		super(mat);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister iconRegister) {
		this.iconFront = iconRegister.registerIcon(RefStrings.MODID + ":cleanroom_vent");
		this.iconBack = iconRegister.registerIcon(RefStrings.MODID + ":cleanroom_vent_back");
		this.blockIcon = iconRegister.registerIcon(RefStrings.MODID + ":cleanroom_plating");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
		return getDirectionalIcon(side, world.getBlockMetadata(x, y, z));
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int metadata) {
		// Inventory rendering uses metadata 0, show the grille on the side facing the viewer
		if(metadata == 0) metadata = 3;
		return getDirectionalIcon(side, metadata);
	}

	@SideOnly(Side.CLIENT)
	private IIcon getDirectionalIcon(int side, int front) {
		if(side == front) return this.iconFront;
		if(side == ForgeDirection.getOrientation(front).getOpposite().ordinal()) return this.iconBack;
		return this.blockIcon;
	}

	@Override
	public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase player, ItemStack stack) {
		int front = BlockPistonBase.determineOrientation(world, x, y, z, player);
		// The grille faces the player who places it; metadata always stores the grille side
		world.setBlockMetadataWithNotify(x, y, z, front, 2);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityCleanroomVent();
	}

	@Override
	public void printHook(Pre event, World world, int x, int y, int z) {
		TileEntity tile = world.getTileEntity(x, y, z);
		if(!(tile instanceof TileEntityCleanroomVent)) return;

		TileEntityCleanroomVent vent = (TileEntityCleanroomVent) tile;
		List<String> text = new ArrayList<>();

		text.add(I18nUtil.resolveKey("hbmfluid." + vent.tank.getTankType().getName().toLowerCase()) + ": " + vent.tank.getFill() + "/" + vent.tank.getMaxFill() + "mB");

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}
}
