package com.hbm.items.tool;

import java.util.List;

import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.saveddata.TriangulationSavedData.Job;
import com.hbm.tileentity.machine.TileEntityDishController;
import com.hbm.tileentity.machine.TileEntityPlanetaryDish;
import com.hbm.util.Compat;
import com.hbm.util.CompatExternal;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class ItemDishLinker extends Item {

	@Override
	public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side, float fX, float fY, float fZ) {
		TileEntity core = CompatExternal.getCoreFromPos(world, x, y, z);

		if(core instanceof TileEntityDishController) {
			if(!world.isRemote) {
				if(!stack.hasTagCompound()) stack.stackTagCompound = new NBTTagCompound();
				stack.stackTagCompound.setInteger("dim", world.provider.dimensionId);
				stack.stackTagCompound.setInteger("ctrlX", core.xCoord);
				stack.stackTagCompound.setInteger("ctrlY", core.yCoord);
				stack.stackTagCompound.setInteger("ctrlZ", core.zCoord);
				chat(player, EnumChatFormatting.YELLOW, "item.dish_linker.selected");
			}
			return true;
		}

		if(core instanceof TileEntityPlanetaryDish) {
			if(!world.isRemote) {
				if(stack.hasTagCompound() && stack.stackTagCompound.hasKey("ctrlX")) {
					int dim = stack.stackTagCompound.getInteger("dim");
					int cx = stack.stackTagCompound.getInteger("ctrlX");
					int cy = stack.stackTagCompound.getInteger("ctrlY");
					int cz = stack.stackTagCompound.getInteger("ctrlZ");

					if(dim != world.provider.dimensionId) {
						chat(player, EnumChatFormatting.RED, "item.dish_linker.wrong_dim");
						return true;
					}

					TileEntity ctrl = Compat.getTileStandard(world, cx, cy, cz);
					if(!(ctrl instanceof TileEntityDishController)) {
						chat(player, EnumChatFormatting.RED, "item.dish_linker.no_controller");
						return true;
					}

					TileEntityPlanetaryDish dish = (TileEntityPlanetaryDish) core;
					TileEntityDishController controller = (TileEntityDishController) ctrl;

					TileEntity old = dish.hasController && !dish.isLinkedTo(cx, cy, cz) ? Compat.getTileStandard(world, dish.ctrlX, dish.ctrlY, dish.ctrlZ) : null;

					// dishes can't be moved around while a triangulation depends on them, but a dish that was
					// broken during a job and rebuilt in the same spot may be linked again to resume the job
					Job targetJob = controller.getJob();
					boolean targetBusy = targetJob != null && TriangulationSavedData.indexOfDish(targetJob, dish.xCoord, dish.yCoord, dish.zCoord) < 0;
					boolean oldBusy = old instanceof TileEntityDishController && ((TileEntityDishController) old).getJob() != null;

					if(!dish.isLinkedTo(cx, cy, cz) && (targetBusy || oldBusy)) {
						chat(player, EnumChatFormatting.RED, "item.dish_linker.busy");
						return true;
					}

					if(!controller.linkDish(dish.xCoord, dish.yCoord, dish.zCoord)) {
						chat(player, EnumChatFormatting.RED, "item.dish_linker.full");
						return true;
					}

					if(old instanceof TileEntityDishController) {
						((TileEntityDishController) old).unlinkDish(dish.xCoord, dish.yCoord, dish.zCoord);
					}

					dish.setController(cx, cy, cz);

					chat(player, EnumChatFormatting.YELLOW, "item.dish_linker.linked", controller.dishCount, TileEntityDishController.MAX_DISHES);
				} else {
					chat(player, EnumChatFormatting.RED, "item.dish_linker.no_controller");
				}
			}
			return true;
		}

		return false;
	}

	private static void chat(EntityPlayer player, EnumChatFormatting color, String key, Object... args) {
		player.addChatComponentMessage(new ChatComponentTranslation(key, args).setChatStyle(new ChatStyle().setColor(color)));
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(player.isSneaking() && !world.isRemote) {
			stack.setTagCompound(null);
		}
		return stack;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		if(stack.hasTagCompound() && stack.stackTagCompound.hasKey("ctrlX")) {
			int x = stack.stackTagCompound.getInteger("ctrlX");
			int y = stack.stackTagCompound.getInteger("ctrlY");
			int z = stack.stackTagCompound.getInteger("ctrlZ");
			list.add(I18nUtil.resolveKey("item.dish_linker.desc", x, y, z));
		} else {
			for(String line : I18nUtil.resolveKeyArray("item.dish_linker.desc_empty")) list.add(line);
		}
	}
}
