package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ModBlocks;
import com.hbm.config.SpaceConfig;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityOrbitalStation;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockOrbitalStation extends BlockDummyable implements ILookOverlay {

	public BlockOrbitalStation(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityOrbitalStation();
		if(meta >= 6) return new TileEntityProxyCombo(true, false, true);
		return null;
	}

	@Override
	public int[] getDimensions() {
		return new int[] {1, 0, 2, 2, 2, 2};
	}

	@Override
	public int getOffset() {
		return 2;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		return true;
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		x += dir.offsetX * o;
		z += dir.offsetZ * o;

		this.makeExtra(world, x + 2, y + 1, z - 1);
		this.makeExtra(world, x + 2, y + 1, z + 0);
		this.makeExtra(world, x + 2, y + 1, z + 1);
		this.makeExtra(world, x - 2, y + 1, z - 1);
		this.makeExtra(world, x - 2, y + 1, z + 0);
		this.makeExtra(world, x - 2, y + 1, z + 1);
		this.makeExtra(world, x - 1, y + 1, z + 2);
		this.makeExtra(world, x + 0, y + 1, z + 2);
		this.makeExtra(world, x + 1, y + 1, z + 2);
		this.makeExtra(world, x - 1, y + 1, z - 2);
		this.makeExtra(world, x + 0, y + 1, z - 2);
		this.makeExtra(world, x + 1, y + 1, z - 2);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		if(!SpaceConfig.inOrbit(world)) {
			List<String> text = new ArrayList<String>();
			text.add("&[" + (BobMathUtil.getBlink() ? 0xff0000 : 0xffff00) + "&]! ! ! " + I18nUtil.resolveKey("atmosphere.noOrbit") + " ! ! !");
			ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
		}
	}

	@Override
	public boolean canPlaceBlockAt(World worldIn, int x, int y, int z) {
		if(this == ModBlocks.orbital_station) return false; // block placing of extra main ports (use the dedicated sub-ports!)
		return super.canPlaceBlockAt(worldIn, x, y, z);
	}

	@Override
	public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
		if(this == ModBlocks.orbital_station) return false; // block removal of main port
		return super.removedByPlayer(world, player, x, y, z, willHarvest);
	}

}
