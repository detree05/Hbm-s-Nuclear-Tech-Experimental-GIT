package com.hbm.crafting.handlers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.hbm.handler.ae2.AE2CompatHandler;
import com.hbm.items.machine.ItemInfiniteFluid;
import com.hbm.tileentity.machine.TileEntityMachineAutocrafter.InventoryCraftingAuto;

import cpw.mods.fml.common.Loader;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.world.World;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/** Variant of a water bucket recipe, of any mod, that takes infinite water tanks as the buckets. */
public class InfiniteWaterCraftingHandler implements IRecipe {

	private final IRecipe recipe;

	private InfiniteWaterCraftingHandler(IRecipe recipe) {
		this.recipe = recipe;
	}

	/** Has to run after all mods have added their recipes */
	public static void register() {
		List<IRecipe> recipes = CraftingManager.getInstance().getRecipeList();
		List<IRecipe> variants = new ArrayList();

		for(IRecipe recipe : recipes) {
			if(usesWaterBucket(recipe)) variants.add(new InfiniteWaterCraftingHandler(recipe));
		}

		recipes.addAll(variants);
	}

	private static boolean usesWaterBucket(IRecipe recipe) {
		// COMPAT(OpenComputers): cable washing looks for the bucket in code and has no ingredient list
		if(recipe.getClass().getName().equals("li.cil.oc.common.recipe.DecolorizeRecipe")) return true;

		for(Object ingredient : getIngredients(recipe)) {
			List options = ingredient instanceof List ? (List) ingredient : Collections.singletonList(ingredient);

			for(Object option : options) {
				if(option instanceof ItemStack && ((ItemStack) option).getItem() == Items.water_bucket) return true;
			}
		}

		return false;
	}

	private static List getIngredients(IRecipe recipe) {
		if(recipe instanceof ShapedRecipes) return Arrays.asList(((ShapedRecipes) recipe).recipeItems);
		if(recipe instanceof ShapelessRecipes) return ((ShapelessRecipes) recipe).recipeItems;
		if(recipe instanceof ShapedOreRecipe) return Arrays.asList(((ShapedOreRecipe) recipe).getInput());
		if(recipe instanceof ShapelessOreRecipe) return ((ShapelessOreRecipe) recipe).getInput();
		if(Loader.isModLoaded("appliedenergistics2")) return AE2CompatHandler.getIngredients(recipe);
		return Collections.emptyList();
	}

	/** The grid with water buckets in place of working infinite water tanks, or the same grid if it has none */
	private static InventoryCrafting replaceTanks(InventoryCrafting grid) {
		int size = grid.getSizeInventory();
		InventoryCrafting replaced = null;

		for(int i = 0; i < size; i++) {
			ItemStack stack = grid.getStackInSlot(i);
			if(stack == null || !ItemInfiniteFluid.isInfiniteWater(stack)) continue;
			if(!((ItemInfiniteFluid) stack.getItem()).canOperate(stack)) continue; // no water on this planet

			if(replaced == null) {
				int width = (int) Math.sqrt(size);
				replaced = new InventoryCraftingAuto(width, size / width);
				for(int j = 0; j < size; j++) replaced.setInventorySlotContents(j, grid.getStackInSlot(j));
			}

			replaced.setInventorySlotContents(i, new ItemStack(Items.water_bucket));
		}

		return replaced != null ? replaced : grid;
	}

	@Override
	public boolean matches(InventoryCrafting grid, World world) {
		InventoryCrafting replaced = replaceTanks(grid);
		return replaced != grid && recipe.matches(replaced, world);
	}

	@Override
	public ItemStack getCraftingResult(InventoryCrafting grid) {
		return recipe.getCraftingResult(replaceTanks(grid));
	}

	@Override
	public int getRecipeSize() {
		return recipe.getRecipeSize();
	}

	@Override
	public ItemStack getRecipeOutput() {
		return recipe.getRecipeOutput();
	}
}
