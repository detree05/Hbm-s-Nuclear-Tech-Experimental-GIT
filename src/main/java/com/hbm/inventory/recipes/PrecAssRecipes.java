package com.hbm.inventory.recipes;

import static com.hbm.inventory.OreDictManager.*;

import com.hbm.config.GeneralConfig;
import com.hbm.inventory.FluidStack;
import com.hbm.inventory.OreDictManager.DictFrame;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.ItemEnums.EnumExpensiveType;
import com.hbm.items.ItemEnums.EnumLegendaryType;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;
import com.hbm.items.machine.ItemDrive.EnumDriveType;
import com.hbm.items.machine.ItemOrbitalAssembly.EnumOrbitalAssembly;
import com.hbm.items.special.ItemSingularity.EnumSingularityType;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFishFood.FishType;
import net.minecraft.item.ItemStack;

public class PrecAssRecipes extends GenericRecipes<GenericRecipe> {

	public static final PrecAssRecipes INSTANCE = new PrecAssRecipes();

	@Override public int inputItemLimit() { return 9; }
	@Override public int inputFluidLimit() { return 1; }
	@Override public int outputItemLimit() { return 9; }
	@Override public int outputFluidLimit() { return 1; }

	@Override public String getFileName() { return "hbmPrecisionAssembly.json"; }
	@Override public GenericRecipe instantiateRecipe(String name) { return new GenericRecipe(name); }

	@Override
	public void registerDefaults() {
		
		this.register(new GenericRecipe("precass.crystalcircuit").setup(600, 20_000L)
				.inputItems(new OreDictStack(GOLD.wireFine(), 16),
						new OreDictStack(PALLADIUM.wireFine(), 32),
						new ComparableStack(ModItems.ingot_cft, 4),
						new ComparableStack(ModItems.circuit, 4, EnumCircuitType.CHIP_QUANTUM),
						new ComparableStack(ModItems.circuit, 16, EnumCircuitType.PCB))
				.inputItemsEx(new OreDictStack(BSCCO.wireDense(), 4),
						new OreDictStack(PALLADIUM.wireFine(), 16),
						new ComparableStack(ModItems.ingot_cft, 4),
						new ComparableStack(ModItems.circuit, 8, EnumCircuitType.CHIP_QUANTUM),
						new ComparableStack(ModItems.circuit, 16, EnumCircuitType.CAPACITOR_TANTALIUM),
						new ComparableStack(ModItems.circuit, 16, EnumCircuitType.PCB))
				.outputItems(DictFrame.fromOne(ModItems.orbital_assembly, EnumOrbitalAssembly.CRYSTAL_CIRCUIT)));
		
		this.register(new GenericRecipe("precass.singularity").setup(600, 20_000L)
				.inputItems(new ComparableStack(ModItems.singularity, 1, EnumSingularityType.PROTO),
						new OreDictStack(SA326.dust(), 32),
						new OreDictStack(ANY_RESISTANTALLOY.plateWelded(), 8),
						new OreDictStack(BSCCO.wireDense(), 16))
				.inputItemsEx(new ComparableStack(ModItems.singularity, 1, EnumSingularityType.PROTO),
						new OreDictStack(SA326.dust(), 32),
						new OreDictStack(ANY_RESISTANTALLOY.plateWelded(), 16),
						new OreDictStack(BSCCO.wireDense(), 16),
						new ComparableStack(ModItems.item_expensive, 1, EnumExpensiveType.DEGENERATE_MATTER))
				.outputItems(DictFrame.fromOne(ModItems.orbital_assembly, EnumOrbitalAssembly.SINGULARITY)));

		this.register(new GenericRecipe("precass.ftlcore").setup(600, 20_000L)
				.inputItems(new OreDictStack(BIGMT.plateCast(), 16), new OreDictStack(IRIDIUM.plateWelded(), 32), new OreDictStack(PALLADIUM.wireDense(), 64), new ComparableStack(ModItems.bar_frp, 64), new ComparableStack(ModItems.circuit, 16, EnumCircuitType.QUANTUM), new ComparableStack(ModItems.circuit, 16, EnumCircuitType.AEROSPACE), new ComparableStack(ModItems.drive, 16, EnumDriveType.FLASH_FLIGHTSIM), new ComparableStack(ModItems.drive, 16, EnumDriveType.FLASH_PARTICLESIM))
				.inputItemsEx(new OreDictStack(IRIDIUM.plateCast(), 32), new ComparableStack(ModItems.item_expensive, 16, EnumExpensiveType.PLASTIC), new OreDictStack(PALLADIUM.ingot(), 32), new ComparableStack(ModItems.item_expensive, 2, EnumExpensiveType.COMPUTER), new ComparableStack(ModItems.circuit, 32, EnumCircuitType.QUANTUM), new ComparableStack(ModItems.circuit, 32, EnumCircuitType.AEROSPACE), new ComparableStack(ModItems.drive, 32, EnumDriveType.FLASH_FLIGHTSIM), new ComparableStack(ModItems.drive, 32, EnumDriveType.FLASH_PARTICLESIM))
				.outputItems(DictFrame.fromOne(ModItems.orbital_assembly, EnumOrbitalAssembly.FTL_CORE)));

		// i cast: bleeding anus
		// i cast: XL horse dildo (unlubed)
		// i cast: salted lemon juice in stab wound
		// i cast: ovorial torsion
		// i cast: perpetually breaking and healing kneecaps
		// i cast: used needle sandwich
		if(GeneralConfig.enable528) {
			this.register(new GenericRecipe("precass.chip").setup(100, 200L)
					.inputItems(new ComparableStack(ModItems.circuit, 1, EnumCircuitType.SILICON),
							new ComparableStack(ModItems.plate_polymer, 3),
							new OreDictStack(GOLD.wireFine(), 4)).setPools(POOL_PREFIX_528 + "chip")
					.outputItems(DictFrame.fromOne(ModItems.circuit, EnumCircuitType.CHIP)));
			
			registerScaled(new GenericRecipe("precass.chip_bismoid").setup(200, 1_000L)
					.inputItems(new ComparableStack(ModItems.circuit, 4, EnumCircuitType.SILICON),
							new ComparableStack(ModItems.plate_polymer, 8),
							new OreDictStack(ANY_BISMOID.nugget(), 2),
							new OreDictStack(GOLD.wireFine(), 4))
					.inputFluids(new FluidStack(Fluids.PERFLUOROMETHYL, 500)).setPools(POOL_PREFIX_528 + "chip_bismoid"),
					DictFrame.fromOne(ModItems.circuit, EnumCircuitType.CHIP_BISMOID), GeneralConfig.enableExpensiveMode ? 1.167F : 1.083F);
			
			this.register(new GenericRecipe("precass.chip_quantum").setup(300, 20_000L)
					.inputItems(new ComparableStack(ModItems.circuit, 8, EnumCircuitType.SILICON),
							new OreDictStack(BSCCO.wireDense(), 2),
							new OreDictStack(ANY_HARDPLASTIC.ingot(), 4),
							new ComparableStack(ModItems.pellet_charged, 4),
							new OreDictStack(GOLD.wireFine(), 8))
					.inputFluids(new FluidStack(Fluids.HELIUM4, 250)).setPools(POOL_PREFIX_528 + "chip_quantum")
					.outputItems(DictFrame.fromOne(ModItems.circuit, EnumCircuitType.CHIP_QUANTUM)));
			
			registerScaled(new GenericRecipe("precass.atomic_clock").setup(200, 2_000L)
					.inputItems(new ComparableStack(ModItems.circuit, 8, EnumCircuitType.CHIP),
							new OreDictStack(ANY_PLASTIC.ingot(), 4),
							new OreDictStack(ZR.wireFine(), 8),
							new OreDictStack(SR.dust(), 1)).setPools(POOL_PREFIX_528 + "strontium"),
					DictFrame.fromOne(ModItems.circuit, EnumCircuitType.ATOMIC_CLOCK), GeneralConfig.enableExpensiveMode ? 1.5F : 1.25F);
			
			registerScaled(new GenericRecipe("precass.controller").setup(400, 15_000L)
					.inputItems(new ComparableStack(ModItems.circuit, 32, EnumCircuitType.CHIP),
							new ComparableStack(ModItems.circuit, 32, EnumCircuitType.CAPACITOR),
							new ComparableStack(ModItems.circuit, 16, EnumCircuitType.CAPACITOR_TANTALIUM),
							new ComparableStack(ModItems.circuit, 1, EnumCircuitType.CONTROLLER_CHASSIS),
							new ComparableStack(ModItems.upgrade_speed_1),
							new OreDictStack(PB.wireFine(), 16))
					.inputFluids(new FluidStack(Fluids.PERFLUOROMETHYL, 1_000)),
					DictFrame.fromOne(ModItems.circuit, EnumCircuitType.CONTROLLER), GeneralConfig.enableExpensiveMode ? 1.167F : 1.033F);

			registerScaled(new GenericRecipe("precass.controller_advanced").setup(600, 25_000)
					.inputItems(new ComparableStack(ModItems.circuit, 16, EnumCircuitType.CHIP_BISMOID),
							new ComparableStack(ModItems.circuit, 48, EnumCircuitType.CAPACITOR_TANTALIUM),
							new ComparableStack(ModItems.circuit, 1, EnumCircuitType.ATOMIC_CLOCK),
							new ComparableStack(ModItems.circuit, 1, EnumCircuitType.CONTROLLER_CHASSIS),
							new ComparableStack(ModItems.upgrade_speed_3),
							new OreDictStack(PB.wireFine(), 24))
					.inputFluids(new FluidStack(Fluids.PERFLUOROMETHYL, 4_000)),
					DictFrame.fromOne(ModItems.circuit, EnumCircuitType.CONTROLLER_ADVANCED), GeneralConfig.enableExpensiveMode ? 1.5F : 1.25F);

			registerScaled(new GenericRecipe("precass.controller_quantum").setup(600, 250_000)
					.inputItems(new ComparableStack(ModItems.circuit, 16, EnumCircuitType.CHIP_QUANTUM),
							new ComparableStack(ModItems.circuit, 48, EnumCircuitType.CHIP_BISMOID),
							new ComparableStack(ModItems.circuit, 8, EnumCircuitType.ATOMIC_CLOCK),
							new ComparableStack(ModItems.circuit, 2, EnumCircuitType.CONTROLLER_ADVANCED),
							new ComparableStack(ModItems.upgrade_overdrive_1),
							new OreDictStack(PB.wireFine(), 32))
					.inputFluids(new FluidStack(Fluids.PERFLUOROMETHYL_COLD, 6_000)),
					DictFrame.fromOne(ModItems.circuit, EnumCircuitType.CONTROLLER_QUANTUM), GeneralConfig.enableExpensiveMode ? 1.167F : 1.083F);
			
			addFirstUpgrade(ModItems.upgrade_speed_1, ModItems.upgrade_speed_2, "precass.upgrade_speed_ii");
			addSecondUpgrade(ModItems.upgrade_speed_2, ModItems.upgrade_speed_3, "precass.upgrade_speed_iii");
			addFirstUpgrade(ModItems.upgrade_effect_1, ModItems.upgrade_effect_2, "precass.upgrade_effect_ii");
			addSecondUpgrade(ModItems.upgrade_effect_2, ModItems.upgrade_effect_3, "precass.upgrade_effect_iii");
			addFirstUpgrade(ModItems.upgrade_power_1, ModItems.upgrade_power_2, "precass.upgrade_power_ii");
			addSecondUpgrade(ModItems.upgrade_power_2, ModItems.upgrade_power_3, "precass.upgrade_power_iii");
			addFirstUpgrade(ModItems.upgrade_fortune_1, ModItems.upgrade_fortune_2, "precass.upgrade_fortune_ii");
			addSecondUpgrade(ModItems.upgrade_fortune_2, ModItems.upgrade_fortune_3, "precass.upgrade_fortune_iii");
			addFirstUpgrade(ModItems.upgrade_afterburn_1, ModItems.upgrade_afterburn_2, "precass.upgrade_ab_ii");
			addSecondUpgrade(ModItems.upgrade_afterburn_2, ModItems.upgrade_afterburn_3, "precass.upgrade_ab_iii");

			registerScaled(new GenericRecipe("precass.upgrade_overdive_i").setup(200, 1_000)
					.inputItems(new ComparableStack(ModItems.upgrade_speed_3, 1),
							new ComparableStack(ModItems.upgrade_effect_3, 1),
							new OreDictStack(BIGMT.ingot(), 16),
							new OreDictStack(ANY_HARDPLASTIC.ingot(), 16),
							new ComparableStack(ModItems.circuit, 16, EnumCircuitType.ADVANCED)),
					new ItemStack(ModItems.upgrade_overdrive_1), GeneralConfig.enableExpensiveMode ? 1.5F : 1.25F);
			registerScaled(new GenericRecipe("precass.upgrade_overdive_ii").setup(600, 5_000)
					.inputItems(new ComparableStack(ModItems.upgrade_overdrive_1, 1),
							new ComparableStack(ModItems.upgrade_speed_3, 1),
							new ComparableStack(ModItems.upgrade_effect_3, 1),
							new OreDictStack(BIGMT.ingot(), 16),
							new ComparableStack(ModItems.ingot_cft, 8),
							new ComparableStack(ModItems.circuit, 16, EnumCircuitType.CAPACITOR_BOARD)),
					new ItemStack(ModItems.upgrade_overdrive_2), GeneralConfig.enableExpensiveMode ? 1.5F : 1.25F);
			registerScaled(new GenericRecipe("precass.upgrade_overdive_iii").setup(1_200, 100_000)
					.inputItems(new ComparableStack(ModItems.upgrade_overdrive_2, 1),
							new ComparableStack(ModItems.upgrade_speed_3, 1),
							new ComparableStack(ModItems.upgrade_effect_3, 1),
							new OreDictStack(ANY_BISMOIDBRONZE.ingot(), 16),
							new ComparableStack(ModItems.ingot_cft, 16),
							new ComparableStack(ModItems.circuit, 16, EnumCircuitType.BISMOID)),
					new ItemStack(ModItems.upgrade_overdrive_3), GeneralConfig.enableExpensiveMode ? 2.5F : 1.75F);
		}
		
		int min = 1_200;
		
		// all hail the pufferfish, driver of all innovation
		this.register(new GenericRecipe("precass.blueprints").setup(5 * min, 20_000L)
				.inputItems(new ComparableStack(Items.paper, 16),
						new OreDictStack(KEY_BLUE, 16),
						new ComparableStack(Items.fish, 4, FishType.PUFFERFISH))
				.outputItems(new ChanceOutputMulti(
					new ChanceOutput(new ItemStack(ModItems.blueprint_folder, 1, 0), 10),
					new ChanceOutput(new ItemStack(Items.paper, 16, 0), 90))
				));
		this.register(new GenericRecipe("precass.beigeprints").setup(5 * min, 50_000L)
				.inputItems(new ComparableStack(Items.paper, 24),
						new OreDictStack(CINNABAR.gem(), 24),
						new ComparableStack(Items.fish, 8, FishType.PUFFERFISH))
				.outputItems(new ChanceOutputMulti(
					new ChanceOutput(new ItemStack(ModItems.blueprint_folder, 1, 1), 5),
					new ChanceOutput(new ItemStack(Items.paper, 24, 0), 95))
				));

		this.register(new GenericRecipe("precass.rpahelmet").setup(3 * min, 25_000L)
				.inputItems(new ComparableStack(ModItems.plate_armor_ajr, 12),
						new OreDictStack(BIGMT.plateCast(), 4),
						new ComparableStack(ModItems.circuit, 4, EnumCircuitType.ADVANCED),
						new ComparableStack(ModItems.plate_kevlar, 8))
				.outputItems(new ItemStack(ModItems.rpa_helmet)).setPools(this.POOL_PREFIX_DISCOVER + ".rpa"));
		this.register(new GenericRecipe("precass.rpaplate").setup(3 * min, 25_000L)
				.inputItems(new ComparableStack(ModItems.plate_armor_ajr, 24),
						new OreDictStack(BIGMT.plateCast(), 8),
						new OreDictStack(BIGMT.mechanism(), 8),
						new ComparableStack(ModItems.motor_desh, 8),
						new ComparableStack(ModItems.plate_kevlar, 16),
						new ComparableStack(ModItems.parts_legendary, 1, EnumLegendaryType.TIER2))
				.outputItems(new ItemStack(ModItems.rpa_plate)).setPools(this.POOL_PREFIX_DISCOVER + ".rpa"));
		this.register(new GenericRecipe("precass.rpalegs").setup(3 * min, 25_000L)
				.inputItems(new ComparableStack(ModItems.plate_armor_ajr, 24),
						new OreDictStack(BIGMT.plateCast(), 8),
						new ComparableStack(ModItems.motor_desh, 8),
						new ComparableStack(ModItems.plate_kevlar, 16))
				.outputItems(new ItemStack(ModItems.rpa_legs)).setPools(this.POOL_PREFIX_DISCOVER + ".rpa"));
		this.register(new GenericRecipe("precass.rpaboots").setup(3 * min, 25_000L)
				.inputItems(new ComparableStack(ModItems.plate_armor_ajr, 12),
						new OreDictStack(BIGMT.plateCast(), 4),
						new ComparableStack(ModItems.plate_kevlar, 8))
				.outputItems(new ItemStack(ModItems.rpa_boots)).setPools(this.POOL_PREFIX_DISCOVER + ".rpa"));
	}
	
	public void addFirstUpgrade(Item lower, Item higher, String name) {
		
		registerScaled(new GenericRecipe(name).setup(300, 10_000)
				.inputItems(new ComparableStack(ModItems.circuit, 8, EnumCircuitType.CHIP),
						new ComparableStack(ModItems.circuit, 4, EnumCircuitType.CAPACITOR_TANTALIUM),
						new ComparableStack(lower), new OreDictStack(ANY_PLASTIC.ingot(), 4)),
				new ItemStack(higher), 1.25F); // upgrades are now actually valuable
	}
	
	public void addSecondUpgrade(Item lower, Item higher, String name) {
		
		registerScaled(new GenericRecipe(name).setup(400, 25_000)
				.inputItems(new ComparableStack(ModItems.circuit, 16, EnumCircuitType.CHIP),
						new ComparableStack(ModItems.circuit, 16, EnumCircuitType.CAPACITOR_TANTALIUM),
						new ComparableStack(lower), new OreDictStack(RUBBER.ingot(), 4))
				.inputFluids(new FluidStack(Fluids.SOLVENT, 500)),
				new ItemStack(higher), 1.75F); // admittedly this one's just me being a dick
	}
	
	/** cost = old average price of the removed failure chance */
	public void registerScaled(GenericRecipe recipe, ItemStack output, float cost) {
		if(recipe.inputItem != null) {
			for(int i = 0; i < recipe.inputItem.length; i++) {
				recipe.inputItem[i].stacksize = Math.round(recipe.inputItem[i].stacksize * cost);
			}
		}
		
		if(recipe.inputFluid != null) {
			for(int i = 0; i < recipe.inputFluid.length; i++) {
				recipe.inputFluid[i].fill = Math.round(recipe.inputFluid[i].fill * cost / 50F) * 50;
			}
		}
		
		recipe.outputItems(output);
		this.register(recipe);
	}
}
