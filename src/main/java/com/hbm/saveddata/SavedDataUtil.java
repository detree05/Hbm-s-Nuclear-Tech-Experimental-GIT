package com.hbm.saveddata;

import java.util.function.Supplier;

import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldServer;

/**
 * Shared helpers for lazily loading WorldSavedData from the overworld's shared map storage.
 */
public final class SavedDataUtil {

	private static final Object LOCK = new Object();

	private SavedDataUtil() {
	}

	/**
	 * Loads shared save data, creating and storing it when it does not exist yet.
	 * Spool ticks every dimension on its own thread at once, so several dimension
	 * threads can race to create the same data on first access. The fast path stays
	 * lock-free, while creation is done under one lock and the lookup is repeated
	 * inside it so that only the first caller creates and stores the data.
	 */
	public static <T extends WorldSavedData> T getOrCreate(WorldServer overworld, Class<T> type, String name, Supplier<T> factory) {
		T data = type.cast(overworld.mapStorage.loadData(type, name));
		if(data != null) return data;

		synchronized(LOCK) {
			data = type.cast(overworld.mapStorage.loadData(type, name));

			if(data == null) {
				data = factory.get();
				overworld.mapStorage.setData(name, data);
			}

			return data;
		}
	}
}
