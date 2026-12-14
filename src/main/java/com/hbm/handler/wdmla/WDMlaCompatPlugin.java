package com.hbm.handler.wdmla;

import java.util.HashSet;
import java.util.Set;

import com.gtnewhorizons.wdmla.api.IWDMlaClientRegistration;
import com.gtnewhorizons.wdmla.api.IWDMlaCommonRegistration;
import com.gtnewhorizons.wdmla.api.IWDMlaPlugin;
import com.gtnewhorizons.wdmla.api.WDMlaPlugin;
import com.gtnewhorizons.wdmla.plugin.core.HideFancyIconProvider;
import com.hbm.lib.RefStrings;

import net.minecraft.block.Block;

// COMPAT(WDMla): its 3D block icon shows multiblock dummies empty and clips TESR models; show our item render instead.
@WDMlaPlugin
public class WDMlaCompatPlugin implements IWDMlaPlugin {

	@Override
	public void register(IWDMlaCommonRegistration registration) {
	}

	@Override
	public void registerClient(IWDMlaClientRegistration registration) {
		Set<Class<?>> registered = new HashSet<>();
		for(Object obj : Block.blockRegistry) {
			Block block = (Block) obj;
			if(!Block.blockRegistry.getNameForObject(block).startsWith(RefStrings.MODID + ":")) continue;
			if(block.getRenderType() != -1) continue;
			if(!registered.add(block.getClass())) continue;
			registration.registerBlockComponent(HideFancyIconProvider.getBlock(), block.getClass());
		}
	}
}
