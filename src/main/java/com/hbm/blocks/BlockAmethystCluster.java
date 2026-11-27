package com.hbm.blocks;

import java.util.ArrayList;

import com.hbm.items.ModItems;

import cpw.mods.fml.client.registry.RenderingRegistry;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class BlockAmethystCluster extends Block {

	public static int renderID = RenderingRegistry.getNextAvailableRenderId();

	private final int height;
	private final int offset;

	public BlockAmethystCluster(int height, int offset, int light, Block.SoundType sound) {
		super(Material.glass);
		this.height = height;
		this.offset = offset;
		this.setHardness(1.5F);
		this.setResistance(1.5F);
		this.setStepSound(sound);
		this.setLightLevel(light / 15F);
	}

	@Override
	public int getRenderType() {
		return renderID;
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
	public int getMobilityFlag() {
		return 1;
	}

	@Override
	public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ, int meta) {
		return side;
	}

	@Override
	public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
		ForgeDirection dir = ForgeDirection.getOrientation(side);
		int sx = x - dir.offsetX;
		int sy = y - dir.offsetY;
		int sz = z - dir.offsetZ;
		return world.getBlock(sx, sy, sz).isSideSolid(world, sx, sy, sz, dir);
	}

	@Override
	public boolean canBlockStay(World world, int x, int y, int z) {
		ForgeDirection dir = ForgeDirection.getOrientation(world.getBlockMetadata(x, y, z));
		int sx = x - dir.offsetX;
		int sy = y - dir.offsetY;
		int sz = z - dir.offsetZ;
		return world.getBlock(sx, sy, sz).isSideSolid(world, sx, sy, sz, dir);
	}

	@Override
	public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
		if(!this.canBlockStay(world, x, y, z)) {
			this.dropBlockAsItem(world, x, y, z, world.getBlockMetadata(x, y, z), 0);
			world.setBlockToAir(x, y, z);
		}
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		this.setBlockBoundsForMeta(world.getBlockMetadata(x, y, z));
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		this.setBlockBoundsForMeta(world.getBlockMetadata(x, y, z));
		return super.getCollisionBoundingBoxFromPool(world, x, y, z);
	}

	private void setBlockBoundsForMeta(int meta) {
		float o = this.offset / 16F;
		float h = this.height / 16F;

		switch(ForgeDirection.getOrientation(meta)) {
		case UP:
			this.setBlockBounds(o, 0F, o, 1F - o, h, 1F - o);
			break;
		case DOWN:
			this.setBlockBounds(o, 1F - h, o, 1F - o, 1F, 1F - o);
			break;
		case NORTH:
			this.setBlockBounds(o, o, 1F - h, 1F - o, 1F - o, 1F);
			break;
		case SOUTH:
			this.setBlockBounds(o, o, 0F, 1F - o, 1F - o, h);
			break;
		case WEST:
			this.setBlockBounds(1F - h, o, o, 1F, 1F - o, 1F - o);
			break;
		case EAST:
			this.setBlockBounds(0F, o, o, h, 1F - o, 1F - o);
			break;
		default:
			this.setBlockBounds(0F, 0F, 0F, 1F, 1F, 1F);
			break;
		}
	}

	@Override
	protected boolean canSilkHarvest() {
		return true;
	}

	@Override
	public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int metadata, int fortune) {
		ArrayList<ItemStack> drops = new ArrayList<ItemStack>();

		if(this == ModBlocks.amethyst_cluster) {
			EntityPlayer player = harvesters.get();
			ItemStack held = player != null ? player.getHeldItem() : null;
			boolean pickaxe = held != null && held.getItem().getToolClasses(held).contains("pickaxe");
			int count = pickaxe ? 4 * (Math.max(0, world.rand.nextInt(fortune + 2) - 1) + 1) : 2;
			drops.add(new ItemStack(ModItems.amethyst_shard, count));
		}

		return drops;
	}
}
