package com.hbm.handler.ae2;

import appeng.api.AEApi;
import appeng.api.exceptions.MissingIngredientError;
import appeng.api.exceptions.RegistrationError;
import appeng.api.features.IBlockingModeIgnoreItemRegistry;
import appeng.api.recipes.IIngredient;
import appeng.recipes.game.ShapedRecipe;
import appeng.recipes.game.ShapelessRecipe;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemBlades;
import com.hbm.items.machine.ItemStamp;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Optional;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AE2CompatHandler {
    public static void init() {
        if (Loader.isModLoaded("appliedenergistics2")) {
            registerHandler();
        }
    }

    @Optional.Method(modid = "appliedenergistics2")
    private static void registerHandler() {
        AEApi.instance().registries().externalStorage().addExternalStorageInterface(new MSUExternalStorageHandler());
		AEApi.instance().registries().externalStorage().addExternalStorageInterface(new AFLExternalStorageHandler());

		IBlockingModeIgnoreItemRegistry blockingIgnore = AEApi.instance().registries().blockingModeIgnoreItem();

		for(Object reg : Item.itemRegistry) {
			if(reg instanceof ItemStamp || reg instanceof ItemBlades) {
				blockingIgnore.register((Item) reg);
			}
		}

		blockingIgnore.register(ModItems.arc_electrode);
		blockingIgnore.register(ModItems.arc_electrode_burnt);
    }

	/** All items that AE2's own crafting recipe classes accept, empty for other recipes */
	@Optional.Method(modid = "appliedenergistics2")
	public static List<ItemStack> getIngredients(IRecipe recipe) {
		List inputs = Collections.emptyList();
		if(recipe instanceof ShapedRecipe) inputs = Arrays.asList(((ShapedRecipe) recipe).getInput());
		if(recipe instanceof ShapelessRecipe) inputs = ((ShapelessRecipe) recipe).getInput();

		List<ItemStack> stacks = new ArrayList();
		for(Object input : inputs) {
			if(!(input instanceof IIngredient)) continue; // empty slot of a shaped recipe
			try {
				Collections.addAll(stacks, ((IIngredient) input).getItemStackSet());
			} catch(RegistrationError | MissingIngredientError e) { } // AE2 disables recipes with missing items
		}
		return stacks;
	}
}
