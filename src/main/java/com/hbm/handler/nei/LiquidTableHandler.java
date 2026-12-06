package com.hbm.handler.nei;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.trait.CBT_Liquid;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.util.Tuple.Pair;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

public class LiquidTableHandler extends NEICelestialHandler {

	public LiquidTableHandler() {
		super("Fluid Table", new ItemStack[] { new ItemStack(ModBlocks.pump_electric), new ItemStack(ModBlocks.pump_steam) }, getRecipes());
	}

	@Override
	public String getKey() {
		return "ntmFluidTable";
	}

	/** Body -> fluid icon pairs, in celestial registration order. */
	private static List<Pair<Object, Object>> getRecipes() {
		List<Pair<Object, Object>> list = new ArrayList<>();

		for(CelestialBody body : CelestialRegistry.all()) {
			if(!body.hasPlanetDimension()) continue;

			CBT_Liquid table = CelestialState.getTrait(Minecraft.getMinecraft().theWorld, body, CBT_Liquid.class);
			if(table == null || table.fluid == null) continue;

			list.add(new Pair<Object, Object>(body, ItemFluidIcon.make(table.fluid, table.fluid == Fluids.WATER ? 10_000 : 1_000)));
		}

		return list;
	}

}
