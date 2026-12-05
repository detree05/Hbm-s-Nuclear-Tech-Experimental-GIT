package com.hbm.dim.extraterrestrial;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockVine;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.IChunkProvider;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.WorldConfig;
import com.hbm.dim.ChunkProviderCelestial;
import com.hbm.dim.extraterrestrial.biome.BiomeGenBaseExtraterrestrial;
import com.hbm.dim.extraterrestrial.hollows.GravHollows;
import com.hbm.dim.extraterrestrial.hollows.GravHollowsDecorator;
import com.hbm.dim.extraterrestrial.worldgen.WorldGenFloatingIsland;
import com.hbm.dim.mapgen.MapGenVanillaCaves;
import com.hbm.dim.mapgen.MapgenRavineButBased;
import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.SimplexCellularNoise;
import com.hbm.dim.noise.SimplexOctave;
import com.hbm.world.feature.BedrockOre;
import com.hbm.world.generator.DungeonToolbox;
import com.hbm.world.gen.terrain.MapGenBedrockOil;
import com.hbm.world.gen.terrain.MapGenBubble;

// Heightmap terrain from the ported RTG terrain classes: one height per column. Unlike
// ChunkProviderCelestial's 3D density field this cannot produce floating blocks or overhangs.
public class ChunkProviderExtraterrestrial extends ChunkProviderCelestial {

	private static final float RIVER_SEPARATION = 420f;
	private static final float LARGE_BEND = 100f;
	private static final float MEDIUM_BEND = 40f;
	private static final float SMALL_BEND = 15f;

	private static final int BLEND_RADIUS = 6;

	// peaks compress between these rather than flat-topping
	private static final float SOFT_CAP = 205f;
	private static final float HARD_CAP = 254f;

	private final OpenSimplexNoise simplexNoise;
	private final SimplexCellularNoise cellNoise;
	private final GravHollows hollows;
	private final GravHollowsDecorator hollowsDecorator = new GravHollowsDecorator();

	private final float[] heightCache = new float[256];

	private final BiomeGenBaseExtraterrestrial[] blendBiomes = new BiomeGenBaseExtraterrestrial[16];
	private final float[] blendWeights = new float[16];

	// 1-in-N 128-block regions get an island site.
	private static final int ISLAND_CHANCE = 7;
	// Half-extent of the widest possible island cluster, plus a chunk's own half-width.
	private static final int ISLAND_SITE_REACH = 80;
	private static final int ISLAND_MAX_Y = 240;

	// Centre first, then the ring that has to be land too; see islandHost.
	private static final int[] ISLAND_PROBE_X = { 0, 24, -24, 0, 0 };
	private static final int[] ISLAND_PROBE_Z = { 0, 0, 0, 24, -24 };

	private final BiomeGenBase[] biomeProbe = new BiomeGenBase[1];

	private final MapGenVanillaCaves caves = new MapGenVanillaCaves(Blocks.stone);
	private final MapgenRavineButBased ravines = new MapgenRavineButBased();

	private final MapGenBubble oil = new MapGenBubble(WorldConfig.oilSpawn);
	private final MapGenBedrockOil bedrockOil = new MapGenBedrockOil(WorldConfig.bedrockOilSpawn);

	public ChunkProviderExtraterrestrial(World world, long seed) {
		super(world, seed);
		this.simplexNoise = new OpenSimplexNoise(seed);
		this.cellNoise = new SimplexCellularNoise(seed);
		this.hollows = new GravHollows(seed, this.simplexNoise);
		this.stoneBlock = Blocks.stone;
		this.seaBlock = Blocks.water;
		this.seaLevel = GravLevels.SEA_LEVEL;

		// width is a squared radius in normalized space; 1.0 is vanilla.
		ravines.yMin = 100;
		ravines.waterLevel = GravLevels.SEA_LEVEL - 1;
		ravines.frequency = 45;
		ravines.strataFreq = 3;
		ravines.strataScale = 3.0F;
		ravines.width = 4.0D;
		ravines.taper = 6.0D;
		ravines.height = 3.0D;
		ravines.allowUnderwater = true;

		oil.block = ModBlocks.ore_oil;
		oil.replace = Blocks.stone;
		oil.setSize(8, 16);

		bedrockOil.replace = Blocks.stone;
	}

	// 1 = no river, approaching 0 along a channel -- what rNoise/erodedNoise expect.
	private float getRiverStrength(int x, int z) {
		SimplexOctave.Disk jitter = new SimplexOctave.Disk();
		simplexNoise.riverJitter()
			.evaluateNoise((float) x / 240.0, (float) z / 240.0, jitter);
		double pX = x + jitter.deltax() * LARGE_BEND;
		double pZ = z + jitter.deltay() * LARGE_BEND;

		simplexNoise.mountain()
			.evaluateNoise((float) x / 80.0, (float) z / 80.0, jitter);
		pX += jitter.deltax() * MEDIUM_BEND;
		pZ += jitter.deltay() * MEDIUM_BEND;

		simplexNoise.octave(4)
			.evaluateNoise((float) x / 30.0, (float) z / 30.0, jitter);
		pX += jitter.deltax() * SMALL_BEND;
		pZ += jitter.deltay() * SMALL_BEND;

		double[] results = cellNoise.eval((float) pX / RIVER_SEPARATION, (float) pZ / RIVER_SEPARATION);

		float edge = (float) ((results[1] - results[0]) / results[1]);
		return edge < 0f ? 0f : (edge > 1f ? 1f : edge);
	}

	// Weighted blend of every nearby biome's terrain; each share is passed as 'border'. Without this
	// a biome boundary becomes a sheer cliff.
	private float blendedHeight(BiomeGenBase[] padded, int stride, int x, int z, int worldX, int worldZ, float river) {
		int count = 0;
		float total = 0f;

		for (int dz = -BLEND_RADIUS; dz <= BLEND_RADIUS; dz++) {
			for (int dx = -BLEND_RADIUS; dx <= BLEND_RADIUS; dx++) {
				int dist2 = dx * dx + dz * dz;
				if (dist2 > BLEND_RADIUS * BLEND_RADIUS) continue;

				BiomeGenBase biome = padded[(z + BLEND_RADIUS + dz) * stride + (x + BLEND_RADIUS + dx)];
				if (!(biome instanceof BiomeGenBaseExtraterrestrial)) continue;

				float weight = 1f - (float) Math.sqrt(dist2) / (BLEND_RADIUS + 1f);
				weight *= weight;

				int slot = -1;
				for (int i = 0; i < count; i++) {
					if (blendBiomes[i] == biome) {
						slot = i;
						break;
					}
				}
				if (slot < 0) {
					if (count == blendBiomes.length) continue;
					slot = count++;
					blendBiomes[slot] = (BiomeGenBaseExtraterrestrial) biome;
					blendWeights[slot] = 0f;
				}

				blendWeights[slot] += weight;
				total += weight;
			}
		}

		if (count == 0 || total <= 0f) return seaLevel;

		float height = 0f;
		for (int i = 0; i < count; i++) {
			float share = blendWeights[i] / total;
			height += share * blendBiomes[i].rNoise(simplexNoise, cellNoise, worldX, worldZ, share, river);
		}

		// Terrain formulas still work in the old world, so lift everything before compressing peaks.
		height += GravLevels.OFFSET;

		// Asymptotic, so overshooting peaks compress instead of flat-topping at the build limit.
		if (height > SOFT_CAP) {
			float room = HARD_CAP - SOFT_CAP;
			height = SOFT_CAP + room * (1f - (float) Math.exp(-(height - SOFT_CAP) / room));
		}
		return height;
	}

	@Override
	protected void generateBlocks(int chunkX, int chunkZ, Block[] blocks) {
		int stride = 16 + BLEND_RADIUS * 2;
		BiomeGenBase[] padded = worldObj.getWorldChunkManager()
			.loadBlockGeneratorData(null, chunkX * 16 - BLEND_RADIUS, chunkZ * 16 - BLEND_RADIUS, stride, stride);

		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				int worldX = chunkX * 16 + x;
				int worldZ = chunkZ * 16 + z;

				float river = getRiverStrength(worldX, worldZ);

				float height = blendedHeight(padded, stride, x, z, worldX, worldZ, river);

				heightCache[x * 16 + z] = height;
				int intHeight = (int) height;

				for (int y = 0; y < 256; y++) {
					Block block;
					if (y <= intHeight) {
						block = stoneBlock;
					} else if (y < seaLevel) {
						block = seaBlock;
					} else {
						block = Blocks.air;
					}
					blocks[x << 12 | z << 8 | y] = block;
				}
			}
		}
	}

	// Terrain heights for the hollows' roof-safety pass. The 16x16 core is already in heightCache;
	// only the four-column border has to be evaluated here. The biome array is widened by the usual
	// blending radius so the border uses the same blendedHeight as the surface.
	private float[] generateHollowHeights(int chunkX, int chunkZ) {
		int size = GravHollows.PADDED_SIZE;
		int stride = size + BLEND_RADIUS * 2;
		int originX = chunkX * 16 - GravHollows.PADDING - BLEND_RADIUS;
		int originZ = chunkZ * 16 - GravHollows.PADDING - BLEND_RADIUS;

		BiomeGenBase[] padded = worldObj.getWorldChunkManager()
			.loadBlockGeneratorData(null, originX, originZ, stride, stride);

		float[] heights = new float[size * size];

		for (int pz = 0; pz < size; pz++) {
			for (int px = 0; px < size; px++) {
				int x = px - GravHollows.PADDING;
				int z = pz - GravHollows.PADDING;

				if (x >= 0 && x < 16 && z >= 0 && z < 16) {
					heights[px * size + pz] = heightCache[x * 16 + z];
					continue;
				}

				int worldX = chunkX * 16 + x;
				int worldZ = chunkZ * 16 + z;
				float river = getRiverStrength(worldX, worldZ);
				heights[px * size + pz] = blendedHeight(padded, stride, px, pz, worldX, worldZ, river);
			}
		}

		return heights;
	}

	@Override
	protected void replaceBlocksForBiome(int chunkX, int chunkZ, Block[] blocks, byte[] metas, BiomeGenBase[] biomes) {
		Random rand = new Random(chunkX * 341873128712L + chunkZ * 132897987541L);

		// Vanilla buffer indexes (x*16+z); ported RTG surfaces index (localY*16+localX). We pass
		// localX=z, localY=x (heightCache is laid out the same way) so the surface writes the vanilla slot.

		int stride = blocks.length / 256;

		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				BiomeGenBase biome = biomes[z * 16 + x];
				int worldX = chunkX * 16 + x;
				int worldZ = chunkZ * 16 + z;

				if (biome instanceof BiomeGenBaseExtraterrestrial) {
					((BiomeGenBaseExtraterrestrial) biome).rReplace(blocks, metas, worldX, worldZ, z, x, rand, simplexNoise,
						heightCache);
				} else {
					biome.genTerrainBlocks(worldObj, rand, blocks, metas, worldX, worldZ, 0.0D);
				}

				// RTG surfaces only paint the top layers, so the world floor would stay stone.
				// Lay the bedrock ourselves, matching the ragged 0..4 layer other planets use.
				int column = (z * 16 + x) * stride;
				int bedrockTop = rand.nextInt(5);
				for (int y = 0; y <= bedrockTop; y++) {
					blocks[column + y] = Blocks.bedrock;
					metas[column + y] = 0;
				}

				paintShore(blocks, metas, x, z, worldX, worldZ);
				paintCliffs(blocks, metas, x, z, worldX, worldZ);
			}
		}
	}

	@Override
	public BlockMetaBuffer getChunkPrimer(int chunkX, int chunkZ) {
		BlockMetaBuffer buffer = new BlockMetaBuffer();
		generateBlocks(chunkX, chunkZ, buffer.blocks);
		biomesForGeneration = worldObj.getWorldChunkManager()
			.loadBlockGeneratorData(biomesForGeneration, chunkX * 16, chunkZ * 16, 16, 16);
		replaceBlocksForBiome(chunkX, chunkZ, buffer.blocks, buffer.metas, biomesForGeneration);

		// Carve before oil, or bubbles end up hanging open in cave ceilings.
		caves.func_151539_a(this, worldObj, chunkX, chunkZ, buffer.blocks);
		ravines.func_151539_a(this, worldObj, chunkX, chunkZ, buffer.blocks);

		// After the surface caves and ravines so the tier can be sealed from below, but before the
		// oil bubbles, which must stay enclosed in the rock.
		float[] hollowHeights = generateHollowHeights(chunkX, chunkZ);
		hollows.carve(chunkX, chunkZ, buffer.blocks, buffer.metas, hollowHeights, seaLevel);

		// Both run after the biome pass -- bedrock oil replaces the bedrock layer laid down there.
		oil.setMetas(buffer.metas);
		bedrockOil.setMetas(buffer.metas);
		oil.func_151539_a(this, worldObj, chunkX, chunkZ, buffer.blocks);
		bedrockOil.func_151539_a(this, worldObj, chunkX, chunkZ, buffer.blocks);

		// Last, so nothing carves or replaces its way back into them.
		generateFloatingIslands(chunkX, chunkZ, buffer.blocks, buffer.metas);

		return buffer;
	}

	// The hollows are not a 2D biome, so their decoration cannot come from BiomeGenBase. Run it on the
	// same seeded rand right after the surface pass has taken its share.
	@Override
	public void populate(IChunkProvider provider, int x, int z) {
		super.populate(provider, x, z);
		BedrockOre.generateAuto(worldObj, rand, x * 16, z * 16);
		hollowsDecorator.decorate(worldObj, rand, x, z);
		removeFloatingVines(x, z);
		generateTravertineOres(x * 16 + 8, z * 16 + 8);
		// Vanilla's first light pass gives up near unloaded neighbours; retry it later instead of every tick.
		DeferredChunkLight.afterPopulate(worldObj, x, z);
	}

	// Vines are placed without neighbour updates, and later decorators (ponds, boulders, reeds...) can remove
	// whatever they hang on. Sweep top-down so a whole unsupported hanging column goes in one pass. The area is
	// the decoration reach (+8..+24) plus spill-over, kept clear of the unloaded chunks past x+1 / z+1. Reuses
	// BlockVine's own neighbour check rather than duplicating its support rule.
	private void removeFloatingVines(int chunkX, int chunkZ) {
		int minX = chunkX * 16 + 4;
		int minZ = chunkZ * 16 + 4;

		for(int y = GravLevels.offset(128); y >= GravLevels.offset(54); y--) {
			for(int x = minX; x < minX + 24; x++) {
				for(int z = minZ; z < minZ + 24; z++) {
					Block block = worldObj.getBlock(x, y, z);
					if(block instanceof BlockVine) block.onNeighborBlockChange(worldObj, x, y, z, block);
				}
			}
		}
	}

	// The hollows repaint their rock from stone to travertine in the primer, so the overworld ores (vanilla
	// decorator, HbmWorldGen) never land there. Same veins and heights, retargeted at travertine. The +8 offset
	// keeps the veins inside the chunks populate may touch. The NTM vein numbers below must be kept in sync
	// with HbmWorldGen.generateSurface.
	private void generateTravertineOres(int x, int z) {
		Block rock = ModBlocks.grav_travertine;
		Block vanilla = ModBlocks.ore_travertine_vanilla;
		Block ntm = ModBlocks.ore_travertine_ntm;

		DungeonToolbox.generateOre(worldObj, rand, x, z, 20, 16, 0, 128, vanilla, 0, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, 20, 8, 0, 64, vanilla, 1, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, 2, 8, 0, 32, vanilla, 2, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, 8, 7, 0, 16, vanilla, 3, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, 1, 6, 0, 32, vanilla, 4, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, 1, 7, 0, 16, vanilla, 5, rock);

		if(!WorldConfig.overworldOre) return;

		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.uraniumSpawn, 5, 5, 20, ntm, 0, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.thoriumSpawn, 5, 5, 25, ntm, 1, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.titaniumSpawn, 6, 5, 30, ntm, 2, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.sulfurSpawn, 8, 5, 30, ntm, 3, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.aluminiumSpawn, 6, 5, 40, ntm, 4, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.copperSpawn, 6, 5, 45, ntm, 5, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.fluoriteSpawn, 4, 5, 45, ntm, 6, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.niterSpawn, 6, 5, 30, ntm, 7, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.tungstenSpawn, 8, 5, 30, ntm, 8, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.leadSpawn, 9, 5, 30, ntm, 9, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.berylliumSpawn, 4, 5, 30, ntm, 10, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.rareSpawn, 5, 5, 20, ntm, 11, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.ligniteSpawn, 24, 35, 25, ntm, 12, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.asbestosSpawn, 4, 16, 16, ntm, 13, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.cinnebarSpawn, 4, 8, 16, ntm, 14, rock);
		DungeonToolbox.generateOre(worldObj, rand, x, z, WorldConfig.cobaltSpawn, 4, 4, 8, ntm, 15, rock);
	}

	private void generateFloatingIslands(int chunkX, int chunkZ, Block[] blocks, byte[] metas) {
		// A site can overhang its own region, so sweep the neighbours or islands get clipped at the seams.
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				buildIslandSite(chunkX, chunkZ, (chunkX >> 3) + dx, (chunkZ >> 3) + dz, blocks, metas);
			}
		}
	}

	private void buildIslandSite(int chunkX, int chunkZ, int regionX, int regionZ, Block[] blocks, byte[] metas) {
		Random rand = new Random(
			worldObj.getSeed() ^ ((long) regionX * 738971239L + (long) regionZ * 1274126177L));

		if (rand.nextInt(ISLAND_CHANCE) != 0) return;

		int siteX = (regionX << 7) + rand.nextInt(128);
		int siteZ = (regionZ << 7) + rand.nextInt(128);

		if (Math.abs(chunkX * 16 + 8 - siteX) > ISLAND_SITE_REACH) return;
		if (Math.abs(chunkZ * 16 + 8 - siteZ) > ISLAND_SITE_REACH) return;

		BiomeGenBaseExtraterrestrial host = islandHost(siteX, siteZ);
		if (host == null) return;

		// Unblended, but a proxy is enough when the island clears it by dozens of blocks either way.
		float ground = host.rNoise(simplexNoise, cellNoise, siteX, siteZ, 1f, getRiverStrength(siteX, siteZ))
			+ GravLevels.OFFSET;

		int clearance = 25 + rand.nextInt(35);
		int count = 1 + rand.nextInt(3);

		for (int i = 0; i < count; i++) {
			int centerX = siteX + (i == 0 ? 0 : -30 + rand.nextInt(61));
			int centerZ = siteZ + (i == 0 ? 0 : -30 + rand.nextInt(61));
			float radius = i == 0 ? 13f + rand.nextInt(14) : 6f + rand.nextInt(8);

			// Hung off its own keel, so the big islands of a cluster ride higher than the small ones.
			int keel = (int) (radius * WorldGenFloatingIsland.KEEL_SCALE);
			int baseY = Math.min((int) ground + keel + clearance - 6 + rand.nextInt(13), ISLAND_MAX_Y);

			// Every island draws the same values first, so skipping one here leaves the sequence in step.
			float reach = radius * WorldGenFloatingIsland.EDGE_SCALE + 8f;
			if (Math.abs(chunkX * 16 + 8 - centerX) > reach) continue;
			if (Math.abs(chunkZ * 16 + 8 - centerZ) > reach) continue;

			WorldGenFloatingIsland.build(blocks, metas, chunkX, chunkZ, centerX, centerZ, baseY, radius,
				host.topBlock, host.fillerBlock, stoneBlock, simplexNoise);
		}
	}

	/** The biome under the site, or null if it or its surroundings are ocean -- islands never hang over open water. */
	private BiomeGenBaseExtraterrestrial islandHost(int x, int z) {
		BiomeGenBaseExtraterrestrial host = null;

		for (int i = 0; i < ISLAND_PROBE_X.length; i++) {
			BiomeGenBase biome = worldObj.getWorldChunkManager()
				.loadBlockGeneratorData(biomeProbe, x + ISLAND_PROBE_X[i], z + ISLAND_PROBE_Z[i], 1, 1)[0];

			if (!(biome instanceof BiomeGenBaseExtraterrestrial)) return null;
			if (((BiomeGenBaseExtraterrestrial) biome).noFloatingIslands) return null;

			if (i == 0) host = (BiomeGenBaseExtraterrestrial) biome;
		}

		return host;
	}


	private void paintShore(Block[] blocks, byte[] metas, int x, int z, int worldX, int worldZ) {
		// Float height avoids snapping to integer terrain steps; three octaves keep the edge organic.
		float height = heightCache[x * 16 + z];
		float band = (height - seaLevel)
			+ simplexNoise.noise2(worldX / 24f, worldZ / 24f) * 1.6f
			+ simplexNoise.noise2(worldX / 7f, worldZ / 7f) * 0.7f
			+ simplexNoise.noise2(worldX / 3f, worldZ / 3f) * 0.35f;

		if (band < -5f || band > 5.5f) return;

		Block surface;
		int depth;
		boolean gravelBand = false;
		if (band <= 1f) {
			surface = Blocks.sand;
			depth = 3;
		} else if (band <= 3f) {
			surface = Blocks.gravel;
			depth = 2;
			gravelBand = true;
		} else {
			if (simplexNoise.noise2(worldX / 9f, worldZ / 9f) < 0.15f) return;
			surface = Blocks.gravel;
			depth = 1;
		}

		int top = (int) height;
		for (int y = top; y > top - depth && y > 0; y--) {
			int index = x << 12 | z << 8 | y;
			Block current = blocks[index];
			if (current == Blocks.air || current == seaBlock) continue;
			blocks[index] = surface;
			metas[index] = 0;
		}

		// Cobble clumps so the gravel shelf isn't a bare expanse; noise-driven so they cluster.
		if (gravelBand && top + 1 < 255) {
			float clump = simplexNoise.noise2(worldX / 5.5f, worldZ / 5.5f);
			if (clump > 0.58f) {
				int lump = clump > 0.78f ? 2 : 1;
				for (int y = top + 1; y <= top + lump && y < 255; y++) {
					int index = x << 12 | z << 8 | y;
					if (blocks[index] != Blocks.air) break;
					blocks[index] = Blocks.cobblestone;
					metas[index] = 0;
				}
			}
		}
	}

	private void paintCliffs(Block[] blocks, byte[] metas, int x, int z, int worldX, int worldZ) {
		int top = (int) heightCache[x * 16 + z];
		if (top < seaLevel || top > 254) return;

		// Bare rock on top means the surface pass classified this column as cliff, not meadow.
		Block crown = blocks[x << 12 | z << 8 | top];
		if (crown != stoneBlock && crown != Blocks.cobblestone) return;

		int lowest = Math.max(1, top - 28);
		for (int y = top; y >= lowest; y--) {
			int index = x << 12 | z << 8 | y;
			Block current = blocks[index];
			if (current != stoneBlock && current != Blocks.cobblestone) continue;

			if (simplexNoise.noise2((worldX + worldZ) / 42f, y / 4.5f) > 0.42f) {
				blocks[index] = Blocks.stained_hardened_clay;
				metas[index] = 9;
			}
		}
	}
}
