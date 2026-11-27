package com.hbm.dim.extraterrestrial;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Direct-array light pass over the 3x3 chunk window around a chunk. World.updateLightByType re-resolves chunks
 * and checks neighbours on every step, which dominates for the tens of thousands of seeds the open cave tier
 * produces; this reads the block storage arrays directly.
 *
 * Sideways skylight only starts where neighbouring heightmaps differ, so seeding those faces plus the centre
 * chunk's emitters matches a full pass, except for the smoothing under stacked partial-opacity blocks of equal
 * heightmap. Only raising is needed: generateSkylightMap already ran and the partial vanilla passes during
 * populate can only have left values too low.
 */
public class ChunkLightPass {

	private static final int WINDOW_MIN = -16;
	private static final int WINDOW_MAX = 32;

	/**
	 * Runs the deferred pass for the center chunk. The window is the 3x3 chunks around it, all of which must be
	 * loaded. Returns a 9-bit mask of touched chunks; bit index is {@code ((dx + 1) * 3 + (dz + 1))}.
	 */
	public static int run(World world, Chunk center) {
		int baseX = center.xPosition << 4;
		int baseZ = center.zPosition << 4;

		Chunk[] chunks = new Chunk[9];
		ExtendedBlockStorage[][] storages = new ExtendedBlockStorage[9][];
		for(int dx = -1; dx <= 1; dx++) {
			for(int dz = -1; dz <= 1; dz++) {
				int index = chunkIndex(dx << 4, dz << 4);
				chunks[index] = world.getChunkFromChunkCoords(center.xPosition + dx, center.zPosition + dz);
				storages[index] = chunks[index].getBlockStorageArray();
			}
		}

		IntQueue skyQueue = new IntQueue();
		IntQueue blockQueue = new IntQueue();
		int touched = 0;

		// Sideways skylight can only change where the heightmap steps up or down; seed those faces.
		for(int lx = 0; lx < 16; lx++) {
			for(int lz = 0; lz < 16; lz++) {
				int height = heightAt(chunks, lx, lz);

				for(int dir = 0; dir < 4; dir++) {
					int nlx = lx + (dir == 0 ? -1 : dir == 1 ? 1 : 0);
					int nlz = lz + (dir == 2 ? -1 : dir == 3 ? 1 : 0);
					int neighbourHeight = heightAt(chunks, nlx, nlz);

					if(neighbourHeight < height) {
						// Neighbour is lower: the taller column faces it.
						for(int y = neighbourHeight; y < height; y++) {
							int opacity = opacityAt(world, storages, baseX, baseZ, lx, y, lz);
							if(opacity < 15) {
								int value = 15 - Math.max(1, opacity);
								if(raiseSky(storages, lx, y, lz, value)) {
									touched |= chunkBit(lx, lz);
									skyQueue.add(pack(lx, lz, y));
								}
							}
						}
					} else if(neighbourHeight > height && (nlx < 0 || nlx >= 16 || nlz < 0 || nlz >= 16)) {
						// Neighbour is taller and outside this chunk: seed its blocks facing our column.
						for(int y = height; y < neighbourHeight; y++) {
							int opacity = opacityAt(world, storages, baseX, baseZ, nlx, y, nlz);
							if(opacity < 15) {
								int value = 15 - Math.max(1, opacity);
								if(raiseSky(storages, nlx, y, nlz, value)) {
									touched |= chunkBit(nlx, nlz);
									skyQueue.add(pack(nlx, nlz, y));
								}
							}
						}
					}
				}
			}
		}

		// Emitters placed during populate may have failed their light update.
		for(ExtendedBlockStorage storage : storages[4]) {
			if(storage == null) continue;

			int baseY = storage.getYLocation();
			for(int ly = 0; ly < 16; ly++) {
				for(int lz = 0; lz < 16; lz++) {
					for(int lx = 0; lx < 16; lx++) {
						int emitted = storage.getBlockByExtId(lx, ly, lz).getLightValue(world, baseX + lx, baseY + ly, baseZ + lz);
						if(emitted > 0) {
							if(raiseBlock(storages, lx, baseY + ly, lz, emitted)) {
								touched |= chunkBit(lx, lz);
							}
							// Enqueue even if the stored value was already high enough, so neighbours get checked.
							blockQueue.add(pack(lx, lz, baseY + ly));
						}
					}
				}
			}
		}

		while(!skyQueue.isEmpty()) {
			int packed = skyQueue.poll();
			int lx = (packed >> 16) - 16;
			int lz = ((packed >> 8) & 255) - 16;
			int y = packed & 255;
			int value = getSky(storages, lx, y, lz);

			for(int dir = 0; dir < 6; dir++) {
				int nlx = lx + (dir == 0 ? -1 : dir == 1 ? 1 : 0);
				int nlz = lz + (dir == 2 ? -1 : dir == 3 ? 1 : 0);
				int ny = y + (dir == 4 ? -1 : dir == 5 ? 1 : 0);

				if(nlx < WINDOW_MIN || nlx >= WINDOW_MAX || nlz < WINDOW_MIN || nlz >= WINDOW_MAX || ny < 0 || ny > 255) continue;

				int opacity = opacityAt(world, storages, baseX, baseZ, nlx, ny, nlz);
				int neighbourValue = value - Math.max(1, opacity);
				if(raiseSky(storages, nlx, ny, nlz, neighbourValue)) {
					touched |= chunkBit(nlx, nlz);
					skyQueue.add(pack(nlx, nlz, ny));
				}
			}
		}

		while(!blockQueue.isEmpty()) {
			int packed = blockQueue.poll();
			int lx = (packed >> 16) - 16;
			int lz = ((packed >> 8) & 255) - 16;
			int y = packed & 255;
			int value = getBlockLight(storages, lx, y, lz);

			for(int dir = 0; dir < 6; dir++) {
				int nlx = lx + (dir == 0 ? -1 : dir == 1 ? 1 : 0);
				int nlz = lz + (dir == 2 ? -1 : dir == 3 ? 1 : 0);
				int ny = y + (dir == 4 ? -1 : dir == 5 ? 1 : 0);

				if(nlx < WINDOW_MIN || nlx >= WINDOW_MAX || nlz < WINDOW_MIN || nlz >= WINDOW_MAX || ny < 0 || ny > 255) continue;

				int opacity = opacityAt(world, storages, baseX, baseZ, nlx, ny, nlz);
				int neighbourValue = value - Math.max(1, opacity);
				if(raiseBlock(storages, nlx, ny, nlz, neighbourValue)) {
					touched |= chunkBit(nlx, nlz);
					blockQueue.add(pack(nlx, nlz, ny));
				}
			}
		}

		return touched;
	}

	private static int chunkIndex(int lx, int lz) {
		return ((lx + 16) >> 4) * 3 + ((lz + 16) >> 4);
	}

	private static int chunkBit(int lx, int lz) {
		return 1 << chunkIndex(lx, lz);
	}

	private static int pack(int lx, int lz, int y) {
		return ((lx + 16) << 16) | ((lz + 16) << 8) | y;
	}

	private static int heightAt(Chunk[] chunks, int lx, int lz) {
		return chunks[chunkIndex(lx, lz)].getHeightValue((lx + 16) & 15, (lz + 16) & 15);
	}

	private static int opacityAt(World world, ExtendedBlockStorage[][] storages, int baseX, int baseZ, int lx, int y, int lz) {
		ExtendedBlockStorage storage = storages[chunkIndex(lx, lz)][y >> 4];
		if(storage == null) return 0;
		Block block = storage.getBlockByExtId((lx + 16) & 15, y & 15, (lz + 16) & 15);
		return block.getLightOpacity(world, baseX + lx, y, baseZ + lz);
	}

	private static int getSky(ExtendedBlockStorage[][] storages, int lx, int y, int lz) {
		ExtendedBlockStorage storage = storages[chunkIndex(lx, lz)][y >> 4];
		if(storage == null) return 0;
		return storage.getExtSkylightValue((lx + 16) & 15, y & 15, (lz + 16) & 15);
	}

	private static boolean raiseSky(ExtendedBlockStorage[][] storages, int lx, int y, int lz, int value) {
		ExtendedBlockStorage storage = storages[chunkIndex(lx, lz)][y >> 4];
		if(storage == null) return false;

		int localX = (lx + 16) & 15;
		int localY = y & 15;
		int localZ = (lz + 16) & 15;
		if(value <= storage.getExtSkylightValue(localX, localY, localZ)) return false;

		storage.setExtSkylightValue(localX, localY, localZ, value);
		return true;
	}

	private static int getBlockLight(ExtendedBlockStorage[][] storages, int lx, int y, int lz) {
		ExtendedBlockStorage storage = storages[chunkIndex(lx, lz)][y >> 4];
		if(storage == null) return 0;
		return storage.getExtBlocklightValue((lx + 16) & 15, y & 15, (lz + 16) & 15);
	}

	private static boolean raiseBlock(ExtendedBlockStorage[][] storages, int lx, int y, int lz, int value) {
		ExtendedBlockStorage storage = storages[chunkIndex(lx, lz)][y >> 4];
		if(storage == null) return false;

		int localX = (lx + 16) & 15;
		int localY = y & 15;
		int localZ = (lz + 16) & 15;
		if(value <= storage.getExtBlocklightValue(localX, localY, localZ)) return false;

		storage.setExtBlocklightValue(localX, localY, localZ, value);
		return true;
	}

	private static final class IntQueue {

		private int[] values = new int[256];
		private int head;
		private int tail;

		private boolean isEmpty() {
			return head >= tail;
		}

		private void add(int value) {
			if(tail == values.length) {
				if(head > 0) {
					System.arraycopy(values, head, values, 0, tail - head);
					tail -= head;
					head = 0;
				} else {
					int[] grown = new int[values.length * 2];
					System.arraycopy(values, 0, grown, 0, tail);
					values = grown;
				}
			}
			values[tail++] = value;
		}

		private int poll() {
			return values[head++];
		}
	}
}
