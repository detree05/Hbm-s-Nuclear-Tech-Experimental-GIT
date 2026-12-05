package com.hbm.world;

import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.BiomeSyncPacket;
import com.hbm.util.Compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.chunkio.ChunkIOExecutor;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

public class WorldUtil {

	public static final boolean EIDS_LOADED = Loader.isModLoaded(Compat.MOD_EIDS);
	private static final MethodHandle getBiomeShortHandle;

	static {
		if(EIDS_LOADED) {
			try {
				MethodHandles.Lookup lookup = MethodHandles.publicLookup();
				MethodType methodType = MethodType.methodType(short[].class);
				getBiomeShortHandle = lookup.findVirtual(Chunk.class, "getBiomeShortArray", methodType);
			} catch(Exception e) {
				throw new AssertionError();
			}
		} else {
			getBiomeShortHandle = null;
		}
	}

	public static void setBiome(World world, int x, int z, BiomeGenBase biome) {
		Chunk chunk = world.getChunkFromBlockCoords(x, z);
		if(EIDS_LOADED) {
			short[] array = getBiomeShortArray(chunk);
			array[(z & 15) << 4 | x & 15] = (short) biome.biomeID;
		} else {
			chunk.getBiomeArray()[(z & 15) << 4 | (x & 15)] = (byte)(biome.biomeID & 255);
		}
		chunk.isModified = true;
	}

	public static void syncBiomeChanges(World world, List<Chunk> chunks) {
		int size = chunks.size();
		for(int i = 0; i < size; i += 32) {
			List<Chunk> batch = chunks.subList(i, Math.min(i + 32, size));
			int batchSize = batch.size();
			int[] chunkX = new int[batchSize];
			int[] chunkZ = new int[batchSize];
			short[][] biomeArrays = new short[batchSize][];

			for(int j = 0; j < batchSize; j++) {
				Chunk chunk = batch.get(j);
				ChunkCoordIntPair coord = chunk.getChunkCoordIntPair();
				chunkX[j] = coord.chunkXPos;
				chunkZ[j] = coord.chunkZPos;
				biomeArrays[j] = EIDS_LOADED ? getBiomeShortArray(chunk) : bytesToShorts(chunk.getBiomeArray());
			}

			ChunkCoordIntPair center = batch.get(0).getChunkCoordIntPair();
			PacketDispatcher.wrapper.sendToAllAround(new BiomeSyncPacket(chunkX, chunkZ, biomeArrays), new TargetPoint(world.provider.dimensionId, center.getCenterXPos(), 128, center.getCenterZPosition(), 1024D));
		}
	}

	public static short[] getBiomeShortArray(Chunk chunk) {
		try {
			return (short[]) getBiomeShortHandle.invokeExact(chunk);
		} catch(Throwable ex) {
			throw new AssertionError();
		}
	}

	private static short[] bytesToShorts(byte[] byteArray) {
		int size = byteArray.length;
		short[] shortArray = new short[size];

		for(int index = 0; index < size; index++)
			shortArray[index] = (short) byteArray[index];

		return shortArray;
	}

	/**Chunkloads the chunk the entity is going to spawn in and then spawns it
	 * @param entity The entity to be spawned**/

	/*fun fact: this is based off of joinEntityInSurroundings in World
	  however, since mojang is staffed by field mice, that function is client side only and half-baked
	 */
	public static void loadAndSpawnEntityInWorld(Entity entity) {

		World world = entity.worldObj;
		int chunkX = MathHelper.floor_double(entity.posX / 16.0D);
		int chunkZ = MathHelper.floor_double(entity.posZ / 16.0D);
		byte loadRadius = 2;

		for(int k = chunkX - loadRadius; k <= chunkX + loadRadius; ++k) {
			for(int l = chunkZ - loadRadius; l <= chunkZ + loadRadius; ++l) {
				world.getChunkFromChunkCoords(k, l);
			}
		}

		if(!world.loadedEntityList.contains(entity)) {
			if(!MinecraftForge.EVENT_BUS.post(new EntityJoinWorldEvent(entity, world))) {
				world.getChunkFromChunkCoords(chunkX, chunkZ).addEntity(entity);
				world.loadedEntityList.add(entity);
				world.onEntityAdded(entity);
			}
		}
	}
	
	public static Chunk provideChunk(WorldServer world, int chunkX, int chunkZ) {
		try {
			ChunkProviderServer provider = world.theChunkProviderServer;
			Chunk chunk = (Chunk) provider.loadedChunkHashMap.getValueByKey(ChunkCoordIntPair.chunkXZ2Int(chunkX, chunkZ));
			if(chunk != null) return chunk;
			return loadChunk(world, provider, chunkX, chunkZ);
		} catch(Throwable x) {
			return null;
		}
	}

	private static Chunk loadChunk(WorldServer world, ChunkProviderServer provider, int chunkX, int chunkZ) {
		long chunkCoord = ChunkCoordIntPair.chunkXZ2Int(chunkX, chunkZ);
		provider.chunksToUnload.remove(Long.valueOf(chunkCoord));
		Chunk chunk = (Chunk) provider.loadedChunkHashMap.getValueByKey(chunkCoord);
		AnvilChunkLoader loader = null;

		if(provider.currentChunkLoader instanceof AnvilChunkLoader) {
			loader = (AnvilChunkLoader) provider.currentChunkLoader;
		}

		if(chunk == null && loader != null && loader.chunkExists(world, chunkX, chunkZ)) {
			chunk = ChunkIOExecutor.syncChunkLoad(world, loader, provider, chunkX, chunkZ);
		}

		return chunk;
	}
}
