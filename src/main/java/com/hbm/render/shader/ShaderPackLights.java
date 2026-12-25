package com.hbm.render.shader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.Spotlight;
import com.hbm.lib.RefStrings;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.NibbleArray;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.event.world.WorldEvent;

/**
 * Holds a 128 x 128 x 128 block window around the camera with, per block, the level and colour of the
 * brightest coloured lamp light there. The light is computed with vanilla's block light rules from coloured
 * lamp sources only, so torches, glowstone, lava and other warm sources are left out.
 *
 * The volume is stored in the texture hbm:shaderpack/lights, 512 by 1024 RGBA texels.
 *
 * The pack reads the window origin and the held lamp colour from texels 10, 25 and 26 of
 * ShaderPackParams.
 *
 * Each cell is one byte: bits 0-3 hold the
 * light level 0-15, bits 4-5 hold the colour, 1 white, 2 green, 3 blue, with 0 meaning no coloured lamp
 * light, and bits 6-7 hold how far vanilla block light exceeds the lamp light, clamped to 0-3. Cell (x, y, z) lives in texel ((x & 127) >> 2) + 32 * (y & 15), (z & 127) + 128 * ((y & 127) >> 4)
 * and byte x & 3 of that texel in the order red, green, blue, alpha. Cells are stored toroidally by the low
 * 7 bits of the world coordinate, so a moved window keeps the cells both windows share.
 *
 * The window starts at (originX, originY, originZ), a multiple of 16 on every axis. Client only.
 */
@SideOnly(Side.CLIENT)
public final class ShaderPackLights implements IWorldAccess {

	public static final ShaderPackLights INSTANCE = new ShaderPackLights();

	private static final int SIZE = 128;
	private static final int TEXEL_WIDTH = 512;
	private static final int TEXEL_HEIGHT = 1024;
	private static final int WHITE = 1;
	private static final int GREEN = 2;
	private static final int BLUE = 3;

	private DynamicTexture texture;
	private final Map<Long, List<Integer>> sources = new HashMap<Long, List<Integer>>();
	private final List<int[]> dirtyBoxes = new ArrayList<int[]>();
	private final List<int[]> dirtyCells = new ArrayList<int[]>();
	private int originX;
	private int originY;
	private int originZ;
	private boolean active;
	private boolean uploadPending;
	private byte[] scratch = new byte[0];
	private int[] queue = new int[256];
	private int queueHead;
	private int queueTail;

	private ShaderPackLights() { }

	private static final int[] DX = { -1, 1, 0, 0, 0, 0 };
	private static final int[] DY = { 0, 0, -1, 1, 0, 0 };
	private static final int[] DZ = { 0, 0, 0, 0, -1, 1 };

	private static int colourOf(Block block, int meta) {
		if(block == ModBlocks.spotlight_fluoro || block == ModBlocks.spotlight_halogen || block == ModBlocks.floodlight_beam
			|| block == ModBlocks.reinforced_lamp_on || block == ModBlocks.lantern) {
			return WHITE;
		}
		if(block == ModBlocks.spotlight_beam) {
			if(meta == Spotlight.META_WHITE) return WHITE;
			if(meta == Spotlight.META_GREEN) return GREEN;
			if(meta == Spotlight.META_BLUE) return BLUE;
			return 0;
		}
		if(block == ModBlocks.lamp_tritium_green_on) return GREEN;
		if(block == ModBlocks.lamp_tritium_blue_on || block == ModBlocks.lamp_demon || block == ModBlocks.space_terminal) return BLUE;
		return 0;
	}

	@SubscribeEvent
	public void onWorldLoad(WorldEvent.Load event) {
		if(!event.world.isRemote) return;
		event.world.addWorldAccess(this);
		reset();
	}

	@SubscribeEvent
	public void onWorldUnload(WorldEvent.Unload event) {
		if(!event.world.isRemote) return;
		reset();
	}

	private void reset() {
		sources.clear();
		dirtyBoxes.clear();
		dirtyCells.clear();
		active = false;
	}

	private static int packPosition(int x, int z, int y) {
		return (x & 15) | ((z & 15) << 4) | (y << 8);
	}

	private void addSource(int x, int y, int z) {
		long key = ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4);
		List<Integer> list = sources.get(key);
		if(list == null) {
			list = new ArrayList<Integer>();
			sources.put(key, list);
		}
		list.add(packPosition(x, z, y));
	}

	private boolean removeSource(int x, int y, int z) {
		long key = ChunkCoordIntPair.chunkXZ2Int(x >> 4, z >> 4);
		List<Integer> list = sources.get(key);
		if(list == null) return false;
		if(list.remove(Integer.valueOf(packPosition(x, z, y)))) {
			if(list.isEmpty()) sources.remove(key);
			return true;
		}
		return false;
	}

	private void scanColumn(World world, int cx, int cz) {
		sources.remove(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
		Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
		if(chunk.isEmpty()) return;

		ExtendedBlockStorage[] storages = chunk.getBlockStorageArray();
		List<Integer> list = null;
		int baseX = cx << 4;
		int baseZ = cz << 4;

		for(ExtendedBlockStorage storage : storages) {
			if(storage == null || storage.isEmpty()) continue;
			NibbleArray blocklight = storage.getBlocklightArray();
			if(!hasNonZeroByte(blocklight.data)) continue;

			int baseY = storage.getYLocation();
			for(int y = 0; y < 16; y++) {
				for(int z = 0; z < 16; z++) {
					for(int x = 0; x < 16; x++) {
						Block block = storage.getBlockByExtId(x, y, z);
						int colour = colourOf(block, storage.getExtBlockMetadata(x, y, z));
						if(colour == 0) continue;
						int wx = baseX + x;
						int wy = baseY + y;
						int wz = baseZ + z;
						if(block.getLightValue(world, wx, wy, wz) <= 0) continue;
						if(list == null) list = new ArrayList<Integer>();
						list.add(packPosition(wx, wz, wy));
					}
				}
			}
		}

		if(list != null) sources.put(ChunkCoordIntPair.chunkXZ2Int(cx, cz), list);
	}

	private static boolean hasNonZeroByte(byte[] data) {
		for(byte b : data) {
			if(b != 0) return true;
		}
		return false;
	}

	private boolean tracking() {
		if(!active) return false;
		if(!ShaderPackCompat.isShaderPackInUse()) {
			active = false;
			return false;
		}
		return true;
	}

	@Override
	public void markBlockForUpdate(int x, int y, int z) {
		if(!tracking()) return;
		World world = Minecraft.getMinecraft().theWorld;
		if(world == null) return;

		boolean wasSource = removeSource(x, y, z);
		boolean nowSource = false;
		Block block = world.getBlock(x, y, z);
		int colour = colourOf(block, world.getBlockMetadata(x, y, z));
		if(colour != 0 && block.getLightValue(world, x, y, z) > 0) {
			addSource(x, y, z);
			nowSource = true;
		}

		if(wasSource || nowSource || hasNeighbourLight(x, y, z)) {
			addDirtyBox(x - 15, y - 15, z - 15, x + 15, y + 15, z + 15);
		}
	}

	@Override
	public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
		if(!tracking()) return;
		// Vanilla calls this per column for sky light changes; the block change itself comes through markBlockForUpdate.
		if(x1 == x2 && z1 == z2) return;
		World world = Minecraft.getMinecraft().theWorld;
		if(world == null) return;

		int minX = Math.min(x1, x2);
		int maxX = Math.max(x1, x2);
		int minZ = Math.min(z1, z2);
		int maxZ = Math.max(z1, z2);
		for(int cx = minX >> 4; cx <= maxX >> 4; cx++) {
			for(int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
				scanColumn(world, cx, cz);
			}
		}

		addDirtyBox(minX - 15, Math.min(y1, y2) - 15, minZ - 15, maxX + 15, Math.max(y1, y2) + 15, maxZ + 15);
	}

	private boolean hasNeighbourLight(int x, int y, int z) {
		if(levelAt(x, y, z) != 0) return true;
		for(int dir = 0; dir < 6; dir++) {
			if(levelAt(x + DX[dir], y + DY[dir], z + DZ[dir]) != 0) return true;
		}
		return false;
	}

	private int levelAt(int x, int y, int z) {
		if(x < originX || x >= originX + SIZE || y < originY || y >= originY + SIZE || z < originZ || z >= originZ + SIZE) return 0;
		return readCell(x, y, z) & 15;
	}

	private int readCell(int x, int y, int z) {
		return (texture.getTextureData()[texelIndex(x, y, z)] >> byteShift(x & 3)) & 0xFF;
	}

	private static int excessBits(int blockLight, int level) {
		return Math.min(3, Math.max(0, blockLight - level)) << 6;
	}

	private static int texelIndex(int x, int y, int z) {
		int u = ((x & 127) >> 2) + 32 * (y & 15);
		int v = (z & 127) + 128 * ((y & 127) >> 4);
		return v * TEXEL_WIDTH + u;
	}

	private void writeCell(int x, int y, int z, int value) {
		int index = texelIndex(x, y, z);
		int shift = byteShift(x & 3);
		int[] data = texture.getTextureData();
		data[index] = (data[index] & ~(0xFF << shift)) | ((value & 0xFF) << shift);
		uploadPending = true;
	}

	private static int byteShift(int index) {
		switch(index) {
		case 0: return 16;
		case 1: return 8;
		case 2: return 0;
		default: return 24;
		}
	}

	private void addDirtyBox(int x1, int y1, int z1, int x2, int y2, int z2) {
		// Far chunk loads would otherwise stretch the merged box of a busy frame over the whole window.
		if(x2 < originX || x1 >= originX + SIZE || y2 < originY || y1 >= originY + SIZE || z2 < originZ || z1 >= originZ + SIZE) return;
		dirtyBoxes.add(new int[] { x1, y1, z1, x2, y2, z2 });
	}

	public void update(Minecraft mc) {
		World world = mc.theWorld;
		if(world == null || mc.renderViewEntity == null) return;

		if(texture == null) {
			texture = new DynamicTexture(TEXEL_WIDTH, TEXEL_HEIGHT);
			mc.getTextureManager().loadTexture(new ResourceLocation(RefStrings.MODID, "shaderpack/lights"), texture);
		}

		int camX = MathHelper.floor_double(mc.renderViewEntity.posX);
		int camY = MathHelper.floor_double(mc.renderViewEntity.posY);
		int camZ = MathHelper.floor_double(mc.renderViewEntity.posZ);

		int newX = ((camX >> 4) << 4) - 64;
		int newY = ((camY >> 4) << 4) - 64;
		int newZ = ((camZ >> 4) << 4) - 64;

		if(!active) {
			int r = mc.gameSettings.renderDistanceChunks + 1;
			int cx = camX >> 4;
			int cz = camZ >> 4;
			for(int x = cx - r; x <= cx + r; x++) {
				for(int z = cz - r; z <= cz + r; z++) {
					scanColumn(world, x, z);
				}
			}
			originX = newX;
			originY = newY;
			originZ = newZ;
			dirtyBoxes.clear();
			addDirtyBox(originX, originY, originZ, originX + SIZE - 1, originY + SIZE - 1, originZ + SIZE - 1);
			active = true;
		} else if(newX != originX || newY != originY || newZ != originZ) {
			int oldX = originX;
			int oldY = originY;
			int oldZ = originZ;
			originX = newX;
			originY = newY;
			originZ = newZ;

			if(newX != oldX) {
				if(newX > oldX) {
					addDirtyBox(oldX + SIZE, originY, originZ, newX + SIZE - 1, originY + SIZE - 1, originZ + SIZE - 1);
				} else {
					addDirtyBox(newX, originY, originZ, oldX - 1, originY + SIZE - 1, originZ + SIZE - 1);
				}
			}
			if(newY != oldY) {
				if(newY > oldY) {
					addDirtyBox(originX, oldY + SIZE, originZ, originX + SIZE - 1, newY + SIZE - 1, originZ + SIZE - 1);
				} else {
					addDirtyBox(originX, newY, originZ, originX + SIZE - 1, oldY - 1, originZ + SIZE - 1);
				}
			}
			if(newZ != oldZ) {
				if(newZ > oldZ) {
					addDirtyBox(originX, originY, oldZ + SIZE, originX + SIZE - 1, originY + SIZE - 1, newZ + SIZE - 1);
				} else {
					addDirtyBox(originX, originY, newZ, originX + SIZE - 1, originY + SIZE - 1, oldZ - 1);
				}
			}
		}

		if(!dirtyBoxes.isEmpty()) {
			if(dirtyBoxes.size() > 8) {
				int minX = Integer.MAX_VALUE;
				int minY = Integer.MAX_VALUE;
				int minZ = Integer.MAX_VALUE;
				int maxX = Integer.MIN_VALUE;
				int maxY = Integer.MIN_VALUE;
				int maxZ = Integer.MIN_VALUE;
				for(int[] box : dirtyBoxes) {
					minX = Math.min(minX, box[0]);
					minY = Math.min(minY, box[1]);
					minZ = Math.min(minZ, box[2]);
					maxX = Math.max(maxX, box[3]);
					maxY = Math.max(maxY, box[4]);
					maxZ = Math.max(maxZ, box[5]);
				}
				dirtyBoxes.clear();
				addDirtyBox(minX, minY, minZ, maxX, maxY, maxZ);
			}

			for(int[] box : dirtyBoxes) {
				int x1 = Math.max(box[0], originX);
				int y1 = Math.max(box[1], originY);
				int z1 = Math.max(box[2], originZ);
				int x2 = Math.min(box[3], originX + SIZE - 1);
				int y2 = Math.min(box[4], originY + SIZE - 1);
				int z2 = Math.min(box[5], originZ + SIZE - 1);
				if(x1 > x2 || y1 > y2 || z1 > z2) continue;
				processBox(world, x1, y1, z1, x2, y2, z2);
			}
		}
		dirtyBoxes.clear();

		// Reading light can append to the list, so no iterator here.
		for(int i = 0; i < dirtyCells.size(); i++) {
			int[] pos = dirtyCells.get(i);
			updateExcess(world, pos[0], pos[1], pos[2]);
		}
		dirtyCells.clear();

		if(uploadPending) {
			texture.updateDynamicTexture();
			uploadPending = false;
		}
	}

	private void processBox(World world, int bx1, int by1, int bz1, int bx2, int by2, int bz2) {
		int rx1 = bx1 - 15;
		int rx2 = bx2 + 15;
		int ry1 = Math.max(by1 - 15, 0);
		int ry2 = Math.min(by2 + 15, 255);
		int rz1 = bz1 - 15;
		int rz2 = bz2 + 15;

		int sx = rx2 - rx1 + 1;
		int sy = Math.max(0, ry2 - ry1 + 1);
		int sz = rz2 - rz1 + 1;
		int size = sx * sy * sz;
		if(scratch.length < size) {
			scratch = new byte[size];
		} else {
			Arrays.fill(scratch, 0, size, (byte)0);
		}

		queueHead = 0;
		queueTail = 0;

		int cx1 = rx1 >> 4;
		int cx2 = rx2 >> 4;
		int cz1 = rz1 >> 4;
		int cz2 = rz2 >> 4;
		for(int cx = cx1; cx <= cx2; cx++) {
			for(int cz = cz1; cz <= cz2; cz++) {
				List<Integer> list = sources.get(ChunkCoordIntPair.chunkXZ2Int(cx, cz));
				if(list == null) continue;
				int baseX = cx << 4;
				int baseZ = cz << 4;
				for(int i = 0; i < list.size(); i++) {
					int packed = list.get(i);
					int x = baseX + (packed & 15);
					int z = baseZ + ((packed >> 4) & 15);
					int y = packed >> 8;
					if(x < rx1 || x > rx2 || y < ry1 || y > ry2 || z < rz1 || z > rz2) continue;

					Block block = world.getBlock(x, y, z);
					int colour = colourOf(block, world.getBlockMetadata(x, y, z));
					if(colour == 0) continue;
					int level = block.getLightValue(world, x, y, z);
					if(level <= 0) continue;

					int lx = x - rx1;
					int ly = y - ry1;
					int lz = z - rz1;
					int index = (ly * sz + lz) * sx + lx;
					if(level > (scratch[index] & 15)) {
						scratch[index] = (byte)(level | (colour << 4));
						queueAdd((lx << 16) | (lz << 8) | ly);
					}
				}
			}
		}

		while(queueHead < queueTail) {
			int packed = queue[queueHead++];
			int lx = (packed >> 16) & 0xFF;
			int lz = (packed >> 8) & 0xFF;
			int ly = packed & 0xFF;
			int index = (ly * sz + lz) * sx + lx;
			int cell = scratch[index] & 0xFF;
			int level = cell & 15;
			int colour = (cell >> 4) & 3;

			for(int dir = 0; dir < 6; dir++) {
				int nlx = lx + DX[dir];
				int nly = ly + DY[dir];
				int nlz = lz + DZ[dir];
				if(nlx < 0 || nlx >= sx || nly < 0 || nly >= sy || nlz < 0 || nlz >= sz) continue;

				int wx = rx1 + nlx;
				int wy = ry1 + nly;
				int wz = rz1 + nlz;
				Block block = world.getBlock(wx, wy, wz);
				int n = level - Math.max(1, block.getLightOpacity(world, wx, wy, wz));
				if(n <= 0) continue;

				int nindex = (nly * sz + nlz) * sx + nlx;
				if(n > (scratch[nindex] & 15)) {
					scratch[nindex] = (byte)(n | (colour << 4));
					queueAdd((nlx << 16) | (nlz << 8) | nly);
				}
			}
		}

		for(int x = bx1; x <= bx2; x++) {
			for(int y = by1; y <= by2; y++) {
				for(int z = bz1; z <= bz2; z++) {
					int value = 0;
					if(y >= ry1 && y <= ry2) {
						int lx = x - rx1;
						int ly = y - ry1;
						int lz = z - rz1;
						value = scratch[(ly * sz + lz) * sx + lx] & 0xFF;
					}
					int level = value & 15;
					if(level > 0) {
						int blockLight = world.getSavedLightValue(EnumSkyBlock.Block, x, y, z);
						value |= excessBits(blockLight, level);
					}
					writeCell(x, y, z, value);
				}
			}
		}
	}

	private void queueAdd(int value) {
		if(queueTail == queue.length) {
			int[] grown = new int[queue.length * 2];
			System.arraycopy(queue, 0, grown, 0, queueTail);
			queue = grown;
		}
		queue[queueTail++] = value;
	}

	public void fill(int[] data) {
		if(active) {
			int x = (originX >> 4) & 0xFFFFFF;
			int y = ((originY >> 4) + 128) & 0xFF;
			int z = (originZ >> 4) & 0xFFFFFF;
			data[10] = (y << 24) | x;
			data[25] = (255 << 24) | z;
		} else {
			data[10] = 0;
			data[25] = 0;
		}

		int heldColour = 0;
		EntityPlayer player = Minecraft.getMinecraft().thePlayer;
		ItemStack held = player != null ? player.getHeldItem() : null;
		if(held != null) {
			Block block = Block.getBlockFromItem(held.getItem());
			int meta = held.getItem().getMetadata(held.getItemDamage());
			heldColour = colourOf(block, meta);
		}
		data[26] = heldColour << 16;
	}

	@Override
	public void markBlockForRenderUpdate(int x, int y, int z) {
		// COMPAT(ArchaicFix): called from inside its light engine, where reading light throws, so update() does the read
		if(tracking() && levelAt(x, y, z) > 0) dirtyCells.add(new int[] { x, y, z });
	}

	private void updateExcess(World world, int x, int y, int z) {
		int level = levelAt(x, y, z);
		if(level <= 0) return;

		int blockLight = world.getSavedLightValue(EnumSkyBlock.Block, x, y, z);
		int bits = excessBits(blockLight, level);
		int cell = readCell(x, y, z);
		int updated = (cell & 0x3F) | bits;
		if(updated != cell) writeCell(x, y, z, updated);
	}

	@Override
	public void playSound(String soundName, double x, double y, double z, float volume, float pitch) { }

	@Override
	public void playSoundToNearExcept(EntityPlayer player, String soundName, double x, double y, double z, float volume, float pitch) { }

	@Override
	public void spawnParticle(String particleName, double x, double y, double z, double velocityX, double velocityY, double velocityZ) { }

	@Override
	public void onEntityCreate(Entity entity) { }

	@Override
	public void onEntityDestroy(Entity entity) { }

	@Override
	public void playRecord(String recordName, int x, int y, int z) { }

	@Override
	public void broadcastSound(int soundId, int x, int y, int z, int data) { }

	@Override
	public void playAuxSFX(EntityPlayer player, int sfxType, int x, int y, int z, int data) { }

	@Override
	public void destroyBlockPartially(int blockDamageID, int x, int y, int z, int progress) { }

	@Override
	public void onStaticEntitiesChanged() { }
}
