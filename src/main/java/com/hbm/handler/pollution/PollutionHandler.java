package com.hbm.handler.pollution;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map.Entry;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm.config.MobConfig;
import com.hbm.config.RadiationConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.state.BodyState;
import com.hbm.dim.state.SolarSystemSavedData;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.entity.mob.glyphid.EntityGlyphid;
import com.hbm.entity.mob.glyphid.EntityGlyphidDigger;
import com.hbm.entity.mob.glyphid.EntityGlyphidScout;
import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.util.ClaimCompat;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.monster.IMob;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.world.WorldEvent;

public class PollutionHandler {
	
	public static final String fileName = "hbmpollution.dat";
	public static ConcurrentHashMap<World, PollutionPerWorld> perWorld = new ConcurrentHashMap();
	
	/** Baserate of soot generation for a furnace-equivalent machine per second */
	public static final float SOOT_PER_SECOND = 1F / 25F;
	/** Baserate of heavy metal generation, balanced around the soot values of combustion engines */
	public static final float HEAVY_METAL_PER_SECOND = 1F / 50F;
	/** Baserate for poison when spilled */
	public static final float POISON_PER_SECOND = 1F / 50F;
	/**
	 * CO2 released into the celestial body's atmosphere per unit of soot, in atm.
	 *
	 * Balanced around a typical industrial base: 10 diesel generators plus 5
	 * furnace-equivalent machines. A diesel generator emits one {@link #SOOT_PER_SECOND}
	 * per second, the same as a furnace, so the base emits 15 * SOOT_PER_SECOND soot/s.
	 * Over 20 hours (72,000 s) that is 15 * (1/25) * 72,000 = 43,200 soot, which should
	 * add about 0.005 atm: 0.005 / 43,200 = 1.157e-7 atm per soot.
	 *
	 * Chimneys that reduce soot therefore also reduce CO2. This is intentional:
	 * cleaner machines produce less of both pollutants.
	 */
	public static final double CO2_PER_SOOT = 0.005D / (15D * SOOT_PER_SECOND * 20D * 60D * 60D);
	/**
	 * CO2 added to a sealed room per unit of soot, in blob units (the same units as
	 * the air pump's fill, where one unit per block is 0.2 atm). One furnace-equivalent
	 * turns ~100 blocks of room air into CO2 in ~40 minutes. Leaf blocks absorb CO2
	 * continuously; see {@link com.hbm.handler.atmosphere.ChunkAtmosphereHandler#LEAF_CO2_PER_SECOND}.
	 */
	public static final double BLOB_CO2_PER_SOOT = 1.0D;
	/** Interval between atmosphere flushes, in ticks (60 seconds). */
	private static final int CO2_FLUSH_INTERVAL_TICKS = 60 * 20;
	/** Interval between atmosphere flushes, in seconds. */
	private static final double CO2_FLUSH_INTERVAL_SECONDS = CO2_FLUSH_INTERVAL_TICKS / 20D;
	/** Half-life of the natural absorption of pollution-made CO2, in seconds (10 hours). */
	private static final double CO2_HALF_LIFE = 10D * 60D * 60D;
	/**
	 * Fraction of the tracked pollution-made CO2 removed per flush, from
	 * {@code 1 - 0.5^(60 s / half-life)}. Natural or terraformed CO2 is never touched.
	 *
	 * With continuous emission {@code r}, tracked pollution CO2 settles at
	 * {@code r * half-life / ln 2}. The reference base on Kerbin settles at about
	 * +0.0036 atm.
	 */
	private static final double CO2_ABSORPTION_PER_FLUSH = 1D - Math.pow(0.5D, CO2_FLUSH_INTERVAL_SECONDS / CO2_HALF_LIFE);
	/** Soft ceiling for tracked pollution-made CO2, in atm (natural CO2 is not counted). */
	private static final double CO2_CEILING = 1.0D;
	/** Emission and absorption changes below this pressure do not trigger an atmosphere edit, in atm. */
	private static final double CO2_MIN_EDIT = 1.0E-6D;
	/** Lower bound for the body-radius emission multiplier. */
	private static final double CO2_SIZE_SCALE_MIN = 0.25D;
	/** Upper bound for the body-radius emission multiplier. */
	private static final double CO2_SIZE_SCALE_MAX = 4.0D;
	/** Accumulated CO2 per body, flushed to the atmosphere once every 60 seconds. */
	public static ConcurrentHashMap<CelestialBody, Double> pendingCO2 = new ConcurrentHashMap();
	/** Un-applied absorption carried between flushes, so sub-threshold decay is not lost. */
	public static HashMap<CelestialBody, Double> pendingCO2Absorption = new HashMap();
	public static Vec3 targetCoords;

	///////////////////////
	/// UTILITY METHODS ///
	///////////////////////
	private static AtmosphereBlob getBlobAt(World world, int x, int y, int z) {
		int[][] offsets = new int[][] {{0, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

		for(int[] offset : offsets) {
			List<AtmosphereBlob> blobs = ChunkAtmosphereManager.proxy.getBlobs(world, x + offset[0], y + offset[1], z + offset[2]);
			if(!blobs.isEmpty()) return blobs.get(0);
		}

		return null;
	}

	public static void incrementPollution(World world, int x, int y, int z, PollutionType type, float amount) {
		
		if(!RadiationConfig.enablePollution) return;

		if(type == PollutionType.SOOT && amount > 0 && world != null && !world.isRemote) {
			AtmosphereBlob blob = getBlobAt(world, x, y, z);

			if(blob != null) {
				synchronized(blob) {
					blob.addCO2(amount * BLOB_CO2_PER_SOOT);
				}
			} else {
				CelestialBody body = CelestialRegistry.getBody(world);
				if(body != null) pendingCO2.merge(body, amount * CO2_PER_SOOT, Double::sum);
			}
		}
		
		PollutionPerWorld ppw = perWorld.get(world);
		if(ppw == null) return;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 6, z >> 6);
		// Writes arrive from TE/entity ticks of several threads under Spool
		synchronized(ppw) {
			PollutionData data = ppw.pollution.computeIfAbsent(pos, k -> new PollutionData());
			data.pollution[type.ordinal()] = MathHelper.clamp_float((float) (data.pollution[type.ordinal()] + amount * MobConfig.pollutionMult), 0F, 10_000F);
		}
	}
	
	public static void decrementPollution(World world, int x, int y, int z, PollutionType type, float amount) {
		incrementPollution(world, x, y, z, type, -amount);
	}
	
	public static void setPollution(World world, int x, int y, int z, PollutionType type, float amount) {
		
		if(!RadiationConfig.enablePollution) return;
		
		PollutionPerWorld ppw = perWorld.get(world);
		if(ppw == null) return;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 6, z >> 6);
		synchronized(ppw) {
			PollutionData data = ppw.pollution.computeIfAbsent(pos, k -> new PollutionData());
			data.pollution[type.ordinal()] = amount;
		}
	}
	
	public static float getPollution(World world, int x, int y, int z, PollutionType type) {
		
		if(!RadiationConfig.enablePollution) return 0;
		
		PollutionPerWorld ppw = perWorld.get(world);
		if(ppw == null) return 0F;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 6, z >> 6);
		PollutionData data = ppw.pollution.get(pos);
		if(data == null) return 0F;
		return data.pollution[type.ordinal()];
	}
	
	public static PollutionData getPollutionData(World world, int x, int y, int z) {
		
		if(!RadiationConfig.enablePollution) return null;
		
		PollutionPerWorld ppw = perWorld.get(world);
		if(ppw == null) return null;
		ChunkCoordIntPair pos = new ChunkCoordIntPair(x >> 6, z >> 6);
		PollutionData data = ppw.pollution.get(pos);
		return data;
	}

	//////////////////////
	/// EVENT HANDLING ///
	//////////////////////
	@SubscribeEvent
	public void onWorldLoad(WorldEvent.Load event) {
		if(!event.world.isRemote && RadiationConfig.enablePollution) {
			WorldServer world = (WorldServer) event.world;
			String dirPath = getDataDir(world);

			try {
				File pollutionFile = new File(dirPath, fileName);

				if(pollutionFile != null) {
					
					if(pollutionFile.exists()) {
						FileInputStream io = new FileInputStream(pollutionFile);
						NBTTagCompound data = CompressedStreamTools.readCompressed(io);
						io.close();
						perWorld.put(event.world, new PollutionPerWorld(data));
					} else {
						perWorld.put(event.world, new PollutionPerWorld());
					}
				}
			} catch(Exception ex) {
				ex.printStackTrace();
			}
		}
	}
	
	@SubscribeEvent
	public void onWorldUnload(WorldEvent.Unload event) {
		if(!event.world.isRemote) perWorld.remove(event.world);
	}

	@SubscribeEvent
	public void onWorldSave(WorldEvent.Save event) {
		if(!event.world.isRemote) {
			WorldServer world = (WorldServer) event.world;
			String dirPath = getDataDir(world);
			File pollutionFile = new File(dirPath, fileName);

			try {
				if(!pollutionFile.getParentFile().exists()) pollutionFile.getParentFile().mkdirs();
				if(!pollutionFile.exists()) pollutionFile.createNewFile();
				PollutionPerWorld ppw = perWorld.get(world);
				if(ppw != null) {
					NBTTagCompound data = ppw.writeToNBT();
					CompressedStreamTools.writeCompressed(data, new FileOutputStream(pollutionFile));
				}
			} catch(Exception ex) {
				System.out.println("Failed to write " + pollutionFile.getAbsolutePath());
				ex.printStackTrace();
			}
		}
	}
	
	public String getDataDir(WorldServer world) {
		String dir = world.getSaveHandler().getWorldDirectory().getAbsolutePath();
		// Crucible and probably Thermos provide dimId by themselves
		String dimId = File.separator + "DIM" + world.provider.dimensionId;
		if(world.provider.dimensionId != 0 && !dir.endsWith(dimId)) {
			dir += dimId;
		}
		dir += File.separator + "data";
		return dir;
	}
	
	//////////////////////////
	/// SYSTEM UPDATE LOOP ///
	//////////////////////////
	int eggTimer = 0;
	int co2Timer = 0;
	@SubscribeEvent
	public void updateSystem(TickEvent.ServerTickEvent event) {
		
		if(event.side == Side.SERVER && event.phase == Phase.END) {
			
			handleWorldDestruction();

			co2Timer++;
			if(co2Timer >= CO2_FLUSH_INTERVAL_TICKS) {
				co2Timer = 0;
				flushCO2();
			}

			eggTimer++;
			if(eggTimer < 60) return;
			eggTimer = 0;
			
			for(Entry<World, PollutionPerWorld> entry : perWorld.entrySet()) {
				// Recompute and swap under the per-world monitor so increments are not lost
				synchronized(entry.getValue()) {
					HashMap<ChunkCoordIntPair, PollutionData> newPollution = new HashMap();
					
					for(Entry<ChunkCoordIntPair, PollutionData> chunk : entry.getValue().pollution.entrySet()) {
						int x = chunk.getKey().chunkXPos;
						int z = chunk.getKey().chunkZPos;
						PollutionData data = chunk.getValue();
						
						float[] pollutionForNeightbors = new float[PollutionType.values().length];
						int S = PollutionType.SOOT.ordinal();
						int H = PollutionType.HEAVYMETAL.ordinal();
						int P = PollutionType.POISON.ordinal();
						
						/* CALCULATION */
						if(data.pollution[S] > 10) {
							pollutionForNeightbors[S] = (float) (data.pollution[S] * 0.05F);
							data.pollution[S] *= 0.8F;
						}

						data.pollution[S] *= 0.99F;
						data.pollution[H] *= 0.9995F;
						
						if(data.pollution[P] > 10) {
							pollutionForNeightbors[P] = data.pollution[P] * 0.025F;
							data.pollution[P] *= 0.9F;
						} else {
							data.pollution[P] *= 0.995F;
						}

						/* SPREADING */
						//apply new data to self
						PollutionData newData = newPollution.get(chunk.getKey());
						if(newData == null) newData = new PollutionData();
						
						boolean shouldPut = false;
						for(int i = 0; i < newData.pollution.length; i++) {
							newData.pollution[i] += data.pollution[i];
							if(newData.pollution[i] > 0) shouldPut = true;
						}
						if(shouldPut) newPollution.put(chunk.getKey(), newData);
						
						//apply neighbor data to neighboring chunks
						int[][] offsets = new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
						for(int[] offset : offsets) {
							ChunkCoordIntPair offPos = new ChunkCoordIntPair(x + offset[0], z + offset[1]);
							PollutionData offsetData = newPollution.get(offPos);
							if(offsetData == null) offsetData = new PollutionData();
							
							shouldPut = false;
							for(int i = 0; i < offsetData.pollution.length; i++) {
								offsetData.pollution[i] += pollutionForNeightbors[i];
								if(offsetData.pollution[i] > 0) shouldPut = true;
							}
							if(shouldPut) newPollution.put(offPos, offsetData);
						}
					}
					
					entry.getValue().pollution.clear();
					entry.getValue().pollution.putAll(newPollution);
				}
			}
		}
	}

	/**
	 * Scales emissions by surface area relative to Kerbin: {@code (Kerbin radius / body radius)^2},
	 * clamped to [{@link #CO2_SIZE_SCALE_MIN}, {@link #CO2_SIZE_SCALE_MAX}], so the same soot
	 * changes a small moon's atmosphere more than a large planet's.
	 */
	private static double getCO2SizeScale(CelestialBody body) {
		CelestialBody kerbin = CelestialRegistry.kerbin();
		if(kerbin == null || body.radiusKm <= 0) return 1D;
		double ratio = kerbin.radiusKm / body.radiusKm;
		return MathHelper.clamp_double(ratio * ratio, CO2_SIZE_SCALE_MIN, CO2_SIZE_SCALE_MAX);
	}

	protected static void flushCO2() {
		// Returns null when the server or the overworld is unavailable
		SolarSystemSavedData data = SolarSystemSavedData.get();
		if(data == null) return;
		WorldServer world = MinecraftServer.getServer().worldServerForDimension(0);

		for(CelestialBody body : CelestialRegistry.all()) {
			double pendingAmount = pendingCO2.getOrDefault(body, 0D);

			CBT_Atmosphere current = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
			if(current == null) {
				// Airless bodies only run machines inside sealed atmosphere blobs, and a hot
				// body's atmosphere may have boiled off. Never create or resurrect one here;
				// the pending CO2 belongs to an atmosphere that no longer exists.
				pendingCO2.remove(body);
				pendingCO2Absorption.remove(body);
				data.setPollutionCO2(body, 0D);
				continue;
			}

			BodyState state = data.getState(body);
			double tracked = state != null ? state.pollutionCO2 : 0D;
			double currentCO2 = current.getPressure(Fluids.CARBONDIOXIDE);

			// Something else may have removed CO2; never absorb more than actually present.
			if(tracked > currentCO2) tracked = currentCO2;

			// A full atmosphere with no CO2 entry can never take the emission, so drop it
			// instead of carrying it in pendingCO2 forever.
			if(!current.hasFluid(Fluids.CARBONDIOXIDE, 0D) && current.fluids.size() >= CBT_Atmosphere.MAX_FLUIDS) {
				pendingCO2.remove(body);
				pendingAmount = 0D;
			}

			double scaledEmission = pendingAmount * getCO2SizeScale(body);
			boolean emitted = scaledEmission >= CO2_MIN_EDIT;

			if(emitted) {
				pendingCO2.remove(body);
				// Near the ceiling the air takes less of it; the rest is lost, not kept pending
				scaledEmission *= Math.max(0D, 1D - tracked / CO2_CEILING);
				tracked += scaledEmission;
			}

			double absorbed = 0D;
			if(tracked < CO2_MIN_EDIT) {
				// Consume the negligible remainder and zero the tracker in one final edit.
				absorbed = tracked;
				tracked = 0D;
				pendingCO2Absorption.remove(body);
			} else {
				// Parts of the decay that fall below the edit threshold are carried over,
				// so a small but non-zero residue still drains instead of lingering.
				double unapplied = pendingCO2Absorption.getOrDefault(body, 0D) + tracked * CO2_ABSORPTION_PER_FLUSH;

				if(unapplied >= CO2_MIN_EDIT) {
					// tracked never exceeds the CO2 present after this flush's emission
					absorbed = Math.min(unapplied, tracked);
					tracked -= absorbed;
					unapplied -= absorbed;

					if(tracked < CO2_MIN_EDIT) {
						absorbed += tracked;
						tracked = 0D;
						unapplied = 0D;
					}
				}

				pendingCO2Absorption.put(body, unapplied);
			}

			if(emitted || absorbed > 0D) {
				final double emission = emitted ? scaledEmission : 0D;
				final double absorption = absorbed;
				CelestialState.edit(world, body, CBT_Atmosphere.class, atmo -> {
					if(emission > 0D) atmo.emit(Fluids.CARBONDIOXIDE, emission);
					if(absorption > 0D) atmo.consume(Fluids.CARBONDIOXIDE, absorption);
				});
			}

			data.setPollutionCO2(body, tracked);
		}
	}

	protected static final float DESTRUCTION_THRESHOLD = 15F;
	protected static final int DESTRUCTION_COUNT = 5;
	
	protected static void handleWorldDestruction() {
		
		for(Entry<World, PollutionPerWorld> entry : perWorld.entrySet()) {
			
			World world = entry.getKey();
			WorldServer serv = (WorldServer) world;
			ChunkProviderServer provider = (ChunkProviderServer) serv.getChunkProvider();
			
			for(Entry<ChunkCoordIntPair, PollutionData> pollution : entry.getValue().pollution.entrySet()) {
				
				float poison = pollution.getValue().pollution[PollutionType.POISON.ordinal()];
				if(poison < DESTRUCTION_THRESHOLD) continue;
				
				ChunkCoordIntPair entryPos = pollution.getKey();
				
				for(int i = 0; i < DESTRUCTION_COUNT; i++) {
					int x = (entryPos.chunkXPos << 6) + world.rand.nextInt(64);
					int z = (entryPos.chunkZPos << 6) + world.rand.nextInt(64);
					
					if(provider.chunkExists(x >> 4, z >> 4) && ClaimCompat.explosionsAllowed(world, x, z)) {
						int y = world.getHeightValue(x, z) - world.rand.nextInt(3) + 1;
						Block b = world.getBlock(x, y, z);
						
						if(b == Blocks.grass || (b == Blocks.dirt && world.getBlockMetadata(x, y, z) == 0)) {
							world.setBlock(x, y, z, Blocks.dirt, 1, 3);
						} else if(b == Blocks.tallgrass || b.getMaterial() == Material.leaves || b.getMaterial() == Material.plants) {
							world.setBlock(x, y, z, Blocks.air);
						}
					}
				}
			}
		}
	}

	//////////////////////
	/// DATA STRUCTURE ///
	//////////////////////
	public static class PollutionPerWorld {
		public ConcurrentHashMap<ChunkCoordIntPair, PollutionData> pollution = new ConcurrentHashMap();
		
		public PollutionPerWorld() { }
		
		public PollutionPerWorld(NBTTagCompound data) {
			
			NBTTagList list = data.getTagList("entries", 10);
			
			for(int i = 0; i < list.tagCount(); i++) {
				NBTTagCompound nbt = list.getCompoundTagAt(i);
				int chunkX = nbt.getInteger("chunkX");
				int chunkZ = nbt.getInteger("chunkZ");
				pollution.put(new ChunkCoordIntPair(chunkX, chunkZ), PollutionData.fromNBT(nbt));
			}
		}
		
		public NBTTagCompound writeToNBT() {
			
			NBTTagCompound data = new NBTTagCompound();
			
			NBTTagList list = new NBTTagList();
			
			for(Entry<ChunkCoordIntPair, PollutionData> entry : pollution.entrySet()) {
				NBTTagCompound nbt = new NBTTagCompound();
				nbt.setInteger("chunkX", entry.getKey().chunkXPos);
				nbt.setInteger("chunkZ", entry.getKey().chunkZPos);
				entry.getValue().toNBT(nbt);
				list.appendTag(nbt);
			}
			
			data.setTag("entries", list);
			
			return data;
		}
	}
	
	public static class PollutionData {
		public float[] pollution = new float[PollutionType.values().length];
		
		public static PollutionData fromNBT(NBTTagCompound nbt) {
			PollutionData data = new PollutionData();
			
			for(int i = 0; i < PollutionType.values().length; i++) {
				data.pollution[i] = nbt.getFloat(PollutionType.values()[i].name().toLowerCase(Locale.US));
			}
			
			return data;
		}
		
		public void toNBT(NBTTagCompound nbt) {
			for(int i = 0; i < PollutionType.values().length; i++) {
				nbt.setFloat(PollutionType.values()[i].name().toLowerCase(Locale.US), pollution[i]);
			}
		}
	}
	
	public static enum PollutionType {
		SOOT, POISON, HEAVYMETAL, FALLOUT;
	}
	
	///////////////////
	/// MOB EFFECTS ///
	///////////////////

	public static final UUID maxHealth = UUID.fromString("25462f6c-2cb2-4ca8-9b47-3a011cc61207");
	public static final UUID attackDamage = UUID.fromString("8f442d7c-d03f-49f6-a040-249ae742eed9");
	
	@SubscribeEvent
	public void decorateMob(LivingSpawnEvent event) {
		
		if(!RadiationConfig.enablePollution) return;
		
		World world = event.world;
		if(world.isRemote) return;
		EntityLivingBase living = event.entityLiving;
		
		PollutionData data = getPollutionData(world, (int) Math.floor(event.x), (int) Math.floor(event.y), (int) Math.floor(event.z));
		if(data == null) return;
		
		if(living instanceof IMob && !(living instanceof EntityGlyphid)) {
			
			if(data.pollution[PollutionType.SOOT.ordinal()] > RadiationConfig.buffMobThreshold) {
				if(living.getEntityAttribute(SharedMonsterAttributes.maxHealth) != null && living.getEntityAttribute(SharedMonsterAttributes.maxHealth).getModifier(maxHealth) == null) living.getEntityAttribute(SharedMonsterAttributes.maxHealth).applyModifier(new AttributeModifier(maxHealth, "Soot Anger Health Increase", 1D, 1));
				if(living.getEntityAttribute(SharedMonsterAttributes.attackDamage) != null && living.getEntityAttribute(SharedMonsterAttributes.attackDamage).getModifier(attackDamage) == null) living.getEntityAttribute(SharedMonsterAttributes.attackDamage).applyModifier(new AttributeModifier(attackDamage, "Soot Anger Damage Increase", 1.5D, 1));
				living.heal(living.getMaxHealth());
			}
		}
	}
	///RAMPANT MODE STUFFS///

	@SubscribeEvent
	public void rampantTargetSetter(PlayerSleepInBedEvent event){
		if (MobConfig.rampantGlyphidGuidance) targetCoords = Vec3.createVectorHelper(event.x, event.y, event.z);
	}

	@SubscribeEvent
	public void rampantScoutPopulator(WorldEvent.PotentialSpawns event){
		
		if(MobConfig.rampantNaturalScoutSpawn && !event.world.isRemote && event.world.provider.dimensionId == 0 && event.world.canBlockSeeTheSky(event.x, event.y, event.z) && !event.isCanceled()) {

					if (event.world.rand.nextInt(MobConfig.rampantScoutSpawnChance) == 0) {

						float soot = PollutionHandler.getPollution(event.world, event.x, event.y, event.z, PollutionType.SOOT);

						if (soot >= MobConfig.rampantScoutSpawnThresh) {
							EntityGlyphidScout scout = new EntityGlyphidScout(event.world);
							scout.setLocationAndAngles(event.x, event.y, event.z, event.world.rand.nextFloat() * 360.0F, 0.0F);
							if(scout.isValidLightLevel()) {
								//escort for the scout, which can also deal with obstacles
								EntityGlyphidDigger digger = new EntityGlyphidDigger(event.world);
								scout.setLocationAndAngles(event.x, event.y, event.z, event.world.rand.nextFloat() * 360.0F, 0.0F);
								digger.setLocationAndAngles(event.x, event.y, event.z, event.world.rand.nextFloat() * 360.0F, 0.0F);
								if(scout.getCanSpawnHere()) event.world.spawnEntityInWorld(scout);
								if(digger.getCanSpawnHere()) event.world.spawnEntityInWorld(digger);
							}
						}
					}
				}

	}

}
