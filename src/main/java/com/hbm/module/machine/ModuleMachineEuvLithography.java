package com.hbm.module.machine;

import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.recipes.EuvLithographyRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;

import api.hbm.energymk2.IEnergyHandlerMK2;
import net.minecraft.item.ItemStack;

public class ModuleMachineEuvLithography extends ModuleMachineBase {

	private static final String WAFER_RECIPE = "euv.wafer";

	public ModuleMachineEuvLithography(int index, IEnergyHandlerMK2 battery, ItemStack[] slots) {
		super(index, battery, slots);
		this.inputSlots = new int[1];
		this.outputSlots = new int[1];
		this.inputTanks = new FluidTank[2];
		this.outputTanks = new FluidTank[0];
		this.recipe = WAFER_RECIPE;
	}

	@Override
	public GenericRecipes getRecipeSet() {
		return EuvLithographyRecipes.INSTANCE;
	}

	@Override
	public GenericRecipe getRecipe() {
		return (GenericRecipe) getRecipeSet().recipeNameMap.get(WAFER_RECIPE);
	}

	@Override
	protected boolean canFitOutput(GenericRecipe recipe) {
		// the wafer slot doubles as input and output, so the input wafer currently sitting there is what the output will replace
		if(inputSlots.length > 0 && recipe.inputItem != null && recipe.inputItem.length > 0 && recipe.inputItem[0].matchesRecipe(slots[inputSlots[0]], false)) return true;
		return super.canFitOutput(recipe);
	}

	public ModuleMachineEuvLithography itemInput(int a) { inputSlots[0] = a; return this; }
	public ModuleMachineEuvLithography itemOutput(int a) { outputSlots[0] = a; return this; }
	public ModuleMachineEuvLithography fluidInput(FluidTank a, FluidTank b) { inputTanks[0] = a; inputTanks[1] = b; return this; }
}
