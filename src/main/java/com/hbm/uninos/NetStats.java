package com.hbm.uninos;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;

import com.hbm.main.MainRegistry;

import api.hbm.energymk2.PowerNetMK2;
import api.hbm.fluidmk2.FluidNetMK2;

public class NetStats {

	static final int INTERVAL = Integer.getInteger("hbm.netStats", 0);

	private static final Field HASH_SET_MAP;
	private static final Field HASH_MAP_TABLE;

	private static int ticks = 0;

	static {
		Field map = null;
		Field table = null;
		try {
			map = HashSet.class.getDeclaredField("map");
			map.setAccessible(true);
			table = HashMap.class.getDeclaredField("table");
			table.setAccessible(true);
		} catch(Throwable t) {
			map = null;
			table = null;
		}
		HASH_SET_MAP = map;
		HASH_MAP_TABLE = table;
	}

	public static void tick() {
		if(INTERVAL <= 0) return;
		ticks++;
		if(ticks % INTERVAL != 0) return;
		dump();
	}

	private static void dump() {
		MainRegistry.logger.info("[NetStats] ticks=" + ticks + " nets=" + UniNodespace.activeNodeNets.size() + " table=" + getTableLength());

		Map<String, ClassStats> stats = new TreeMap<>();
		for(NodeNet net : UniNodespace.activeNodeNets) {
			String name = net.getClass().getSimpleName();
			ClassStats cs = stats.get(name);
			if(cs == null) {
				cs = new ClassStats();
				stats.put(name, cs);
			}
			cs.nets++;
			cs.providers += net.providerEntries.size();
			cs.receivers += net.receiverEntries.size();
			cs.links += net.links.size();

			boolean isPower = net instanceof PowerNetMK2;
			boolean isFluid = net instanceof FluidNetMK2;
			if(isPower || isFluid) cs.split = true;

			boolean hasProviders = !net.providerEntries.isEmpty();
			boolean hasReceivers = !net.receiverEntries.isEmpty();
			if(!hasProviders) {
				cs.noProviders++;
			} else if(!hasReceivers) {
				cs.noReceivers++;
			} else {
				cs.ready++;
				if(isPower) {
					if(((PowerNetMK2) net).energyTracker == 0) cs.readyIdle++;
					else cs.readyMoving++;
				} else if(isFluid) {
					if(((FluidNetMK2) net).fluidTracker == 0) cs.readyIdle++;
					else cs.readyMoving++;
				}
			}
		}

		for(Map.Entry<String, ClassStats> entry : stats.entrySet()) {
			ClassStats cs = entry.getValue();
			String line = "[NetStats] " + entry.getKey()
					+ " nets=" + cs.nets
					+ " noProviders=" + cs.noProviders
					+ " noReceivers=" + cs.noReceivers
					+ " ready=" + cs.ready;
			if(cs.split) {
				line += " readyIdle=" + cs.readyIdle + " readyMoving=" + cs.readyMoving;
			}
			line += " providers=" + cs.providers
					+ " receivers=" + cs.receivers
					+ " links=" + cs.links;
			MainRegistry.logger.info(line);
		}
	}

	private static int getTableLength() {
		if(HASH_SET_MAP == null || HASH_MAP_TABLE == null) return -1;
		try {
			Object map = HASH_SET_MAP.get(UniNodespace.activeNodeNets);
			if(map == null) return -1;
			Object[] table = (Object[]) HASH_MAP_TABLE.get(map);
			return table == null ? 0 : table.length;
		} catch(Throwable t) {
			return -1;
		}
	}

	private static class ClassStats {
		long nets;
		long noProviders;
		long noReceivers;
		long ready;
		long readyIdle;
		long readyMoving;
		long providers;
		long receivers;
		long links;
		boolean split;
	}
}
