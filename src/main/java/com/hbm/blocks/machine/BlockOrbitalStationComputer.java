package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.handler.ThreeInts;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityOrbitalStationComputer;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import api.hbm.tile.IPropulsion;
import cpw.mods.fml.common.network.internal.FMLNetworkHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;

public class BlockOrbitalStationComputer extends BlockDummyable implements ILookOverlay {

	public BlockOrbitalStationComputer(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityOrbitalStationComputer();
	}

	@Override
	public int[] getDimensions() {
		return new int[] {0, 0, 0, 0, 0, 0};
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		int[] pos = this.findCore(world, x, y, z);

		if(pos == null) return false;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);

		if(!(te instanceof TileEntityOrbitalStationComputer)) return false;

		TileEntityOrbitalStationComputer computer = (TileEntityOrbitalStationComputer) te;
		ItemStack held = player.getHeldItem();

		if(held != null) {
			if(PlanetaryData.isFtlDrive(held)) {
				if(!world.isRemote) computer.insert(player);
				return true;
			}
		} else if(player.isSneaking()) {
			if(!world.isRemote) computer.extract(player);
			return true;
		}

		if(!SpaceConfig.inOrbit(world)) return false;

		if(world.isRemote) return true;

		if(computer.isTravelling()) return false;

		FMLNetworkHandler.openGui(player, MainRegistry.instance, 0, world, pos[0], pos[1], pos[2]);

		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		if(!SpaceConfig.inOrbit(world)) {
			List<String> text = new ArrayList<String>();
			text.add("&[" + (BobMathUtil.getBlink() ? 0xff0000 : 0xffff00) + "&]! ! ! " + I18nUtil.resolveKey("atmosphere.noOrbit") + " ! ! !");
			ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0x00ffff, 0x004040, text);
			return;
		}

		int[] pos = this.findCore(world, x, y, z);

		if(pos == null) return;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);

		if(!(te instanceof TileEntityOrbitalStationComputer)) return;

		OrbitalStation station = OrbitalStation.clientStation;
		double progress = station.getUnscaledProgress(0);
		List<String> text = new ArrayList<String>();

		TileEntityOrbitalStationComputer computer = (TileEntityOrbitalStationComputer) te;

		if(computer.jumpErrorTimer > 0) {
			text.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.jump.cannot"));
		}

		List<ThreeInts> errorsAt = station.errorsAt;
		if(!station.hasEngines) {
			text.add(EnumChatFormatting.RED + "No engines available");
		} else if(errorsAt.size() > 0) {
			for(ThreeInts errorAt : errorsAt) {
				TileEntity error = world.getTileEntity(errorAt.x, errorAt.y, errorAt.z);
				if(error == null || !(error instanceof IPropulsion)) continue;

				List<String> errors = new ArrayList<String>();
				((IPropulsion) error).addErrors(errors);

				if(!errors.isEmpty()) {
					text.add(EnumChatFormatting.RED + I18nUtil.resolveKey(error.getBlockType().getUnlocalizedName() + ".name"));
					text.addAll(errors);
				}
			}
		} else if(progress > 0) {
			if(station.state == StationState.LEAVING) {
				text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("station.engage") + ": " + EnumChatFormatting.RESET + I18nUtil.resolveKey("body." + station.target.id));
			} else if(station.state == StationState.ARRIVING) {
				text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("station.disengage"));
			} else {
				text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("station.ftl") + ": " + EnumChatFormatting.RESET + I18nUtil.resolveKey("body." + station.target.id));
			}
			text.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("station.progress") + ": " + EnumChatFormatting.RESET + "" + Math.round(progress * 100) + "%");
		}

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0x00ffff, 0x004040, text);
	}

}
