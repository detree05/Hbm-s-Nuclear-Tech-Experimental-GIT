package com.hbm.handler.atmosphere;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.Stack;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.hbm.blocks.BlockDummyable;
import com.hbm.config.GeneralConfig;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.entity.effect.EntityDepress;
import com.hbm.handler.ThreeInts;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityCleanroomController;
import com.hbm.util.AdjacencyGraph;

import net.minecraft.block.Block;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.IGrowable;
import net.minecraft.block.material.Material;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.common.util.ForgeDirection;

public class AtmosphereBlob implements Runnable {

	/**
	 * Somewhat based on the Advanced-Rocketry implementation, but extended to
	 * define the gases and gas pressure inside the enclosed volume
	 */

	// Graph containing the enclosed area
	protected final AdjacencyGraph<ThreeInts> graph;

	// Handler, provides atmosphere information and receives callbacks
	protected IAtmosphereProvider handler;


	private static ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 16, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(32));

	// Threads: the workers, every dimension thread and the client (RoomLeakFinder)
	private static final Map<Block, Boolean> fullBounds = new ConcurrentHashMap<>();


	// Up is last, so the search tries it first: a leak then reaches the open sky at once. Sideways it would fill
	// all the loaded terrain, since unloaded chunks count as walls
	private static final ForgeDirection[] SEARCH_ORDER = {ForgeDirection.DOWN, ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.EAST, ForgeDirection.UP};

	private final AtomicBoolean executing = new AtomicBoolean();
	private ThreeInts blockPos;

	// Loaded chunks in reach, for the worker to read blocks from. It must not ask the world: a chunk missing there
	// (Hodgepodge shows other threads a list up to a second old) would be loaded a second time with all its tiles
	private Map<Long, Chunk> chunks;

	// Set by the worker when the room doesn't seal, applied on a world tick; the blob stays busy until then
	private volatile boolean failed;

	// Blocks that changed while the worker was running, applied on a world tick once it is done
	private final Queue<ThreeInts> pendingChanges = new ConcurrentLinkedQueue<>();

	// If true, run depressurization effects on blobbing failure
	private boolean runDepress;
	private ForgeDirection depressDir = ForgeDirection.UP;

	private LinkedHashMap<ThreeInts, Integer> plants = new LinkedHashMap<>();

	// Leaves never seal, so leaf blocks are part of the blob's locations; recount occasionally, not every tick
	private int leafCount;
	private double leafRecountTimer;
	private double photosynthesisOxygenRemainder;
	private static final double LEAF_RECOUNT_INTERVAL_SECONDS = 20D;

	// Independent air temperature (Celsius) of the sealed room, meaningful once temperatureInitialised is true
	private float temperature;
	private boolean temperatureInitialised = false;
	private double thermalPower = 0; // net machine watts this cycle (signed), reset after each update
	private double tickThermalPower = 0; // watts pledged during the current tick
	private long lastThermalTick = -1;

	// Tuned so a ~1kW heater lifts a small (~64 block) room ~15C above ambient
	private static final double THERMAL_MASS = 4.0;
	private static final float EASE_FACTOR = 0.25F;
	private static final float ABSOLUTE_ZERO = -273.15F;

	public AtmosphereBlob(IAtmosphereProvider handler) {
		this.handler = handler;
		graph = new AdjacencyGraph<ThreeInts>();
	}

	public static boolean isBlockSealed(World world, ThreeInts pos) {
		return isBlockSealed(world, pos.x, pos.y, pos.z);
	}

	public static boolean isBlockSealed(World world, int x, int y, int z) {
		if(y < 0 || y > 256) return false;

		if(world instanceof WorldServer && !((WorldServer) world).getChunkProvider().chunkExists(x >> 4, z >> 4))
			return true;

		return isBlockSealed(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
	}

	private static boolean isBlockSealed(Block block, int meta) {
		Material material = block.getMaterial();
		if(material == Material.air) return false; // Air obviously doesn't seal
		if(block instanceof BlockFarmland) return false;
		if(block instanceof BlockFence) return false;
		if(block instanceof IBlockSealable) { // Custom semi-sealables, like doors
			return ((IBlockSealable)block).isSealed(meta);
		}
		if(block instanceof BlockDummyable) return false; // Machines can't seal, almost all have gaps

		if(material.isLiquid() || !material.isSolid()) return false; // Liquids need to know what pressurized atmosphere they're in to determine evaporation
		if(material == Material.leaves) return false; // Leaves never block air

		Boolean isFull = fullBounds.get(block);
		if(isFull != null) return isFull;

		AxisAlignedBB bb = null;
		try {
			// In the most common case, blocks don't use the passed World, only when they need to check neighbours to modify their bounding box
			// we just want to check that it attempts to change its bounding box at all, resulting in null if it does so by checking neighbours
			// anything that modifies its own bounding box safely (like half slabs) will still work as normal
			bb = block.getCollisionBoundingBoxFromPool(null, 0, 0, 0);
		} catch(Exception ex) {}

		if(bb == null) {
			fullBounds.put(block, false);
			return false; // No collision, can't seal (like lamps)
		}

		// size * 100 to correct rounding errors
		int minX = (int) (bb.minX * 100);
		int minY = (int) (bb.minY * 100);
		int minZ = (int) (bb.minZ * 100);
		int maxX = (int) (bb.maxX * 100);
		int maxY = (int) (bb.maxY * 100);
		int maxZ = (int) (bb.maxZ * 100);

		isFull = minX == 0 && minY == 0 && minZ == 0 && maxX == 100 && maxY == 100 && maxZ == 100;

		fullBounds.put(block, isFull);

		return isFull;
	}

	public int getBlobMaxRadius() {
		return handler.getMaxBlobRadius();
	}

	public boolean hasFluid(FluidType fluid) {
		return hasFluid(fluid, 0.001);
	}

	public boolean hasFluid(FluidType fluid, double abovePressure) {
		if(handler.getFluidType() != fluid) return false;
		return handler.getFluidPressure() >= abovePressure;
	}

	public boolean hasPressure(double abovePressure) {
		return handler.getFluidPressure() >= abovePressure;
	}

	public void consume(int amount) {
		handler.consume(amount);
	}

	public void produce(int amount) {
		handler.produce(amount);
	}

	public void addCO2(double units) {
		handler.addCO2(units);
	}

	public float getTemperature() {
		if(!temperatureInitialised) return getOutsideTemperature();
		return temperature;
	}

	// Temperature-changing machines call this each tick while running; positive heats, negative cools
	public void addThermalPower(double watts) {
		syncThermalTick();
		tickThermalPower += watts;
		thermalPower += watts;
	}

	// Watts already pledged this tick, so a second machine tops up the shortfall instead of stacking
	public double getThermalPowerThisTick() {
		syncThermalTick();
		return tickThermalPower;
	}

	private void syncThermalTick() {
		long tick = handler.getWorld().getTotalWorldTime();
		if(tick != lastThermalTick) {
			lastThermalTick = tick;
			tickThermalPower = 0;
		}
	}

	// Outdoor temp + biome, matching getLocalTemperature; can't call it directly as that would recurse back here
	public float getOutsideTemperature() {
		World world = handler.getWorld();
		ThreeInts root = handler.getRootPosition();
		return CBT_Temperature.getCurrentTemperature(world, CBT_Temperature.getBodyAt(world, root.x, root.z), root.x, root.y, root.z)
				+ CBT_Temperature.getBiomeOffset(world, root.x, root.y, root.z);
	}

	// Watts over one cycle that hold equilibrium at target; positive heats, negative cools
	public double getThermalPowerForTarget(float target) {
		int size = getBlobSize();
		if(size <= 0) return 0;
		return (target - getOutsideTemperature()) * size * THERMAL_MASS;
	}

	// Celsius the room shifts if this per-tick wattage is held for a full cycle; inverse of getThermalPowerForTarget
	public float getDegreesForPower(double wattsPerTick) {
		int size = getBlobSize();
		if(size <= 0) return 0;
		return (float)(wattsPerTick * ChunkAtmosphereHandler.TEMPERATURE_INTERVAL / (size * THERMAL_MASS));
	}

	// Eases the room toward its equilibrium (outside + machine watts spread over volume); no machine -> outside
	public void updateTemperature() {
		float equilibrium = getOutsideTemperature();

		int size = getBlobSize();
		if(size > 0) {
			equilibrium += (float)(thermalPower / (size * THERMAL_MASS));
		}

		if(!temperatureInitialised) {
			temperature = equilibrium;
			temperatureInitialised = true;
		} else {
			temperature += (equilibrium - temperature) * EASE_FACTOR;
		}

		if(temperature < ABSOLUTE_ZERO) temperature = ABSOLUTE_ZERO;

		thermalPower = 0;
	}

	// Clears the cached temperature so it recomputes from ambient
	public void equalizeTemperature() {
		temperatureInitialised = false;
		thermalPower = 0;
		tickThermalPower = 0;
	}

	/**
	 * Adds a block position to the blob
	 */
	public void addBlock(int x, int y , int z) {
		addBlock(new ThreeInts(x, y, z));
	}

	/**
	 * Recursively checks for contiguous blocks and adds them to the graph
	 */
	public void addBlock(ThreeInts blockPos) {
		if(!this.contains(blockPos) &&
				(this.graph.size() == 0 || this.contains(blockPos.getPositionAtOffset(ForgeDirection.UP)) || this.contains(blockPos.getPositionAtOffset(ForgeDirection.DOWN)) ||
						this.contains(blockPos.getPositionAtOffset(ForgeDirection.EAST)) || this.contains(blockPos.getPositionAtOffset(ForgeDirection.WEST)) ||
						this.contains(blockPos.getPositionAtOffset(ForgeDirection.NORTH)) || this.contains(blockPos.getPositionAtOffset(ForgeDirection.SOUTH)))) {
			if(executing.compareAndSet(false, true)) {
				this.blockPos = blockPos;
				this.chunks = getLoadedChunks();

				if(GeneralConfig.enableThreadedAtmospheres) {
					try {
						pool.execute(this);
					} catch (RejectedExecutionException e) {
						MainRegistry.logger.warn("Atmosphere calculation at " + this.getRootPosition() + " aborted due to oversize queue!");
						chunks = null;
						executing.set(false);
					}
				} else {
					this.run();
				}
			}
		}
	}

	private void addSingleBlock(ThreeInts blockPos) {
		if(!graph.contains(blockPos)) {
			graph.add(blockPos, getPositionsToAdd(blockPos));

			// The block the search started from can be just out of reach
			Chunk chunk = getChunk(blockPos);
			if(chunk != null && chunk.getBlock(blockPos.x & 15, blockPos.y, blockPos.z & 15) instanceof IGrowable) {
				plants.put(blockPos, chunk.getBlockMetadata(blockPos.x & 15, blockPos.y, blockPos.z & 15));
			}
		}
	}

	private Map<Long, Chunk> getLoadedChunks() {
		IChunkProvider provider = handler.getWorld().getChunkProvider();
		ThreeInts root = getRootPosition();
		int radius = getBlobMaxRadius();
		Map<Long, Chunk> loaded = new HashMap<>();

		for(int x = (root.x - radius) >> 4; x <= (root.x + radius) >> 4; x++) {
			for(int z = (root.z - radius) >> 4; z <= (root.z + radius) >> 4; z++) {
				if(provider.chunkExists(x, z)) loaded.put(ChunkCoordIntPair.chunkXZ2Int(x, z), provider.provideChunk(x, z));
			}
		}

		return loaded;
	}

	private Chunk getChunk(ThreeInts pos) {
		return chunks.get(ChunkCoordIntPair.chunkXZ2Int(pos.x >> 4, pos.z >> 4));
	}

	/** Same as {@link #isBlockSealed(World, ThreeInts)}, for the worker */
	private boolean isSealed(ThreeInts pos) {
		if(pos.y < 0 || pos.y > 256) return false;

		Chunk chunk = getChunk(pos);
		return chunk == null || isBlockSealed(chunk.getBlock(pos.x & 15, pos.y, pos.z & 15), chunk.getBlockMetadata(pos.x & 15, pos.y, pos.z & 15));
	}

	/**
	 * @return the BlockPosition of the root of the blob
	 */
	public ThreeInts getRootPosition() {
		return handler.getRootPosition();
	}

	public IAtmosphereProvider getHandler() {
		return handler;
	}

	/**
	 * Gets adjacent blocks if they exist in the blob
	 * @param blockPos block to find things adjacent to
	 * @return list containing valid adjacent blocks
	 */
	protected HashSet<ThreeInts> getPositionsToAdd(ThreeInts blockPos) {
		HashSet<ThreeInts> set = new HashSet<>();

		for(ForgeDirection direction : ForgeDirection.VALID_DIRECTIONS) {

			ThreeInts offset = blockPos.getPositionAtOffset(direction);
			if(graph.contains(offset))
				set.add(offset);
		}

		return set;
	}

	/**
	 * Given a block position returns whether or not it exists in the graph
	 * @return true if the block exists in the blob
	 */
	public boolean contains(ThreeInts position) {
		boolean contains;

		synchronized (graph) {
			contains = graph.contains(position);
		}

		return contains;
	}

	/**
	 * Given a block position returns whether or not it exists in the graph
	 * @param x
	 * @param y
	 * @param z
	 * @return true if the block exists in the blob
	 */
	public boolean contains(int x, int y, int z) {
		return contains(new ThreeInts(x, y, z));
	}

	/**
	 * Call when a block starts to seal: takes it out of the room, or retries a room that failed to seal
	 */
	public void onBlockSealed(ThreeInts pos) {
		if(executing.get()) {
			pendingChanges.add(pos);
		} else if(contains(pos)) {
			removeBlock(pos);
		} else if(!contains(getRootPosition())) {
			runDepress = false;
			addBlock(getRootPosition());
		}
	}

	/**
	 * Call when a block stops sealing: extends the room through it if they touch
	 * @return true if the block touches the room
	 */
	public boolean onBlockUnsealed(ThreeInts pos) {
		if(executing.get()) {
			pendingChanges.add(pos);
			return false;
		}

		for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
			if(contains(pos.getPositionAtOffset(dir))) {
				runDepress = true;
				depressDir = dir;
				addBlock(pos);
				return true;
			}
		}

		return false;
	}

	public void applyPendingChanges() {
		if(failed) {
			// BANG HISSS
			if(runDepress) decompress(blockPos, depressDir);

			clearBlob();
			failed = false;
			executing.set(false);
		}

		while(!executing.get()) {
			ThreeInts pos = pendingChanges.poll();
			if(pos == null) return;

			if(isBlockSealed(handler.getWorld(), pos)) {
				onBlockSealed(pos);
			} else {
				onBlockUnsealed(pos);
			}
		}
	}

	/**
	 * Removes the block at the given coords for this blob
	 * @param blockPos
	 */
	private void removeBlock(ThreeInts blockPos) {
		synchronized (graph) {
			graph.remove(blockPos);

			ThreeInts root = handler.getRootPosition();
			HashSet<ThreeInts> neighbours = getPositionsToAdd(blockPos);
			if(!blockPos.equals(root) && areConnectedAround(blockPos, neighbours)) return;

			Set<ThreeInts> connected = graph.contains(root) ? graph.getAllNodesConnectedToNode(root) : Collections.emptySet();

			for(ThreeInts neighbour : neighbours) {
				if(graph.contains(neighbour) && !connected.contains(neighbour))
					runEffectOnWorldBlocks(handler.getWorld(), graph.removeAllNodesConnectedTo(neighbour));
			}
		}
	}

	/**
	 * Whether the neighbours of a removed block still connect within the 3x3x3 cube around it. If they do, the
	 * room can't have been split, which spares a search through all of it.
	 */
	private boolean areConnectedAround(ThreeInts center, HashSet<ThreeInts> neighbours) {
		if(neighbours.isEmpty()) return true;

		HashSet<ThreeInts> reached = new HashSet<>();
		Stack<ThreeInts> stack = new Stack<>();
		stack.push(neighbours.iterator().next());

		while(!stack.isEmpty()) {
			ThreeInts pos = stack.pop();
			if(!reached.add(pos)) continue;

			for(ThreeInts next : getPositionsToAdd(pos)) {
				if(Math.abs(next.x - center.x) <= 1 && Math.abs(next.y - center.y) <= 1 && Math.abs(next.z - center.z) <= 1) stack.push(next);
			}
		}

		return reached.containsAll(neighbours);
	}

	/**
	 * Removes all nodes from the blob
	 */
	public void clearBlob() {
		World world = handler.getWorld();

		runEffectOnWorldBlocks(world, getLocations());

		synchronized(graph) {
			graph.clear();
		}
		leafCount = 0;
		leafRecountTimer = 0;

		// Containment is gone; the room's air mixes with outside, so its temperature equalizes
		equalizeTemperature();
	}

	/**
	 * @return a set containing all locations
	 */
	public Set<ThreeInts> getLocations() {
		return graph.getKeys();
	}

	/**
	 * @return a copy of all locations, safe to iterate while the blob is being updated
	 */
	public Set<ThreeInts> getLocationsSnapshot() {
		synchronized(graph) {
			return new HashSet<>(graph.getKeys());
		}
	}

	/**
	 * @return the number of elements in the blob
	 */
	public int getBlobSize() {
		return graph.size();
	}

	@Override
	public void run() {
		boolean sealed = false;

		try {
			Stack<ThreeInts> stack = new Stack<>();
			stack.push(blockPos);

			final int maxSize = this.getBlobMaxRadius();
			final HashSet<ThreeInts> addableBlocks = new HashSet<>();

			// Depth first search; non recursive
			while(!stack.isEmpty()) {
				ThreeInts stackElement = stack.pop();
				addableBlocks.add(stackElement);

				for(ForgeDirection dir : SEARCH_ORDER) {
					ThreeInts searchNextPosition = stackElement.getPositionAtOffset(dir);

					// Don't path areas we have already scanned
					if(!graph.contains(searchNextPosition) && !addableBlocks.contains(searchNextPosition)) {

						try {
							if(!isSealed(searchNextPosition)) {
								if(searchNextPosition.getDistanceSquared(this.getRootPosition()) <= maxSize * maxSize) {
									stack.push(searchNextPosition);
									addableBlocks.add(searchNextPosition);
								} else {
									return;
								}
							}
						} catch (Exception e){
							// Catches errors with additional information
							MainRegistry.logger.info("Error: AtmosphereBlob has failed to form correctly due to an error. \nCurrentBlock: " + stackElement + "\tNextPos: " + searchNextPosition + "\tDir: " + dir + "\tStackSize: " + stack.size());
							e.printStackTrace();

							runDepress = false;
							return;
						}
					}
				}
			}

			//only one instance can editing this at a time because this will not run again b/c "worker" is not null
			synchronized (graph) {
				for(ThreeInts addableBlock : addableBlocks) {
					addSingleBlock(addableBlock);
				}

				handler.onBlobCreated(this);
			}
			sealed = true;
		} finally {
			chunks = null;
			// Last, as either one hands the blob back to the world thread
			if(sealed) executing.set(false);
			else failed = true;
		}
	}


	/**
	 * @param world
	 * @param blocks Collection containing affected locations
	 */
	protected void runEffectOnWorldBlocks(World world, Collection<ThreeInts> blocks) {
		ThreeInts root = handler.getRootPosition();
		CBT_Atmosphere newAtmosphere = ChunkAtmosphereManager.proxy.getAtmosphere(world, root.x, root.y, root.z, this);

		for(ThreeInts pos : blocks) {
			final Block block = world.getBlock(pos.x, pos.y, pos.z);
			ChunkAtmosphereManager.proxy.runEffectsOnBlock(newAtmosphere, world, block, pos.x, pos.y, pos.z);
		}
	}

	public void decompress(ThreeInts pos, ForgeDirection dir) {
		World world = handler.getWorld();
		ForgeDirection flow = dir.getOpposite();

		// Cleanroom leaks only hiss when the pressure difference is significant
		if(handler instanceof TileEntityCleanroomController) {
			double inside = ((TileEntityCleanroomController) handler).getTotalPressure();
			double outside = ChunkAtmosphereManager.proxy.getCelestialAtmosphere(world).getPressure();
			if(Math.abs(inside - outside) < TileEntityCleanroomController.DEPRESS_PRESSURE_DIFF) return;
			// Air rushes into a cleanroom holding vacuum
			if(inside < outside) flow = dir;
		}

		EntityDepress depress = new EntityDepress(world, flow, 20);
		depress.posX = pos.x + 0.5;
		depress.posY = pos.y + 0.5;
		depress.posZ = pos.z + 0.5;
		world.spawnEntityInWorld(depress);

		world.playSoundEffect(depress.posX, depress.posY, depress.posZ, "random.explode", 1.0F, 1.6F);
		world.playSoundEffect(depress.posX, depress.posY, depress.posZ, "random.fizz", 1.0F, 0.25F);
	}

	public void checkGrowth() {
		World world = handler.getWorld();

		Iterator<HashMap.Entry<ThreeInts, Integer>> iterator = plants.entrySet().iterator();
		while(iterator.hasNext()) {
			HashMap.Entry<ThreeInts, Integer> entry = iterator.next();
			ThreeInts pos = entry.getKey();
			int oldMeta = entry.getValue();
			Block block = world.getBlock(pos.x, pos.y, pos.z);

			if(!(block instanceof IGrowable)) {
				iterator.remove();
				continue;
			}

			int newMeta = world.getBlockMetadata(pos.x, pos.y, pos.z);

			if(newMeta != oldMeta) {
				entry.setValue(newMeta);
				produce(Math.max(newMeta - oldMeta, 0) * ChunkAtmosphereHandler.CROP_GROWTH_CONVERSION);
			}
		}
	}

	public void addPlant(World world, int x, int y, int z) {
		plants.put(new ThreeInts(x, y, z), world.getBlockMetadata(x, y, z));
	}

	/**
	 * Absorbs CO2 for the leaf blocks in the room and returns the same amount as room air.
	 * The leaf count is cached and only rescanned once per {@link #LEAF_RECOUNT_INTERVAL_SECONDS}.
	 */
	public void updatePhotosynthesis(double seconds) {
		leafRecountTimer -= seconds;
		if(leafRecountTimer <= 0) {
			leafCount = countLeaves();
			leafRecountTimer = LEAF_RECOUNT_INTERVAL_SECONDS;
		}

		if(leafCount <= 0) return;

		double absorbed = handler.absorbCO2(leafCount * ChunkAtmosphereHandler.LEAF_CO2_PER_SECOND * seconds);
		if(absorbed <= 0) return;

		photosynthesisOxygenRemainder += absorbed;
		int whole = (int) photosynthesisOxygenRemainder;
		if(whole > 0) {
			photosynthesisOxygenRemainder -= whole;
			produce(whole);
		}
	}

	private int countLeaves() {
		World world = handler.getWorld();
		int count = 0;

		synchronized(graph) {
			for(ThreeInts pos : graph.getKeys()) {
				if(world.getBlock(pos.x, pos.y, pos.z) instanceof BlockLeaves) count++;
			}
		}

		return count;
	}

}
