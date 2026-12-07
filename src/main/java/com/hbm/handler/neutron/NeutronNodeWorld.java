package com.hbm.handler.neutron;

import com.hbm.util.Compat;
import com.hbm.util.fauxpointtwelve.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class NeutronNodeWorld {

	// List of all stream worlds.
	public static Map<World, StreamWorld> streamWorlds = new ConcurrentHashMap<>();

	public static NeutronNode getNode(World world, BlockPos pos) {
		StreamWorld streamWorld = streamWorlds.get(world);
		return streamWorld != null ? streamWorld.getNode(pos) : null;
	}

	public static void removeNode(World world, BlockPos pos) {
		StreamWorld streamWorld = streamWorlds.get(world);
		if(streamWorld == null) return;
		streamWorld.removeNode(pos);
	}

	public static StreamWorld getOrAddWorld(World world) {
		StreamWorld streamWorld = streamWorlds.get(world);
		if(streamWorld == null) {
			// A late call after the world's unload must not re-add the unloaded world under Spool.
			if(DimensionManager.getWorld(world.provider.dimensionId) != world) return new StreamWorld();
			streamWorld = streamWorlds.computeIfAbsent(world, k -> new StreamWorld());
		}
		return streamWorld;
	}

	public static void removeAllWorlds() {
		streamWorlds.clear();
	}

	public static void removeEmptyWorlds() {
		streamWorlds.values().removeIf((streamWorld) -> {
			return streamWorld.streams.isEmpty();
		});
	}

	public static class StreamWorld {

		private Queue<NeutronStream> streams;
		private ConcurrentHashMap<BlockPos, NeutronNode> nodeCache = new ConcurrentHashMap<>();

		public StreamWorld() {
			streams = new ConcurrentLinkedQueue<>();
		}

		public void runStreamInteractions(World world) {
			NeutronStream stream;
			while((stream = streams.poll()) != null) {
				stream.runStreamInteraction(world, this);
			}
		}

		public void addStream(NeutronStream stream) {
			streams.add(stream);
		}

		public void removeAllStreams() {
			streams.clear();
		}

		public void cleanNodes() {
			List<BlockPos> toRemove = new ArrayList<>();
			for(NeutronNode cachedNode : nodeCache.values()) {
				// Drop nodes whose TE moved, invalidated, or was re-added after its chunk unloaded.
				if(Compat.getTileStandard(cachedNode.tile.getWorldObj(), cachedNode.pos.getX(), cachedNode.pos.getY(), cachedNode.pos.getZ()) != cachedNode.tile) {
					toRemove.add(cachedNode.pos);
					continue;
				}
				if(cachedNode.type == NeutronStream.NeutronType.RBMK) {
					RBMKNeutronHandler.RBMKNeutronNode node = (RBMKNeutronHandler.RBMKNeutronNode) cachedNode;
					toRemove.addAll(node.checkNode(this));
				}
				/* TODO: actually do this and uncache pile nodes
				if(cachedNode.type == NeutronStream.NeutronType.PILE) {
					PileNeutronNode node = (PileNeutronNode) cachedNode;
					toRemove.addAll(node.checkNode());
				}
				*/
			}

			for(BlockPos pos : toRemove) {
				nodeCache.remove(pos);
			}
		}

		private boolean isStale(NeutronNode node) {
			return node.tile.isInvalid()
					|| node.tile.xCoord != node.pos.getX()
					|| node.tile.yCoord != node.pos.getY()
					|| node.tile.zCoord != node.pos.getZ();
		}

		public NeutronNode getNode(BlockPos pos) {
			NeutronNode node = nodeCache.get(pos);
			if(node != null && isStale(node)) {
				nodeCache.remove(pos, node);
				return null;
			}
			return node;
		}

		public void addNode(NeutronNode node) {
			nodeCache.put(node.pos, node);
		}

		public void removeNode(BlockPos pos) {
			nodeCache.remove(pos);
		}

		public void removeAllStreamsOfType(NeutronStream.NeutronType type) {
			streams.removeIf(stream -> stream.type == type);
		}
	}
}
