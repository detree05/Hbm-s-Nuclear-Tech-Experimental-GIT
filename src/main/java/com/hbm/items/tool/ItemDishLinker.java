package com.hbm.items.tool;

import com.hbm.main.MainRegistry;
import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.saveddata.TriangulationSavedData.Job;
import com.hbm.tileentity.machine.TileEntityDishController;
import com.hbm.tileentity.machine.TileEntityHubbleTerminal;
import com.hbm.tileentity.machine.TileEntityWidebandDish;
import com.hbm.util.Compat;
import com.hbm.util.CompatExternal;

import net.minecraft.entity.Entity;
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

		if(core instanceof TileEntityDishController || core instanceof TileEntityHubbleTerminal) {
			if(!world.isRemote) {
				if(!stack.hasTagCompound()) stack.stackTagCompound = new NBTTagCompound();
				stack.stackTagCompound.setInteger("dim", world.provider.dimensionId);
				stack.stackTagCompound.setInteger("ctrlX", core.xCoord);
				stack.stackTagCompound.setInteger("ctrlY", core.yCoord);
				stack.stackTagCompound.setInteger("ctrlZ", core.zCoord);
				boolean terminal = core instanceof TileEntityHubbleTerminal;
				stack.stackTagCompound.setBoolean("terminal", terminal);
				chat(player, EnumChatFormatting.YELLOW, terminal ? "item.dish_linker.selected_terminal" : "item.dish_linker.selected");
			}
			return true;
		}

		if(core instanceof TileEntityWidebandDish) {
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
					boolean controller = ctrl instanceof TileEntityDishController;
					boolean terminal = ctrl instanceof TileEntityHubbleTerminal;

					if(!controller && !terminal) {
						chat(player, EnumChatFormatting.RED, "item.dish_linker.no_controller");
						return true;
					}

					TileEntityWidebandDish dish = (TileEntityWidebandDish) core;
					TileEntity old = dish.hasController && !dish.isLinkedTo(cx, cy, cz) ? Compat.getTileStandard(world, dish.ctrlX, dish.ctrlY, dish.ctrlZ) : null;
					boolean oldBusy = old instanceof TileEntityDishController && ((TileEntityDishController) old).getJob() != null;

					if(controller) {
						TileEntityDishController target = (TileEntityDishController) ctrl;

						// dishes can't be moved around while a triangulation depends on them, but a dish that was
						// broken during a job and rebuilt in the same spot may be linked again to resume the job
						Job targetJob = target.getJob();
						boolean targetBusy = targetJob != null && TriangulationSavedData.indexOfDish(targetJob, dish.xCoord, dish.yCoord, dish.zCoord) < 0;

						if(!dish.isLinkedTo(cx, cy, cz) && (targetBusy || oldBusy)) {
							chat(player, EnumChatFormatting.RED, "item.dish_linker.busy");
							return true;
						}

						if(!target.linkDish(dish.xCoord, dish.yCoord, dish.zCoord)) {
							chat(player, EnumChatFormatting.RED, "item.dish_linker.full");
							return true;
						}

						chat(player, EnumChatFormatting.YELLOW, "item.dish_linker.linked", target.dishCount, TileEntityDishController.MAX_DISHES);
					} else {
						TileEntityHubbleTerminal target = (TileEntityHubbleTerminal) ctrl;

						// a dish that still belongs to a running triangulation cannot be moved
						if(oldBusy) {
							chat(player, EnumChatFormatting.RED, "item.dish_linker.busy");
							return true;
						}

						target.linkDish(dish.xCoord, dish.yCoord, dish.zCoord);

						chat(player, EnumChatFormatting.YELLOW, "item.dish_linker.linked_terminal");
					}

					if(old instanceof TileEntityDishController) {
						((TileEntityDishController) old).unlinkDish(dish.xCoord, dish.yCoord, dish.zCoord);
					} else if(old instanceof TileEntityHubbleTerminal) {
						((TileEntityHubbleTerminal) old).unlinkDish(dish.xCoord, dish.yCoord, dish.zCoord);
					}

					dish.setController(cx, cy, cz);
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
	public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean inHand) {
		if(!inHand) return;
		NBTTagCompound tag = stack.stackTagCompound;
		if(tag == null || !tag.hasKey("ctrlX") || tag.getBoolean("terminal") || tag.getInteger("dim") != world.provider.dimensionId) return;

		if(!world.isRemote) {
			if(world.getTotalWorldTime() % 20 != 0) return;
			int cx = tag.getInteger("ctrlX");
			int cy = tag.getInteger("ctrlY");
			int cz = tag.getInteger("ctrlZ");
			if(!Compat.isPositionLoaded(world, cx, cz)) return;
			TileEntity tile = Compat.getTileStandard(world, cx, cy, cz);

			if(tile instanceof TileEntityDishController) {
				tag.setIntArray("dishes", ((TileEntityDishController) tile).dishCoords());
			} else {
				tag.removeTag("dishes");
			}
			return;
		}

		if(entity != MainRegistry.proxy.me() || world.getTotalWorldTime() % 10 != 0) return;
		int[] arr = tag.getIntArray("dishes");
		if(arr.length != 6) return;

		double ax0 = arr[0] + 0.5, az0 = arr[2] + 0.5;
		double bx = arr[3] + 0.5, bz = arr[5] + 0.5;
		double dx = bx - ax0, dz = bz - az0;
		double d = Math.sqrt(dx * dx + dz * dz);
		double y0 = arr[1], y1 = arr[4];
		if(Math.abs(d - TileEntityDishController.DISH_SPACING) > TileEntityDishController.DISH_TOLERANCE) {
			line(ax0, y0 + 1.5, az0, bx, y1 + 1.5, bz, 1, 1.0, 0.0, 0.0);
			return;
		}

		double mx = (ax0 + bx) / 2, mz = (az0 + bz) / 2;
		double h = Math.sqrt(TileEntityDishController.DISH_SPACING * TileEntityDishController.DISH_SPACING - (d / 2) * (d / 2));
		double nx = -dz / d * h, nz = dx / d * h;
		double s = nx * (mx - entity.posX) + nz * (mz - entity.posZ) <= 0 ? 1 : -1;
		int ax = (int) Math.floor(mx + s * nx);
		int az = (int) Math.floor(mz + s * nz);
		double cx = ax + 0.5, cz = az + 0.5;

		double apexY = world.getHeightValue(ax, az);
		if(apexY == 0) apexY = (y0 + y1) / 2.0;

		line(ax0, y0 + 1.5, az0, bx, y1 + 1.5, bz, 1, 0.01, 1.0, 0.01);
		line(bx, y1 + 1.5, bz, cx, apexY + 1.5, cz, 1, 0.01, 1.0, 0.01);
		line(cx, apexY + 1.5, cz, ax0, y0 + 1.5, az0, 1, 0.01, 1.0, 0.01);
		line(cx, apexY + 1.5, cz, cx, apexY + 11.5, cz, 0.5, 0.01, 1.0, 0.01);
	}

	private static void line(double x1, double y1, double z1, double x2, double y2, double z2, double step, double r, double g, double b) {
		double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
		int steps = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / step);
		for(int i = 0; i <= steps; i++) {
			double t = (double) i / steps;
			NBTTagCompound data = new NBTTagCompound();
			data.setString("type", "vanillaExt");
			data.setString("mode", "reddust");
			data.setDouble("posX", x1 + dx * t);
			data.setDouble("posY", y1 + dy * t);
			data.setDouble("posZ", z1 + dz * t);
			data.setDouble("mX", r);
			data.setDouble("mY", g);
			data.setDouble("mZ", b);
			data.setBoolean("noclip", true);
			data.setInteger("overrideAge", 20);
			MainRegistry.proxy.effectNT(data);
		}
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(player.isSneaking() && !world.isRemote) {
			stack.setTagCompound(null);
		}
		return stack;
	}
}
