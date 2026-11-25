package com.hbm.blocks;

import java.util.Random;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;

public class BlockExtraterrestrialLeaves extends BlockLeaves {

	public static final int COLOR = 0x2E4A7D;

	/** Height above ground the tint ramps over, and the shade at either end of it. */
	private static final int RAMP = 16;
	private static final float GROUND_SHADE = 0.75F;
	private static final float CANOPY_SHADE = 1.25F;

	public BlockExtraterrestrialLeaves() {
		this.field_150121_P = true;
	}

	// Flat tint instead of the biome foliage colour, which would drag these back towards Grav's greens
	@Override
	@SideOnly(Side.CLIENT)
	public int getBlockColor() {
		return COLOR;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderColor(int meta) {
		return COLOR;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int colorMultiplier(IBlockAccess world, int x, int y, int z) {
		return foliageTint(world, x, y, z);
	}

	/** Shared with the vines that hang off these leaves, so both ramp together. */
	@SideOnly(Side.CLIENT)
	public static int foliageTint(IBlockAccess world, int x, int y, int z) {
		float t = heightAboveGround(world, x, y, z) / (float) RAMP;
		return shade(COLOR, GROUND_SHADE + (CANOPY_SHADE - GROUND_SHADE) * t);
	}

	/**
	 * Distance down to the terrain, passing through anything the tree itself is made of, so a canopy sitting on
	 * a branch still reports its height over the ground rather than over the branch. Capped at RAMP.
	 */
	private static int heightAboveGround(IBlockAccess world, int x, int y, int z) {
		for(int i = 1; i <= RAMP; i++) {
			Block b = world.getBlock(x, y - i, z);

			if(b.isAir(world, x, y - i, z)) continue;
			if(b.isLeaves(world, x, y - i, z) || b.isWood(world, x, y - i, z)) continue;

			Material mat = b.getMaterial();
			if(mat == Material.plants || mat == Material.vine || mat == Material.water) continue;

			return i;
		}

		return RAMP;
	}

	private static int shade(int color, float factor) {
		int r = Math.min(255, (int) (((color >> 16) & 0xFF) * factor));
		int g = Math.min(255, (int) (((color >> 8) & 0xFF) * factor));
		int b = Math.min(255, (int) ((color & 0xFF) * factor));
		return r << 16 | g << 8 | b;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.field_150129_M[0] = new IIcon[] { reg.registerIcon(RefStrings.MODID + ":leaves_extraterrestrial") };
		this.field_150129_M[1] = new IIcon[] { reg.registerIcon(RefStrings.MODID + ":leaves_extraterrestrial_opaque") };
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		// Vanilla only drives setGraphicsLevel for Blocks.leaves and leaves2, so read the setting ourselves
		return this.field_150129_M[Minecraft.getMinecraft().gameSettings.fancyGraphics ? 0 : 1][0];
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return Item.getItemFromBlock(ModBlocks.extraterrestrial_sapling);
	}

	@Override
	public int damageDropped(int meta) {
		return 0;
	}

	@Override
	public String[] func_150125_e() {
		// we don't use `ItemLeaves` so just give nothing
		return null;
	}

}
