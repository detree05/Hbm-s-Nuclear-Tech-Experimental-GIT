package com.hbm.blocks.generic;

import java.util.List;

import com.hbm.blocks.BlockMulti;
import com.hbm.lib.RefStrings;
import com.hbm.render.block.ISBRHUniversal;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * A lily pad generated as a 2x2 cluster, so four blocks read as one oversized pad. The Eido-Flora
 * original is a 40x40 model overhanging its own block, which 1.7.10 can't express without a renderer
 * that clips at chunk borders; the 32x32 texture is split into quadrant icons instead, and metadata
 * carries both quadrant and colour.
 *
 * Every colour shares one pad texture and differs only by the blossom modelled on top of it, as in the
 * original. Four colours is the ceiling: 4 bits of metadata have to hold the quadrant as well, and the
 * plain green pad is left to vanilla's own lily pad rather than spending a colour slot on it.
 */
public class BlockBigLilypad extends BlockMulti implements ISBRHUniversal {

	private static final double PAD_Y = 0.09375D;

	/** Blossom footprint in blocks, centred on the cluster's middle and so spanning all four quadrants. */
	private static final double FLOWER_SIZE = 1.2D;

	/** How far the leaf's rim curls up, and the radius over which it gets there. */
	private static final double PAD_RIM_LIFT = 0.1875D;
	private static final double PAD_LIFT_RADIUS = 1.0D;

	/** The same for the blossom's petals, plus how far it floats above the leaf. */
	private static final double PETAL_LIFT = 0.15D;
	private static final double FLOWER_RISE = 0.01D;

	/** Subdivisions per axis; the lift is applied per vertex, so this sets how smooth the curl looks. */
	private static final int GRID = 4;

	/** Quadrant is the low two bits of the metadata; colour is the rest. */
	public static final int QUADRANT_MASK = 3;
	public static final int COLOR_SHIFT = 2;

	private static final String[] QUADRANTS = { "nw", "ne", "sw", "se" };

	/** Parallel to COLOR_NAMES. */
	private static final String[] FLOWERS = { "flower_pink", "flower_white", "flower_red", "flower_blue" };

	private static final String[] COLOR_NAMES = { "pink", "white", "red", "blue" };

	public static final int COLOR_COUNT = FLOWERS.length;

	@SideOnly(Side.CLIENT) private IIcon[] quadrantIcons;
	@SideOnly(Side.CLIENT) private IIcon[] flowerIcons;
	@SideOnly(Side.CLIENT) private IIcon centerIcon;

	public BlockBigLilypad() {
		super(Material.plants);
	}

	public static int quadrantOf(int meta) {
		return meta & QUADRANT_MASK;
	}

	public static int colorOf(int meta) {
		return (meta >> COLOR_SHIFT) % COLOR_COUNT;
	}

	public static int metaFor(int color, int quadrant) {
		return (color << COLOR_SHIFT) | (quadrant & QUADRANT_MASK);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.quadrantIcons = new IIcon[QUADRANTS.length];
		for(int i = 0; i < QUADRANTS.length; i++) {
			this.quadrantIcons[i] = reg.registerIcon(RefStrings.MODID + ":plant_big_lilypad." + QUADRANTS[i]);
		}

		this.flowerIcons = new IIcon[FLOWERS.length];
		for(int i = 0; i < FLOWERS.length; i++) {
			this.flowerIcons[i] = reg.registerIcon(RefStrings.MODID + ":plant_big_lilypad." + FLOWERS[i]);
		}

		this.centerIcon = reg.registerIcon(RefStrings.MODID + ":plant_big_lilypad.flower_center");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		return this.quadrantIcons[quadrantOf(meta)];
	}

	@Override
	public int getRenderType() {
		return ISBRHUniversal.renderID;
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, Object renderBlocks) {
		int meta = world.getBlockMetadata(x, y, z);
		int quadrant = quadrantOf(meta);

		// The cluster centre is this block's inner corner: +x for a west quadrant, +z for a north one.
		double centerX = x + ((quadrant & 1) == 0 ? 1.0D : 0.0D);
		double centerZ = z + ((quadrant & 2) == 0 ? 1.0D : 0.0D);

		Tessellator tess = Tessellator.instance;
		tess.setBrightness(this.getMixedBrightnessForBlock(world, x, y, z));

		// The pad takes the foliage tint; the blossom keeps its own colour.
		int color = this.colorMultiplier(world, x, y, z);
		tess.setColorOpaque_F((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);

		renderLifted(this.getIcon(1, meta), x, z, x + 1, z + 1, x, z, 1.0D,
			y + PAD_Y, centerX, centerZ, PAD_LIFT_RADIUS, PAD_RIM_LIFT, true);

		tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);
		renderFlowerLayer(this.flowerIcons[colorOf(meta)], x, y, z, centerX, centerZ, FLOWER_SIZE, FLOWER_RISE);
		renderFlowerLayer(this.centerIcon, x, y, z, centerX, centerZ, FLOWER_SIZE * 0.4D, FLOWER_RISE + 0.004D);

		return true;
	}

	/** The item shows the whole cluster shrunk into one block, so the four quadrant icons read as one pad. */
	@Override
	@SideOnly(Side.CLIENT)
	public void renderInventoryBlock(Block block, int meta, int modelId, Object renderBlocks) {
		Tessellator tess = Tessellator.instance;

		tess.startDrawingQuads();
		tess.setNormal(0.0F, 1.0F, 0.0F);
		tess.setColorOpaque_F(1.0F, 1.0F, 1.0F);

		for(int quadrant = 0; quadrant < QUADRANTS.length; quadrant++) {
			double x0 = (quadrant & 1) == 0 ? -0.5D : 0.0D;
			double z0 = (quadrant & 2) == 0 ? -0.5D : 0.0D;

			renderLifted(this.quadrantIcons[quadrant], x0, z0, x0 + 0.5D, z0 + 0.5D, x0, z0, 0.5D,
				0.0D, 0.0D, 0.0D, PAD_LIFT_RADIUS * 0.5D, PAD_RIM_LIFT * 0.5D, true);
		}

		renderInventoryFlower(this.flowerIcons[colorOf(meta)], FLOWER_SIZE * 0.5D, FLOWER_RISE);
		renderInventoryFlower(this.centerIcon, FLOWER_SIZE * 0.2D, FLOWER_RISE + 0.004D);

		tess.draw();
	}

	/** Centred on the item's origin, where the world form straddles the cluster centre. */
	@SideOnly(Side.CLIENT)
	private static void renderInventoryFlower(IIcon icon, double size, double rise) {
		double half = size * 0.5D;
		renderLifted(icon, -half, -half, half, half, -half, -half, size,
			rise, 0.0D, 0.0D, half, PETAL_LIFT * 0.5D, false);
	}

	/**
	 * One blossom for the whole cluster, straddling its centre: each quadrant draws only the slice of it
	 * that falls inside this block, so the four together make a single flower rather than four of them.
	 */
	@SideOnly(Side.CLIENT)
	private static void renderFlowerLayer(IIcon icon, double x, double y, double z, double centerX, double centerZ,
			double size, double rise) {
		double half = size * 0.5D;
		double spriteMinX = centerX - half, spriteMinZ = centerZ - half;

		double minX = Math.max(spriteMinX, x), maxX = Math.min(centerX + half, x + 1);
		double minZ = Math.max(spriteMinZ, z), maxZ = Math.min(centerZ + half, z + 1);

		if(minX >= maxX || minZ >= maxZ) return;

		renderLifted(icon, minX, minZ, maxX, maxZ, spriteMinX, spriteMinZ, size,
			y + PAD_Y + rise, centerX, centerZ, half, PETAL_LIFT, false);
	}

	/**
	 * A horizontal sheet subdivided into a grid, every vertex raised by how far it sits from
	 * (centerX, centerZ). That turns a flat sprite into a shallow bowl whose rim curls upwards, which is
	 * what gives the pad and its petals volume -- 1.7.10 has no JSON models, but the tessellator will take
	 * whatever geometry it is handed.
	 */
	@SideOnly(Side.CLIENT)
	private static void renderLifted(IIcon icon, double minX, double minZ, double maxX, double maxZ,
			double uOriginX, double uOriginZ, double uSpan, double baseY,
			double centerX, double centerZ, double liftRadius, double lift, boolean doubleSided) {
		Tessellator tess = Tessellator.instance;

		for(int gx = 0; gx < GRID; gx++) {
			for(int gz = 0; gz < GRID; gz++) {
				double x0 = minX + (maxX - minX) * gx / GRID;
				double x1 = minX + (maxX - minX) * (gx + 1) / GRID;
				double z0 = minZ + (maxZ - minZ) * gz / GRID;
				double z1 = minZ + (maxZ - minZ) * (gz + 1) / GRID;

				double u0 = interp(icon.getMinU(), icon.getMaxU(), (x0 - uOriginX) / uSpan);
				double u1 = interp(icon.getMinU(), icon.getMaxU(), (x1 - uOriginX) / uSpan);
				double v0 = interp(icon.getMinV(), icon.getMaxV(), (z0 - uOriginZ) / uSpan);
				double v1 = interp(icon.getMinV(), icon.getMaxV(), (z1 - uOriginZ) / uSpan);

				double y00 = baseY + riseAt(x0, z0, centerX, centerZ, liftRadius, lift);
				double y01 = baseY + riseAt(x0, z1, centerX, centerZ, liftRadius, lift);
				double y11 = baseY + riseAt(x1, z1, centerX, centerZ, liftRadius, lift);
				double y10 = baseY + riseAt(x1, z0, centerX, centerZ, liftRadius, lift);

				tess.addVertexWithUV(x0, y00, z0, u0, v0);
				tess.addVertexWithUV(x0, y01, z1, u0, v1);
				tess.addVertexWithUV(x1, y11, z1, u1, v1);
				tess.addVertexWithUV(x1, y10, z0, u1, v0);

				if(doubleSided) {
					tess.addVertexWithUV(x1, y10, z0, u1, v0);
					tess.addVertexWithUV(x1, y11, z1, u1, v1);
					tess.addVertexWithUV(x0, y01, z1, u0, v1);
					tess.addVertexWithUV(x0, y00, z0, u0, v0);
				}
			}
		}
	}

	/** Flat at the centre, rising to the full lift at liftRadius and beyond. */
	@SideOnly(Side.CLIENT)
	private static double riseAt(double px, double pz, double centerX, double centerZ, double liftRadius, double lift) {
		double dx = px - centerX;
		double dz = pz - centerZ;
		double t = Math.min(1.0D, Math.sqrt(dx * dx + dz * dz) / liftRadius);
		return lift * t * t;
	}

	@SideOnly(Side.CLIENT)
	private static double interp(double min, double max, double f) {
		return min + (max - min) * f;
	}

	@Override
	public boolean isOpaqueCube() {
		return false;
	}

	@Override
	public boolean renderAsNormalBlock() {
		return false;
	}

	@Override
	public int getSubCount() {
		return COLOR_COUNT;
	}

	/** One entry per colour in creative, always the NW quadrant; the other three are worldgen's business. */
	@Override
	@SideOnly(Side.CLIENT)
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public void getSubBlocks(net.minecraft.item.Item item, net.minecraft.creativetab.CreativeTabs tab, List list) {
		for(int color = 0; color < COLOR_COUNT; color++) {
			list.add(new ItemStack(item, 1, metaFor(color, 0)));
		}
	}

	@Override
	public int damageDropped(int meta) {
		return metaFor(colorOf(meta), 0);
	}

	/** Named by colour only: the quadrant is an artefact of how the pad is assembled, not a distinct item. */
	@Override
	public String getUnlocalizedName(ItemStack stack) {
		return super.getUnlocalizedName() + "." + COLOR_NAMES[colorOf(stack.getItemDamage())];
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.09375F, 1.0F);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		return AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 0.09375D, z + 1);
	}

	@Override
	@SuppressWarnings("rawtypes")
	public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB mask, List list, Entity entity) {
		// As vanilla: boats pass through rather than beaching on the pad.
		if(!(entity instanceof EntityBoat)) {
			super.addCollisionBoxesToList(world, x, y, z, mask, list, entity);
		}
	}

	@Override
	public boolean canPlaceBlockAt(World world, int x, int y, int z) {
		return super.canPlaceBlockAt(world, x, y, z) && this.canBlockStay(world, x, y, z);
	}

	@Override
	public boolean canBlockStay(World world, int x, int y, int z) {
		return canRestOn(world, x, y - 1, z);
	}

	/** Still water directly below, as vanilla; on flowing water the pad would drop the moment it updates. */
	public static boolean canRestOn(IBlockAccess world, int x, int y, int z) {
		Block below = world.getBlock(x, y, z);
		return (below == Blocks.water && world.getBlockMetadata(x, y, z) == 0) || below == Blocks.ice;
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
		super.onNeighborBlockChange(world, x, y, z, block);

		if(!this.canBlockStay(world, x, y, z)) {
			this.dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
			world.setBlock(x, y, z, Blocks.air, 0, 2);
		}
	}
}
