package com.hbm.dim.extraterrestrial;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S21PacketChunkData;
import net.minecraft.server.management.PlayerManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * Defers the first light pass of extraterrestrial chunks. Vanilla's pass gives up near unloaded neighbours and
 * reruns every tick; instead the chunk is marked lit after populate and relit once with ChunkLightPass when its
 * neighbourhood is loaded.
 */
public class DeferredChunkLight {

	private static final Map<Integer, LinkedHashSet<Long>> pending = new HashMap<Integer, LinkedHashSet<Long>>();

	public static void afterPopulate(World world, int cx, int cz) {
		Chunk chunk = world.getChunkFromChunkCoords(cx, cz);

		// Vanilla's pass gave up partway; leaving the flag false re-runs it every tick.
		if(!chunk.isLightPopulated) {
			chunk.isLightPopulated = true;
			queue(world, cx, cz);
		}
	}

	private static void queue(World world, int cx, int cz) {
		int dim = world.provider.dimensionId;
		LinkedHashSet<Long> set = pending.get(dim);
		if(set == null) {
			set = new LinkedHashSet<Long>();
			pending.put(dim, set);
		}
		set.add(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
	}

	@SubscribeEvent
	public void onChunkLoad(ChunkEvent.Load event) {
		World world = event.world;
		if(!(world.getChunkProvider() instanceof ChunkProviderServer)) return;

		ChunkProviderServer provider = (ChunkProviderServer) world.getChunkProvider();
		if(!(provider.currentChunkProvider instanceof ChunkProviderExtraterrestrial)) return;

		Chunk chunk = event.getChunk();
		// Reloaded before the deferred pass finished; queue it again instead of letting vanilla repeat.
		if(chunk.isTerrainPopulated && !chunk.isLightPopulated) {
			chunk.isLightPopulated = true;
			queue(world, chunk.xPosition, chunk.zPosition);
		}
	}

	@SubscribeEvent
	public void onChunkSave(ChunkDataEvent.Save event) {
		LinkedHashSet<Long> set = pending.get(event.world.provider.dimensionId);
		if(set == null) return;

		Chunk chunk = event.getChunk();
		if(set.contains(ChunkCoordIntPair.chunkXZ2Int(chunk.xPosition, chunk.zPosition))) {
			// Saved while still pending; force a requeue on reload.
			event.getData().getCompoundTag("Level").setBoolean("LightPopulated", false);
		}
	}

	@SubscribeEvent
	public void onWorldUnload(WorldEvent.Unload event) {
		if(event.world.isRemote) return;
		pending.remove(event.world.provider.dimensionId);
	}

	@SubscribeEvent
	public void onWorldTick(TickEvent.WorldTickEvent event) {
		if(event.phase != TickEvent.Phase.END || event.side != Side.SERVER) return;

		WorldServer world = (WorldServer) event.world;

		LinkedHashSet<Long> set = pending.get(world.provider.dimensionId);
		if(set == null || set.isEmpty()) return;

		world.theProfiler.startSection("hbmDeferredLight");
		long deadline = System.nanoTime() + 5000000L;
		int relit = 0;
		Iterator<Long> iterator = set.iterator();

		while(iterator.hasNext()) {
			// Always finish at least one relight; then stay under the per-tick budget.
			if(relit > 0 && System.nanoTime() > deadline) break;

			long key = iterator.next();
			int cx = (int) key;
			int cz = (int) (key >> 32);

			if(!world.getChunkProvider().chunkExists(cx, cz)) {
				iterator.remove();
				continue;
			}

			// The pass needs all neighbours it may reach to be loaded.
			if(!world.checkChunksExist(cx * 16 - 17, 0, cz * 16 - 17, cx * 16 + 32, 255, cz * 16 + 32)) {
				continue;
			}

			iterator.remove();
			int touched = ChunkLightPass.run(world, world.getChunkFromChunkCoords(cx, cz));
			relit++;

			for(int bit = 0; bit < 9; bit++) {
				if((touched & (1 << bit)) == 0) continue;

				Chunk touchedChunk = world.getChunkFromChunkCoords(cx + bit / 3 - 1, cz + bit % 3 - 1);
				touchedChunk.setChunkModified();
				resend(world, touchedChunk);
			}
		}
		world.theProfiler.endSection();
	}

	private void resend(WorldServer world, Chunk chunk) {
		PlayerManager playerManager = world.getPlayerManager();

		for(Object obj : world.playerEntities) {
			EntityPlayerMP player = (EntityPlayerMP) obj;
			if(playerManager.isPlayerWatchingChunk(player, chunk.xPosition, chunk.zPosition)) {
				// The chunk went out unlit, so players who already have it need it again.
				player.playerNetServerHandler.sendPacket(new S21PacketChunkData(chunk, true, 65535));

				for(Object tileEntityObj : chunk.chunkTileEntityMap.values()) {
					TileEntity tileEntity = (TileEntity) tileEntityObj;
					Packet description = tileEntity.getDescriptionPacket();
					if(description != null) player.playerNetServerHandler.sendPacket(description);
				}
			}
		}
	}
}
