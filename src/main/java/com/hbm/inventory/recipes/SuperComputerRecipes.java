package com.hbm.inventory.recipes;

import static com.hbm.inventory.OreDictManager.CINNABAR;
import static com.hbm.inventory.OreDictManager.KEY_BLUE;

import com.hbm.inventory.FluidStack;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemDrive.EnumDriveType;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

public class SuperComputerRecipes extends GenericRecipes<GenericRecipe> {
	
	public static final SuperComputerRecipes INSTANCE = new SuperComputerRecipes();

	@Override public int inputItemLimit() { return 3; }
	@Override public int inputFluidLimit() { return 1; }
	@Override public int outputItemLimit() { return 3; }
	@Override public int outputFluidLimit() { return 1; }

	@Override public String getFileName() { return "hbmSuperComputer.json"; }
	@Override public GenericRecipe instantiateRecipe(String name) { return new GenericRecipe(name); }

	@Override
	public void registerDefaults() {
		
		int min = 60 * 20;

		// simulate
		registerSimulation(EnumDriveType.FLASH_FLIGHTSIM, "com.flightcalc");
		registerSimulation(EnumDriveType.FLASH_PARTICLESIM, "com.particlecalc");
		
		// refine planetary data
		registerPlanet("com.refineplanet", 30 * min, 15 * min, 5 * min,
				new AStack[] { new ComparableStack(ModItems.drive, 1, EnumDriveType.FLASH_PLANET) },
				new ItemStack[] { new ItemStack(ModItems.drive, 1, EnumDriveType.FLASH_PLANET.ordinal()) });
		
		// write planetary data from a flash drive to a hard drive
		registerPlanet("com.flashdisk", 2 * min, 1 * min, 20 * 20,
				new AStack[] {
						new ComparableStack(ModItems.drive, 1, EnumDriveType.FLASH_PLANET),
						new ComparableStack(ModItems.hard_drive, 1)
				},
				new ItemStack[] {
						new ItemStack(ModItems.hard_drive, 1),
						new ItemStack(ModItems.drive, 1, EnumDriveType.FLASH_EMPTY.ordinal())
				});
		
		// copy planetary data between hard drives
		registerPlanet("com.copydisk", 2 * min, 1 * min, 20 * 20,
				new AStack[] {
						new ComparableStack(ModItems.hard_drive, 1),
						new ComparableStack(ModItems.hard_drive, 1)
				},
				new ItemStack[] {
						new ItemStack(ModItems.hard_drive, 1),
						new ItemStack(ModItems.hard_drive, 1)
				});
		
		// write satellite IDs from a chip onto a hard drive
		registerPlanet("com.satdisk", 1 * min, 30 * 20, 10 * 20,
				new AStack[] {
						new ComparableStack(ModItems.sat_chip, 1),
						new ComparableStack(ModItems.hard_drive, 1)
				},
				new ItemStack[] {
						new ItemStack(ModItems.hard_drive, 1),
						new ItemStack(ModItems.sat_chip, 1)
				});
		
		// write star data from a triangulated flash drive to an FTL drive
		registerFtl("com.flashftl", 15 * min,
				new AStack[] {
						new ComparableStack(ModItems.drive, 1, EnumDriveType.FLASH_PLANET),
						new ComparableStack(ModItems.ftl_drive, 1)
				},
				new ItemStack[] {
						new ItemStack(ModItems.ftl_drive, 1),
						new ItemStack(ModItems.drive, 1, EnumDriveType.FLASH_EMPTY.ordinal())
				});
		
		// copy star data between FTL drives
		registerFtl("com.copyftl", 15 * min,
				new AStack[] {
						new ComparableStack(ModItems.ftl_drive, 1),
						new ComparableStack(ModItems.ftl_drive, 1)
				},
				new ItemStack[] {
						new ItemStack(ModItems.ftl_drive, 1),
						new ItemStack(ModItems.ftl_drive, 1)
				});
		
		// process
		registerTriplet("com.processflight", 30 * min, 15 * min, 2 * min, EnumDriveType.DISK_FLIGHTDATA, EnumDriveType.DISK_FLIGHTDATA_PROCESSED);
		registerTriplet("com.processorbit", 60 * min, 30 * min, 5 * min, EnumDriveType.DISK_ORBITDATA, EnumDriveType.DISK_ORBITDATA_PROCESSED);
		
		this.register(new GenericRecipe("com.blueprints").setup(75 * min, 50_000L)
				.inputItems(new ComparableStack(Items.paper, 16),
						new OreDictStack(KEY_BLUE, 16))
				.outputItems(new ItemStack(ModItems.blueprint_folder, 1, 0)));
		this.register(new GenericRecipe("com.beigeprints").setup(150 * min, 50_000L)
				.inputItems(new ComparableStack(Items.paper, 24),
						new OreDictStack(CINNABAR.gem(), 24))
				.outputItems(new ItemStack(ModItems.blueprint_folder, 1, 1)));
		this.register(new GenericRecipe("com.klaus").setup(60 * min, 5_000_000L)
				.inputItems(new ComparableStack(ModItems.drive, 64, EnumDriveType.DISK_EMPTY),
						new ComparableStack(ModItems.drive, 64, EnumDriveType.DISK_EMPTY),
						new ComparableStack(ModItems.drive, 64, EnumDriveType.DISK_EMPTY))
				.inputFluids(new FluidStack(Fluids.WATER, 1_000_000))
				.outputItems(new ItemStack(ModItems.drive, 1, EnumDriveType.KLAUS.ordinal()))
				.outputFluids(new FluidStack(Fluids.SLOP, 1_000)
				));
	}
	
	protected void registerSimulation(EnumDriveType type, String name) {
		
		int min = 60 * 20;
		registerTriplet(name, 15 * min, 5 * min / 2, 1 * min, EnumDriveType.FLASH_EMPTY, type);
	}
	
	protected void registerTriplet(String name, int time0, int time1, int time2, EnumDriveType input, EnumDriveType output) {
		
		this.register(new GenericRecipe(name + "_water").setup(time0, 10_000)
				.inputItems(new ComparableStack(ModItems.drive, 1, input))
				.outputItems(new ItemStack(ModItems.drive, 1, output.ordinal()))
				.inputFluids(new FluidStack(Fluids.WATER, 16_000)).outputFluids(new FluidStack(Fluids.SPENTSTEAM, 16_000)));
		
		this.register(new GenericRecipe(name + "_pfm").setup(time1, 10_000)
				.inputItems(new ComparableStack(ModItems.drive, 1, input))
				.outputItems(new ItemStack(ModItems.drive, 1, output.ordinal()))
				.inputFluids(new FluidStack(Fluids.PERFLUOROMETHYL_COLD, 16_000)).outputFluids(new FluidStack(Fluids.PERFLUOROMETHYL, 16_000)));
		
		this.register(new GenericRecipe(name + "_helium").setup(time2, 10_000)
				.inputItems(new ComparableStack(ModItems.drive, 1, input))
				.outputItems(new ItemStack(ModItems.drive, 1, output.ordinal()))
				.inputFluids(new FluidStack(Fluids.HELIUM4, 16_000)));
	}
	
	protected void registerPlanet(String name, int time0, int time1, int time2, AStack[] inputs, ItemStack[] outputs) {
		
		this.register(new GenericRecipe(name + "_water").setup(time0, 10_000).setNameWrapper(name)
				.inputItems(inputs).outputItems(outputs)
				.inputFluids(new FluidStack(Fluids.WATER, 16_000)).outputFluids(new FluidStack(Fluids.SPENTSTEAM, 16_000)));
		
		this.register(new GenericRecipe(name + "_pfm").setup(time1, 10_000).setNameWrapper(name)
				.inputItems(inputs).outputItems(outputs)
				.inputFluids(new FluidStack(Fluids.PERFLUOROMETHYL_COLD, 16_000)).outputFluids(new FluidStack(Fluids.PERFLUOROMETHYL, 16_000)));
		
		this.register(new GenericRecipe(name + "_helium").setup(time2, 10_000).setNameWrapper(name)
				.inputItems(inputs).outputItems(outputs)
				.inputFluids(new FluidStack(Fluids.HELIUM4, 16_000)));
	}
	
	/** Star recipes only run on helium-3, there is no water or perfluoromethyl variant. */
	protected void registerFtl(String name, int time, AStack[] inputs, ItemStack[] outputs) {
		
		this.register(new GenericRecipe(name + "_helium3").setup(time, 10_000).setNameWrapper(name)
				.inputItems(inputs).outputItems(outputs)
				.inputFluids(new FluidStack(Fluids.HELIUM3, 16_000)));
	}
}
