package com.hbm.blocks;

import java.util.Random;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockGrass;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Grav's turf. Renders as vanilla grass, except a blue tint baked into each block's metadata at generation
 * time: glowing stems paint the ground around them as they grow, and that shade is fixed for good. Nothing at
 * runtime re-evaluates it -- breaking the stem or placing fresh grass leaves existing blocks exactly as they are.
 */
public class BlockGravGrass extends BlockGrass {

	public static final int renderID = RenderingRegistry.getNextAvailableRenderId();

	/** Full-strength tint under a glowing stem. Metadata holds a 0..MAX_TINT fraction of it. */
	public static final int GLOW_TINT = 0x253C66;
	private static final int MAX_TINT = 15;

	/** How far a glowing stem paints the ground. Kept small so the paint stays near its own chunk. */
	private static final int PAINT_RADIUS = 5;

	@Override
	public int getRenderType() {
		return renderID;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
		int base = super.colorMultiplier(world, x, y, z);

		int meta = world.getBlockMetadata(x, y, z);
		if(meta <= 0) return base;

		return blend(base, GLOW_TINT, meta / (float) MAX_TINT);
	}

	private static int blend(int from, int to, float t) {
		float k = 1F - t;
		int r = (int) (((from >> 16) & 0xFF) * k + ((to >> 16) & 0xFF) * t);
		int g = (int) (((from >> 8) & 0xFF) * k + ((to >> 8) & 0xFF) * t);
		int b = (int) ((from & 0xFF) * k + (to & 0xFF) * t);
		return r << 16 | g << 8 | b;
	}

	/**
	 * Paints the ground around a freshly placed glowing stem, strongest directly beneath and fading to nothing
	 * at PAINT_RADIUS. Only ever called from tree generation, so hand-placed stems don't tint anything, and the
	 * shade is written into metadata once and never recomputed.
	 */
	public static void tintGround(World world, int stemX, int stemY, int stemZ) {
		if(world.isRemote) return;

		for(int dx = -PAINT_RADIUS; dx <= PAINT_RADIUS; dx++) {
			for(int dz = -PAINT_RADIUS; dz <= PAINT_RADIUS; dz++) {

				int distSq = dx * dx + dz * dz;
				if(distSq > PAINT_RADIUS * PAINT_RADIUS) continue;

				int level = Math.round((1F - (float) Math.sqrt(distSq) / PAINT_RADIUS) * MAX_TINT);
				if(level <= 0) continue;

				int cx = stemX + dx;
				int cz = stemZ + dz;

				// topmost turf in the column near the stem base; blockExists keeps us off unloaded chunks
				for(int cy = stemY + 2; cy >= stemY - 5; cy--) {
					if(!world.blockExists(cx, cy, cz)) continue;
					if(world.getBlock(cx, cy, cz) != ModBlocks.grav_grass) continue;

					if(world.getBlockMetadata(cx, cy, cz) < level) {
						world.setBlockMetadataWithNotify(cx, cy, cz, level, 2);
					}
					break;
				}
			}
		}
	}

	// Pick-block and creative pull the plain block; the tint is a worldgen artifact, not an obtainable variant
	@Override
	public int getDamageValue(World world, int x, int y, int z) {
		return 0;
	}

	/**
	 * Forge's default answers Plains and Beach with a hardcoded `this == Blocks.grass`, so without this every
	 * plant on Grav -- saplings, tallgrass, flowers, reeds -- would refuse to stay. Answer as grass does.
	 */
	@Override
	public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection dir, IPlantable plantable) {
		EnumPlantType type = plantable.getPlantType(world, x, y + 1, z);

		if(type == EnumPlantType.Plains) return true;

		if(type == EnumPlantType.Beach) {
			return world.getBlock(x - 1, y, z).getMaterial() == Material.water
				|| world.getBlock(x + 1, y, z).getMaterial() == Material.water
				|| world.getBlock(x, y, z - 1).getMaterial() == Material.water
				|| world.getBlock(x, y, z + 1).getMaterial() == Material.water;
		}

		return super.canSustainPlant(world, x, y, z, dir, plantable);
	}

	// As vanilla, but spreading ourselves; inheriting it would seed plain grass across Grav. Tint is not
	// carried to the target -- spread turf comes in green (meta 0), as intended.
	@Override
	public void updateTick(World world, int x, int y, int z, Random rand) {
		if(world.isRemote) return;

		if(world.getBlockLightValue(x, y + 1, z) < 4 && world.getBlockLightOpacity(x, y + 1, z) > 2) {
			world.setBlock(x, y, z, Blocks.dirt);
			return;
		}

		if(world.getBlockLightValue(x, y + 1, z) < 9) return;

		for(int i = 0; i < 4; i++) {
			int tx = x + rand.nextInt(3) - 1;
			int ty = y + rand.nextInt(5) - 3;
			int tz = z + rand.nextInt(3) - 1;

			if(world.getBlock(tx, ty, tz) == Blocks.dirt && world.getBlockMetadata(tx, ty, tz) == 0
				&& world.getBlockLightValue(tx, ty + 1, tz) >= 4 && world.getBlockLightOpacity(tx, ty + 1, tz) <= 2) {
				world.setBlock(tx, ty, tz, this, 0, 2);
			}
		}
	}

}
