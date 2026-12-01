package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.handler.atmosphere.IBlockSealable;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityMachineThermalRegulator;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import api.hbm.block.IToolable;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineThermalRegulator extends BlockDummyable implements ILookOverlay, IToolable, IBlockSealable {

	public MachineThermalRegulator(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityMachineThermalRegulator();
		if(meta >= 6) return new TileEntityProxyCombo().power().fluid();
		return null;
	}

	@Override
	public int[] getDimensions() {
		return new int[] {1, 0, 1, 0, 1, 0};
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{0, 0, 0, ForgeDirection.WEST.ordinal()},
			{0, 0, 0, ForgeDirection.SOUTH.ordinal()},
			{1, 0, 0, ForgeDirection.EAST.ordinal()},
			{1, 0, 0, ForgeDirection.SOUTH.ordinal()},
			{0, 0, -1, ForgeDirection.WEST.ordinal()},
			{0, 0, -1, ForgeDirection.NORTH.ordinal()},
			{1, 0, -1, ForgeDirection.EAST.ordinal()},
			{1, 0, -1, ForgeDirection.NORTH.ordinal()}
		}, dir);
	}

	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		for(int[] offset : getAllPorts(dir)) {
			this.makeExtra(world, x + offset[0], y + offset[1], z + offset[2]);
		}
	}

	// Don't wall off the room's air blob, so the regulator sits inside the sealed volume it regulates
	@Override
	public boolean isSealed(World world, int x, int y, int z) {
		return false;
	}

	@Override
	public boolean onScrew(World world, EntityPlayer player, int x, int y, int z, int side, float fX, float fY, float fZ, ToolType tool) {

		if(tool != ToolType.SCREWDRIVER) return false;

		if(world.isRemote) return true;

		int[] pos = this.findCore(world, x, y, z);

		if(pos == null) return false;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);

		if(!(te instanceof TileEntityMachineThermalRegulator)) return false;

		((TileEntityMachineThermalRegulator) te).adjustTarget(player.isSneaking());

		return true;
	}

	@Override
	public void printHook(Pre event, World world, int x, int y, int z) {

		int[] pos = this.findCore(world, x, y, z);

		if(pos == null) return;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);

		if(!(te instanceof TileEntityMachineThermalRegulator)) return;

		TileEntityMachineThermalRegulator regulator = (TileEntityMachineThermalRegulator) te;

		List<String> text = new ArrayList<>();
		text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("thermalRegulator.target") + ": " + EnumChatFormatting.RESET + String.format("%.1f", regulator.targetTemperature) + "°C");

		if(!regulator.sealed) {
			text.add("&[" + (BobMathUtil.getBlink() ? 0xff0000 : 0xffff00) + "&]! ! ! " + I18nUtil.resolveKey("atmosphere.noSeal") + " ! ! !");
		}

		text.add((regulator.missingPower ? EnumChatFormatting.RED : EnumChatFormatting.GREEN) + I18nUtil.resolveKey("thermalRegulator.power") + ": " + BobMathUtil.getShortNumber(regulator.power) + "HE");
		if(regulator.stabilizing && regulator.consumption > 0) text.add(EnumChatFormatting.YELLOW + "-> " + EnumChatFormatting.RESET + BobMathUtil.getShortNumber(regulator.consumption) + "HE/t");
		text.add(EnumChatFormatting.GREEN + "-> " + EnumChatFormatting.RESET + regulator.water.getTankType().getLocalizedName() + ": " + regulator.water.getFill() + "/" + regulator.water.getMaxFill() + "mB");
		text.add(EnumChatFormatting.RED + "<- " + EnumChatFormatting.RESET + regulator.steam.getTankType().getLocalizedName() + ": " + regulator.steam.getFill() + "/" + regulator.steam.getMaxFill() + "mB");

		if(regulator.missingPower) text.add(EnumChatFormatting.RED + I18nUtil.resolveKey("thermalRegulator.noPower"));
		if(regulator.missingWater) text.add(EnumChatFormatting.RED + I18nUtil.resolveKey("thermalRegulator.noWater"));

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}

}
