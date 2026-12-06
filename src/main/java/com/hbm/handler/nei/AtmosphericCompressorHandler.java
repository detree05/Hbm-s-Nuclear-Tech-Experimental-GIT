package com.hbm.handler.nei;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Atmosphere.FluidEntry;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.util.Tuple.Pair;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

public class AtmosphericCompressorHandler extends NEICelestialHandler {

	public AtmosphericCompressorHandler() {
		super("Atmosphere Extraction", ModBlocks.machine_atmo_vent, getRecipes());
	}

	@Override
	public String getKey() {
		return "ntmAtmoCompressor";
	}

	/** Body -> its atmospheric gases, most abundant first, in celestial registration order. */
	private static List<Pair<Object, Object>> getRecipes() {
		List<Pair<Object, Object>> list = new ArrayList<>();

		for(CelestialBody body : CelestialRegistry.all()) {
			if(!body.hasPlanetDimension()) continue;

			CBT_Atmosphere atmosphere = CelestialState.getTrait(Minecraft.getMinecraft().theWorld, body, CBT_Atmosphere.class);
			if(atmosphere == null) continue;

			List<FluidEntry> entries = new ArrayList<>(atmosphere.fluids);
			entries.sort((a, b) -> Double.compare(b.pressure, a.pressure));

			ItemStack[] outputs = new ItemStack[entries.size()];
			for(int i = 0; i < outputs.length; i++) outputs[i] = ItemFluidIcon.make(entries.get(i).fluid, 0);

			if(outputs.length > 0) list.add(new Pair<Object, Object>(body, outputs));
		}

		return list;
	}

}
