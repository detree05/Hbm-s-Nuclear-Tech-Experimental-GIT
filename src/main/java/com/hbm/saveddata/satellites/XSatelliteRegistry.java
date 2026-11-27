package com.hbm.saveddata.satellites;

import com.google.common.collect.HashBiMap;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.items.ModItems;
import com.hbm.items.special.ItemSatellite.EnumSatType;
import com.hbm.saveddata.SatelliteSavedData;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map.Entry;

public class XSatelliteRegistry {
	
	public static final HashBiMap<Integer, Class<? extends SatelliteBase>> idToClass = HashBiMap.create(20);
	public static final HashMap<ComparableStack, Class<? extends SatelliteBase>> itemToClass = new HashMap<>();
	private static final HashMap<Class<? extends SatelliteBase>, Integer> satelliteColors = new HashMap<>();
	private static final HashMap<Class<? extends SatelliteBase>, ItemStack> classToItem = new HashMap<>();
	
	public static void register() {

		// ID mapping
		idToClass.put(0, SatelliteMapper.class);
		idToClass.put(1, SatelliteScanner.class);
		idToClass.put(2, SatelliteRadar.class);
		idToClass.put(3, SatelliteDeathRay.class);
		idToClass.put(4, SatelliteResonator.class);
		idToClass.put(5, SatelliteRelay.class);
		idToClass.put(6, SatelliteMiner.class);
		idToClass.put(7, SatelliteLunarMiner.class);
		idToClass.put(8, SatelliteHorizons.class);
		idToClass.put(9, SatellitePrecisionLaser.class);
		idToClass.put(10, SatelliteDetector.class);
		idToClass.put(11, SatelliteRayScan.class);
		idToClass.put(12, SatelliteScience.class);
		idToClass.put(13, SatelliteASAT.class);
		idToClass.put(14, SatelliteDataRelay.class);
		idToClass.put(15, SatelliteKerboNetRelay.class);
		idToClass.put(16, SatelliteHubble.class);

		// default colors per satellite class
		registerColor(SatelliteMapper.class,					0x89FF85);
		registerColor(SatelliteScanner.class,					0x8BADFF);
		registerColor(SatelliteRadar.class,						0x22FF22);
		registerColor(SatelliteDeathRay.class,					0x38A9FF);
		registerColor(SatelliteResonator.class,					0xFFA52E);
		registerColor(SatelliteRelay.class,						0xFF2626);
		registerColor(SatelliteMiner.class,						0x758FAD);
		registerColor(SatelliteLunarMiner.class,				0x6B8AD1);
		registerColor(SatelliteHorizons.class,					0x00FF00);
		registerColor(SatellitePrecisionLaser.class,			0x38FFA9);
		registerColor(SatelliteDetector.class,					0x1A334D);
		registerColor(SatelliteRayScan.class,					0x1A334D);
		registerColor(SatelliteScience.class,					0x33A3CC);
		registerColor(SatelliteASAT.class,						0xFF0000);
		registerColor(SatelliteHubble.class,					0xC9D8FF);

		// item to sat type mapping
		registerSatellite(SatelliteMapper.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.SPY));
		registerSatellite(SatelliteScanner.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.SCANNER));
		registerSatellite(SatelliteRadar.class,				new ComparableStack(ModItems.satellite, 1, EnumSatType.RADAR));
		registerSatellite(SatelliteDeathRay.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.DEATH_RAY));
		registerSatellite(SatelliteResonator.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.XENIUM_RESONATOR));
		registerSatellite(SatelliteRelay.class,				new ComparableStack(ModItems.satellite, 1, EnumSatType.RELAY));
		registerSatellite(SatelliteMiner.class,				new ComparableStack(ModItems.satellite, 1, EnumSatType.MINER_ASTRO));
		registerSatellite(SatelliteLunarMiner.class,		new ComparableStack(ModItems.satellite, 1, EnumSatType.MINER_LUNAR));
		registerSatellite(SatelliteHorizons.class,			ModItems.sat_gerald);
		registerSatellite(SatellitePrecisionLaser.class,	new ComparableStack(ModItems.satellite, 1, EnumSatType.PRECISION_LASER));
		registerSatellite(SatelliteDetector.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.DETECTOR));
		registerSatellite(SatelliteRayScan.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.RAY_SCAN));
		registerSatellite(SatelliteScience.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.SCIENCE));
		registerSatellite(SatelliteASAT.class,				new ComparableStack(ModItems.satellite, 1, EnumSatType.ASAT));
		registerSatellite(SatelliteDataRelay.class,			new ComparableStack(ModItems.satellite, 1, EnumSatType.DATA_RELAY));
		registerSatellite(SatelliteKerboNetRelay.class,		new ComparableStack(ModItems.satellite, 1, EnumSatType.KERBONET_RELAY));
		registerSatellite(SatelliteHubble.class,				new ComparableStack(ModItems.satellite, 1, EnumSatType.HUBBLE));
		
		// and all the legacy crap
		registerSatellite(SatelliteMapper.class, ModItems.sat_mapper);
		registerSatellite(SatelliteScanner.class, ModItems.sat_scanner);
		registerSatellite(SatelliteRadar.class, ModItems.sat_radar);
		registerSatellite(SatelliteDeathRay.class, ModItems.sat_laser);
		registerSatellite(SatelliteResonator.class, ModItems.sat_resonator);
		registerSatellite(SatelliteMiner.class, ModItems.sat_miner);
		registerSatellite(SatelliteLunarMiner.class, ModItems.sat_lunar_miner);
	}

	/**
	 * Register satellite.
	 * @param sat - Satellite class
	 * @param item - Satellite item (which will be placed in a rocket)
	 */
	@Deprecated
	public static void registerSatellite(Class<? extends SatelliteBase> sat, Item item) {
		if(!itemToClass.containsKey(item) && !itemToClass.containsValue(sat)) {
			itemToClass.put(new ComparableStack(item), sat);
			classToItem.put(sat, new ComparableStack(item).toStack());
		}
	}

	public static void registerSatellite(Class<? extends SatelliteBase> sat, ComparableStack item) {
		if(!itemToClass.containsKey(item) && !itemToClass.containsValue(sat)) {
			itemToClass.put(item, sat);
			classToItem.put(sat, item.toStack());
		}
	}
	
	private static void registerColor(Class<? extends SatelliteBase> sat, int rgb) {
		satelliteColors.put(sat, rgb);
	}
	
	public static int getDefaultColor(Class<? extends SatelliteBase> satelliteClass) {
		Integer color = satelliteClass == null ? null : satelliteColors.get(satelliteClass);
		return color != null ? color : 0xFFFFFF;
	}
	
	public static int getDefaultColor(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return 0xFFFFFF;
		return getDefaultColor(itemToClass.get(new ComparableStack(stack).makeSingular()));
	}

	public static ItemStack getItemForId(int id) {
		Class<? extends SatelliteBase> sat = idToClass.get(id);
		return sat == null ? null : classToItem.get(sat);
	}
	
	public static void orbit(World world, ItemStack stack, int freq, double x, double y, double z) {
		if(world.isRemote) return;

		SatelliteSavedData data = SatelliteSavedData.getData(world);
		SatelliteBase existing = data.sats.get(freq);
		
		if(existing != null) {
			existing.onPartDelivered(world, stack);

			if(existing instanceof SatelliteConstellation) {
				int type = getRelayType(stack);
				if(type != SatelliteSavedData.SLOT_EMPTY) {
					((SatelliteConstellation) existing).addUnit(type);
					if(data.assignSlot(freq, type)) data.markDirty();
				}
			}
			
		} else {
			
			SatelliteBase sat = createFromItem(stack);
			
			if(sat != null) {
				sat.orbit = SatelliteOrbit.fromStack(stack);
				data.sats.put(freq, sat);

				if(sat instanceof SatelliteConstellation) {
					int type = getRelayType(stack);
					((SatelliteConstellation) sat).addUnit(type);
					data.assignSlot(freq, type);
				}

				sat.onOrbit(world, x, y, z);
				data.markDirty();
			}
		}
	}

	/** Slot type of the relay item, or {@link SatelliteSavedData#SLOT_EMPTY} for anything else. */
	public static int getRelayType(ItemStack stack) {
		Class<? extends SatelliteBase> satelliteClass = itemToClass.get(new ComparableStack(stack).makeSingular());

		if(satelliteClass == SatelliteDataRelay.class) return SatelliteSavedData.SLOT_DATA_RELAY;
		if(satelliteClass == SatelliteKerboNetRelay.class) return SatelliteSavedData.SLOT_KERBONET;
		return SatelliteSavedData.SLOT_EMPTY;
	}
	
	public static int getFreqFromTargetId(World world, String targetId) {
		if(targetId == null || targetId.isEmpty()) return -1;
		
		SatelliteSavedData data = SatelliteSavedData.getData(world);
		
		for(Entry<Integer, SatelliteBase> sat : data.sats.entrySet()) {
			if(targetId.equals(sat.getValue().getPositionData())) {
				return sat.getKey();
			}
		}
		
		return -1;
	}
	
	public static SatelliteBase createFromId(int i) {
		try {
			return idToClass.get(i).newInstance();
		} catch(Exception e) { }
		return null;
	}
	
	public static SatelliteBase createFromItem(ItemStack stack) {
		try {
			return itemToClass.get(new ComparableStack(stack).makeSingular()).newInstance();
		} catch(Exception e) { }
		return null;
	}
}
