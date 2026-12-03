package com.hbm.handler.nei;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.tileentity.machine.oil.TileEntityMachineThermalWell;
import com.hbm.util.Tuple.Pair;

import net.minecraft.item.ItemStack;

public class OilExtractionHandler extends NEICelestialHandler {

	public OilExtractionHandler() {
		super("Oil Extraction", new ItemStack[] { new ItemStack(ModBlocks.machine_well), new ItemStack(ModBlocks.machine_pumpjack), new ItemStack(ModBlocks.machine_fracking_tower), new ItemStack(ModBlocks.machine_thermal_well) }, getRecipes());
	}

	@Override
	public String getKey() {
		return "ntmOilExtraction";
	}

	/** Body -> fluid icon pairs, in celestial registration order. */
	public static List<Pair<Object, Object>> getRecipes() {
		List<Pair<Object, Object>> list = new ArrayList<>();

		for(CelestialBody body : CelestialRegistry.all()) {
			String name = body.getUnlocalizedName();
			ItemStack[] fluids;

			if(name.equals("kerbin") || name.equals("grav")) {
				fluids = new ItemStack[] { ItemFluidIcon.make(Fluids.OIL, 1_000), ItemFluidIcon.make(Fluids.GAS, 200) };
			} else if(name.equals("mun")) {
				fluids = new ItemStack[] { ItemFluidIcon.make(Fluids.REGOLITH_DISTILLATE, TileEntityMachineThermalWell.DISTILLATE_PER_OP), ItemFluidIcon.make(Fluids.METHANE, TileEntityMachineThermalWell.METHANE_PER_OP) };
			} else {
				continue;
			}

			list.add(new Pair<Object, Object>(body, fluids));
		}

		return list;
	}

}
