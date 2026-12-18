package com.hbm.handler.atmosphere;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.GeneralConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Atmosphere.FluidEntry;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.handler.EntityEffectHandler;
import com.hbm.handler.ThreeInts;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Corrosive;
import com.hbm.inventory.fluid.trait.FT_Poison;
import com.hbm.inventory.fluid.trait.FT_Toxin;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityCleanroomController;
import com.hbm.util.Tuple.Pair;

import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.relauncher.ReflectionHelper;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFire;
import net.minecraft.block.BlockRedstoneTorch;
import net.minecraft.block.BlockTorch;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.event.world.WorldEvent;

public class ChunkAtmosphereHandler {

	// Misnomer, this isn't actually "chunk" based, but instead a global handler
	// ah who feckin cares, for all you need to know, this is _magic_
	// Breathe easy, bub

	// accessed from several dimension threads
	private ConcurrentHashMap<Integer, ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob>> worldBlobs = new ConcurrentHashMap<>();
	private final int MAX_BLOB_RADIUS = 256;

	// The dead-world verdict is cached per dimension since it only needs to be recomputed periodically.
	// Threads: the per-dimension world tick (isDeadWorld) and WorldEvent.Unload.
	private ConcurrentHashMap<Integer, Boolean> deadWorldCache = new ConcurrentHashMap<>();
	private ConcurrentHashMap<Integer, Long> deadWorldCacheTime = new ConcurrentHashMap<>();
	private static final int SPAWN_CACHE_INTERVAL = 100;

	// Spawn flags are cleared only for the span of WorldServer.tick(), so SpawnerAnimals skips the whole
	// spawn pass on dead worlds without iterating chunks or constructing entities. They are restored at the
	// end of every tick, so difficulty changes and server settings are never overwritten.
	// Threads: the per-dimension world tick (START and END phases) and WorldEvent.Unload.
	private ConcurrentHashMap<Integer, boolean[]> savedSpawnFlags = new ConcurrentHashMap<>();

	private static final Field spawnHostileMobs = ReflectionHelper.findField(World.class, "spawnHostileMobs", "field_72985_G");
	private static final Field spawnPeacefulMobs = ReflectionHelper.findField(World.class, "spawnPeacefulMobs", "field_72992_H");

	// Blob temperature eases once per this many ticks; thermal-power machines spread a cycle's worth across it
	public static final int TEMPERATURE_INTERVAL = 20;

	// Partial pressure (in bar, ~10 mbar) at which a toxic or poisonous gas makes an atmosphere lethal
	private static final double TOXIC_PRESSURE = 0.01D;

	// How much oxygen is produced by various growing plants, in blob units.
	// CO2 is not consumed by growth events; leaf blocks absorb it continuously instead.
	// Balanced around these amounts of plants providing for a single pressurized room:
	//  * 200 crops (300s per stage)
	public static final int CROP_GROWTH_CONVERSION = 15; // per stage
	public static final int GRASS_GROWTH_CONVERSION = 100; // per block

	/**
	 * CO2 absorbed by each leaf block per second, in blob units.
	 *
	 * A furnace-equivalent emits 0.04 blob units of CO2 per second
	 * ({@link com.hbm.handler.pollution.PollutionHandler#SOOT_PER_SECOND} *
	 * {@link com.hbm.handler.pollution.PollutionHandler#BLOB_CO2_PER_SOOT}), so about
	 * 40 leaves (roughly one small oak) offset a single furnace.
	 */
	public static final double LEAF_CO2_PER_SECOND = 0.001D;

	/*
	 * Methods to get information about the current atmosphere
	 */
	public CBT_Atmosphere getAtmosphere(Entity entity) {
		return getAtmosphere(entity.worldObj, MathHelper.floor_double(entity.posX), MathHelper.floor_double(entity.posY + entity.getEyeHeight()), MathHelper.floor_double(entity.posZ), null);
	}

	public CBT_Atmosphere getAtmosphere(World world, int x, int y, int z) {
		return getAtmosphere(world, x, y, z, null);
	}

	public CBT_Atmosphere getAtmosphere(World world, int x, int y, int z, AtmosphereBlob excludeBlob) {
		ThreeInts pos = new ThreeInts(x, y, z);
		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(world.provider.dimensionId);
		if(blobs == null) return null;

		CBT_Atmosphere atmosphere = null;
		AtmosphereBlob cleanroomBlob = null;

		for(AtmosphereBlob blob : blobs.values()) {
			if(blob == excludeBlob) continue;

			if(blob.contains(pos) && blob.handler instanceof TileEntityCleanroomController) {
				atmosphere = ((TileEntityCleanroomController) blob.handler).getCompositionAtmosphere();
				cleanroomBlob = blob;
				break;
			}
		}

		if(atmosphere == null) atmosphere = getCelestialAtmosphere(world);

		for(AtmosphereBlob blob : blobs.values()) {
			if(blob == excludeBlob || blob == cleanroomBlob) continue;

			if(blob.contains(pos)) {
				double pressure = blob.handler.getFluidPressure();
				if(pressure < 0) {
					atmosphere.reduce(pressure);
				} else {
					atmosphere.add(blob.handler.getFluidType(), pressure);
				}

				double co2Pressure = blob.handler.getCO2Pressure();
				if(co2Pressure > 0) {
					atmosphere.add(Fluids.CARBONDIOXIDE, co2Pressure);
				}
			}
		}

		if(atmosphere.fluids.size() == 0) return null;

		return atmosphere;
	}

	// returns a atmosphere that is safe for modification
	public CBT_Atmosphere getCelestialAtmosphere(World world) {
		CBT_Atmosphere atmosphere = CelestialState.getAtmosphere(world);
		return atmosphere != null ? atmosphere.copy() : new CBT_Atmosphere();
	}

	public List<AtmosphereBlob> getBlobs(World world, int x, int y, int z) {
		List<AtmosphereBlob> inBlobs = new ArrayList<AtmosphereBlob>();

		ThreeInts pos = new ThreeInts(x, y, z);
		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(world.provider.dimensionId);

		if(blobs == null) return inBlobs;

		for(AtmosphereBlob blob : blobs.values()) {
			if(blob.contains(pos)) {
				inBlobs.add(blob);
			}
		}

		return inBlobs;
	}

	public boolean hasAtmosphere(World world, int x, int y, int z) {
		ThreeInts pos = new ThreeInts(x, y, z);
		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(world.provider.dimensionId);

		if(blobs == null) return false;

		for(AtmosphereBlob blob : blobs.values()) {
			if(blob.contains(pos)) {
				return true;
			}
		}

		return false;
	}

	// Sealed-room air temperature (Celsius) at this position, or NaN if not inside any bubble (also NaN on the
	// client, where the blob system doesn't exist) - callers should fall back to celestial. Overlaps: coldest wins.
	public float getRoomTemperature(World world, int x, int y, int z) {
		ThreeInts pos = new ThreeInts(x, y, z);
		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(world.provider.dimensionId);

		if(blobs == null) return Float.NaN;

		float temperature = Float.NaN;
		for(AtmosphereBlob blob : blobs.values()) {
			if(blob.contains(pos)) {
				float blobTemp = blob.getTemperature();
				if(Float.isNaN(temperature) || blobTemp < temperature) temperature = blobTemp;
			}
		}

		return temperature;
	}

	protected List<AtmosphereBlob> getBlobsWithinRadius(World world, ThreeInts pos) {
		return getBlobsWithinRadius(world, pos, MAX_BLOB_RADIUS);
	}

	protected List<AtmosphereBlob> getBlobsWithinRadius(World world, ThreeInts pos, int radius) {
		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(world.provider.dimensionId);
		List<AtmosphereBlob> list = new LinkedList<AtmosphereBlob>();

		if(blobs == null) return list;

		double radiusSqr = radius * radius;

		for(AtmosphereBlob blob : blobs.values()) {
			if(blob.getRootPosition().getDistanceSquared(pos) <= radiusSqr) {
				list.add(blob);
			}
		}

		return list;
	}

	// Assuming 21% AIR/9% OXY is required for breathable atmosphere
	public boolean canBreathe(EntityLivingBase entity) {
		CBT_Atmosphere atmosphere = getAtmosphere(entity);

		if(GeneralConfig.enableDebugMode && entity instanceof EntityPlayer && entity.worldObj.getTotalWorldTime() % 20 == 0) {
			if(atmosphere != null && atmosphere.fluids.size() > 0) {
				for(FluidEntry entry : atmosphere.fluids) {
					MainRegistry.logger.info("Atmosphere: " + entry.fluid.getUnlocalizedName() + " - " + entry.pressure + "bar");
				}
			} else {
				MainRegistry.logger.info("Atmosphere: TOTAL VACUUM");
			}
		}

		return canBreathe(atmosphere);
	}

	public boolean canBreathe(CBT_Atmosphere atmosphere) {
		return atmosphere != null && (atmosphere.hasFluid(Fluids.AIR, 0.21) || atmosphere.hasFluid(Fluids.OXYGEN, 0.09));
	}

	// Is the air pressure high enough to support liquids
	public boolean hasLiquidPressure(CBT_Atmosphere atmosphere) {
		return atmosphere != null && atmosphere.getPressure() >= 0.19D;
	}

	public boolean canIceMelt(World world, int x, int y, int z) {
		// Ice seals for the atmosphere, so its own cell reads as outside air and the neighbours decide
		if(!(world.provider instanceof WorldProviderCelestial) && !(world.provider instanceof WorldProviderOrbit)) return true;

		for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
			if(hasLiquidPressure(getAtmosphere(world, x + dir.offsetX, y + dir.offsetY, z + dir.offsetZ))) return true;
		}

		return false;
	}

	public boolean willCorrode(EntityLivingBase entity) {
		return willCorrode(getAtmosphere(entity));
	}

	public boolean willCorrode(CBT_Atmosphere atmosphere) {
		return atmosphere != null && atmosphere.hasTrait(FT_Corrosive.class, 0.2);
	}

	// Is the atmosphere harmful enough to be lethal, from toxins, poisons or corrosive gases
	public boolean isToxic(CBT_Atmosphere atmosphere) {
		return atmosphere != null && (atmosphere.hasTrait(FT_Toxin.class, TOXIC_PRESSURE) || atmosphere.hasTrait(FT_Poison.class, TOXIC_PRESSURE) || willCorrode(atmosphere));
	}

	/**
	 * Actions to rectify world status based on atmosphere
	 */
	private boolean runEffectsOnBlock(CBT_Atmosphere atmosphere, World world, Block block, int x, int y, int z, boolean fetchAtmosphere) {
		boolean requiresPressure = block == Blocks.water || block == Blocks.flowing_water;
		boolean requiresO2 = (block instanceof BlockTorch && !(block instanceof BlockRedstoneTorch)) || block instanceof BlockFire;
		boolean requiresCO2 = block instanceof IPlantable;

		if(!requiresO2 && !requiresCO2 && !requiresPressure) return false;

		if(fetchAtmosphere) {
			atmosphere = getAtmosphere(world, x, y, z);
		}

		boolean canExist = true;

		if(requiresO2) {
			// Check for an atmosphere and destroy torches if there is insufficient oxygen
			canExist = !(atmosphere == null || (!atmosphere.hasFluid(Fluids.OXYGEN, 0.09) && !atmosphere.hasFluid(Fluids.AIR, 0.21)));
		} else if(requiresPressure) {
			canExist = hasLiquidPressure(atmosphere);
		} else if(requiresCO2) {
			// TODO: Make plants rely on CO2 once CO2 is more readily available (via natural gas most likely)
			if(block instanceof IPlantableBreathing) {
				canExist = ((IPlantableBreathing) block).canBreathe(atmosphere);
			} else {
				canExist = !(atmosphere == null || (!atmosphere.hasFluid(Fluids.OXYGEN, 0.01) && !atmosphere.hasFluid(Fluids.AIR, 0.1)));
			}
		}

		if(canExist) return false;

		block.dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
		world.setBlockToAir(x, y, z);

		return true;
	}

	public boolean runEffectsOnBlock(CBT_Atmosphere atmosphere, World world, Block block, int x, int y, int z) {
		return runEffectsOnBlock(atmosphere, world, block, x, y, z, false);
	}

	public boolean runEffectsOnBlock(World world, Block block, int x, int y, int z) {
		return runEffectsOnBlock(null, world, block, x, y, z, true);
	}


	/*
	 * Registration methods
	 */
	public void registerAtmosphere(IAtmosphereProvider handler) {
		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(handler.getWorld().provider.dimensionId);
		if(blobs == null) return;

		AtmosphereBlob blob = blobs.get(handler);

		if(blob == null) {
			AtmosphereBlob created = new AtmosphereBlob(handler);
			created.addBlock(handler.getRootPosition());
			blobs.putIfAbsent(handler, created);
		}
	}

	public void unregisterAtmosphere(IAtmosphereProvider handler) {
		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(handler.getWorld().provider.dimensionId);
		if(blobs == null) return;
		blobs.remove(handler);
	}


	/*
	 * Hooks to update our volumes as necessary
	 */
	public void onSealableChange(World world, ThreeInts pos, IBlockSealable sealable, List<AtmosphereBlob> nearbyBlobs) {
		if(world.isRemote) return;

		if(sealable.isSealed(world, pos.x, pos.y, pos.z)) {
			for(AtmosphereBlob blob : nearbyBlobs) {
				if(blob.contains(pos)) {
					blob.removeBlock(pos);
				} else if(!blob.contains(blob.getRootPosition())) {
					blob.runDepress = false;
					blob.addBlock(blob.getRootPosition());
				}
			}
		} else {
			onBlockRemoved(world, pos);
		}
	}

	private void onBlockPlaced(World world, ThreeInts pos) {
		if(!AtmosphereBlob.isBlockSealed(world, pos)) return;

		List<AtmosphereBlob> nearbyBlobs = getBlobsWithinRadius(world, pos);
		for(AtmosphereBlob blob : nearbyBlobs) {
			if(blob.contains(pos)) {
				blob.removeBlock(pos);
			} else if(!blob.contains(blob.getRootPosition())) {
				blob.runDepress = false;
				blob.addBlock(blob.getRootPosition());
			}
		}
	}

	private void onBlockRemoved(World world, ThreeInts pos) {
		List<AtmosphereBlob> nearbyBlobs = getBlobsWithinRadius(world, pos);
		for(AtmosphereBlob blob : nearbyBlobs) {
			// Make sure that a block can actually be attached to the blob
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				if(blob.contains(pos.getPositionAtOffset(dir))) {
					blob.runDepress = true;
					blob.depressDir = dir;
					blob.addBlock(pos);
					break;
				}
			}
		}
	}


	/*
	 * Event handlers
	 */
	public void receiveWorldLoad(WorldEvent.Load event) {
		if(event.world.isRemote) return;
		worldBlobs.put(event.world.provider.dimensionId, new ConcurrentHashMap<>());
		growthMap.put(event.world.provider.dimensionId, new ConcurrentLinkedQueue<>());
	}

	public void receiveWorldUnload(WorldEvent.Unload event) {
		if(event.world.isRemote) return;
		worldBlobs.remove(event.world.provider.dimensionId);
		growthMap.remove(event.world.provider.dimensionId);
		deadWorldCache.remove(event.world.provider.dimensionId);
		deadWorldCacheTime.remove(event.world.provider.dimensionId);
		savedSpawnFlags.remove(event.world.provider.dimensionId);
	}

	private boolean isDeadWorld(World world) {
		int dimension = world.provider.dimensionId;
		long time = world.getTotalWorldTime();

		Long cachedTime = deadWorldCacheTime.get(dimension);
		Boolean cached = deadWorldCache.get(dimension);

		if(cachedTime != null && cached != null && time >= cachedTime && time - cachedTime < SPAWN_CACHE_INTERVAL) return cached;

		boolean dead = computeDeadWorld(world);
		deadWorldCacheTime.put(dimension, time);
		deadWorldCache.put(dimension, dead);
		return dead;
	}

	private boolean computeDeadWorld(World world) {
		CelestialBody body = CelestialRegistry.getBody(world);
		if(body == null) return false;
		if(world.provider instanceof WorldProviderOrbit) return false;

		float temperature = CBT_Temperature.getCurrentTemperature(world, body, 0, 64, 0);
		if(temperature > EntityEffectHandler.TEMP_HOT_THRESHOLD) return true;
		if(temperature < EntityEffectHandler.TEMP_COLD_THRESHOLD) return true;

		CBT_Atmosphere atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
		return !canBreathe(atmosphere) || isToxic(atmosphere);
	}

	public void receiveWorldTick(TickEvent.WorldTickEvent tick) {
		if(tick.world.isRemote) return;

		if(tick.phase == Phase.START) {
			skipDeadWorldSpawning(tick.world);
			return;
		}

		restoreSpawnFlags(tick.world);

		tickTerraforming(tick.world);

		if(tick.world.getTotalWorldTime() % TEMPERATURE_INTERVAL != 0) return;

		ConcurrentHashMap<IAtmosphereProvider, AtmosphereBlob> blobs = worldBlobs.get(tick.world.provider.dimensionId);
		if(blobs == null) return;

		double seconds = TEMPERATURE_INTERVAL / 20D;
		for(AtmosphereBlob blob : blobs.values()) {
			blob.checkGrowth();
			blob.updatePhotosynthesis(seconds);
			blob.updateTemperature();
		}
	}

	private void skipDeadWorldSpawning(World world) {
		int dimension = world.provider.dimensionId;
		if(savedSpawnFlags.containsKey(dimension)) return;
		if(!isDeadWorld(world)) return;

		try {
			boolean hostile = spawnHostileMobs.getBoolean(world);
			boolean peaceful = spawnPeacefulMobs.getBoolean(world);
			savedSpawnFlags.put(dimension, new boolean[] { hostile, peaceful });
			world.setAllowedSpawnTypes(false, false);
		} catch(Exception e) {
			MainRegistry.logger.warn("Failed to suppress natural spawning on dead world " + dimension, e);
		}
	}

	private void restoreSpawnFlags(World world) {
		boolean[] flags = savedSpawnFlags.remove(world.provider.dimensionId);
		if(flags == null) return;

		world.setAllowedSpawnTypes(flags[0], flags[1]);
	}

	public void receiveBlockPlaced(BlockEvent.PlaceEvent event) {
		if(event.world.isRemote) return;
		if(runEffectsOnBlock(event.world, event.block, event.x, event.y, event.z)) return;
		if(event.block instanceof net.minecraft.block.IGrowable) trackPlant(event.world, event.x, event.y, event.z);
		onBlockPlaced(event.world, new ThreeInts(event.x, event.y, event.z));
	}

	public void receiveBlockBroken(BlockEvent.BreakEvent event) {
		if(event.world.isRemote) return;
		onBlockRemoved(event.world, new ThreeInts(event.x, event.y, event.z));
	}

	// Stores explosion events to execute unsealing after they complete, and the blocks that actually unseal from the explosion
	// Threads: appended from any dimension thread (receiveDetonate), drained by the Server thread (receiveServerTick).
	private static Queue<Pair<ExplosionEvent.Detonate, List<ThreeInts>>> explosions = new ConcurrentLinkedQueue<>();

	// For every affected blob, attempt addBlock once for the first valid position only
	// This just stores the affected blocks, since the explosion hasn't actually occurred yet
	public void receiveDetonate(ExplosionEvent.Detonate event) {
		if(event.world.isRemote) return;
		List<ThreeInts> unsealingBlocks = new ArrayList<ThreeInts>();
		for(ChunkPosition block : event.getAffectedBlocks()) {
			if(AtmosphereBlob.isBlockSealed(event.world, block.chunkPosX, block.chunkPosY, block.chunkPosZ)) {
				unsealingBlocks.add(new ThreeInts(block.chunkPosX, block.chunkPosY, block.chunkPosZ));
			}
		}
		explosions.add(new Pair<>(event, unsealingBlocks));
	}

	// If we stored any explosions, process them now
	public void receiveServerTick(TickEvent.ServerTickEvent tick) {
		if(tick.phase == Phase.END) return;

		Pair<ExplosionEvent.Detonate, List<ThreeInts>> queued;
		while((queued = explosions.poll()) != null) {
			ExplosionEvent.Detonate event = queued.key;
			ThreeInts explosion = new ThreeInts(MathHelper.floor_double(event.explosion.explosionX), MathHelper.floor_double(event.explosion.explosionY), MathHelper.floor_double(event.explosion.explosionZ));
			List<AtmosphereBlob> nearbyBlobs = getBlobsWithinRadius(event.world, explosion, MAX_BLOB_RADIUS + MathHelper.ceiling_float_int(event.explosion.explosionSize));

			for(ThreeInts pos : queued.value) {
				if(nearbyBlobs.size() == 0) break;

				Iterator<AtmosphereBlob> iterator = nearbyBlobs.iterator();

				while(iterator.hasNext()) {
					AtmosphereBlob blob = iterator.next();
					for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
						if(blob.contains(pos.getPositionAtOffset(dir))) {
							blob.runDepress = true;
							blob.depressDir = dir;
							blob.addBlock(pos);
							iterator.remove();
							break;
						}
					}
				}
			}
		}
	}

	public void trackPlant(World world, int x, int y, int z) {
		ThreeInts pos = new ThreeInts(x, y, z);

		List<AtmosphereBlob> nearbyBlobs = getBlobsWithinRadius(world, pos);
		for(AtmosphereBlob blob : nearbyBlobs) {
			if(blob.contains(pos)) {
				blob.addPlant(world, x, y, z);
			}
		}
	}

	// accessed from several dimension threads
	private static ConcurrentHashMap<Integer, Queue<Growth>> growthMap = new ConcurrentHashMap<>();

	private void tickTerraforming(World world) {
		Queue<Growth> growths = growthMap.get(world.provider.dimensionId);
		if(growths == null) return;

		for(int g = 0; g < 64; g++) {
			Growth growth = growths.poll();

			if(growth == null) return;

			for(int i = 0; i < 4; i++) {
				ForgeDirection dir = ForgeDirection.VALID_DIRECTIONS[world.rand.nextInt(4) + 2];

				int x = growth.x + dir.offsetX;
				int z = growth.z + dir.offsetZ;

				for(int y = growth.y + 1; y >= growth.y - 1; y--) {
					Block block = world.getBlock(x, y, z);

					boolean shouldReplace = growth.from != null
						? block == growth.from
						: block == Blocks.dirt || block == ModBlocks.waste_earth || block == ModBlocks.dirt_dead || block == ModBlocks.dirt_oily;

					if(shouldReplace) {
						world.setBlock(x, y, z, growth.into);

						if(growth.into == Blocks.grass) world.playAuxSFX(2005, x, y + 1, z, 0);

						if(growth.time > 0) addGrowth(world, growth.from, growth.into, x, y, z, growth.time - 1);

						return;
					}
				}
			}
		}
	}

	public void addGrowth(World world, Block into, int x, int y, int z, int size) {
		addGrowth(world, null, into, x, y, z, size);
	}

	public void addGrowth(World world, Block into, int x, int y, int z, int count, int size) {
		addGrowth(world, null, into, x, y, z, count, size);
	}

	public void addGrowth(World world, Block from, Block into, int x, int y, int z, int size) {
		Queue<Growth> growths = growthMap.get(world.provider.dimensionId);
		if(growths == null) return;
		growths.add(new Growth(from, into, x, y, z, size));
	}

	public void addGrowth(World world, Block from, Block into, int x, int y, int z, int count, int size) {
		Queue<Growth> growths = growthMap.get(world.provider.dimensionId);
		if(growths == null) return;
		for(int i = 0; i < count; i++) {
			growths.add(new Growth(from, into, x, y, z, size));
		}
	}

	private static class Growth {

		public final Block from;
		public final Block into;
		public final int time; // remaining

		public final int x;
		public final int y;
		public final int z;

		public Growth(Block from, Block into, int x, int y, int z, int time) {
			this.from = from;
			this.into = into;
			this.time = time;

			this.x = x;
			this.y = y;
			this.z = z;
		}

	}

}
