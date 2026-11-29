package com.hbm.handler.ae2;

import appeng.api.AEApi;
import appeng.api.features.IBlockingModeIgnoreItemRegistry;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemBlades;
import com.hbm.items.machine.ItemStamp;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Optional;
import net.minecraft.item.Item;

public class AE2CompatHandler {
    public static void init() {
        if (Loader.isModLoaded("appliedenergistics2")) {
            registerHandler();
        }
    }

    @Optional.Method(modid = "appliedenergistics2")
    private static void registerHandler() {
        AEApi.instance().registries().externalStorage().addExternalStorageInterface(new MSUExternalStorageHandler());
		AEApi.instance().registries().externalStorage().addExternalStorageInterface(new AFLExternalStorageHandler());

		IBlockingModeIgnoreItemRegistry blockingIgnore = AEApi.instance().registries().blockingModeIgnoreItem();

		for(Object reg : Item.itemRegistry) {
			if(reg instanceof ItemStamp || reg instanceof ItemBlades) {
				blockingIgnore.register((Item) reg);
			}
		}

		blockingIgnore.register(ModItems.arc_electrode);
		blockingIgnore.register(ModItems.arc_electrode_burnt);
    }
}
