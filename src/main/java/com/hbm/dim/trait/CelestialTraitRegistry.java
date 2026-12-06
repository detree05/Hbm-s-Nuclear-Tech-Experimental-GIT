package com.hbm.dim.trait;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class CelestialTraitRegistry {

	// Net ids are part of the network protocol. Only EVER append new entries: never
	// reorder, renumber or reuse an id, or old clients and saves will misread traits.

	public static class TraitEntry<T extends CelestialBodyTrait> {

		public final int netId;
		public final String name;
		public final Class<T> type;
		private final Supplier<? extends T> factory;

		private TraitEntry(int netId, String name, Class<T> type, Supplier<? extends T> factory) {
			this.netId = netId;
			this.name = name;
			this.type = type;
			this.factory = factory;
		}

		public T create() {
			return factory.get();
		}
	}

	private static final List<TraitEntry<?>> entries = new ArrayList<TraitEntry<?>>();
	private static final Map<String, TraitEntry<?>> nameMap = new LinkedHashMap<String, TraitEntry<?>>();
	private static final Map<Integer, TraitEntry<?>> idMap = new HashMap<Integer, TraitEntry<?>>();
	private static final Map<Class<?>, TraitEntry<?>> classMap = new HashMap<Class<?>, TraitEntry<?>>();

	static {
		register(0, "atmosphere", CBT_Atmosphere.class, new Supplier<CBT_Atmosphere>() {
			@Override public CBT_Atmosphere get() { return new CBT_Atmosphere(); }
		});
		register(2, "temperature", CBT_Temperature.class, new Supplier<CBT_Temperature>() {
			@Override public CBT_Temperature get() { return new CBT_Temperature(); }
		});
		register(3, "lights", CBT_Lights.class, new Supplier<CBT_Lights>() {
			@Override public CBT_Lights get() { return new CBT_Lights(); }
		});
		register(4, "liquid", CBT_Liquid.class, new Supplier<CBT_Liquid>() {
			@Override public CBT_Liquid get() { return new CBT_Liquid(); }
		});
		register(5, "weather", CBT_Weather.class, new Supplier<CBT_Weather>() {
			@Override public CBT_Weather get() { return new CBT_Weather(); }
		});
		register(6, "terraform", CBT_Terraform.class, new Supplier<CBT_Terraform>() {
			@Override public CBT_Terraform get() { return new CBT_Terraform(); }
		});
	}

	public static <T extends CelestialBodyTrait> void register(int netId, String name, Class<T> type, Supplier<? extends T> factory) {
		if(name == null || type == null || factory == null) throw new IllegalArgumentException("Celestial trait registration needs a name, type and factory");
		if(idMap.containsKey(netId)) throw new IllegalStateException("Duplicate celestial trait net id " + netId + " for " + name);
		if(nameMap.containsKey(name)) throw new IllegalStateException("Duplicate celestial trait name " + name);
		if(classMap.containsKey(type)) throw new IllegalStateException("Celestial trait " + type.getName() + " registered twice");

		TraitEntry<T> entry = new TraitEntry<T>(netId, name, type, factory);
		entries.add(entry);
		nameMap.put(name, entry);
		idMap.put(netId, entry);
		classMap.put(type, entry);
	}

	@SuppressWarnings("unchecked")
	public static <T extends CelestialBodyTrait> TraitEntry<T> byName(String name) {
		return (TraitEntry<T>) nameMap.get(name);
	}

	@SuppressWarnings("unchecked")
	public static <T extends CelestialBodyTrait> TraitEntry<T> byNetId(int netId) {
		return (TraitEntry<T>) idMap.get(netId);
	}

	@SuppressWarnings("unchecked")
	public static <T extends CelestialBodyTrait> TraitEntry<T> byClass(Class<T> type) {
		return (TraitEntry<T>) classMap.get(type);
	}

	public static String nameOf(Class<? extends CelestialBodyTrait> type) {
		TraitEntry<?> entry = classMap.get(type);
		return entry != null ? entry.name : null;
	}

	public static int netIdOf(Class<? extends CelestialBodyTrait> type) {
		TraitEntry<?> entry = classMap.get(type);
		return entry != null ? entry.netId : -1;
	}

	public static List<TraitEntry<?>> all() {
		return Collections.unmodifiableList(entries);
	}
}
