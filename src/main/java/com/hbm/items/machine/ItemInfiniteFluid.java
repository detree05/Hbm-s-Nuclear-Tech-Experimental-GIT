package com.hbm.items.machine;

import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Liquid;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

public class ItemInfiniteFluid extends Item {

	private FluidType type;
	private int amount;
	private int chance;
	private boolean requiresTable;

	public ItemInfiniteFluid(FluidType type, int amount) {
		this(type, amount, 1, false);
	}

	public ItemInfiniteFluid(FluidType type, int amount, int chance) {
		this(type, amount, chance, false);
	}

	public ItemInfiniteFluid(FluidType type, int amount, boolean requiresTable) {
		this(type, amount, 1, requiresTable);
	}

	public ItemInfiniteFluid(FluidType type, int amount, int chance, boolean requiresTable) {
		this.type = type;
		this.amount = amount;
		this.chance = chance;
		this.requiresTable = requiresTable;
	}

	@Override
	public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean inHand) {
		if(!requiresTable || world.isRemote) return;

		boolean canOperate;
		int fluidId;

		if(world.provider instanceof WorldProviderOrbit) {
			canOperate = false;
			fluidId = 0;
		} else {
			CelestialBody body = CelestialRegistry.getBody(world);

			if(body == null) {
				canOperate = true;
				fluidId = 0;
			} else {
				CBT_Liquid liquid = CelestialState.getTrait(world, body, CBT_Liquid.class);
				canOperate = liquid != null && liquid.fluid == type;
				fluidId = liquid != null && liquid.fluid != null ? liquid.fluid.getID() : 0;
			}
		}

		boolean noAtmo = !canOperate;
		NBTTagCompound nbt = stack.stackTagCompound;
		boolean previousNoAtmo = nbt != null && nbt.getBoolean("noAtmo");
		int previousFluid = nbt != null ? nbt.getInteger("fluid") : 0;

		if(previousNoAtmo != noAtmo || previousFluid != fluidId) {
			if(stack.stackTagCompound == null)
				stack.stackTagCompound = new NBTTagCompound();

			stack.stackTagCompound.setBoolean("noAtmo", noAtmo);
			stack.stackTagCompound.setInteger("fluid", fluidId);
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		if(canOperate(stack)) {
			if(isInfiniteWater(stack)) list.add(I18nUtil.resolveKey("desc.item.infiniteFluid.crafting"));
			return;
		}

		if(stack.stackTagCompound == null) return;

		FluidType currentFluid = Fluids.fromID(stack.stackTagCompound.getInteger("fluid"));

		if(currentFluid == Fluids.NONE) {
			list.add(I18nUtil.resolveKey("desc.item.infiniteFluid.noVapor"));
		} else {
			list.add(I18nUtil.resolveKey("desc.item.infiniteFluid.incompatible"));
		}

		list.add(I18nUtil.resolveKey("desc.item.infiniteFluid.requires", type.getLocalizedName()));

		if(currentFluid == Fluids.NONE) {
			list.add(I18nUtil.resolveKey("desc.item.infiniteFluid.release"));
		} else {
			list.add(I18nUtil.resolveKey("desc.item.infiniteFluid.current", currentFluid.getLocalizedName()));
		}
	}

	/** Infinite water replaces water buckets in crafting, see InfiniteWaterCraftingHandler */
	public static boolean isInfiniteWater(ItemStack stack) {
		return stack.getItem() instanceof ItemInfiniteFluid && ((ItemInfiniteFluid) stack.getItem()).type == Fluids.WATER;
	}

	@Override
	public boolean hasContainerItem(ItemStack stack) {
		return isInfiniteWater(stack);
	}

	@Override
	public ItemStack getContainerItem(ItemStack stack) {
		return isInfiniteWater(stack) ? stack.copy() : null;
	}

	@Override
	public boolean doesContainerItemLeaveCraftingGrid(ItemStack stack) {
		return !isInfiniteWater(stack);
	}

	public FluidType getType() { return this.type; }
	public int getAmount() { return this.amount; }
	public int getChance() { return this.chance; }
	public boolean allowPressure(int pressure) { return this == ModItems.fluid_barrel_infinite || pressure == 0; }
	public boolean canOperate(ItemStack stack) { return stack.stackTagCompound == null || !stack.stackTagCompound.getBoolean("noAtmo"); }
}
