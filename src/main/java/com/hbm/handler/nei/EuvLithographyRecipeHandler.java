package com.hbm.handler.nei;

import java.awt.Rectangle;

import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.gui.GUIMachineEuvLithography;
import com.hbm.inventory.recipes.EuvLithographyRecipes;

public class EuvLithographyRecipeHandler extends NEIGenericRecipeHandler {

	public EuvLithographyRecipeHandler() {
		super(ModBlocks.machine_euv_lithography.getLocalizedName(), EuvLithographyRecipes.INSTANCE, ModBlocks.machine_euv_lithography);
	}

	@Override public String getRecipeID() { return "ntmEuvLithography"; }

	@Override
	public void loadTransferRects() {
		super.loadTransferRects();
		transferRectsGui.add(new RecipeTransferRect(new Rectangle(44, 4, 42, 50), getRecipeID())); // NEI offsets GUI rects by (5, 11): covers GUI x 49..90, y 15..64
		guiGui.add(GUIMachineEuvLithography.class);
		RecipeTransferRectHandler.registerRectsToGuis(guiGui, transferRectsGui);
	}
}
