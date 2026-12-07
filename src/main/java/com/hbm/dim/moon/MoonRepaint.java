package com.hbm.dim.moon;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.extraterrestrial.DeferredChunkLight;
import com.hbm.dim.trait.CBT_Terraform;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.SpawnerAnimals;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.gen.feature.WorldGenAbstractTree;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * Repaints already generated Mun chunks as terraforming progress grows. Since the terrestrial mask only
 * grows, each chunk stores the progress it was last repainted to, and only the columns that crossed the
 * line since then are changed. Only natural lunar blocks are touched, so player structures stay intact.
 */
public class MoonRepaint {

	private static final String NBT_KEY = "hbmTerraform";
	private static final String LAKE_NBT_KEY = "hbmTerraformLakes";
	private static final long BUDGET = 5000000L;

	private static final Map<Integer, Set<Long>> pending = new ConcurrentHashMap<Integer, Set<Long>>();
	private static final Map<Integer, Float> lastProgress = new ConcurrentHashMap<Integer, Float>();
	private static final Map<Integer, Float> lastWater = new ConcurrentHashMap<Integer, Float>();
	// Chunk identity equality. Never dropped on Unload: it fires before the unload save.
	private static final Map<Chunk, Float> marks = Collections.synchronizedMap(new WeakHashMap<Chunk, Float>());
	private static final Map<Chunk, Float> lakeMarks = Collections.synchronizedMap(new WeakHashMap<Chunk, Float>());

	@SubscribeEvent
	public void onChunkDataLoad(ChunkDataEvent.Load event) {
		if(event.world.isRemote || !isMoon(event.world)) return;

		NBTTagCompound level = event.getData().getCompoundTag("Level");
		marks.put(event.getChunk(), level.getFloat(NBT_KEY));
		lakeMarks.put(event.getChunk(), level.hasKey(LAKE_NBT_KEY) ? level.getFloat(LAKE_NBT_KEY) : -1.0F);
	}

	@SubscribeEvent
	public void onChunkDataSave(ChunkDataEvent.Save event) {
		if(event.world.isRemote || !isMoon(event.world)) return;

		Float mark = marks.get(event.getChunk());
		if(mark == null) return;

		NBTTagCompound level = event.getData().getCompoundTag("Level");
		level.setFloat(NBT_KEY, mark);
		level.setFloat(LAKE_NBT_KEY, lakeMarks.get(event.getChunk()));
	}

	@SubscribeEvent
	public void onChunkLoad(ChunkEvent.Load event) {
		World world = event.world;
		if(world.isRemote || !isMoon(world)) return;

		Chunk chunk = event.getChunk();
		float progress = CBT_Terraform.progressOf(world);
		float water = CBT_Terraform.waterOf(world);
		Float mark = marks.get(chunk);

		if(mark == null) {
			// Not read from disk, so it was just generated with the current progress and water already applied.
			// Lake mark first: a visible mark must never lack its lake mark.
			lakeMarks.put(chunk, water >= 1.0F ? progress : -1.0F);
			marks.put(chunk, progress);
			return;
		}

		if(needsRepaint(chunk, progress, water)) queue(world, chunk.xPosition, chunk.zPosition);
	}

	@SubscribeEvent
	public void onWorldUnload(WorldEvent.Unload event) {
		if(event.world.isRemote) return;

		int dim = event.world.provider.dimensionId;
		pending.remove(dim);
		lastProgress.remove(dim);
		lastWater.remove(dim);
	}

	@SubscribeEvent
	public void onWorldTick(TickEvent.WorldTickEvent event) {
		if(event.phase != TickEvent.Phase.END || event.side != Side.SERVER) return;

		WorldServer world = (WorldServer) event.world;
		if(!isMoon(world)) return;
		MoonTerraform terraform = ((WorldProviderMoon) world.provider).getTerraform();

		int dim = world.provider.dimensionId;
		float progress = CBT_Terraform.progressOf(world);
		float water = CBT_Terraform.waterOf(world);
		Float last = lastProgress.get(dim);
		Float lastWaterValue = lastWater.get(dim);
		lastProgress.put(dim, progress);
		lastWater.put(dim, water);

		boolean waterArrived = water >= 1.0F && (lastWaterValue == null || lastWaterValue < 1.0F);
		if(last != null && (progress > last || waterArrived)) queueLoaded(world, progress, water);

		Set<Long> set = pending.get(dim);
		if(set == null || set.isEmpty()) return;

		world.theProfiler.startSection("hbmMoonRepaint");
		long deadline = System.nanoTime() + BUDGET;
		int done = 0;
		Iterator<Long> iterator = set.iterator();

		while(iterator.hasNext()) {
			// Always finish at least one repaint; then stay under the per-tick budget.
			if(done > 0 && System.nanoTime() > deadline) break;

			long key = iterator.next();
			int cx = (int) key;
			int cz = (int) (key >> 32);

			if(!world.getChunkProvider().chunkExists(cx, cz)) {
				iterator.remove();
				continue;
			}

			// Trees may grow into the neighbours, so wait for the whole 3x3 to be loaded.
			if(!world.checkChunksExist(cx * 16 - 16, 0, cz * 16 - 16, cx * 16 + 31, 255, cz * 16 + 31)) continue;

			iterator.remove();
			repaint(world, terraform, world.getChunkFromChunkCoords(cx, cz), progress, water);
			done++;
		}

		world.theProfiler.endSection();
	}

	private static void queueLoaded(World world, float progress, float water) {
		for(Object obj : ((ChunkProviderServer) world.getChunkProvider()).loadedChunks) {
			Chunk chunk = (Chunk) obj;

			if(needsRepaint(chunk, progress, water)) queue(world, chunk.xPosition, chunk.zPosition);
		}
	}

	private static void queue(World world, int cx, int cz) {
		int dim = world.provider.dimensionId;
		Set<Long> set = pending.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet());
		set.add(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
	}

	private static void repaint(WorldServer world, MoonTerraform terraform, Chunk chunk, float progress, float water) {
		int cx = chunk.xPosition;
		int cz = chunk.zPosition;
		float old = marks.get(chunk);
		float lakeMark = lakeMarks.get(chunk);

		boolean surfaces = old < progress;
		boolean lakes = water >= 1.0F && lakeMark < progress;
		if(!surfaces && !lakes) return;

		ChunkProviderMoon provider = terraform.getProvider();
		List<MoonCraters.Crater> craters = provider.getCratersForChunk(cx, cz);
		int[] lakeSurfaces = terraform.lakeSurface(cx, cz, craters, progress);

		Random rand = new Random(world.getSeed() + cx * 341873128712L + cz * 132897987541L + Float.floatToIntBits(progress));
		byte[] biomeArray = chunk.getBiomeArray();
		// Biomes and heights by local column, from before any tree grows.
		BiomeGenBase[] biomes = new BiomeGenBase[256];
		int[] tops = new int[256];

		if(surfaces) {
			for(int localZ = 0; localZ < 16; localZ++) {
				for(int localX = 0; localX < 16; localX++) {
					int worldX = cx * 16 + localX;
					int worldZ = cz * 16 + localZ;
					BiomeGenBase biome = terraform.terrestrialBiome(worldX, worldZ, progress);
					if(biome == null || terraform.terrestrialBiome(worldX, worldZ, old) != null) continue;

					int top = world.getHeightValue(worldX, worldZ) - 1;
					if(top < 0) continue;

					Block block = world.getBlock(worldX, top, worldZ);
					if(block != ModBlocks.moon_turf || !world.isAirBlock(worldX, top + 1, worldZ)) continue;

					int index = localZ * 16 + localX;
					if(lakeSurfaces[index] > provider.terrainTop(worldX, worldZ, craters)) {
						biomeArray[index] = (byte) (biome.biomeID & 255);
						continue;
					}

					world.setBlock(worldX, top, worldZ, Blocks.grass, 0, 2);
					for(int depth = 1; depth <= 3; depth++) {
						if(world.getBlock(worldX, top - depth, worldZ) == ModBlocks.moon_rock) {
							world.setBlock(worldX, top - depth, worldZ, Blocks.dirt, 0, 2);
						}
					}

					biomeArray[index] = (byte) (biome.biomeID & 255);
					biomes[index] = biome;
					tops[index] = top;
				}
			}

			marks.put(chunk, progress);
		}

		if(lakes) {
			fillLakes(world, provider, chunk, craters, lakeSurfaces);
			lakeMarks.put(chunk, progress);
		}

		chunk.setChunkModified();

		int count = 0;
		boolean treeGrew = false;
		BiomeGenBase spawnBiome = null;

		for(int index = 0; index < 256; index++) {
			BiomeGenBase biome = biomes[index];
			if(biome == null) continue;
			count++;
			if(spawnBiome == null) spawnBiome = biome;

			int top = tops[index];
			int worldX = cx * 16 + (index & 15);
			int worldZ = cz * 16 + (index >> 4);

			// Skip columns already covered above the top (lake water, leaves of an earlier tree).
			if(!world.isAirBlock(worldX, top + 1, worldZ)) continue;

			if(rand.nextFloat() < treeChance(biome) && hasTreeClearance(world, worldX, top, worldZ)) {
				WorldGenAbstractTree tree = biome.func_150567_a(rand);
				if(tree.generate(world, rand, worldX, top + 1, worldZ)) treeGrew = true;
			}

			if(!world.isAirBlock(worldX, top + 1, worldZ)) continue;

			if(rand.nextFloat() < density(biome.theBiomeDecorator.grassPerChunk)) {
				world.setBlock(worldX, top + 1, worldZ, Blocks.tallgrass, 1, 2);
			}

			if(rand.nextFloat() < density(biome.theBiomeDecorator.flowersPerChunk)) {
				Block flower = rand.nextBoolean() ? Blocks.yellow_flower : Blocks.red_flower;
				world.setBlock(worldX, top + 1, worldZ, flower, 0, 2);
			}
		}

		if(count == 0) {
			if(lakes) DeferredChunkLight.resend(world, chunk);
			return;
		}

		if(treeGrew) {
			resendNeighbourhood(world, cx, cz);
		} else {
			DeferredChunkLight.resend(world, chunk);
		}

		if(count >= 64) {
			SpawnerAnimals.performWorldGenSpawning(world, spawnBiome, cx * 16 + 8, cz * 16 + 8, 16, 16, rand);
		}
	}

	private static void fillLakes(WorldServer world, ChunkProviderMoon provider, Chunk chunk, List<MoonCraters.Crater> craters, int[] surfaces) {
		int cx = chunk.xPosition;
		int cz = chunk.zPosition;

		for(int localZ = 0; localZ < 16; localZ++) {
			for(int localX = 0; localX < 16; localX++) {
				int surface = surfaces[localZ * 16 + localX];
				if(surface < 0) continue;

				int worldX = cx * 16 + localX;
				int worldZ = cz * 16 + localZ;
				int floor = provider.terrainTop(worldX, worldZ, craters);
				if(surface <= floor) continue;

				int y = surface;
				while(y > floor) {
					Block block = world.getBlock(worldX, y, worldZ);
					if(block != Blocks.air && block != Blocks.water && block != Blocks.flowing_water) break;
					y--;
				}

				if(y != floor) continue;

				Block block = world.getBlock(worldX, y, worldZ);
				if(block == Blocks.air) {
					world.setBlock(worldX, y, worldZ, ModBlocks.moon_turf, 0, 2);
				} else {
					if(block != ModBlocks.moon_turf && block != ModBlocks.moon_rock && block != Blocks.grass && block != Blocks.dirt && block != ModBlocks.basalt) continue;
					if(block == Blocks.grass) world.setBlock(worldX, y, worldZ, Blocks.dirt, 0, 2);
				}

				for(int fill = y + 1; fill <= surface; fill++) {
					if(world.getBlock(worldX, fill, worldZ) == Blocks.air) {
						world.setBlock(worldX, fill, worldZ, Blocks.water, 0, 2);
					}
				}
			}
		}
	}

	private static void resendNeighbourhood(WorldServer world, int cx, int cz) {
		for(int dz = -1; dz <= 1; dz++) {
			for(int dx = -1; dx <= 1; dx++) {
				Chunk chunk = world.getChunkFromChunkCoords(cx + dx, cz + dz);
				chunk.setChunkModified();
				DeferredChunkLight.resend(world, chunk);
			}
		}
	}

	// Oak and birch only write into air or leaves, but the dark oak sets some trunk and branch logs unchecked, so the
	// box its logs can reach may hold only air, leaves and our own grass and flowers.
	private static boolean hasTreeClearance(World world, int worldX, int top, int worldZ) {
		for(int y = top + 1; y <= top + 9; y++) {
			for(int z = worldZ - 2; z <= worldZ + 3; z++) {
				for(int x = worldX - 2; x <= worldX + 3; x++) {
					Block block = world.getBlock(x, y, z);
					if(block.isAir(world, x, y, z) || block.isLeaves(world, x, y, z)) continue;
					if(block == Blocks.tallgrass || block == Blocks.yellow_flower || block == Blocks.red_flower) continue;

					return false;
				}
			}
		}

		return true;
	}

	private static float treeChance(BiomeGenBase biome) {
		int perChunk = biome.theBiomeDecorator.treesPerChunk;
		// Plains-style biomes use -999 for their rare bonus tree.
		return (perChunk > 0 ? perChunk : 0.1F) / 256.0F;
	}

	private static float density(int perChunk) {
		return perChunk > 0 ? perChunk / 256.0F : 0.0F;
	}

	private static boolean needsRepaint(Chunk chunk, float progress, float water) {
		Float mark = marks.get(chunk);
		if(mark == null) return false;
		return mark < progress || (water >= 1.0F && lakeMarks.get(chunk) < progress);
	}

	private static boolean isMoon(World world) {
		return world.provider instanceof WorldProviderMoon;
	}

}
