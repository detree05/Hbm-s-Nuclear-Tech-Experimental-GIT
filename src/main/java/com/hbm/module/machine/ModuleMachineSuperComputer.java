package com.hbm.module.machine;

import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.recipes.SuperComputerRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.ISatChip;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.util.BobMathUtil;

import api.hbm.energymk2.IEnergyHandlerMK2;
import net.minecraft.item.ItemStack;

public class ModuleMachineSuperComputer extends ModuleMachineBase {

	public static final String RECIPE_REFINE_PLANET = "com.refineplanet";
	public static final String RECIPE_FLASH_TO_DISK = "com.flashdisk";
	public static final String RECIPE_COPY_DISK = "com.copydisk";
	public static final String RECIPE_SAT_TO_DISK = "com.satdisk";
	public static final String RECIPE_FLASH_TO_FTL = "com.flashftl";
	public static final String RECIPE_COPY_FTL = "com.copyftl";

	public static final float REFINE_ACCURACY_BONUS = 0.25F;

	/** Planetary recipes keep the NBT of their inputs, so the consumed stacks are kept until the output is made */
	protected ItemStack lastInput0;
	protected ItemStack lastInput1;

	public ModuleMachineSuperComputer(int index, IEnergyHandlerMK2 battery, ItemStack[] slots) {
		super(index, battery, slots);
		this.inputSlots = new int[3];
		this.outputSlots = new int[3];
		this.inputTanks = new FluidTank[1];
		this.outputTanks = new FluidTank[1];
	}

	@Override
	public GenericRecipes getRecipeSet() {
		return SuperComputerRecipes.INSTANCE;
	}

	private static boolean isRefinablePlanetFlash(ItemStack stack) {
		return !PlanetaryData.isStarFlash(stack) && PlanetaryData.getStage(stack) == PlanetaryData.STAGE_TRIANGULATION && !PlanetaryData.getSupercomputed(stack);
	}

	private static boolean isTriangulatedPlanetFlash(ItemStack stack) {
		return !PlanetaryData.isStarFlash(stack) && PlanetaryData.getStage(stack) == PlanetaryData.STAGE_TRIANGULATION && PlanetaryData.getBody(stack) != null;
	}

	private static boolean isTriangulatedStarFlash(ItemStack stack) {
		return PlanetaryData.isStarFlash(stack) && PlanetaryData.getStage(stack) == PlanetaryData.STAGE_TRIANGULATION;
	}

	private static boolean canCopyDisk(ItemStack source, ItemStack target) {
		if(!PlanetaryData.isDisk(source) || !PlanetaryData.isDisk(target)) return false;
		return !PlanetaryData.getDiskBodies(target).containsAll(PlanetaryData.getDiskBodies(source))
				|| !PlanetaryData.getDiskSatIds(target).containsAll(PlanetaryData.getDiskSatIds(source));
	}

	private static boolean isSatChipWithFreq(ItemStack stack) {
		return ISatChip.getFreqS(stack) != 0;
	}

	private static boolean canCopyFtl(ItemStack source, ItemStack target) {
		if(!PlanetaryData.isFtlDrive(source) || !PlanetaryData.isFtlDrive(target)) return false;
		return !PlanetaryData.getFtlStars(target).containsAll(PlanetaryData.getFtlStars(source));
	}

	/** Planetary recipes are registered as one coolant variant per suffix: name_water, name_pfm, name_helium */
	public static boolean isRecipe(GenericRecipe recipe, String base) {
		return recipe != null && recipe.getInternalName().startsWith(base + "_");
	}

	private static boolean isPlanetaryRecipe(GenericRecipe recipe) {
		return isRecipe(recipe, RECIPE_REFINE_PLANET) || isRecipe(recipe, RECIPE_FLASH_TO_DISK) || isRecipe(recipe, RECIPE_COPY_DISK)
				|| isRecipe(recipe, RECIPE_SAT_TO_DISK) || isRecipe(recipe, RECIPE_FLASH_TO_FTL) || isRecipe(recipe, RECIPE_COPY_FTL);
	}

	@Override
	public boolean canProcess(GenericRecipe recipe, double speed, double power) {
		if(isRecipe(recipe, RECIPE_REFINE_PLANET) && !isRefinablePlanetFlash(slots[inputSlots[0]])) return false;
		if(isRecipe(recipe, RECIPE_FLASH_TO_DISK) && (!isTriangulatedPlanetFlash(slots[inputSlots[0]]) || !PlanetaryData.isDisk(slots[inputSlots[1]]))) return false;
		if(isRecipe(recipe, RECIPE_COPY_DISK) && !canCopyDisk(slots[inputSlots[0]], slots[inputSlots[1]])) return false;
		if(isRecipe(recipe, RECIPE_SAT_TO_DISK) && (!isSatChipWithFreq(slots[inputSlots[0]]) || !PlanetaryData.isDisk(slots[inputSlots[1]])
				|| PlanetaryData.hasDiskSatId(slots[inputSlots[1]], ISatChip.getFreqS(slots[inputSlots[0]])))) return false;
		if(isRecipe(recipe, RECIPE_FLASH_TO_FTL) && (!isTriangulatedStarFlash(slots[inputSlots[0]]) || !PlanetaryData.isFtlDrive(slots[inputSlots[1]]))) return false;
		if(isRecipe(recipe, RECIPE_COPY_FTL) && !canCopyFtl(slots[inputSlots[0]], slots[inputSlots[1]])) return false;
		return super.canProcess(recipe, speed, power);
	}

	@Override
	protected boolean canFitOutput(GenericRecipe recipe) {
		if(isPlanetaryRecipe(recipe)) {
			for(int i = 0; i < recipe.outputItem.length; i++) {
				if(slots[outputSlots[i]] != null) return false; // never merge NBT-specific drives
			}
		}
		return super.canFitOutput(recipe);
	}

	@Override
	protected void consumeInput(GenericRecipe recipe) {
		if(isPlanetaryRecipe(recipe)) {
			this.lastInput0 = copySingle(slots[inputSlots[0]]);
			this.lastInput1 = copySingle(slots[inputSlots[1]]);
		}
		super.consumeInput(recipe);
	}

	/** Every planetary input is consumed one at a time, flash drives may come stacked */
	private static ItemStack copySingle(ItemStack stack) {
		if(stack == null) return null;
		ItemStack copy = stack.copy();
		copy.stackSize = 1;
		return copy;
	}

	@Override
	protected void produceItem(GenericRecipe recipe) {
		super.produceItem(recipe); // fluids, plus placeholder items that are replaced below

		if(isRecipe(recipe, RECIPE_REFINE_PLANET)) {
			PlanetaryData.setTriangulated(this.lastInput0, PlanetaryData.getAccuracy(this.lastInput0) + REFINE_ACCURACY_BONUS);
			PlanetaryData.setSupercomputed(this.lastInput0);
			slots[outputSlots[0]] = this.lastInput0;
		} else if(isRecipe(recipe, RECIPE_FLASH_TO_DISK)) {
			PlanetaryData.writeFlashToDisk(this.lastInput0, this.lastInput1, GenericRecipes.RNG);
			slots[outputSlots[0]] = this.lastInput1;
			slots[outputSlots[1]] = this.lastInput0;
		} else if(isRecipe(recipe, RECIPE_COPY_DISK)) {
			PlanetaryData.copyDisk(this.lastInput0, this.lastInput1);
			slots[outputSlots[0]] = this.lastInput0;
			slots[outputSlots[1]] = this.lastInput1;
		} else if(isRecipe(recipe, RECIPE_SAT_TO_DISK)) {
			PlanetaryData.addDiskSatId(this.lastInput1, ISatChip.getFreqS(this.lastInput0));
			slots[outputSlots[0]] = this.lastInput1;
			slots[outputSlots[1]] = this.lastInput0;
		} else if(isRecipe(recipe, RECIPE_FLASH_TO_FTL)) {
			PlanetaryData.writeFlashToFtl(this.lastInput0, this.lastInput1);
			slots[outputSlots[0]] = this.lastInput1;
			slots[outputSlots[1]] = this.lastInput0;
		} else if(isRecipe(recipe, RECIPE_COPY_FTL)) {
			PlanetaryData.copyFtl(this.lastInput0, this.lastInput1);
			slots[outputSlots[0]] = this.lastInput0;
			slots[outputSlots[1]] = this.lastInput1;
		}

		this.lastInput0 = null;
		this.lastInput1 = null;
	}

	@Override
	public boolean isItemValid(int slot, ItemStack stack) {
		GenericRecipe recipe = getRecipe();
		if(isRecipe(recipe, RECIPE_REFINE_PLANET)) return slot == inputSlots[0] && isRefinablePlanetFlash(stack);
		if(isRecipe(recipe, RECIPE_FLASH_TO_DISK)) {
			if(slot == inputSlots[0]) return isTriangulatedPlanetFlash(stack);
			return slot == inputSlots[1] && PlanetaryData.isDisk(stack);
		}
		if(isRecipe(recipe, RECIPE_COPY_DISK)) return (slot == inputSlots[0] || slot == inputSlots[1]) && PlanetaryData.isDisk(stack);
		if(isRecipe(recipe, RECIPE_SAT_TO_DISK)) {
			if(slot == inputSlots[0]) return isSatChipWithFreq(stack);
			return slot == inputSlots[1] && PlanetaryData.isDisk(stack) && !PlanetaryData.hasDiskSatId(stack, ISatChip.getFreqS(slots[inputSlots[0]]));
		}
		if(isRecipe(recipe, RECIPE_FLASH_TO_FTL)) {
			if(slot == inputSlots[0]) return isTriangulatedStarFlash(stack);
			return slot == inputSlots[1] && PlanetaryData.isFtlDrive(stack);
		}
		if(isRecipe(recipe, RECIPE_COPY_FTL)) return (slot == inputSlots[0] || slot == inputSlots[1]) && PlanetaryData.isFtlDrive(stack);
		return super.isItemValid(slot, stack);
	}
	
	@Override
	public void setupTanks(GenericRecipe recipe) {
		super.setupTanks(recipe);
		if(recipe == null) return;
		for(int i = 0; i < inputTanks.length; i++) if(recipe.inputFluid != null && recipe.inputFluid.length > i) inputTanks[i].changeTankSize(BobMathUtil.max(inputTanks[i].getFill(), recipe.inputFluid[i].fill * 2, 4_000));
		for(int i = 0; i < outputTanks.length; i++) if(recipe.outputFluid != null && recipe.outputFluid.length > i) outputTanks[i].changeTankSize(BobMathUtil.max(outputTanks[i].getFill(), recipe.outputFluid[i].fill * 2, 4_000));
	}

	public ModuleMachineSuperComputer itemInput(int from) { for(int i = 0; i < inputSlots.length; i++) inputSlots[i] = from + i; return this; }
	public ModuleMachineSuperComputer itemOutput(int from) { for(int i = 0; i < outputSlots.length; i++) outputSlots[i] = from + i; return this; }
	public ModuleMachineSuperComputer fluidInput(FluidTank a) { inputTanks[0] = a; return this; }
	public ModuleMachineSuperComputer fluidOutput(FluidTank a) { outputTanks[0] = a; return this; }
}
