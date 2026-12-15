package com.hbm.uninos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.hbm.util.Tuple.Pair;
import com.hbm.util.fauxpointtwelve.BlockPos;
import com.hbm.util.fauxpointtwelve.DirPos;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/**
 * Unified Nodespace, a Nodespace for all applications.
 * "Nodespace" is an invisible "dimension" where nodes exist, a node is basically the "soul" of a tile entity with networking capabilities.
 * Instead of tile entities having to find each other which is costly and assumes the tiles are loaded, tiles simply create nodes at their
 * respective position in nodespace, the nodespace itself handles stuff like connections which can also happen in unloaded chunks.
 * A node is so to say the "soul" of a tile entity which can act independent of its "body".
 * @author hbm
 */
public class UniNodespace {

	public static Map<World, UniNodeWorld> worlds = new HashMap();
	public static Set<NodeNet> activeNodeNets = new HashSet();
	public static List<NodeNet> updateList = new ArrayList<>();

	public static GenNode getNode(World world, int x, int y, int z, INetworkProvider type) {
		UniNodeWorld nodeWorld = worlds.get(world);
		if(nodeWorld != null) return nodeWorld.nodes.get(new Pair(new BlockPos(x, y, z), type));
		return null;
	}

	public static void createNode(World world, GenNode node) {
		UniNodeWorld nodeWorld = worlds.get(world);
		if(nodeWorld == null) {
			nodeWorld = new UniNodeWorld();
			worlds.put(world, nodeWorld);
		}
		nodeWorld.pushNode(node);
	}

	public static void destroyNode(World world, int x, int y, int z, INetworkProvider type) {
		GenNode node = getNode(world, x, y, z, type);
		if(node != null) {
			worlds.get(world).popNode(node);
		}
	}

	public static void destroyNode(World world, GenNode node) {
		if(node != null) {
			worlds.get(world).popNode(node);
		}
	}

	private static final ConcurrentLinkedQueue<INodeHolder> nodeRequests = new ConcurrentLinkedQueue<>();

	public static void requestNode(INodeHolder holder) {
		nodeRequests.add(holder);
	}

	private static int reapTimer = 0;
	public static void updateNodespace() {

		INodeHolder holder;
		while((holder = nodeRequests.poll()) != null) {
			if(holder.isNodeHolderValid()) holder.ensureNode();
		}

		for(World world : MinecraftServer.getServer().worldServers) {
			UniNodeWorld nodeWorld = worlds.get(world);

			if(nodeWorld == null) continue;

			int toCheck = nodeWorld.changedNodes.size();
			for(int i = 0; i < toCheck; i++) {
				GenNode node = nodeWorld.changedNodes.poll();
				if(node.expired || !nodeWorld.isMapped(node)) continue;
				if(!node.hasValidNet() || node.recentlyChanged) {
					checkNodeConnection(world, node, node.networkProvider);
					node.recentlyChanged = false;
				}
			}
		}

		updateNetworks();
		updateReapTimer();
	}

	private static void updateNetworks() {

		for(int i = 0; i < updateList.size(); i++) updateList.get(i).resetTrackers(); //reset has to be done before everything else

		int write = 0;
		for(int i = 0; i < updateList.size(); i++) {
			NodeNet net = updateList.get(i);
			if(!net.isValid() || net.canSkipUpdate()) {
				net.inUpdateList = false;
				continue;
			}
			net.update();
			updateList.set(write++, net);
		}
		while(updateList.size() > write) updateList.remove(updateList.size() - 1);
		
		NetStats.tick();
		
		if(reapTimer <= 0) {
			activeNodeNets.forEach((net) -> { net.links.removeIf((link) -> { return ((GenNode) link).expired; }); });
			activeNodeNets.removeIf((net) -> { return net.links.size() <= 0; }); // reap empty networks
			updateList.removeIf((net) -> { if(activeNodeNets.contains(net)) return false; net.inUpdateList = false; return true; });
		}
	}
	
	private static void updateReapTimer() {
		if(reapTimer <= 0) reapTimer = 5 * 60 * 20; // 5 minutes is more than plenty 
		else reapTimer--;
	}

	/** Goes over each connection point of the given node, tries to find neighbor nodes and to join networks with them */
	private static void checkNodeConnection(World world, GenNode node, INetworkProvider provider) {

		for(DirPos con : node.connections) {
			GenNode conNode = getNode(world, con.getX(), con.getY(), con.getZ(), provider); // get whatever neighbor node intersects with that connection
			if(conNode != null) { // if there is a node at that place
				if(conNode.hasValidNet() && conNode.net == node.net) continue; // if the net is valid and both nodes have the same net, skip
				if(checkConnection(conNode, con, false)) {
					connectToNode(node, conNode);
				}
			}
		}

		NodeNet net = node.net;
		if(net == null || !net.isValid()) provider.provideNetwork().joinLink(node);
	}

	/** Checks if the node can be connected to given the DirPos, skipSideCheck will ignore the DirPos' direction value */
	public static boolean checkConnection(GenNode connectsTo, DirPos connectFrom, boolean skipSideCheck) {
		for(DirPos revCon : connectsTo.connections) {
			if(revCon.getX() - revCon.getDir().offsetX == connectFrom.getX() && revCon.getY() - revCon.getDir().offsetY == connectFrom.getY() && revCon.getZ() - revCon.getDir().offsetZ == connectFrom.getZ() && (revCon.getDir() == connectFrom.getDir().getOpposite() || skipSideCheck)) {
				return true;
			}
		}
		return false;
	}

	/** Links two nodes with different or potentially no networks */
	private static void connectToNode(GenNode origin, GenNode connection) {

		NodeNet originNet = origin.net;
		NodeNet connectionNet = connection.net;
		boolean originValid = originNet != null && originNet.isValid();
		boolean connectionValid = connectionNet != null && connectionNet.isValid();

		if(originValid && connectionValid) { // both nodes have nets, but the nets are different (previous assumption), join networks
			if(originNet.links.size() > connectionNet.links.size()) {
				originNet.joinNetworks(connectionNet);
			} else {
				connectionNet.joinNetworks(originNet);
			}
		} else if(!originValid && connectionValid) { // origin has no net, connection does, have origin join connection's net
			connectionNet.joinLink(origin);
		} else if(originValid && !connectionValid) { // ...and vice versa
			originNet.joinLink(connection);
		}
	}

	public static class UniNodeWorld {

		public HashMap<Pair<BlockPos, INetworkProvider>, GenNode> nodes = new LinkedHashMap<>();
		public ConcurrentLinkedQueue<GenNode> changedNodes = new ConcurrentLinkedQueue<>();

		/** Adds a node at all its positions to the nodespace */
		public void pushNode(GenNode node) {
			node.nodeWorld = this;
			node.markChanged();
			for(BlockPos pos : node.positions) {
				nodes.put(new Pair(pos, node.networkProvider), node);
			}
		}

		private boolean isMapped(GenNode node) {
			for(BlockPos pos : node.positions) {
				if(nodes.get(new Pair(pos, node.networkProvider)) == node) return true;
			}
			return false;
		}

		/** Removes the specified node from all positions from nodespace */
		public void popNode(GenNode node) {
			NodeNet net = node.net;
			if(net != null) net.destroy();
			for(BlockPos pos : node.positions) {
				nodes.remove(new Pair(pos, node.networkProvider));
			}
			node.expired = true;
			if(node.holder != null) requestNode(node.holder);
		}
	}
}
