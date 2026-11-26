package com.hbm.handler.nei;

import static codechicken.lib.gui.GuiDraw.drawStringC;

import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.items.ModItems;
import com.hbm.render.util.CelestialBodyIconRenderer;
import com.hbm.util.InventoryUtil;
import com.hbm.util.Tuple.Pair;
import com.hbm.util.i18n.I18nUtil;

import codechicken.nei.NEIServerUtils;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Base for NEI pages where the "input" is a CelestialBody (not an ItemStack) and the output is whatever the body provides.
 * The body is kept as the originalInputInstance of the RecipeSet, so there is no separate index cache that could go stale.
 */
public abstract class NEICelestialHandler extends NEIUniversalHandler {

	public NEICelestialHandler(String display, ItemStack machine[], List recipes) { super(display, machine, recipes); }
	public NEICelestialHandler(String display, List recipes, java.util.HashMap machines) { super(display, recipes, machines); }
	public NEICelestialHandler(String display, ItemStack machine, List recipes) { super(display, machine, recipes); }
	public NEICelestialHandler(String display, Item machine, List recipes) { super(display, machine, recipes); }
	public NEICelestialHandler(String display, Block machine, List recipes) { super(display, machine, recipes); }

	@Override
	public void drawBackground(int recipe) {
		super.drawBackground(recipe);

		CelestialBody body = getBody(recipe);
		if(body == null) return;

		CelestialBodyIconRenderer.drawBodyIcon(body, 32, 12, 32);

		drawStringC(I18nUtil.resolveKey("body." + body.getUnlocalizedName()), 16, 48, 64, 12, 0x000000, false);
	}

	private CelestialBody getBody(int recipe) {
		if(recipe < 0 || recipe >= arecipes.size()) return null;
		Object input = ((RecipeSet) arecipes.get(recipe)).originalInputInstance;
		return input instanceof CelestialBody ? (CelestialBody) input : null;
	}

	/** Builds the page entry for a body, or null if the entry is malformed or hidden (secret items). */
	private RecipeSet makeRecipe(Pair<Object, Object> recipe, ItemStack result) {
		if(!(recipe.getKey() instanceof CelestialBody)) return null;

		// the "input" is a body, there are no input stacks to show
		ItemStack[][] ins = new ItemStack[0][0];
		ItemStack[][] outs = InventoryUtil.extractObject(recipe.getValue());

		for(ItemStack[] array : outs) for(ItemStack stack : array) if(stack.getItem() == ModItems.item_secret) return null;

		if(result != null) {
			boolean match = false;
			for(ItemStack[] array : outs) for(ItemStack stack : array) if(NEIServerUtils.areStacksSameTypeCrafting(stack, result)) match = true;
			if(!match) return null;
		}

		return new RecipeSet(ins, outs, recipe.getKey());
	}

	// Gotta skip trying to read the recipe inputs because they are not ItemStacks

	@Override
	public void loadCraftingRecipes(String outputId, Object... results) {

		if(outputId.equals(getKey())) {

			for(Pair<Object, Object> recipe : recipes) {
				RecipeSet set = makeRecipe(recipe, null);
				if(set != null) arecipes.add(set);
			}

		} else {
			super.loadCraftingRecipes(outputId, results);
		}
	}

	@Override
	public void loadCraftingRecipes(ItemStack result) {

		for(Pair<Object, Object> recipe : recipes) {
			RecipeSet set = makeRecipe(recipe, result);
			if(set != null) arecipes.add(set);
		}
	}

	@Override
	public void loadUsageRecipes(ItemStack ingredient) {
		// nop
	}

}
