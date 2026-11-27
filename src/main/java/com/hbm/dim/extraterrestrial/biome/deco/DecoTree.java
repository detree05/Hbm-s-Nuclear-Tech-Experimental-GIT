package com.hbm.dim.extraterrestrial.biome.deco;

import static net.minecraftforge.event.terraingen.DecorateBiomeEvent.Decorate.EventType.TREE;

import java.util.Random;

import net.minecraft.world.World;
import net.minecraft.world.gen.feature.WorldGenerator;
import net.minecraftforge.event.terraingen.TerrainGen;

import com.hbm.dim.extraterrestrial.GravLevels;
import com.hbm.dim.extraterrestrial.worldgen.tree.rtg.TreeRTG;
import com.hbm.dim.noise.OpenSimplexNoise;
import com.hbm.dim.noise.RandomUtil;

/**
 * Plants either an RTG tree (sized per tree from the trunk/crown ranges) or a plain WorldGenerator tree.
 * A tree goes in where the distribution noise is above treeConditionNoise and a 1-in-treeConditionChance
 * roll passes.
 *
 * @author WhichOnesPink
 *
 */
public class DecoTree extends DecoBase {

	// simplex.noise2(chunkX / NOISE_DIVISOR, chunkY / NOISE_DIVISOR) * NOISE_FACTOR + NOISE_ADDEND
	private static final float NOISE_DIVISOR = 100f;
	private static final float NOISE_FACTOR = 5f;
	private static final float NOISE_ADDEND = 0.8f;

	private final TreeRTG tree;
	private final WorldGenerator worldGen;

	public float strengthFactorForLoops = 0f; // Attempts per chunk.
	public float treeConditionNoise = 0f;
	public int treeConditionChance = 1;
	public int minY = GravLevels.offset(62); // No underwater trees by default.
	public int maxY = 254; // Sensible upper height limit by default.
	public int minTrunkSize;
	public int maxTrunkSize;
	public int minCrownSize = 2;
	public int maxCrownSize = 4;

	public DecoTree(TreeRTG tree) {
		this.tree = tree;
		this.worldGen = null;
		this.minTrunkSize = tree.minTrunkSize;
		this.maxTrunkSize = tree.maxTrunkSize;
	}

	public DecoTree(WorldGenerator worldGen) {
		this.tree = null;
		this.worldGen = worldGen;
	}

	@Override
	public void generate(World world, Random rand, int chunkX, int chunkY, OpenSimplexNoise simplex) {
		if (TerrainGen.decorate(world, rand, chunkX, chunkY, TREE)) {

			float noise = simplex.noise2(chunkX / NOISE_DIVISOR, chunkY / NOISE_DIVISOR) * NOISE_FACTOR + NOISE_ADDEND;

			int loopCount = scaledCount(this.strengthFactorForLoops, rand);
			for (int i = 0; i < loopCount; i++) {
				int intX = chunkX + rand.nextInt(16);
				int intZ = chunkY + rand.nextInt(16);
				int intY = world.getHeightValue(intX, intZ);

				if (intY <= this.maxY && intY >= this.minY && noise > this.treeConditionNoise
					&& rand.nextInt(this.treeConditionChance) == 0) {

					if (this.tree != null) {
						this.tree.setTrunkSize(RandomUtil.getRandomInt(rand, this.minTrunkSize, this.maxTrunkSize));
						this.tree.setCrownSize(RandomUtil.getRandomInt(rand, this.minCrownSize, this.maxCrownSize));
						this.tree.generate(world, rand, intX, intY, intZ);
					} else {
						this.worldGen.generate(world, rand, intX, intY, intZ);
					}
				}
			}
		}
	}
}
