package com.hbm.dim.moon;

import java.util.List;
import java.util.Random;

import com.hbm.blocks.ModBlocks;

import net.minecraft.block.Block;

public class MoonRegolithDistillate {

	public static void generate(int chunkX, int chunkZ, Block[] blocks, int[] columnHeights, List<MoonCraters.Crater> giants) {
		for(int i = 0; i < giants.size(); i++) {
			MoonCraters.Crater crater = giants.get(i);
			Random r = new Random(crater.x * 341873128712L + crater.z * 132897987541L);
			int count = 2 + r.nextInt(3);

			for(int pocket = 0; pocket < count; pocket++) {
				double angle = r.nextDouble() * Math.PI * 2.0D;
				double distance = (0.1D + r.nextDouble() * 0.3D) * crater.radius;
				int px = crater.x + (int) Math.round(Math.cos(angle) * distance);
				int pz = crater.z + (int) Math.round(Math.sin(angle) * distance);

				int[] stainX = new int[60];
				int[] stainZ = new int[60];
				for(int stain = 0; stain < 60; stain++) {
					stainX[stain] = px + (int) Math.round(r.nextGaussian() * 6.0D);
					stainZ[stain] = pz + (int) Math.round(r.nextGaussian() * 6.0D);
				}

				for(int localX = 0; localX < 16; localX++) {
					for(int localZ = 0; localZ < 16; localZ++) {
						int worldX = chunkX * 16 + localX;
						int worldZ = chunkZ * 16 + localZ;
						int index = (localX * 16 + localZ) * 256;
						int dx = worldX - px;
						int dz = worldZ - pz;
						int absX = Math.abs(dx);
						int absZ = Math.abs(dz);

						if(absX < 5 && absZ < 5) {
							for(int y = 0; y <= 4; y++) {
								if(absX + y + absZ <= 6) {
									blocks[index + y] = ModBlocks.ore_bedrock_regolith_distillate;
								}
							}
						}

						int distSq = dx * dx + dz * dz;
						if(distSq <= 36) {
							int maxY = 12 - (int) (Math.sqrt(distSq) / 2.0D);
							for(int y = 5; y <= maxY; y++) {
								blocks[index + y] = ModBlocks.stone_depth;
							}
						}
					}
				}

				for(int stain = 0; stain < 60; stain++) {
					int stainWorldX = stainX[stain];
					int stainWorldZ = stainZ[stain];
					int localX = stainWorldX - chunkX * 16;
					int localZ = stainWorldZ - chunkZ * 16;

					if(localX < 0 || localX >= 16 || localZ < 0 || localZ >= 16) {
						continue;
					}

					int index = (localX * 16 + localZ) * 256;
					int top = columnHeights[localX * 16 + localZ];
					Block block = blocks[index + top];

					if(block == ModBlocks.basalt || block == ModBlocks.moon_rock || block == ModBlocks.moon_turf) {
						blocks[index + top] = ModBlocks.moon_regolith_bitumen;
					}
				}
			}
		}
	}

}
