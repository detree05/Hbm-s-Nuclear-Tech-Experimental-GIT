package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.blocks.ITooltipProvider;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.items.ISatChip;
import com.hbm.tileentity.machine.TileEntityDysonReceiver;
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

public class MachineDysonReceiver extends BlockDummyable implements ILookOverlay, ITooltipProvider {

	public MachineDysonReceiver(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityDysonReceiver();
		return null;
	}

	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int coreX = x + dir.offsetX * o;
		int coreY = y + dir.offsetY * o;
		int coreZ = z + dir.offsetZ * o;

		for(int[] dim : this.getAllDimensions()) if(!MultiblockHandlerXR.checkSpace(world, coreX, coreY, coreZ, dim, x, y, z, dir)) return false;
		return true;
	}

	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int coreX = x + dir.offsetX * o;
		int coreY = y + dir.offsetY * o;
		int coreZ = z + dir.offsetZ * o;

		for(int[] dim : this.getAllDimensions()) MultiblockHandlerXR.fillSpace(world, coreX, coreY, coreZ, dim, this, dir);
	}

	@Override
	public int[] getDimensions() {
		return new int[] {5, 0, 4, 4, 7, 7};
	}

	@Override
	public int getOffset() {
		return 7;
	}

	/** Full blocks for the plinth and one layer above it (y 0..5); nothing above has collision. Boxes printed by tools/dyson/hitbox.py. */
	@Override
	public int[][] getAllDimensions() {
		return new int[][] {
			new int[] {5, 0, 4, 4, 7, 7},
			new int[] {5, 0, 5, 5, 6, 6},
			new int[] {5, 0, 6, 6, 5, 5},
			new int[] {5, 0, 7, 7, 4, 4}
		};
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		if(world.isRemote) return true;
		if(player.isSneaking()) return true;

		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return false;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityDysonReceiver)) return false;

		TileEntityDysonReceiver receiver = (TileEntityDysonReceiver) te;
		ItemStack held = player.getHeldItem();

		if(held != null && held.getItem() instanceof ISatChip && receiver.slots[0] == null) {
			ItemStack chip = held.copy();
			chip.stackSize = 1;
			receiver.slots[0] = chip;
			held.stackSize--;
			if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
			receiver.markChanged();
			world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "hbm:item.upgradePlug", 1.0F, 1.0F);
			return true;
		}

		if(held == null && receiver.slots[0] != null) {
			if(player.inventory.addItemStackToInventory(receiver.slots[0].copy())) {
				receiver.slots[0] = null;
				receiver.markChanged();
				world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "hbm:item.upgradePlug", 1.0F, 1.0F);
			}
		}

		return true;
	}

	@Override
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = this.findCore(world, x, y, z);
		if(pos == null) return;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);
		if(!(te instanceof TileEntityDysonReceiver)) return;

		TileEntityDysonReceiver receiver = (TileEntityDysonReceiver) te;

		List<String> text = new ArrayList<String>();

		if(receiver.status == 0) {
			text.add(EnumChatFormatting.RED + "<- " + EnumChatFormatting.RESET + BobMathUtil.getShortNumber(receiver.share) + "TU/t");
		} else {
			text.add(I18nUtil.resolveKey("gui.dysonReceiver.status." + receiver.status));
		}

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}

	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean ext) {
		this.addStandardInfo(stack, player, list, ext);
	}
}
