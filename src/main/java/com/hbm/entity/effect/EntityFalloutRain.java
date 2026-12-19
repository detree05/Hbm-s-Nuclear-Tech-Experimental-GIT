package com.hbm.entity.effect;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.generic.BlockSellafieldOre;
import com.hbm.config.BombConfig;
import com.hbm.config.FalloutConfigJSON;
import com.hbm.config.FalloutConfigJSON.FalloutEntry;
import com.hbm.config.WorldConfig;
import com.hbm.entity.item.EntityFallingBlockNT;
import com.hbm.entity.logic.EntityExplosionChunkloading;
import com.hbm.explosion.ExplosionNukeGeneric;
import com.hbm.inventory.RecipesCommon.MetaBlock;
import com.hbm.util.ClaimCompat;
import com.hbm.world.WorldUtil;
import com.hbm.world.biome.BiomeGenCraterBase;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.*;
import java.util.function.Predicate;

public class EntityFalloutRain extends EntityExplosionChunkloading {
	
	private static final ForgeDirection[] HORIZONTALS = { ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.EAST, ForgeDirection.WEST };

	private boolean firstTick = true; // Of course Vanilla has it private in Entity...
	private boolean vented;

	public EntityFalloutRain(World p_i1582_1_) {
		super(p_i1582_1_);
		this.setSize(4, 20);
		this.ignoreFrustumCheck = true;
		this.isImmuneToFire = true;
	}

	public EntityFalloutRain(World p_i1582_1_, int maxAge) {
		super(p_i1582_1_);
		this.setSize(4, 20);
		this.isImmuneToFire = true;
	}

	@Override
	public void onUpdate() {
		
		if(!worldObj.isRemote) {
			
			if(firstTick) {
				if(chunksToProcess.isEmpty() && outerChunksToProcess.isEmpty() && biomeChunksToProcess.isEmpty()) gatherChunks();
				vented = ExplosionNukeGeneric.isVented(worldObj, (int) Math.floor(posX), (int) Math.floor(posY), (int) Math.floor(posZ));
				if(!vented) biomeChunksToProcess.clear();
				firstTick = false;
			}

			processBiomeWave();

			long start = System.currentTimeMillis();
				
			while(System.currentTimeMillis() < start + BombConfig.falloutTime) {
				if(!chunksToProcess.isEmpty()) {
					long chunkPos = chunksToProcess.remove(chunksToProcess.size() - 1); // Just so it doesn't shift the whole list every time
					int chunkPosX = chunkX(chunkPos);
					int chunkPosZ = chunkZ(chunkPos);
					int topY = worldObj.getChunkFromChunkCoords(chunkPosX, chunkPosZ).getTopFilledSegment() + 15;
					for(int x = chunkPosX << 4; x < (chunkPosX << 4) + 16; x++) {
						for(int z = chunkPosZ << 4; z < (chunkPosZ << 4) + 16; z++) {
							double percent = Math.hypot(x - posX, z - posZ) * 100 / getScale();
							stompColumn(x, z, percent, topY);
						}
					}
					
				} else if (!outerChunksToProcess.isEmpty()) {
					long chunkPos = outerChunksToProcess.remove(outerChunksToProcess.size() - 1);
					int chunkPosX = chunkX(chunkPos);
					int chunkPosZ = chunkZ(chunkPos);
					int topY = worldObj.getChunkFromChunkCoords(chunkPosX, chunkPosZ).getTopFilledSegment() + 15;
					for(int x = chunkPosX << 4; x < (chunkPosX << 4) + 16; x++) {
						for(int z = chunkPosZ << 4; z < (chunkPosZ << 4) + 16; z++) {
							double distance = Math.hypot(x - posX, z - posZ);
							if(distance <= getScale()) {
								double percent = distance * 100 / getScale();
								stompColumn(x, z, percent, topY);
							}
						}
					}
					
				} else {
					break;
				}
			}

			if(chunksToProcess.isEmpty() && outerChunksToProcess.isEmpty() && biomeChunksToProcess.isEmpty()) {
				this.clearChunkLoader();
				this.setDead();
			}
		}
	}
	
	private void processBiomeWave() {
		biomeWaveRadius += 16; // wave speed: one chunk ring per tick
		long start = System.currentTimeMillis();
		List<Chunk> modified = new ArrayList<>();

		// cap biome updates at 10 ms per tick to keep the wave smooth
		while(!biomeChunksToProcess.isEmpty() && System.currentTimeMillis() < start + 10) {
			long chunkPos = biomeChunksToProcess.get(biomeChunksToProcess.size() - 1);
			if(getChunkDistance(chunkPos) > biomeWaveRadius) break;
			biomeChunksToProcess.remove(biomeChunksToProcess.size() - 1);

			int chunkPosX = chunkX(chunkPos);
			int chunkPosZ = chunkZ(chunkPos);

			boolean modifiedChunk = false;
			for(int x = chunkPosX << 4; x < (chunkPosX << 4) + 16; x++) {
				for(int z = chunkPosZ << 4; z < (chunkPosZ << 4) + 16; z++) {
					double distance = Math.hypot(x - posX, z - posZ);
					if(distance <= getScale()) {
						double percent = distance * 100 / getScale();
						BiomeGenBase biome = getBiomeChange(percent, getScale(), worldObj.getBiomeGenForCoords(x, z));
						if(biome != null) {
							WorldUtil.setBiome(worldObj, x, z, biome);
							modifiedChunk = true;
						}
					}
				}
			}
			if(modifiedChunk) modified.add(worldObj.getChunkFromChunkCoords(chunkPosX, chunkPosZ));
		}

		if(!modified.isEmpty()) WorldUtil.syncBiomeChanges(worldObj, modified);
	}
	
	public static BiomeGenBase getBiomeChange(double dist, int scale, BiomeGenBase original) {
		if(scale >= 150 && dist < 15)
			return BiomeGenCraterBase.craterInnerBiome;
		if(scale >= 100 && dist < 55 && original != BiomeGenCraterBase.craterInnerBiome)
			return BiomeGenCraterBase.craterBiome;
		if(scale >= 25 && original != BiomeGenCraterBase.craterInnerBiome && original != BiomeGenCraterBase.craterBiome)
			return BiomeGenCraterBase.craterOuterBiome;
		return null;
	}

	private final List<Long> chunksToProcess = new ArrayList<>();
	private final List<Long> outerChunksToProcess = new ArrayList<>();
	private final List<Long> biomeChunksToProcess = new ArrayList<>();
	private int biomeWaveRadius = 0;

	// Is it worth the effort to split this into a method that can be called over multiple ticks? I'd say it's fast enough anyway...
	private void gatherChunks() {
		Set<Long> chunks = new LinkedHashSet<>(); // LinkedHashSet preserves insertion order
		Set<Long> outerChunks = new LinkedHashSet<>();
		int outerRange = getScale();
		// Basically defines something like the step size, but as indirect proportion. The actual angle used for rotation will always end up at 360° for angle == adjustedMaxAngle
		// So yea, I mathematically worked out that 20 is a good value for this, with the minimum possible being 18 in order to reach all chunks
		int adjustedMaxAngle = 20 * outerRange / 32; // step size = 20 * chunks / 2
		for (int angle = 0; angle <= adjustedMaxAngle; angle++) {
			Vec3 vector = Vec3.createVectorHelper(outerRange, 0, 0);
			vector.rotateAroundY((float) (angle * Math.PI / 180.0 / (adjustedMaxAngle / 360.0))); // Ugh, mutable data classes (also, ugh, radians; it uses degrees in 1.18; took me two hours to debug)
			outerChunks.add(ChunkCoordIntPair.chunkXZ2Int((int) (posX + vector.xCoord) >> 4, (int) (posZ + vector.zCoord) >> 4));
		}
		for (int distance = 0; distance <= outerRange; distance += 8) for (int angle = 0; angle <= adjustedMaxAngle; angle++) {
			Vec3 vector = Vec3.createVectorHelper(distance, 0, 0);
			vector.rotateAroundY((float) (angle * Math.PI / 180.0 / (adjustedMaxAngle / 360.0)));
			long chunkCoord = ChunkCoordIntPair.chunkXZ2Int((int) (posX + vector.xCoord) >> 4, (int) (posZ + vector.zCoord) >> 4);
			if (!outerChunks.contains(chunkCoord)) chunks.add(chunkCoord);
		}

		Predicate<Long> protectedChunk = chunk -> !ClaimCompat.explosionsAllowed(worldObj, chunkX(chunk) << 4, chunkZ(chunk) << 4);
		chunks.removeIf(protectedChunk);
		outerChunks.removeIf(protectedChunk);

		chunksToProcess.addAll(chunks);
		outerChunksToProcess.addAll(outerChunks);
		Collections.reverse(chunksToProcess); // So it starts nicely from the middle
		Collections.reverse(outerChunksToProcess);

		if(worldObj.provider.dimensionId == 0 && WorldConfig.enableCraterBiomes) {
			biomeChunksToProcess.addAll(chunks);
			biomeChunksToProcess.addAll(outerChunks);
			Collections.sort(biomeChunksToProcess, (a, b) -> Double.compare(getChunkDistance(b), getChunkDistance(a)));
		}
	}

	private static int chunkX(long chunkPos) {
		return (int) chunkPos;
	}

	private static int chunkZ(long chunkPos) {
		return (int) (chunkPos >> 32);
	}

	private double getChunkDistance(long chunkPos) {
		return Math.hypot((chunkX(chunkPos) << 4) + 8 - posX, (chunkZ(chunkPos) << 4) + 8 - posZ);
	}
	
	private int stomp(int x, int z, double dist, int topY) {

		int depth = 0;

		for(int y = topY; y >= 0; y--) {
			
			if(depth >= 3) return y + 1;

			Block b = worldObj.getBlock(x, y, z);

			if(b.getMaterial() == Material.air || b == ModBlocks.fallout) continue;
			
			if(b == ModBlocks.volcano_core) {
				worldObj.setBlock(x, y, z, ModBlocks.volcano_rad_core, worldObj.getBlockMetadata(x, y, z), 3);
				continue;
			}
			
			int meta = worldObj.getBlockMetadata(x, y, z);

			boolean eval = false;
			boolean removed = false;
			
			for(FalloutEntry entry : FalloutConfigJSON.getEntriesFor(b)) {
				
				MetaBlock conversion = entry.eval(worldObj, y, b, meta, dist);
				if(conversion != null) {
					if(entry.isSolid()) {
						depth++;
					}
					eval = true;
					setBlock(x, y, z, conversion.block, conversion.meta);
					removed = conversion.block.getMaterial() == Material.air;
					break;
				}
			}
			
			if(removed) {
				if(ExplosionNukeGeneric.isUnsupportedLayerAbove(worldObj, x, y, z)) setBlock(x, y + 1, z, Blocks.air);
				continue;
			}

			Block ab = worldObj.getBlock(x, y + 1, z);
			if(depth == 0 && b != ModBlocks.fallout && (ab == Blocks.air || (ab.isReplaceable(worldObj, x, y + 1, z) && !ab.getMaterial().isLiquid()))) {

				double d = dist / 100;

				double chance = 0.1 - Math.pow((d - 0.7) * 1.0, 2);

				if(chance >= rand.nextDouble() && ModBlocks.fallout.canPlaceBlockAt(worldObj, x, y + 1, z))
					setBlock(x, y + 1, z, ModBlocks.fallout);
			}

			if(dist < 65 && b.isFlammable(worldObj, x, y, z, ForgeDirection.UP)) {
				if(rand.nextInt(5) == 0 && worldObj.getBlock(x, y + 1, z).isAir(worldObj, x, y + 1, z))
					setBlock(x, y + 1, z, Blocks.fire);
			}
			
			float hardness = b.getBlockHardness(worldObj, x, y, z);
			if(y > 0 && dist < 65 && hardness <= Blocks.stonebrick.getExplosionResistance(null) && hardness >= 0/* && !b.hasTileEntity(worldObj.getBlockMetadata(x, y, z))*/ && !(b instanceof BlockDummyable)) {
				
				if(worldObj.getBlock(x, y - 1, z) == Blocks.air) {
					for(int i = 0; i <= depth; i++) {
						Block block = worldObj.getBlock(x, y + i, z);
						if(block.getMaterial() == Material.air || block == ModBlocks.fallout) continue;
						hardness = block.getBlockHardness(worldObj, x, y + i, z);
						if(hardness <= Blocks.stonebrick.getExplosionResistance(null) && hardness >= 0) {
							EntityFallingBlockNT entityfallingblock = new EntityFallingBlockNT(worldObj, x + 0.5D, y + 0.5D + i, z + 0.5D, block, worldObj.getBlockMetadata(x, y + i, z));
							entityfallingblock.canDrop = false; //turn off block drops because block dropping was coded by a mule with dementia
							worldObj.spawnEntityInWorld(entityfallingblock);
						}
					}
				}
			}
			
			if(!eval && b.isNormalCube()) {
				depth++;
			}
		}

		return 0;
	}

	private void stompColumn(int x, int z, double dist, int topY) {
		int y0 = (int) Math.floor(posY);
		int lowest = Integer.MAX_VALUE;

		if(vented) lowest = stomp(x, z, dist, topY);

		int capTop = Math.min(255, Math.min(y0 + 96, lowest - 1));
		int capBottom = Math.max(1, y0 - 96);

		int bandTop = ExplosionNukeGeneric.walkColumn(worldObj, x, z, y0, 1, capTop);
		int bandBottom = ExplosionNukeGeneric.walkColumn(worldObj, x, z, Math.min(y0, capTop), -1, capBottom);

		if(bandTop < bandBottom) return;

		falloutBand(x, z, dist, bandTop, bandBottom);
	}

	private void falloutBand(int x, int z, double dist, int bandTop, int bandBottom) {
		Block above = bandTop < 255 ? worldObj.getBlock(x, bandTop + 1, z) : Blocks.air;
		int depth = above.isNormalCube() ? 3 : 0;

		for(int y = bandTop; y >= bandBottom; y--) {

			Block b = worldObj.getBlock(x, y, z);

			if(b.getMaterial() == Material.air || b == ModBlocks.fallout || !b.isNormalCube()) {
				convertWalls(x, y, z, dist);
			}

			if(b.getMaterial() == Material.air || b == ModBlocks.fallout) {
				depth = 0;
				continue;
			}

			if(!b.isNormalCube()) depth = 0;

			boolean ceiling = depth >= 3 && b.isNormalCube() && !worldObj.getBlock(x, y - 1, z).isNormalCube();

			if(depth >= 3 && !ceiling) continue;

			if(b == ModBlocks.volcano_core) {
				worldObj.setBlock(x, y, z, ModBlocks.volcano_rad_core, worldObj.getBlockMetadata(x, y, z), 3);
				continue;
			}

			int meta = worldObj.getBlockMetadata(x, y, z);

			FalloutEntry converted = convertBlock(x, y, z, b, meta, dist);

			boolean eval = converted != null;
			if(eval && converted.isSolid()) depth++;

			boolean removed = eval && worldObj.getBlock(x, y, z).getMaterial() == Material.air;

			if(removed) {
				if(ExplosionNukeGeneric.isUnsupportedLayerAbove(worldObj, x, y, z)) setBlock(x, y + 1, z, Blocks.air);
				continue;
			}

			if(!ceiling) {
				Block ab = worldObj.getBlock(x, y + 1, z);

				if(depth == 0 && b != ModBlocks.fallout && (ab == Blocks.air || (ab.isReplaceable(worldObj, x, y + 1, z) && !ab.getMaterial().isLiquid()))) {

					double d = dist / 100;

					double chance = 0.1 - Math.pow((d - 0.7) * 1.0, 2);

					if(chance >= rand.nextDouble() && ModBlocks.fallout.canPlaceBlockAt(worldObj, x, y + 1, z))
						setBlock(x, y + 1, z, ModBlocks.fallout);
				}

				if(dist < 65 && b.isFlammable(worldObj, x, y, z, ForgeDirection.UP)) {
					if(rand.nextInt(5) == 0 && worldObj.getBlock(x, y + 1, z).isAir(worldObj, x, y + 1, z))
						setBlock(x, y + 1, z, Blocks.fire);
				}
			}

			if(!eval && b.isNormalCube()) {
				depth++;
			}
		}
	}

	// Applies the first matching FalloutConfigJSON entry to the block and returns it, or null when nothing matches.
	// A face can be reached from several openings, so ores this rain already made are left alone (Material.rock would slake them).
	private FalloutEntry convertBlock(int x, int y, int z, Block b, int meta, double dist) {
		if(b instanceof BlockSellafieldOre) return null;
		for(FalloutEntry entry : FalloutConfigJSON.getEntriesFor(b)) {

			MetaBlock conversion = entry.eval(worldObj, y, b, meta, dist);
			if(conversion != null) {
				setBlock(x, y, z, conversion.block, conversion.meta);
				return entry;
			}
		}
		return null;
	}

	// Converts normal-cube blocks exposed by an opening to the four horizontal directions, without fallout, fire or depth changes.
	private void convertWalls(int x, int y, int z, double dist) {
		for(ForgeDirection dir : HORIZONTALS) {

			int nx = x + dir.offsetX;
			int nz = z + dir.offsetZ;

			if(!worldObj.getChunkProvider().chunkExists(nx >> 4, nz >> 4)) continue;

			Block nb = worldObj.getBlock(nx, y, nz);
			if(nb.isNormalCube()) {
				convertBlock(nx, y, nz, nb, worldObj.getBlockMetadata(nx, y, nz), dist);
			}
		}
	}
	
	private void setBlock(int x, int y, int z, Block block) {
		setBlock(x, y, z, block, 0);
	}
	
	// Writes straight into the chunk, relights only when opacity or light value changed and skips neighbour updates (was much faster in game)
	private void setBlock(int x, int y, int z, Block block, int meta) {
		Chunk chunk = worldObj.getChunkFromBlockCoords(x, z);
		Block old = chunk.getBlock(x & 15, y, z & 15);
		int oldOpacity = old.getLightOpacity(worldObj, x, y, z);
		int oldLight = old.getLightValue(worldObj, x, y, z);
		if(chunk.func_150807_a(x & 15, y, z & 15, block, meta)) {
			if(block.getLightOpacity(worldObj, x, y, z) != oldOpacity || block.getLightValue(worldObj, x, y, z) != oldLight) {
				worldObj.func_147451_t(x, y, z);
			}
			worldObj.markBlockForUpdate(x, y, z);
		}
	}

	@Override
	protected void entityInit() {
		super.entityInit();
		this.dataWatcher.addObject(16, 0);
	}

	@Override
	protected void readEntityFromNBT(NBTTagCompound tag) {
		setScale(tag.getInteger("scale"));
		chunksToProcess.addAll(readChunksFromIntArray(tag.getIntArray("chunks")));
		outerChunksToProcess.addAll(readChunksFromIntArray(tag.getIntArray("outerChunks")));
		biomeChunksToProcess.addAll(readChunksFromIntArray(tag.getIntArray("biomeChunks")));
	}

	private Collection<Long> readChunksFromIntArray(int[] data) {
		List<Long> coords = new ArrayList<>();
		boolean firstPart = true;
		int x = 0;
		for (int coord : data) {
			if (firstPart) x = coord;
			else coords.add(ChunkCoordIntPair.chunkXZ2Int(x, coord));
			firstPart = !firstPart;
		}
		return coords;
	}

	@Override
	protected void writeEntityToNBT(NBTTagCompound tag) {
		tag.setInteger("scale", getScale());
		tag.setIntArray("chunks", writeChunksToIntArray(chunksToProcess));
		tag.setIntArray("outerChunks", writeChunksToIntArray(outerChunksToProcess));
		tag.setIntArray("biomeChunks", writeChunksToIntArray(biomeChunksToProcess));
	}

	private int[] writeChunksToIntArray(List<Long> coords) {
		int[] data = new int[coords.size() * 2];
		for (int i = 0; i < coords.size(); i++) {
			data[i * 2] = chunkX(coords.get(i));
			data[i * 2 + 1] = chunkZ(coords.get(i));
		}
		return data;
	}

	public void setScale(int i) {
		this.dataWatcher.updateObject(16, i);
	}

	public int getScale() {
		int scale = this.dataWatcher.getWatchableObjectInt(16);
		return scale == 0 ? 1 : scale;
	}
}
