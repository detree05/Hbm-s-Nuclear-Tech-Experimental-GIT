package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.config.SpaceConfig;
import com.hbm.items.ISatChip;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityFtlWarpThruster;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineFtlWarpThruster extends BlockDummyable implements ILookOverlay {

	public MachineFtlWarpThruster(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityFtlWarpThruster();
		if(meta >= 6) return new TileEntityProxyCombo().fluid();
		return null;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityFtlWarpThruster)) return false;

		TileEntityFtlWarpThruster thruster = (TileEntityFtlWarpThruster) te;
		ItemStack held = player.getHeldItem();

		if(held != null && held.getItem() instanceof ISatChip) {
			if(!world.isRemote) thruster.insert(player);
			return true;
		}

		if(held == null && player.isSneaking()) {
			if(!world.isRemote) thruster.extract(player);
			return true;
		}

		return false;
	}

	// The core's horizontal meta points back towards the player, so the nozzle (model +Z) points the other way:
	// meta - offset NORTH -> nozzle SOUTH, SOUTH -> NORTH, WEST -> EAST, EAST -> WEST.
	// That means the engine only counts when the core meta is EAST (nozzle WEST), see TileEntityFtlWarpThruster.
	@Override
	public int[] getDimensions() {
		return new int[] {4, 0, 10, 9, 2, 2}; // up, down, forward (away from player), backward (towards player), left, right
	}

	@Override
	public int getOffset() {
		return 9;
	}

	// Only widens BlockDummyable.fillSpace to public for TileEntityFtlWarpThrusterStruct (like MachineFusionTorus).
	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		int cx = x + dir.offsetX * o;
		int cz = z + dir.offsetZ * o;
		ForgeDirection side = dir.getRotation(ForgeDirection.UP);

		for(int along : new int[] {4, 7}) {
			for(int height : new int[] {1, 3}) {
				for(int s : new int[] {-1, 1}) {
					this.makeExtra(world,
							cx + dir.offsetX * along + side.offsetX * 2 * s,
							y + height,
							cz + dir.offsetZ * along + side.offsetZ * 2 * s);
				}
			}
		}
	}

	/** Required ftl_component meta for a cell relative to the struct core, or -1 if not checked. */
	public static int getLayoutMeta(int dx, int y, int dz) {

		if(dx < -10 || dx > 8 || y < 0 || y > 4 || dz < -2 || dz > 2) return -1;

		boolean frameSlice = dx >= -6; // frame slices are dx -6..8
		boolean rib = dx == -6 || dx == -3 || dx == 1 || dx == 8; // ribs carry the whole outer ring
		boolean outer = y == 0 || y == 4 || dz == -2 || dz == 2;
		boolean corner = (y == 0 || y == 4) && (dz == -2 || dz == 2);
		boolean inner = y >= 1 && y <= 3 && dz >= -1 && dz <= 1 && !(y == 2 && dz == 0);

		if(frameSlice && (corner || (rib && outer))) return 0; // frame

		if(inner) {
			if(dx <= -8) return 4; // emitter
			else if(dx <= -4) return 3; // rotor
			else if(dx <= 0) return 1; // casing
			else return 2; // coil
		}

		return -1;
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
			String info = EnumChatFormatting.GREEN + "-> " + EnumChatFormatting.RESET;

			text.add(info + I18nUtil.resolveKey("station.thruster.flux", thruster.tank.getFill(), thruster.tank.getMaxFill()));

			if(thruster.chipFreq == -1) {
				text.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.thruster.noChip"));
			} else {
				text.add(info + I18nUtil.resolveKey("station.thruster.frequency", thruster.chipFreq));
			}

			if(thruster.points.length == 0) {
				text.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.thruster.noChain"));
			} else {
				for(int i = 0; i < thruster.points.length; i++) {
					String percent = Math.round(thruster.laserProgress[i] * 100F) + "%";
					EnumChatFormatting color = thruster.laserReady[i] ? EnumChatFormatting.GREEN : EnumChatFormatting.RED;
					text.add(color + I18nUtil.resolveKey("station.thruster.laserLine", I18nUtil.resolveKey("body." + thruster.points[i]), percent));
				}

				EnumChatFormatting groundColor = thruster.groundRunning ? EnumChatFormatting.GREEN : EnumChatFormatting.RED;
				text.add(groundColor + I18nUtil.resolveKey("station.thruster.groundLine", I18nUtil.resolveKey("body." + thruster.getGroundBodyId()),
						I18nUtil.resolveKey(thruster.groundRunning ? "station.thruster.running" : "station.thruster.offline")));

				if(thruster.ready) {
					text.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey("station.thruster.ready"));
				}
			}
		}

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}
}
