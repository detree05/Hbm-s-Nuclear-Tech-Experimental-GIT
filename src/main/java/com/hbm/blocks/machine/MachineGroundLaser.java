package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityMachineGroundLaser;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineGroundLaser extends BlockDummyable {

	public MachineGroundLaser(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityMachineGroundLaser();
		if(meta >= 6) return new TileEntityProxyCombo().power().fluid();
		return null;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		return this.standardOpenBehavior(world, x, y, z, player, 0);
	}

	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int cx = x + dir.offsetX * o;
		int cy = y + dir.offsetY * o;
		int cz = z + dir.offsetZ * o;
		if(cy + 48 > 255) return false;

		for(int[] dim : this.getAllDimensions()) if(!MultiblockHandlerXR.checkSpace(world, cx, cy, cz, dim, x, y, z, dir)) return false;
		return true;
	}

	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int cx = x + dir.offsetX * o;
		int cy = y + dir.offsetY * o;
		int cz = z + dir.offsetZ * o;

		int[][] dims = getAllDimensions();
		for(int i = 0; i < 10; i++) {
			MultiblockHandlerXR.fillSpace(world, cx, cy, cz, dims[i], this, dir);
		}

		int[] ladder = toWorldOffset(dir, -7, 0);
		for(int dy = 21; dy <= 45; dy += 6) {
			MultiblockHandlerXR.fillSpace(world, cx + ladder[0], cy + dy, cz + ladder[1], new int[] {0, 0, 2, 1, 1, 0}, this, dir);
		}

		for(int[] port : getAllPorts(dir)) {
			this.makeExtra(world, x + port[0], y + port[1], z + port[2]);
		}
	}

	@Override
	public int[] getDimensions() {
		return new int[] {3, 0, 5, 4, 12, 12};
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{-5, 0, 4, ForgeDirection.SOUTH.ordinal()},
			{0, 0, 4, ForgeDirection.SOUTH.ordinal()},
			{5, 0, 4, ForgeDirection.SOUTH.ordinal()},
			{-5, 0, -5, ForgeDirection.NORTH.ordinal()},
			{5, 0, -5, ForgeDirection.NORTH.ordinal()}
		}, dir);
	}

	@Override
	public int getOffset() {
		return 4;
	}

	@Override
	public int[][] getAllDimensions() {
		return new int[][] {
			new int[] {3, 0, 5, 4, 12, 12},
			new int[] {4, -4, 5, -4, 2, 2},
			new int[] {15, -4, 2, 1, 8, -7},
			new int[] {8, -4, 1, 0, 10, -9},
			new int[] {15, -4, 2, 1, -7, 8},
			new int[] {8, -4, 1, 0, -9, 10},
			new int[] {25, -4, 3, 2, 6, 6},
			new int[] {47, -26, 3, 2, 6, 6},
			new int[] {48, -48, 2, 1, -2, 5},
			new int[] {47, -16, 0, 0, 7, -7},
			new int[] {21, -21, 2, 1, 8, -7},
			new int[] {27, -27, 2, 1, 8, -7},
			new int[] {33, -33, 2, 1, 8, -7},
			new int[] {39, -39, 2, 1, 8, -7},
			new int[] {45, -45, 2, 1, 8, -7}
		};
	}

	@Override
	public boolean isLadder(IBlockAccess world, int x, int y, int z, EntityLivingBase entity) {
		int[] local = localize(world, x, y, z);
		return local != null && isLadderCell(local[0], local[1], local[2]);
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	@Override
	public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB entityBounding, List list, Entity entity) {
		List<AxisAlignedBB> boxes = getCollisionBoxes(world, x, y, z);

		if(boxes == null) {
			super.addCollisionBoxesToList(world, x, y, z, entityBounding, list, entity);
			return;
		}

		for(AxisAlignedBB box : boxes) {
			AxisAlignedBB aabb = box.getOffsetBoundingBox(x, y, z);
			if(entityBounding.intersectsWith(aabb)) list.add(aabb);
		}
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		List<AxisAlignedBB> boxes = getCollisionBoxes(world, x, y, z);

		if(boxes == null) {
			this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F); // the bounds are shared: undo a ladder cell's thin box
			return;
		}

		AxisAlignedBB box = boxes.get(0);
		double minX = box.minX;
		double minY = box.minY;
		double minZ = box.minZ;
		double maxX = box.maxX;
		double maxY = box.maxY;
		double maxZ = box.maxZ;

		for(AxisAlignedBB other : boxes) {
			if(other.minX < minX) minX = other.minX;
			if(other.minY < minY) minY = other.minY;
			if(other.minZ < minZ) minZ = other.minZ;
			if(other.maxX > maxX) maxX = other.maxX;
			if(other.maxY > maxY) maxY = other.maxY;
			if(other.maxZ > maxZ) maxZ = other.maxZ;
		}

		this.setBlockBounds((float) minX, (float) minY, (float) minZ, (float) maxX, (float) maxY, (float) maxZ);
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
		this.setBlockBoundsBasedOnState(world, x, y, z);
		return super.getCollisionBoundingBoxFromPool(world, x, y, z);
	}

	@Override
	public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
		this.setBlockBoundsBasedOnState(world, x, y, z);
		return super.getSelectedBoundingBoxFromPool(world, x, y, z);
	}

	private List<AxisAlignedBB> getCollisionBoxes(IBlockAccess world, int x, int y, int z) {
		int[] local = localize(world, x, y, z);
		if(local == null) return null;

		int lx = local[0];
		int dy = local[1];
		int lz = local[2];
		ForgeDirection facing = ForgeDirection.getOrientation(local[3]);

		List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();

		if(isLadderCell(lx, dy, lz)) {
			boxes.add(rotateBox(facing, 0.875F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F));
			return boxes;
		}

		if(!isPlatformCell(lx, dy, lz)) return null;

		float x0 = lx == -7 ? 0.0F : 0.5F;
		boxes.add(rotateBox(facing, x0, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F));
		if(lx == -8) boxes.add(rotateBox(facing, 0.5F, 0.0F, 0.0F, 0.5625F, 1.5F, 1.0F));
		if(lz == -2) boxes.add(rotateBox(facing, x0, 0.0F, 0.0F, 1.0F, 1.5F, 0.0625F));
		if(lz == 1) boxes.add(rotateBox(facing, x0, 0.0F, 0.9375F, 1.0F, 1.5F, 1.0F));

		return boxes;
	}

	private static boolean isLadderCell(int lx, int dy, int lz) {
		return lz == 0 && lx == -7 && dy >= 16 && dy <= 47;
	}

	private static boolean isPlatformCell(int lx, int dy, int lz) {
		if(lx != -8 && lx != -7) return false;
		if(lz < -2 || lz > 1) return false;
		return dy == 21 || dy == 27 || dy == 33 || dy == 39 || dy == 45;
	}

	private int[] localize(IBlockAccess world, int x, int y, int z) {
		int[] core = findCore(world, x, y, z);
		if(core == null) return null;

		int dx = x - core[0];
		int dy = y - core[1];
		int dz = z - core[2];

		ForgeDirection facing = ForgeDirection.getOrientation(world.getBlockMetadata(core[0], core[1], core[2]) - offset);

		if(facing == ForgeDirection.SOUTH) return new int[] {dx, dy, dz, facing.ordinal()};
		if(facing == ForgeDirection.NORTH) return new int[] {-dx, dy, -dz, facing.ordinal()};
		if(facing == ForgeDirection.EAST) return new int[] {-dz, dy, dx, facing.ordinal()};
		if(facing == ForgeDirection.WEST) return new int[] {dz, dy, -dx, facing.ordinal()};
		return null;
	}

	private static int[] toWorldOffset(ForgeDirection facing, int lx, int lz) {
		if(facing == ForgeDirection.SOUTH) return new int[] {lx, lz};
		if(facing == ForgeDirection.NORTH) return new int[] {-lx, -lz};
		if(facing == ForgeDirection.EAST) return new int[] {lz, -lx};
		if(facing == ForgeDirection.WEST) return new int[] {-lz, lx};
		return null;
	}

	private static AxisAlignedBB rotateBox(ForgeDirection facing, float x0, float y0, float z0, float x1, float y1, float z1) {
		double ax;
		double bx;
		double az;
		double bz;

		if(facing == ForgeDirection.SOUTH) {
			ax = x0; bx = x1; az = z0; bz = z1;
		} else if(facing == ForgeDirection.NORTH) {
			ax = 1 - x1; bx = 1 - x0; az = 1 - z1; bz = 1 - z0;
		} else if(facing == ForgeDirection.EAST) {
			ax = z0; bx = z1; az = 1 - x1; bz = 1 - x0;
		} else {
			ax = 1 - z1; bx = 1 - z0; az = x0; bz = x1;
		}

		return AxisAlignedBB.getBoundingBox(ax, y0, az, bx, y1, bz);
	}
}
