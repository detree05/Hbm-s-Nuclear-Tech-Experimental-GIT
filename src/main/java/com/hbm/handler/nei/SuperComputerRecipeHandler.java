package com.hbm.handler.nei;

import static com.hbm.module.machine.ModuleMachineSuperComputer.isRecipe;
import static com.hbm.module.machine.ModuleMachineSuperComputer.RECIPE_REFINE_PLANET;
import static com.hbm.module.machine.ModuleMachineSuperComputer.RECIPE_FLASH_TO_DISK;
import static com.hbm.module.machine.ModuleMachineSuperComputer.RECIPE_COPY_DISK;
import static com.hbm.module.machine.ModuleMachineSuperComputer.RECIPE_SAT_TO_DISK;
import static com.hbm.module.machine.ModuleMachineSuperComputer.RECIPE_FLASH_TO_FTL;
import static com.hbm.module.machine.ModuleMachineSuperComputer.RECIPE_COPY_FTL;
import static com.hbm.module.machine.ModuleMachineSuperComputer.REFINE_ACCURACY_BONUS;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.inventory.recipes.SuperComputerRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemDrive.EnumDriveType;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

public class SuperComputerRecipeHandler extends NEIGenericRecipeHandler {

	private static final int EXAMPLE_SAT_ID = 1234567;
	private static final float EXAMPLE_ACCURACY = 0.5F;

	public SuperComputerRecipeHandler() {
		super(ModBlocks.machine_supercomputer.getLocalizedName(), SuperComputerRecipes.INSTANCE, ModBlocks.machine_supercomputer);
	}

	@Override public String getRecipeID() { return "ntmSuperComputer"; }

	@Override
	public Object getInputStacks(GenericRecipe recipe, int index) {
		if(index == 0) {
			if(isRecipe(recipe, RECIPE_REFINE_PLANET) || isRecipe(recipe, RECIPE_FLASH_TO_DISK)) return makeFlash(CelestialRegistry.kerbin(), EXAMPLE_ACCURACY);
			if(isRecipe(recipe, RECIPE_FLASH_TO_FTL)) return makeFlash(CelestialRegistry.kerbol(), 1F);
			if(isRecipe(recipe, RECIPE_SAT_TO_DISK)) return makeSatChip();
			if(isRecipe(recipe, RECIPE_COPY_DISK)) return makeKerbinDisk();
			if(isRecipe(recipe, RECIPE_COPY_FTL)) return makeKerbolFtl();
		}
		return super.getInputStacks(recipe, index);
	}

	@Override
	public Object getOutputStacks(GenericRecipe recipe, int index) {
		if(isRecipe(recipe, RECIPE_COPY_DISK) || index == 0 && isRecipe(recipe, RECIPE_FLASH_TO_DISK)) return makeKerbinDisk();
		if(isRecipe(recipe, RECIPE_COPY_FTL) || index == 0 && isRecipe(recipe, RECIPE_FLASH_TO_FTL)) return makeKerbolFtl();
		if(isRecipe(recipe, RECIPE_SAT_TO_DISK)) return index == 0 ? makeSatDisk() : makeSatChip();
		if(isRecipe(recipe, RECIPE_REFINE_PLANET)) {
			ItemStack flash = makeFlash(CelestialRegistry.kerbin(), EXAMPLE_ACCURACY + REFINE_ACCURACY_BONUS);
			PlanetaryData.setSupercomputed(flash);
			return flash;
		}
		return super.getOutputStacks(recipe, index);
	}

	private static ItemStack makeFlash(CelestialBody body, float accuracy) {
		ItemStack flash = new ItemStack(ModItems.drive, 1, EnumDriveType.FLASH_PLANET.ordinal());
		PlanetaryData.makeScan(flash, body);
		PlanetaryData.setTriangulated(flash, accuracy);
		return flash;
	}

	private static ItemStack makeKerbinDisk() {
		ItemStack disk = new ItemStack(ModItems.hard_drive);
		PlanetaryData.addBody(disk, CelestialRegistry.kerbin().id);
		return disk;
	}

	private static ItemStack makeKerbolFtl() {
		ItemStack ftl = new ItemStack(ModItems.ftl_drive);
		PlanetaryData.addStar(ftl, CelestialRegistry.kerbol().id);
		return ftl;
	}

	private static ItemStack makeSatChip() {
		ItemStack chip = new ItemStack(ModItems.sat_chip);
		ISatChip.setFreqS(chip, EXAMPLE_SAT_ID);
		return chip;
	}

	private static ItemStack makeSatDisk() {
		ItemStack disk = new ItemStack(ModItems.hard_drive);
		PlanetaryData.addDiskSatId(disk, EXAMPLE_SAT_ID);
		return disk;
	}

	@Override
	public void drawExtras(int recipe) {
		super.drawExtras(recipe);
		RecipeSet rec = (RecipeSet) this.arecipes.get(recipe);
		if(isRecipe(rec.recipe, RECIPE_REFINE_PLANET)) {
			String text = I18nUtil.resolveKey("desc.drive.planet.accuracy", "+" + Math.round(REFINE_ACCURACY_BONUS * 100F));
			Minecraft.getMinecraft().fontRenderer.drawString(text, rec.input[0].relx, 57, 0x007000);
		}
	}
}
