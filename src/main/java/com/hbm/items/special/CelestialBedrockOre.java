package com.hbm.items.special;

import static com.hbm.inventory.material.Mats.*;
import static com.hbm.items.special.ItemBedrockOreNew.o;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.items.special.ItemBedrockOreNew.BedrockOreOutput;

public class CelestialBedrockOre {

	private static final Map<String, List<CelestialBedrockOreType>> typesByBody = new LinkedHashMap<String, List<CelestialBedrockOreType>>();
	private static final List<CelestialBedrockOreType> allTypes = new ArrayList<CelestialBedrockOreType>();
	private static int nextIndex;

	static {
		register("kerbin",
			t(0xFFFFFF, 0x353535, "light",		o(MAT_IRON, 18),	o(MAT_COPPER, 18),		o(MAT_IRON, 6),			o(MAT_COPPER, 6),		o(MAT_CRYOLITE, 3),		o(MAT_SODIUM, 3),		o(MAT_CRYOLITE, 3),		o(MAT_COBALT, 6),		o(MAT_SODIUM, 6),		o(MAT_COPPER, 6),		o(MAT_STRONTIUM, 3)),
			t(0x868686, 0x000000, "heavy",		o(MAT_TUNGSTEN, 18),	o(MAT_LEAD, 18),			o(MAT_GOLD, 3),			o(MAT_BERYLLIUM, 3),	o(MAT_TANTALIUM, 3),	o(MAT_TUNGSTEN, 9),		o(MAT_LEAD, 9),			o(MAT_GOLD, 6),			o(MAT_TECHNETIUM, 3),	o(MAT_NIOBIUM, 3),	o(MAT_BISMUTH, 3)),
			t(0xAFAFAF, 0x0F0F0F, "nonmetal",	o(MAT_COAL, 18),		o(MAT_SULFUR, 18),		o(MAT_LIGNITE, 9),		o(MAT_KNO, 6),			o(MAT_FLUORITE, 6),		o(MAT_PHOSPHORUS, 6),	o(MAT_FLUORITE, 6),		o(MAT_SULFUR, 6),		o(MAT_BORAX, 6),		o(MAT_COAL, 6),			o(MAT_PHOSPHORUS, 3)),
			t(0xE2FFFA, 0x1E8A77, "crystal",	o(MAT_REDSTONE, 18),	o(MAT_ASBESTOS, 9),		o(MAT_DIAMOND, 3),		o(MAT_ASBESTOS, 6),		o(MAT_REDSTONE, 6),		o(MAT_EMERALD, 3),		o(MAT_LITHIUM, 6),		o(MAT_ZIRCONIUM, 3),		o(MAT_EMERALD, 3),		o(MAT_REDSTONE, 6),		o(MAT_NEODYMIUM, 3))
		);

		register("mun",
			t(0xFFFFFF, 0x353535, "light",		o(MAT_LITHIUM, 18),	o(MAT_IRON, 18),			o(MAT_SODIUM, 3),		o(MAT_CHLOROCALCITE, 6),o(MAT_IRON, 6),		o(MAT_CHLOROCALCITE, 6),o(MAT_LITHIUM, 6),		o(MAT_SODIUM, 3),		o(MAT_CHLOROCALCITE, 6),o(MAT_LITHIUM, 6),		o(MAT_SODIUM, 6)),
			t(0x868686, 0x000000, "heavy",		o(MAT_LEAD, 18),		o(MAT_GOLD, 9),			o(MAT_BISMUTH, 3),		o(MAT_GOLD, 3),			o(MAT_COPPER, 6),		o(MAT_TUNGSTEN, 9),		o(MAT_PALLADIUM, 6),	o(MAT_BISMUTH, 3),		o(MAT_BISMUTH, 3),		o(MAT_IRIDIUM, 6),		o(MAT_LEAD, 6)),
			t(0xE6E6B6, 0x1C1C00, "rare",		o(MAT_COBALT, 9),	o(MAT_RAREEARTH, 9),	o(MAT_BORON, 6),		o(MAT_COBALT, 3),		o(MAT_NEODYMIUM, 3),	o(MAT_TANTALIUM, 3),	o(MAT_STRONTIUM, 3),	o(MAT_RAREEARTH, 3),	o(MAT_NEODYMIUM, 6),	o(MAT_STRONTIUM, 3),	o(MAT_COBALT, 3)),
			t(0xAFAFAF, 0x0F0F0F, "nonmetal",	o(MAT_SULFUR, 18),	o(MAT_FLUORITE, 9),		o(MAT_KNO, 6),			o(MAT_FLUORITE, 6),		o(MAT_SILICON, 3),		o(MAT_FLUORITE, 6),		o(MAT_SULFUR, 6),		o(MAT_KNO, 3),			o(MAT_SILICON, 3),		o(MAT_FLUORITE, 6),		o(MAT_SULFUR, 6)),
			t(0xE2FFFA, 0x1E8A77, "crystal",	o(MAT_CINNABAR, 9),	o(MAT_EMERALD, 9),		o(MAT_CINNABAR, 3),		o(MAT_EMERALD, 3),		o(MAT_REDSTONE, 3),		o(MAT_CINNABAR, 3),		o(MAT_EMERALD, 3),		o(MAT_CINNABAR, 3),		o(MAT_EMERALD, 3),		o(MAT_CINNABAR, 6),		o(MAT_EMERALD, 3)),
			t(0xC2A27A, 0x2B1D10, "regolith",	o(MAT_ILMENITE, 18),	o(MAT_BAUXITE, 9),		o(MAT_TITANIUM, 6),		o(MAT_IRON, 6),			o(MAT_CALCIUM, 3),		o(MAT_ALUMINIUM, 6),	o(MAT_SILICON, 3),		o(MAT_IRON, 6),			o(MAT_TITANIUM, 3),		o(MAT_CALCIUM, 3),		o(MAT_SILICON, 3))
		);

		register("grav",
			t(0xDBE3EF, 0x3A4660, "platinoid",	o(MAT_DIRTY_OSMIRIDIUM, 9),	o(MAT_GOLD, 9),		o(MAT_TUNGSTEN, 3),		o(MAT_COBALT, 3),		o(MAT_DIRTY_OSMIRIDIUM, 3),	o(MAT_GOLD, 6),		o(MAT_TUNGSTEN, 6),		o(MAT_DIRTY_OSMIRIDIUM, 3),	o(MAT_COBALT, 3),		o(MAT_DIRTY_OSMIRIDIUM, 3),	o(MAT_GOLD, 3)),
			t(0xE6E6B6, 0x1C1C00, "rare",		o(MAT_TANTALIUM, 9),o(MAT_NIOBIUM, 9),		o(MAT_LANTHANIUM, 3),	o(MAT_ZIRCONIUM, 3),	o(MAT_NIOBIUM, 3),		o(MAT_TANTALIUM, 3),	o(MAT_ZIRCONIUM, 3),	o(MAT_LANTHANIUM, 3),	o(MAT_NIOBIUM, 6),		o(MAT_TANTALIUM, 3),	o(MAT_ZIRCONIUM, 3)),
			t(0xC1C7BD, 0x2B3227, "actinide",	o(MAT_PLUTONIUM, 9),	o(MAT_AM241, 9),			o(MAT_URANIUM, 3),		o(MAT_NEPTUNIUM, 3),		o(MAT_POLONIUM, 3),		o(MAT_RADIUM, 3),		o(MAT_THORIUM, 3),		o(MAT_SCHRABIDIUM, 3),		o(MAT_TECHNETIUM, 3),	o(MAT_YHARONITE, 1),	o(MAT_GHIORSIUM, 3)),
			t(0xE2FFFA, 0x1E8A77, "crystal",	o(MAT_BORAX, 9),	o(MAT_SODALITE, 18),		o(MAT_MOLYSITE, 3),		o(MAT_BORAX, 3),		o(MAT_SODALITE, 6),		o(MAT_MOLYSITE, 3),		o(MAT_BORAX, 3),		o(MAT_SODALITE, 6),		o(MAT_BORAX, 3),		o(MAT_MOLYSITE, 3),		o(MAT_SODALITE, 9))
		);
	}

	private static CelestialBedrockOreType t(int light, int dark, String suffix,
			BedrockOreOutput p1, BedrockOreOutput p2,
			BedrockOreOutput bA1, BedrockOreOutput bA2, BedrockOreOutput bA3,
			BedrockOreOutput bS1, BedrockOreOutput bS2, BedrockOreOutput bS3,
			BedrockOreOutput bR1, BedrockOreOutput bR2, BedrockOreOutput bR3) {
		return new CelestialBedrockOreType(nextIndex++, light, dark, suffix, p1, p2, bA1, bA2, bA3, bS1, bS2, bS3, bR1, bR2, bR3);
	}

	private static void register(String bodyId, CelestialBedrockOreType... types) {
		List<CelestialBedrockOreType> list = new ArrayList<CelestialBedrockOreType>();
		Collections.addAll(list, types);
		for(CelestialBedrockOreType type : types) type.bodyId = bodyId;
		typesByBody.put(bodyId, list);
		allTypes.addAll(list);
	}

	public static List<CelestialBedrockOreType> getAllTypes() {
		return allTypes;
	}

	public static List<CelestialBedrockOreType> get(String bodyId) {
		List<CelestialBedrockOreType> types = typesByBody.get(bodyId);
		return types != null ? types : Collections.<CelestialBedrockOreType>emptyList();
	}

	public static CelestialBedrockOreType getByIndex(int index) {
		return allTypes.get(index % allTypes.size());
	}

	public static Set<String> getBodyIds() {
		return typesByBody.keySet();
	}
}
