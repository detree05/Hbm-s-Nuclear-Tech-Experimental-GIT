package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ModBlocks;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.entity.missile.EntityDropPod;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.ModItems;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityOrbitalStation;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockOrbitalStation extends BlockDummyable implements ILookOverlay {

	/** Lets the seated drop pod camera pass through the station core instead of being clamped inside it. */
	public static boolean cameraPassThrough = false;

	public BlockOrbitalStation(Material mat) {
		super(mat);
	}

	@Override
	public boolean canCollideCheck(int meta, boolean hitIfLiquid) {
		if(cameraPassThrough && FMLCommonHandler.instance().getEffectiveSide().isClient()) return false;
		return super.canCollideCheck(meta, hitIfLiquid);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityOrbitalStation();
		if(meta >= 6) return new TileEntityProxyCombo(false, false, true);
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
		if(world.isRemote || !SpaceConfig.inOrbit(world)) return true;

		OrbitalStationSavedData data = OrbitalStationSavedData.get();
		if(data == null) return true;

		OrbitalStation station = data.getStationFromPosition(x, z);
		if(station == null || !station.hasStation) return true;

		EntityDropPod pod = EntityDropPod.findDockedPod(world, station);
		ItemStack held = player.getHeldItem();

		if(player.isSneaking()) {
			if(pod != null && held == null) {
				if(pod.hasPayload()) {
					takeCargo(player, pod);
				} else if(!pod.hasCrew()) {
					removePod(player, pod, station, data);
				}
			}

			return true;
		}

		if(held != null && held.getItem() == ModItems.drop_pod) {
			if(pod == null && !station.dockOccupied) placePod(world, station, data, player, held);
			return true;
		}

		if(pod != null) pod.board(player);
		return true;
	}

	private static void placePod(World world, OrbitalStation station, OrbitalStationSavedData data, EntityPlayer player, ItemStack held) {
		int[] dock = OrbitalStation.getDockPos(station);

		EntityDropPod pod = new EntityDropPod(world);
		pod.setPosition(dock[0] + 0.5D, dock[1] - EntityDropPod.DOCKED_Y_OFFSET, dock[2] + 0.5D);
		pod.setOrbitedDim(station);
		world.spawnEntityInWorld(pod);

		station.dockOccupied = true;
		station.moduleDocked = true;
		data.markDirty();

		if(!player.capabilities.isCreativeMode) {
			held.stackSize--;
			if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
		}
	}

	private static void takeCargo(EntityPlayer player, EntityDropPod pod) {
		for(ItemStack stack : pod.takePayload()) {
			if(stack != null) EntityDropPod.giveItem(player, stack);
		}
	}

	private static void removePod(EntityPlayer player, EntityDropPod pod, OrbitalStation station, OrbitalStationSavedData data) {
		pod.setDead();

		EntityDropPod.giveItem(player, new ItemStack(ModItems.drop_pod));

		station.dockOccupied = false;
		station.moduleDocked = false;
		data.markDirty();
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		x += dir.offsetX * o;
		z += dir.offsetZ * o;

		for(int i = -1; i <= 1; i++) {
			this.makeExtra(world, x + 2, y + 1, z + i);
			this.makeExtra(world, x - 2, y + 1, z + i);
			this.makeExtra(world, x + i, y + 1, z + 2);
			this.makeExtra(world, x + i, y + 1, z - 2);
		}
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

		int[] corePos = findCore(world, x, y, z);
		if(corePos == null) return;

		TileEntity tile = world.getTileEntity(corePos[0], corePos[1], corePos[2]);
		if(!(tile instanceof TileEntityOrbitalStation)) return;
		TileEntityOrbitalStation core = (TileEntityOrbitalStation) tile;

		List<String> text = new ArrayList<String>();
		Minecraft mc = Minecraft.getMinecraft();

		if(core.hasDocked) {
			if(!core.hasRider) {
				if(mc.thePlayer.isSneaking()) {
					if(mc.thePlayer.getHeldItem() == null) text.add(I18nUtil.resolveKey("station.removeRocket"));
				} else {
					text.add(I18nUtil.resolveKey("station.enterRocket"));
				}
			} else {
				text.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey("station.occupiedRocket"));
			}

			for(FluidTank tank : core.getReceivingTanks()) {
				text.add(EnumChatFormatting.GREEN + "-> " + EnumChatFormatting.RESET + tank.getTankType().getLocalizedName() + ": " + tank.getFill() + "/" + tank.getMaxFill() + "mB");
			}
			if(!core.hasFuel) text.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.emptyRocket"));
		} else if(!mc.thePlayer.isSneaking()) {
			ItemStack held = mc.thePlayer.getHeldItem();
			if(held != null && held.getItem() == ModItems.drop_pod && !OrbitalStation.clientStation.dockOccupied) {
				text.add(I18nUtil.resolveKey("station.placeRocket"));
			}
		}

		if(text.isEmpty()) return;

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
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
