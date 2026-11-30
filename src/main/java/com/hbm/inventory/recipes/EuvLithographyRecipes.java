package com.hbm.inventory.recipes;

import static com.hbm.inventory.OreDictManager.*;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;

import net.minecraft.item.ItemStack;

public class EuvLithographyRecipes extends GenericRecipes<GenericRecipe> {
	
	public static final EuvLithographyRecipes INSTANCE = new EuvLithographyRecipes();

	@Override public int inputItemLimit() { return 1; }
	@Override public int inputFluidLimit() { return 2; }
	@Override public int outputItemLimit() { return 1; }
	@Override public int outputFluidLimit() { return 0; }

	@Override public String getFileName() { return "hbmEuvLithography.json"; }
	@Override public GenericRecipe instantiateRecipe(String name) { return new GenericRecipe(name); }

	@Override
	public void registerDefaults() {
		
		this.register(new GenericRecipe("euv.wafer").setup(100, 50_000)
				.inputItems(new OreDictStack(SI.billet(), 1))
				.inputFluids(new FluidStack(Fluids.PHOTORESIST, 125), new FluidStack(Fluids.HYDROGEN, 250))
				.outputItems(new ItemStack(ModItems.circuit, 1, EnumCircuitType.SILICON_EUV.ordinal())));
	}
}
