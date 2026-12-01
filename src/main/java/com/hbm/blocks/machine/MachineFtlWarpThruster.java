package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.config.SpaceConfig;
import com.hbm.tileentity.machine.TileEntityFtlWarpThruster;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.block.material.Material;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;

public class MachineFtlWarpThruster extends BlockDummyable implements ILookOverlay {

	public MachineFtlWarpThruster(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityFtlWarpThruster();
		return null;
	}

	// The core's horizontal meta points back towards the player, so the nozzle (model +Z) points the other way:
	// meta - offset NORTH -> nozzle SOUTH, SOUTH -> NORTH, WEST -> EAST, EAST -> WEST.
	// That means the engine only counts when the core meta is EAST (nozzle WEST), see TileEntityFtlWarpThruster.
	@Override
	public int[] getDimensions() {
		return new int[] {4, 0, 10, 8, 2, 2}; // up, down, forward (away from player), backward (towards player), left, right
	}

	@Override
	public int getOffset() {
		return 8;
	}

	@Override
	public void printHook(Pre event, World world, int x, int y, int z) {
		if(!SpaceConfig.inOrbit(world)) return;

		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityFtlWarpThruster)) return;

		TileEntityFtlWarpThruster thruster = (TileEntityFtlWarpThruster) te;

		List<String> text = new ArrayList<String>();

		if(!thruster.isFacingPrograde()) {
			text.add("&[" + (BobMathUtil.getBlink() ? 0xff0000 : 0xffff00) + "&]! ! ! " + I18nUtil.resolveKey("atmosphere.engineFacing") + " ! ! !");
		} else {
			text.add(EnumChatFormatting.GREEN + "-> " + EnumChatFormatting.RESET + I18nUtil.resolveKey("station.thruster.ready"));
		}

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}
}
