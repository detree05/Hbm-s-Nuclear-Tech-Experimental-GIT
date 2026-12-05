package com.hbm.handler.nei;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialRegistry;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.items.special.CelestialBedrockOre;
import com.hbm.items.special.CelestialBedrockOreType;
import com.hbm.items.special.ItemBedrockOreBase;
import com.hbm.items.special.ItemBedrockOreNew;
import com.hbm.items.special.ItemBedrockOreNew.BedrockOreGrade;

import net.minecraft.item.ItemStack;

public class OreSlopperHandler extends NEIUniversalHandler {

	public OreSlopperHandler() {
		super(ModBlocks.machine_ore_slopper.getLocalizedName(), ModBlocks.machine_ore_slopper, getRecipes());
	}

	@Override
	public String getKey() {
		return "ntmOreSlopper";
	}
	
	public static HashMap getRecipes() {
		HashMap<Object, Object> recipes = new HashMap<Object, Object>();
		for(String bodyId : CelestialBedrockOre.getBodyIds()) {
			if(!CelestialRegistry.byId(bodyId).hasPlanetDimension()) continue;

			List<ItemStack> outputs = new ArrayList();
			for(CelestialBedrockOreType type : CelestialBedrockOre.get(bodyId)) outputs.add(ItemBedrockOreNew.make(BedrockOreGrade.BASE, type));
			outputs.add(ItemFluidIcon.make(Fluids.SLOP, 1000));
			recipes.put(new ItemStack[] {ItemFluidIcon.make(Fluids.WATER, 1000), ItemBedrockOreBase.make(bodyId)}, outputs.toArray(new ItemStack[0]));
		}
		
		return recipes;
	}
}
