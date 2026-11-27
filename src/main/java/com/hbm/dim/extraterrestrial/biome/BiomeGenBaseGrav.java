package com.hbm.dim.extraterrestrial.biome;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.FLOWERS;
import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.LILYPAD;
import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.TREE;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.feature.WorldGenMegaPineTree;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockNTMFlower.EnumFlowerType;
import com.hbm.blocks.generic.BlockTallPlant.EnumTallFlower;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.BiomeDecoratorCelestial;
import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.extraterrestrial.biome.deco.DecoBoulder;
import com.hbm.dim.extraterrestrial.biome.deco.DecoClay;
import com.hbm.dim.extraterrestrial.biome.deco.DecoFlowersRTG;
import com.hbm.dim.extraterrestrial.biome.deco.DecoGeysir;
import com.hbm.dim.extraterrestrial.biome.deco.DecoGrass;
import com.hbm.dim.extraterrestrial.biome.deco.DecoJungleGrassVines;
import com.hbm.dim.extraterrestrial.biome.deco.DecoLargeFernDoubleTallgrass;
import com.hbm.dim.extraterrestrial.biome.deco.DecoMelon;
import com.hbm.dim.extraterrestrial.biome.deco.DecoMushrooms;
import com.hbm.dim.extraterrestrial.biome.deco.DecoNTMReed;
import com.hbm.dim.extraterrestrial.biome.deco.DecoPodzolMushrooms;
import com.hbm.dim.extraterrestrial.biome.deco.DecoPond;
import com.hbm.dim.extraterrestrial.biome.deco.DecoReed;
import com.hbm.dim.extraterrestrial.biome.deco.DecoScatter;
import com.hbm.dim.extraterrestrial.biome.deco.DecoSeaFlora;
import com.hbm.dim.extraterrestrial.biome.deco.DecoShrub;
import com.hbm.dim.extraterrestrial.biome.deco.DecoTree;
import com.hbm.dim.extraterrestrial.hollows.GravHollows;
import com.hbm.dim.extraterrestrial.surface.SurfaceExtraterrestrialBase;
import com.hbm.dim.extraterrestrial.surface.SurfaceExtraterrestrialGeneric;
import com.hbm.dim.extraterrestrial.surface.SurfaceExtraterrestrialGrassland;
import com.hbm.dim.extraterrestrial.surface.SurfaceExtraterrestrialGrasslandMix1;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialBase;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialBeach;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialLonelyMountain;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialMarsh;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialMountainSpikes;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialOcean;
import com.hbm.dim.extraterrestrial.terrain.TerrainExtraterrestrialRollingHills;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenBigLilypad;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenHibiscus;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenNTMFlower;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenNTMTallPlant;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenPhosphorVine;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTG;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGCeibaPentandra;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGCeibaRosea;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGCocosNucifera;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGPiceaSitchensis;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGPinusPonderosa;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGRhizophoraMucronata;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTGSalixMyrtilloides;

// Grav: humid jungle ocean world. Grass/foliage tints vary per biome so it isn't one flat colour.
public abstract class BiomeGenBaseGrav extends BiomeGenBaseExtraterrestrial {

	public static final int WATER_OCEAN = 0x24A344;
	public static final int WATER_LAND = 0x35F264;

	// Primordial Caves palette: flat grass and foliage under a warm orange haze.
	public static final int HOLLOWS_GRASS_COLOR = 0xB3D600;
	public static final int HOLLOWS_FOLIAGE_COLOR = 0xA1C442;
	public static final int HOLLOWS_FOG_COLOR = 0xF2D860;
	public static final int HOLLOWS_SKY_COLOR = 0xF1C973;

	public static final BiomeGenBase gravOcean = new Ocean(SpaceConfig.gravOceanBiome);
	public static final BiomeGenBase gravGrove = new Grove(SpaceConfig.gravGroveBiome);
	public static final BiomeGenBase gravSpikes = new Spikes(SpaceConfig.gravSpikesBiome);
	public static final BiomeGenBase gravMountains = new Mountains(SpaceConfig.gravMountainsBiome);
	public static final BiomeGenBase gravBeach = new Beach(SpaceConfig.gravBeachBiome);
	public static final BiomeGenBase gravBoulderShore = new BoulderShore(SpaceConfig.gravBoulderShoreBiome);
	public static final BiomeGenBase gravMarsh = new Marsh(SpaceConfig.gravMarshBiome);
	public static final BiomeGenBase gravHighland = new Highland(SpaceConfig.gravHighlandBiome);

	protected int grassColor = 0x74B063;
	protected int foliageColor = 0x66A257;

	public BiomeGenBaseGrav(int id, TerrainExtraterrestrialBase terrain, SurfaceExtraterrestrialBase surface, String name) {
		super(id, terrain, surface);
		this.setBiomeName(name);
		this.setTemperatureRainfall(0.95F, 0.9F);
		this.waterColorMultiplier = WATER_LAND;

		this.theBiomeDecorator = new BiomeDecoratorCelestial();

		this.topBlock = ModBlocks.grav_grass;
		this.fillerBlock = Blocks.dirt;

		this.lakeInterval = 560.0f;
		this.lakeShoreLevel = 0.20f;
		this.lakeWaterLevel = 0.16f;
		this.lakeDepressionLevel = 0.38f;

		addClay(1f, 8);
	}

	@Override
	public int getBiomeGrassColor(int x, int y, int z) {
		if (y <= GravHollows.COLOR_TOP) return HOLLOWS_GRASS_COLOR;
		return grassColor;
	}

	@Override
	public int getBiomeFoliageColor(int x, int y, int z) {
		if (y <= GravHollows.COLOR_TOP) return HOLLOWS_FOLIAGE_COLOR;
		return foliageColor;
	}

	// Crown carries the trunk range: left at DecoTree's default the canopy sits on the ground and the
	// roots are the only tall part of the tree.
	protected void addTrees(float density, TreeRTG... species) {
		for (TreeRTG tree : species) addTree(tree, density, tree.minTrunkSize, tree.maxTrunkSize,
			GravLevels.offset(62), GravLevels.offset(130));
	}

	/** As addTrees, but planting into the shallows; DecoTree's default minY exists to prevent that. */
	protected void addWaterTrees(float density, TreeRTG... species) {
		for (TreeRTG tree : species) addTree(tree, density, tree.minTrunkSize, tree.maxTrunkSize,
			GravLevels.offset(58), GravLevels.offset(63));
	}

	/** As addTrees, but with an explicit crown range, which conifers need to grow a canopy at all. */
	protected void addTallTrees(float density, int minCrown, int maxCrown, TreeRTG... species) {
		for (TreeRTG tree : species) addTree(tree, density, minCrown, maxCrown,
			GravLevels.offset(62), GravLevels.offset(130));
	}

	private void addTree(TreeRTG tree, float density, int minCrown, int maxCrown, int minY, int maxY) {
		DecoTree deco = new DecoTree(tree);
		deco.strengthFactorForLoops = density;
		deco.treeConditionChance = 3;
		deco.minCrownSize = minCrown;
		deco.maxCrownSize = maxCrown;
		deco.minY = minY;
		deco.maxY = maxY;
		this.addDeco(deco);
	}

	/** Vanilla 2x2 mega spruce; sizes itself and lays its own podzol patch. */
	protected void addMegaSpruce(float density, int chance) {
		DecoTree deco = new DecoTree(new WorldGenMegaPineTree(false, true));
		deco.strengthFactorForLoops = density;
		deco.treeConditionChance = chance;
		deco.maxY = GravLevels.offset(130);
		this.addDeco(deco);
	}

	protected void addMushrooms(float strength, int chance) {
		DecoMushrooms shrooms = new DecoMushrooms();
		shrooms.strengthFactor = strength;
		shrooms.chance = chance;
		shrooms.maxY = GravLevels.offset(130);
		this.addDeco(shrooms);
	}

	/** Brown and red mushrooms, but only on the podzol patches; chance is a 1-in-N rarity per attempt. */
	protected void addPodzolMushrooms(float strength, int chance) {
		this.addDeco(new DecoPodzolMushrooms(strength, chance));
	}

	// Accessors rather than constants: the biomes above are built during static init, so field order would matter.
	protected static Block stem() {
		return ModBlocks.extraterrestrial_stem;
	}

	protected static Block leaves() {
		return ModBlocks.extraterrestrial_leaves;
	}

	protected TreeRTG tree(TreeRTG tree, Block log, byte logMeta, Block leaves, byte leavesMeta, int minTrunk,
		int maxTrunk) {
		tree.logBlock = log;
		tree.logMeta = logMeta;

		// Extraterrestrial roots glow; the vanilla-wood species' don't.
		if (log == stem()) {
			tree.rootLogBlock = ModBlocks.extraterrestrial_glowing_stem;
		}

		tree.leavesBlock = leaves;
		tree.leavesMeta = leavesMeta;
		tree.minTrunkSize = minTrunk;
		tree.maxTrunkSize = maxTrunk;
		return tree;
	}

	protected void addVinesAndUndergrowth(float grassStrength) {
		addVinesAndUndergrowth(grassStrength, 0, 0, 1);
	}

	protected void addVinesAndUndergrowth(float grassStrength, int minHang, int maxHang, int hangChance) {
		this.addDeco(new DecoJungleGrassVines(minHang, maxHang, hangChance));

		DecoGrass grass = new DecoGrass();
		grass.maxY = GravLevels.offset(128);
		grass.strengthFactor = grassStrength;
		this.addDeco(grass);

		DecoFlowersRTG flowers = new DecoFlowersRTG();
		flowers.strengthFactor = grassStrength * 0.5f;
		flowers.maxY = GravLevels.offset(128);
		this.addDeco(flowers);
	}

	protected void addFerns(float strength) {
		DecoLargeFernDoubleTallgrass ferns = new DecoLargeFernDoubleTallgrass();
		ferns.strengthFactor = strength;
		ferns.maxY = GravLevels.offset(130);
		this.addDeco(ferns);
	}

	/** Low bushes, ferns and melon patches; melonChance is a 1-in-N rarity per chunk. */
	protected void addGroveFloor(float bushStrength, int melonChance, float fernStrength) {
		addFerns(fernStrength);

		DecoShrub bushes = new DecoShrub();
		bushes.logBlock = stem();
		bushes.logMeta = (byte) 0;
		bushes.leavesBlock = leaves();
		bushes.leavesMeta = (byte) 0;
		bushes.minSize = 2;
		bushes.maxSize = 3;
		bushes.strengthFactor = bushStrength;
		bushes.maxY = GravLevels.offset(130);
		this.addDeco(bushes);

		DecoMelon melons = new DecoMelon();
		melons.chance = melonChance;
		melons.maxY = GravLevels.offset(130);
		this.addDeco(melons);
	}

	/** A patch of one NTM flower; chance is a 1-in-N rarity per attempt. */
	protected void addNTMFlower(EnumFlowerType type, float strength, int chance) {
		this.addDeco(new DecoScatter(new WorldGenNTMFlower(ModBlocks.plant_flower, type.ordinal()), FLOWERS, strength,
			chance, GravLevels.offset(63), GravLevels.offset(130)));
	}

	/** As addNTMFlower, for the two-block plants. */
	protected void addNTMTallPlant(EnumTallFlower type, float strength, int chance) {
		this.addDeco(new DecoScatter(new WorldGenNTMTallPlant(ModBlocks.plant_tall, type.ordinal()), FLOWERS,
			strength, chance, GravLevels.offset(63), GravLevels.offset(130)));
	}

	/** Mixed-colour hibiscus patches. */
	protected void addHibiscus(float strength, int chance) {
		this.addDeco(new DecoScatter(new WorldGenHibiscus(), FLOWERS, strength, chance, GravLevels.offset(63), GravLevels.offset(130)));
	}

	/** Big lily pads, as 2x2 clusters on standing water. Add after whatever creates that water. */
	protected void addBigLilypads(float strength, int chance) {
		this.addDeco(new DecoScatter(new WorldGenBigLilypad(), LILYPAD, strength, chance, 0, GravLevels.offset(128)));
	}

	/** NTM reeds, one block tall, fringing water big enough to have a middle. Puddles stay clear. */
	protected void addNTMReeds(float strength, int shoreRadius, int minOpenWater) {
		this.addDeco(new DecoNTMReed(strength, shoreRadius, minOpenWater));
	}

	/** Glowing vines trailing from canopies. Must be added after the trees that carry them. */
	protected void addPhosphorVines(float strength, int chance, int minLength, int maxLength) {
		// TREE event, so it decorates after the trees exist: the vines need leaves overhead to anchor to.
		this.addDeco(new DecoScatter(new WorldGenPhosphorVine(minLength, maxLength, 16), TREE, strength, chance,
			GravLevels.offset(63), GravLevels.offset(130)));
	}

	/** Clay circles in river, lake and shore beds; chance is a 1-in-N rarity per attempt. */
	protected void addClay(float strength, int chance) {
		DecoClay clay = new DecoClay();
		clay.strengthFactor = strength;
		clay.chance = chance;
		this.addDeco(clay);
	}

	protected void addSeaFlora(int plants, int corals) {
		DecoSeaFlora flora = new DecoSeaFlora();
		flora.plantLoops = plants;
		flora.coralLoops = corals;
		this.addDeco(flora);
	}

	/** Steam vents on cyan-clay mineral mounds. Mountain biomes only. */
	protected void addGeysirs(float strength, int chance, int minY) {
		DecoGeysir geysir = new DecoGeysir();
		geysir.strengthFactor = strength;
		geysir.chance = chance;
		geysir.minY = minY;
		this.addDeco(geysir);
	}

	protected void addShoreBoulders(float strength, int chance) {
		addBoulders(Blocks.cobblestone, Blocks.mossy_cobblestone, 3, strength, chance,
			GravLevels.offset(58), GravLevels.offset(90));
	}

	/** Mossy erratics scattered through forest floor; chance is a 1-in-N rarity per attempt. */
	protected void addMossyBoulders(float strength, int chance) {
		addBoulders(Blocks.mossy_cobblestone, Blocks.cobblestone, 4, strength, chance,
			GravLevels.offset(64), GravLevels.offset(130));
	}

	private void addBoulders(Block block, Block alt, int altChance, float strength, int chance, int minY, int maxY) {
		DecoBoulder boulder = new DecoBoulder(block, alt, altChance);
		boulder.boulderSize = 1;
		boulder.strengthFactor = strength;
		boulder.chance = chance;
		boulder.minY = minY;
		boulder.maxY = maxY;
		this.addDeco(boulder);
	}

	private static class Ocean extends BiomeGenBaseGrav {
		Ocean(int id) {
			super(id, new TerrainExtraterrestrialOcean(),
				new SurfaceExtraterrestrialGeneric(Blocks.sand, Blocks.sand),
				"Grav Ocean");
			this.waterColorMultiplier = WATER_OCEAN;
			this.rootHeight = -1.0F;
			this.heightVariation = 0.1F;
			this.topBlock = Blocks.sand;
			this.fillerBlock = Blocks.sand;
			this.noLakes = true;
			this.noFloatingIslands = true;
			addSeaFlora(28, 10);
		}
	}

	private static class Beach extends BiomeGenBaseGrav {
		Beach(int id) {
			super(id, new TerrainExtraterrestrialBeach(),
				new SurfaceExtraterrestrialGeneric(Blocks.sand, Blocks.sand),
				"Grav Shore");
			this.waterColorMultiplier = WATER_OCEAN;
			this.rootHeight = 0.0F;
			this.heightVariation = 0.05F;
			this.topBlock = Blocks.sand;
			this.fillerBlock = Blocks.sand;
			this.grassColor = 0x9CBE84;
			this.foliageColor = 0x8CB075;
			this.noLakes = true;
			addSeaFlora(20, 16);
			addTrees(0.6f, tree(new TreeRTGCocosNucifera(), Blocks.log, (byte) 3, Blocks.leaves, (byte) 3, 7, 12));
		}
	}

	private static class BoulderShore extends BiomeGenBaseGrav {
		BoulderShore(int id) {
			super(id, new TerrainExtraterrestrialBeach(),
				new SurfaceExtraterrestrialGrassland(Blocks.gravel, Blocks.gravel,
					Blocks.stone, Blocks.cobblestone),
				"Grav Boulder Shore");
			this.waterColorMultiplier = WATER_OCEAN;
			this.rootHeight = 0.0F;
			this.heightVariation = 0.1F;
			this.topBlock = Blocks.gravel;
			this.fillerBlock = Blocks.gravel;
			this.grassColor = 0x8FAE7C;
			this.foliageColor = 0x7FA06C;
			this.noLakes = true;
			addSeaFlora(16, 6);
			addShoreBoulders(4f, 1);
			addVinesAndUndergrowth(3f);
		}
	}

	private static class Grove extends BiomeGenBaseGrav {
		Grove(int id) {
			super(id, new TerrainExtraterrestrialRollingHills(70f, 50f),
				new SurfaceExtraterrestrialGrassland(ModBlocks.grav_grass, Blocks.dirt,
					Blocks.stone, Blocks.cobblestone),
				"Grav Grove");
			this.rootHeight = 0.4F;
			this.heightVariation = 0.3F;
			addTrees(2.5f,
				tree(new TreeRTGCeibaPentandra(), stem(), (byte) 0, leaves(), (byte) 0, 9, 16),
				tree(new TreeRTGCeibaRosea(), stem(), (byte) 0, leaves(), (byte) 0, 8, 14),
				tree(new TreeRTGRhizophoraMucronata(), stem(), (byte) 0, leaves(), (byte) 0, 6, 11));
			addWaterTrees(0.8f,
				tree(new TreeRTGRhizophoraMucronata(), stem(), (byte) 0, leaves(), (byte) 0, 6, 11));
			addVinesAndUndergrowth(12f, 3, 9, 6);
			addGroveFloor(4f, 40, 6f);
			addMossyBoulders(1f, 16);
			addPhosphorVines(3f, 2, 2, 7);
			addNTMFlower(EnumFlowerType.FOXGLOVE, 2f, 2);
			addNTMFlower(EnumFlowerType.NIGHTSHADE, 1.5f, 3);
			addHibiscus(2.5f, 2);

			DecoPond puddles = new DecoPond();
			puddles.chunksPerPond = 4;
			this.addDeco(puddles);

			// After the ponds: the reeds and pads need that standing water to already be there.
			addNTMReeds(1.8f, 1, 14);
			addBigLilypads(3f, 8);
		}
	}

	private static class Marsh extends BiomeGenBaseGrav {
		Marsh(int id) {
			super(id, new TerrainExtraterrestrialMarsh(),
				new SurfaceExtraterrestrialGrassland(ModBlocks.grav_grass, Blocks.dirt,
					Blocks.stone, Blocks.cobblestone),
				"Grav Marshland");
			this.rootHeight = 0.0F;
			this.heightVariation = 0.08F;
			this.grassColor = 0x7A9A6B;
			this.foliageColor = 0x6E8F5F;
			this.lakeInterval = 420.0f;
			this.lakeDepressionLevel = 0.45f;
			addTrees(1.0f,
				tree(new TreeRTGSalixMyrtilloides(), stem(), (byte) 0, leaves(), (byte) 0, 5, 9));
			addVinesAndUndergrowth(10f);

			this.addDeco(new DecoReed());

			DecoPond pond = new DecoPond();
			pond.chunksPerPond = 6;
			this.addDeco(pond);
		}
	}

	private static class Highland extends BiomeGenBaseGrav {
		Highland(int id) {
			super(id, new TerrainExtraterrestrialRollingHills(74f, 70f),
				// Podzol clearings under the conifers, as patches rather than a uniform grass sheet.
				new SurfaceExtraterrestrialGrasslandMix1(ModBlocks.grav_grass, Blocks.dirt,
					Blocks.dirt, (byte) 2, Blocks.stone, Blocks.cobblestone, 14f, 0.22f),
				"Grav Highland");
			this.setTemperatureRainfall(0.6F, 0.6F);
			this.rootHeight = 0.6F;
			this.heightVariation = 0.4F;
			this.grassColor = 0x8FAE7C;
			this.foliageColor = 0x7FA06C;
			addTallTrees(1.0f, 14, 22,
				tree(new TreeRTGPiceaSitchensis(), Blocks.log, (byte) 1, Blocks.leaves, (byte) 1, 14, 22));
			addMegaSpruce(0.8f, 2);
			addMushrooms(2.5f, 3);
			addPodzolMushrooms(2f, 4);
			addFerns(5f);
			addVinesAndUndergrowth(6f);
			addShoreBoulders(1.5f, 4);
			addNTMTallPlant(EnumTallFlower.WEED, 1.5f, 3);
			addNTMFlower(EnumFlowerType.WEED, 1f, 4);
			addNTMFlower(EnumFlowerType.TOBACCO, 2f, 2);
			addGeysirs(1f, 40, GravLevels.offset(80)); // Rarest here; the highland sits lowest of the three.
		}
	}

	private static class Spikes extends BiomeGenBaseGrav {
		Spikes(int id) {
			super(id, new TerrainExtraterrestrialMountainSpikes(),
				new SurfaceExtraterrestrialGrassland(ModBlocks.grav_grass, Blocks.stone,
					Blocks.stone, Blocks.cobblestone),
				"Grav Spires");
			this.rootHeight = 0.8F;
			this.heightVariation = 0.6F;
			this.grassColor = 0x86A177;
			this.foliageColor = 0x789468;
			addTrees(0.5f,
				tree(new TreeRTGPinusPonderosa(), Blocks.log, (byte) 1, Blocks.leaves, (byte) 1, 8, 14));
			addVinesAndUndergrowth(4f);
			addShoreBoulders(3f, 2);
			addGeysirs(1.5f, 24, GravLevels.offset(90));
		}
	}

	private static class Mountains extends BiomeGenBaseGrav {
		Mountains(int id) {
			super(id, new TerrainExtraterrestrialLonelyMountain(240f, 260f, 90f),
				new SurfaceExtraterrestrialGrassland(ModBlocks.grav_grass, Blocks.stone,
					Blocks.stone, Blocks.cobblestone),
				"Grav Highpeaks");
			this.rootHeight = 1.5F;
			this.heightVariation = 0.8F;
			this.grassColor = 0x86A177;
			this.foliageColor = 0x789468;
			addTrees(0.6f,
				tree(new TreeRTGPiceaSitchensis(), Blocks.log, (byte) 1, Blocks.leaves, (byte) 1, 8, 15),
				tree(new TreeRTGPinusPonderosa(), Blocks.log, (byte) 1, Blocks.leaves, (byte) 1, 9, 16));
			addVinesAndUndergrowth(3f);
			addShoreBoulders(3f, 2);
			addGeysirs(2f, 18, GravLevels.offset(95)); // Densest on the high peaks.
		}
	}
}
