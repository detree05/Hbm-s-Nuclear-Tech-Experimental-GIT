package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import static com.hbm.tileentity.machine.TileEntityLaunchpadRocket.WALKWAY_Y;

import com.hbm.blocks.BlockDummyable;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class LaunchpadRocket extends BlockDummyable {

	/** Pad-local collision boxes of the walkway: u0, u1, y0, y1, v0, v1. */
	private static final float[][] CELL_BOXES = new float[][] {
		{-4.5F, -3.5F, WALKWAY_Y - 0.125F, WALKWAY_Y, 1.5F, 2.5F},
		{-4.5F, -4.4375F, WALKWAY_Y, WALKWAY_Y + 1.5F, 1.5F, 2.75F},
		{-3.5625F, -3.5F, WALKWAY_Y, WALKWAY_Y + 1.5F, 1.5F, 2.75F}
	};

	/**
	 * Lowered drawbridge gangway, cut into GANGWAY_STEP long pieces that follow the sloping deck: u0, u1, y0, y1 relative
	 * to the deck top at the piece (TileEntityLaunchpadRocket.gangwayDeckY), deck slab and the two rails. Must match the model.
	 */
	private static final float[][] GANGWAY_STRIPS = new float[][] {
		{-4.4375F, -3.5625F, -0.125F, 0F},
		{-4.4375F, -4.375F, 0F, 1.5F},
		{-3.625F, -3.5625F, 0F, 1.5F}
	};
	private static final float GANGWAY_STEP = 0.5F;

	/** Pad-local gate box closing the open walkway end while the drawbridge is raised: u0, u1, y0, y1, v0, v1. */
	private static final float[] GANGWAY_GATE_BOX = {-4.4375F, -3.5625F, WALKWAY_Y, WALKWAY_Y + 1.5F, 1.375F, 1.5F};

	/** Pad-local boxes of the tower at walkway level, the full-height support columns and the lift posts: u0, u1, y0, y1, v0, v1. */
	private static final float[][] TOWER_BOXES = new float[][] {
		{-6.25F, -6.1875F, WALKWAY_Y - 0.25F, 54F, 2.5F, 7.5F},		// side lattice walls
		{-1.8125F, -1.75F, WALKWAY_Y - 0.25F, 54F, 2.5F, 7.5F},
		{-6.5F, -6F, WALKWAY_Y - 0.25F, 54F, 2.5F, 3F},				// corner posts
		{-6.5F, -6F, WALKWAY_Y - 0.25F, 54F, 7F, 7.5F},
		{-2F, -1.5F, WALKWAY_Y - 0.25F, 54F, 2.5F, 3F},
		{-2F, -1.5F, WALKWAY_Y - 0.25F, 54F, 7F, 7.5F},
		{-1.75F, -1.5F, WALKWAY_Y - 0.25F, 54F, 3.5F, 4.5F},			// pipes
		{-1.75F, -1.5F, WALKWAY_Y - 0.25F, 54F, 5.5F, 6.5F},
		{-6F, -4.5F, WALKWAY_Y, WALKWAY_Y + 1.5F, 2.6875F, 2.75F},		// tower front railings
		{-3.5F, -2F, WALKWAY_Y, WALKWAY_Y + 1.5F, 2.6875F, 2.75F},
		{-6.5F, -1.5F, WALKWAY_Y - 0.25F, WALKWAY_Y, 2.5F, 4F},			// walkway-level floor around the hole
		{-6.5F, -1.5F, WALKWAY_Y - 0.25F, WALKWAY_Y, 6F, 7.5F},
		{-6.5F, -5F, WALKWAY_Y - 0.25F, WALKWAY_Y, 4F, 6F},
		{-3F, -1.5F, WALKWAY_Y - 0.25F, WALKWAY_Y, 4F, 6F},
		{-6.25F, -1.75F, WALKWAY_Y - 0.25F, 54F, 7.25F, 7.3125F},	// tower back lattice wall
		{-5.0625F, -5F, WALKWAY_Y, WALKWAY_Y + 1.5F, 4.25F, 5.75F},		// railings around the hole
		{-3F, -2.9375F, WALKWAY_Y, WALKWAY_Y + 1.5F, 4.25F, 5.75F},
		{-4.75F, -3.25F, WALKWAY_Y, WALKWAY_Y + 1.5F, 6F, 6.0625F},
		{-6.1875F, -5.4375F, 4F, 54F, 2.8125F, 3.5625F},	// support columns
		{-6.1875F, -5.4375F, 4F, 54F, 6.4375F, 7.1875F},
		{-2.5625F, -1.8125F, 4F, 54F, 2.8125F, 3.5625F},
		{-2.5625F, -1.8125F, 4F, 54F, 6.4375F, 7.1875F},
		{-5.0F, -4.75F, 4F, 54F, 4.0F, 4.25F},			// lift guide posts
		{-5.0F, -4.75F, 4F, 54F, 5.75F, 6.0F},
		{-3.25F, -3.0F, 4F, 54F, 4.0F, 4.25F},
		{-3.25F, -3.0F, 4F, 54F, 5.75F, 6.0F}
	};

	private static final int DECK_CZ = 2;
	private static final int WALKWAY_CX = -4;
	private static final int WALKWAY_CZ_MIN = -3;
	private static final int DECK_CY = 51;

	private static final int LIFT_CX0 = -5;
	private static final int LIFT_CX1 = -3;
	private static final int LIFT_CZ0 = 4;
	private static final int LIFT_CZ1 = 6;
	private static final int LIFT_CELL_Y0 = 4;
	private static final int LIFT_CELL_Y1 = 53;

	/** Pad-local heights above the cage floor of the cage roof plate, matching the cage roof in the launchpad model. */
	private static final float CAGE_ROOF_Y0 = 1.875F;
	private static final float CAGE_ROOF_Y1 = 2.1875F;

	private static final int PASSAGE_CX0 = -6;
	private static final int PASSAGE_CX1 = -2;
	private static final int PASSAGE_CZ0 = 3;
	private static final int PASSAGE_CZ1 = 7;
	private static final int PASSAGE_Y1 = 53;

	private static final int GROUND_PASSAGE_CX0 = -5;
	private static final int GROUND_PASSAGE_CX1 = -3;
	private static final int GROUND_PASSAGE_CZ = 7;
	private static final int GROUND_PASSAGE_Y1 = 5;

	/** Returns { cx, cy, cz, meta } for every cell that fillSpace places and checkRequirement checks. */
	private static int[][] getPlacedCells(ForgeDirection rot) {
		List<int[]> cells = new ArrayList<int[]>();
		for(int cz = DECK_CZ; cz >= WALKWAY_CZ_MIN; cz--) cells.add(new int[] { WALKWAY_CX, DECK_CY, cz, rot.getOpposite().ordinal() });

		return cells.toArray(new int[cells.size()][]);
	}

	private static boolean isWalkwayCell(int cx, int cy, int cz) {
		return cx == WALKWAY_CX && cy == DECK_CY && cz >= WALKWAY_CZ_MIN && cz <= DECK_CZ;
	}

	private static boolean isLiftCell(int cx, int cy, int cz) {
		return cx >= LIFT_CX0 && cx <= LIFT_CX1 && cy >= LIFT_CELL_Y0 && cy <= LIFT_CELL_Y1 && cz >= LIFT_CZ0 && cz <= LIFT_CZ1;
	}

	private static boolean isTowerPassageCell(int cx, int cy, int cz) {
		return cx >= PASSAGE_CX0 && cx <= PASSAGE_CX1 && cy >= DECK_CY && cy <= PASSAGE_Y1 && cz >= PASSAGE_CZ0 && cz <= PASSAGE_CZ1;
	}

	private static boolean isGroundPassageCell(int cx, int cy, int cz) {
		return cx >= GROUND_PASSAGE_CX0 && cx <= GROUND_PASSAGE_CX1 && cy >= LIFT_CELL_Y0 && cy <= GROUND_PASSAGE_Y1 && cz == GROUND_PASSAGE_CZ;
	}

	private static boolean isExtraCell(int cx, int cy, int cz) {
		return isWalkwayCell(cx, cy, cz)
				|| isLiftCell(cx, cy, cz) || isTowerPassageCell(cx, cy, cz)
				|| isGroundPassageCell(cx, cy, cz);
	}

	public LaunchpadRocket() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityLaunchpadRocket();
		if(meta >= 6) return new TileEntityProxyCombo().power().fluid().inventory();
		return null;
	}
	
	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		int[] cell = getCellInfo(world, x, y, z);

		if(cell != null && isLiftCell(cell[3], cell[4], cell[5])) {
			if(!world.isRemote) {
				TileEntity tile = world.getTileEntity(cell[0], cell[1], cell[2]);
				if(tile instanceof TileEntityLaunchpadRocket) ((TileEntityLaunchpadRocket) tile).toggleLift();
			}
			return true;
		}

		return super.standardOpenBehavior(world, x, y, z, player, 0);
	}

	@Override public int getOffset() { return 2; }
	@Override public int[] getDimensions() { return new int[] {2, 0, 2, 2, 2, 2}; }

	@Override
	public int[][] getAllDimensions() {
		return new int[][] {
			new int[] {2, 0, 2, 2, 2, 2},
			new int[] {3, 0, 2, 1, 1, 2},

			new int[] {2, -2, 2, 2, -2, 10},
			new int[] {2, -2, 10, -2, 2, 10},
			new int[] {3, -3, 9, 1, 1, 9},
			new int[] {1, 0, 2, 2, -6, 10},
			new int[] {1, 0, 10, -6, 2, 2},
			new int[] {1, 0, 10, -6, -6, 10},

			new int[] {0, 0, 0, 0, -10, 58,   2, 0, 0},
			new int[] {1, -1, 0, 0, -56, 58,   2, 0, 0},
			new int[] {0, 0, 0, 0, -10, 58,   -10, 0, 0},
			new int[] {1, -1, 0, 0, -56, 58,   -10, 0, 0},
			
			new int[] {2, 0, 2, 1, 7, -3},
			new int[] {2, 0, 2, 1, 7, -3,   -6, 0, 0},
			new int[] {0, 0, 1, 1, 7, -3,   -4, 2, 0},
			new int[] {1, -1, 5, 5, 7, -3,   -4, 2, 0},
			new int[] {3, -2, 4, 4, 7, -3,   -4, 2, 0},
			new int[] {6, -4, 3, 3, 7, -3,   -4, 2, 0},
			new int[] {51, -7, 2, 2, 7, -3,   -4, 2, 0},

			new int[] {7, 0, -2, 3, 2, 2,   0, 0, 5},
		};
	}
	
	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);
		
		x += dir.offsetX * o;
		z += dir.offsetZ * o;
		
		MultiblockHandlerXR.fillSpace(world, x, y, z, new int[] {3, 0, 2, 1, 1, 2}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x, y + 2, z, new int[] {0, 0, 2, 2, -2, 10}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x, y + 2, z, new int[] {0, 0, 10, -2, 2, 10}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x, y, z, new int[] {3, -3, 9, 1, 1, 9}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x, y + 2, z, new int[] {-1, 2, 2, 2, -6, 10}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x, y + 2, z, new int[] {-1, 2, 10, -6, 2, 2}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x, y + 2, z, new int[] {-1, 2, 10, -6, -6, 10}, this, dir);

		MultiblockHandlerXR.fillSpace(world, x + dir.offsetX * 2, y, z + dir.offsetZ * 2, new int[] {0, 0, 0, 0, -10, 58}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x + dir.offsetX * 2, y, z + dir.offsetZ * 2, new int[] {1, -1, 0, 0, -56, 58}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 10, y, z - dir.offsetZ * 10, new int[] {0, 0, 0, 0, -10, 58}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 10, y, z - dir.offsetZ * 10, new int[] {1, -1, 0, 0, -56, 58}, this, dir);

		MultiblockHandlerXR.fillSpace(world, x, y, z, new int[] {2, 0, 2, 1, 7, -3}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 7, y, z - dir.offsetZ * 7, new int[] {2, 0, 2, 1, 7, -3}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 4, y + 2, z - dir.offsetZ * 4, new int[] {0, 0, 1, 1, 7, -3}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 4, y + 2, z - dir.offsetZ * 4, new int[] {1, -1, 5, 5, 7, -3}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 4, y + 2, z - dir.offsetZ * 4, new int[] {3, -2, 4, 4, 7, -3}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 4, y + 2, z - dir.offsetZ * 4, new int[] {6, -4, 3, 3, 7, -3}, this, dir);
		MultiblockHandlerXR.fillSpace(world, x - dir.offsetX * 4, y + 2, z - dir.offsetZ * 4, new int[] {51, -7, 2, 2, 7, -3}, this, dir);

		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		
		MultiblockHandlerXR.fillSpace(world, x + rot.offsetX * 5, y, z + rot.offsetZ * 5, new int[] {7, 0, -2, 3, 2, 2}, this, dir);

		// service tower walkway, chained back to the core
		BlockDummyable.safeRem = true;

		for(int[] cell : getPlacedCells(rot)) {
			world.setBlock(x + dir.offsetX * cell[0] + rot.offsetX * cell[2], y + cell[1], z + dir.offsetZ * cell[0] + rot.offsetZ * cell[2], this, cell[3], 3);
		}

		BlockDummyable.safeRem = false;
		
		this.makeExtra(world, x + dir.offsetX * 2 + rot.offsetX * 1, y + 1, z + dir.offsetZ * 2 + rot.offsetZ * 1);
		this.makeExtra(world, x + dir.offsetX * 2 - rot.offsetX * 1, y + 1, z + dir.offsetZ * 2 - rot.offsetZ * 1);
		this.makeExtra(world, x + dir.offsetX * 2 - rot.offsetX * 7, y + 1, z + dir.offsetZ * 2 - rot.offsetZ * 7);
		this.makeExtra(world, x + dir.offsetX * 2 - rot.offsetX * 9, y + 1, z + dir.offsetZ * 2 - rot.offsetZ * 9);
		this.makeExtra(world, x - dir.offsetX * 10 + rot.offsetX * 1, y + 1, z - dir.offsetZ * 10 + rot.offsetZ * 1);
		this.makeExtra(world, x - dir.offsetX * 10 - rot.offsetX * 1, y + 1, z - dir.offsetZ * 10 - rot.offsetZ * 1);
		this.makeExtra(world, x - dir.offsetX * 10 - rot.offsetX * 7, y + 1, z - dir.offsetZ * 10 - rot.offsetZ * 7);
		this.makeExtra(world, x - dir.offsetX * 10 - rot.offsetX * 9, y + 1, z - dir.offsetZ * 10 - rot.offsetZ * 9);
		this.makeExtra(world, x + dir.offsetX * 1 - rot.offsetX * 10, y + 1, z + dir.offsetZ * 1 - rot.offsetZ * 10);
		this.makeExtra(world, x - dir.offsetX * 1 - rot.offsetX * 10, y + 1, z - dir.offsetZ * 1 - rot.offsetZ * 10);
		this.makeExtra(world, x - dir.offsetX * 7 - rot.offsetX * 10, y + 1, z - dir.offsetZ * 7 - rot.offsetZ * 10);
		this.makeExtra(world, x - dir.offsetX * 9 - rot.offsetX * 10, y + 1, z - dir.offsetZ * 9 - rot.offsetZ * 10);
	}

	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		if(!super.checkRequirement(world, x, y, z, dir, o)) return false;
		
		int ix = x + dir.offsetX * o;
		int iz = z + dir.offsetZ * o;

		if(!MultiblockHandlerXR.checkSpace(world, ix, y, iz, new int[] {3, 0, 2, 1, 1, 2}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix, y + 2, iz, new int[] {0, 0, 2, 2, -2, 10}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix, y + 2, iz, new int[] {0, 0, 10, -2, 2, 10}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix, y, iz, new int[] {3, -3, 9, 1, 1, 9}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix, y + 2, iz, new int[] {-1, 2, 2, 2, -6, 10}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix, y + 2, iz, new int[] {-1, 2, 10, -6, 2, 2}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix, y + 2, iz, new int[] {-1, 2, 10, -6, -6, 10}, x, y, z, dir)) return false;

		if(!MultiblockHandlerXR.checkSpace(world, ix + dir.offsetX * 2, y, iz + dir.offsetZ * 2, new int[] {0, 0, 0, 0, -10, 58}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix + dir.offsetX * 2, y, iz + dir.offsetZ * 2, new int[] {1, -1, 0, 0, -56, 58}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 10, y, iz - dir.offsetZ * 10, new int[] {0, 0, 0, 0, -10, 58}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 10, y, iz - dir.offsetZ * 10, new int[] {1, -1, 0, 0, -56, 58}, x, y, z, dir)) return false;

		if(!MultiblockHandlerXR.checkSpace(world, ix, y, iz, new int[] {2, 0, 2, 1, 7, -3}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 7, y, iz - dir.offsetZ * 7, new int[] {2, 0, 2, 1, 7, -3}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 4, y + 2, iz - dir.offsetZ * 4, new int[] {0, 0, 1, 1, 7, -3}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 4, y + 2, iz - dir.offsetZ * 4, new int[] {1, -1, 5, 5, 7, -3}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 4, y + 2, iz - dir.offsetZ * 4, new int[] {3, -2, 4, 4, 7, -3}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 4, y + 2, iz - dir.offsetZ * 4, new int[] {6, -4, 3, 3, 7, -3}, x, y, z, dir)) return false;
		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 4, y + 2, iz - dir.offsetZ * 4, new int[] {51, -7, 2, 2, 7, -3}, x, y, z, dir)) return false;

		if(!MultiblockHandlerXR.checkSpace(world, ix - dir.offsetX * 4, y, iz - dir.offsetZ * 4, new int[] {7, 0, -6, 7, 7, -3}, x, y, z, dir)) return false;

		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);

		for(int[] cell : getPlacedCells(rot)) {
			if(!isFree(world, ix + dir.offsetX * cell[0] + rot.offsetX * cell[2], y + cell[1], iz + dir.offsetZ * cell[0] + rot.offsetZ * cell[2])) return false;
		}
		
		return true;
	}

	private boolean isFree(World world, int x, int y, int z) {
		return world.getBlock(x, y, z).isReplaceable(world, x, y, z);
	}

	/** Returns { coreX, coreY, coreZ, cx, cy, cz } if the block is one of the cells with custom collision, else null. */
	private int[] getCellInfo(IBlockAccess world, int x, int y, int z) {
		int[] core = findCore(world, x, y, z);
		if(core == null) return null;

		ForgeDirection dir = ForgeDirection.getOrientation(world.getBlockMetadata(core[0], core[1], core[2]) - offset);
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);

		int dx = x - core[0];
		int dz = z - core[2];
		int cx = dx * dir.offsetX + dz * dir.offsetZ;
		int cz = dx * rot.offsetX + dz * rot.offsetZ;
		int cy = y - core[1];

		if(!isExtraCell(cx, cy, cz)) return null;
		return new int[] { core[0], core[1], core[2], cx, cy, cz };
	}

	private List<AxisAlignedBB> getCellBoxes(IBlockAccess world, int[] cell, boolean clipTop) {
		int coreX = cell[0];
		int coreY = cell[1];
		int coreZ = cell[2];
		int cx = cell[3];
		int cy = cell[4];
		int cz = cell[5];

		ForgeDirection dir = ForgeDirection.getOrientation(world.getBlockMetadata(coreX, coreY, coreZ) - offset);
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);

		float gangway = 0F;
		float lift = 0F;
		float cageFront = 0F;
		float cageBack = 0F;
		float liftGate = 0F;
		TileEntity tile = world.getTileEntity(coreX, coreY, coreZ);
		if(tile instanceof TileEntityLaunchpadRocket) {
			TileEntityLaunchpadRocket launchpad = (TileEntityLaunchpadRocket) tile;
			gangway = launchpad.positions[TileEntityLaunchpadRocket.INDEX_GANGWAY];
			lift = launchpad.positions[TileEntityLaunchpadRocket.INDEX_LIFT];
			cageFront = launchpad.positions[TileEntityLaunchpadRocket.INDEX_CAGE_FRONT];
			cageBack = launchpad.positions[TileEntityLaunchpadRocket.INDEX_CAGE_BACK];
			liftGate = launchpad.positions[TileEntityLaunchpadRocket.INDEX_LIFT_GATE];
		}

		List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();

		for(float[] box : CELL_BOXES) {
			addClippedBox(boxes, box[0], box[1], box[2], box[3], box[4], box[5], cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		}

		for(float[] box : TOWER_BOXES) {
			addClippedBox(boxes, box[0], box[1], box[2], box[3], box[4], box[5], cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		}

		if(gangway >= 1F) {
			float endV = TileEntityLaunchpadRocket.GANGWAY_END_V;
			for(float v1 = TileEntityLaunchpadRocket.GANGWAY_HINGE_V; v1 > endV + 0.001F; v1 -= GANGWAY_STEP) {
				float v0 = Math.max(v1 - GANGWAY_STEP, endV);
				float top = TileEntityLaunchpadRocket.gangwayDeckY((v0 + v1) * 0.5F);
				for(float[] strip : GANGWAY_STRIPS) {
					addClippedBox(boxes, strip[0], strip[1], top + strip[2], top + strip[3], v0, v1, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
				}
			}
		} else {
			addClippedBox(boxes, GANGWAY_GATE_BOX[0], GANGWAY_GATE_BOX[1], GANGWAY_GATE_BOX[2], GANGWAY_GATE_BOX[3], GANGWAY_GATE_BOX[4], GANGWAY_GATE_BOX[5],
					cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		}

		float y = TileEntityLaunchpadRocket.LIFT_Y0 + TileEntityLaunchpadRocket.LIFT_TRAVEL * lift;

		addClippedBox(boxes, TileEntityLaunchpadRocket.LIFT_U0, TileEntityLaunchpadRocket.LIFT_U1, y - 0.5F, y, TileEntityLaunchpadRocket.LIFT_V0, TileEntityLaunchpadRocket.LIFT_V1, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		addClippedBox(boxes, -4.75F, -4.6875F, y, y + CAGE_ROOF_Y0, 4.0F, 6.0F, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		addClippedBox(boxes, -3.3125F, -3.25F, y, y + CAGE_ROOF_Y0, 4.0F, 6.0F, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		addClippedBox(boxes, -4.75F, -3.25F, y + CAGE_ROOF_Y0, y + CAGE_ROOF_Y1, 4.0F, 6.0F, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);

		if(cageFront < 1F) {
			addClippedBox(boxes, -4.75F, -3.25F, y, y + 1.5F, 4.0F, 4.0625F, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		}

		if(cageBack < 1F) {
			addClippedBox(boxes, -4.75F, -3.25F, y, y + 1.5F, 5.9375F, 6.0F, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		}

		if(liftGate < 1F) {
			addClippedBox(boxes, -4.75F, -3.25F, TileEntityLaunchpadRocket.WALKWAY_Y, TileEntityLaunchpadRocket.WALKWAY_Y + 1.5F, 3.9375F, 4.0F, cx, cy, cz, coreX, coreY, coreZ, dir, rot, clipTop);
		}

		return boxes;
	}

	private void addClippedBox(List<AxisAlignedBB> boxes, float u0, float u1, float y0, float y1, float v0, float v1,
			int cx, int cy, int cz, int coreX, int coreY, int coreZ, ForgeDirection dir, ForgeDirection rot, boolean clipTop) {

		u0 = Math.max(u0, cx - 0.5F);
		u1 = Math.min(u1, cx + 0.5F);
		y0 = Math.max(y0, cy);
		if(clipTop) y1 = Math.min(y1, cy + 1F);
		v0 = Math.max(v0, cz - 0.5F);
		v1 = Math.min(v1, cz + 0.5F);

		if(u0 >= u1 || y0 >= y1 || v0 >= v1) return;

		double x0 = coreX + 0.5D + dir.offsetX * u0 + rot.offsetX * v0;
		double z0 = coreZ + 0.5D + dir.offsetZ * u0 + rot.offsetZ * v0;
		double x1 = coreX + 0.5D + dir.offsetX * u1 + rot.offsetX * v1;
		double z1 = coreZ + 0.5D + dir.offsetZ * u1 + rot.offsetZ * v1;

		boxes.add(AxisAlignedBB.getBoundingBox(
				Math.min(x0, x1), coreY + y0, Math.min(z0, z1),
				Math.max(x0, x1), coreY + y1, Math.max(z0, z1)));
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	@Override
	public void addCollisionBoxesToList(World world, int x, int y, int z, AxisAlignedBB entityBounding, List list, Entity entity) {
		int[] cell = getCellInfo(world, x, y, z);

		if(cell == null) {
			// block bounds are shared by every cell: undo what a walkway cell set for its selection outline
			this.setBlockBounds(0F, 0F, 0F, 1F, 1F, 1F);
			super.addCollisionBoxesToList(world, x, y, z, entityBounding, list, entity);
			return;
		}

		for(AxisAlignedBB box : getCellBoxes(world, cell, false)) {
			if(entityBounding.intersectsWith(box)) list.add(box);
		}
	}

	@Override
	public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 startVec, Vec3 endVec) {
		int[] cell = getCellInfo(world, x, y, z);

		if(cell == null) return super.collisionRayTrace(world, x, y, z, startVec, endVec);

		for(AxisAlignedBB box : getCellBoxes(world, cell, true)) {
			MovingObjectPosition intercept = box.calculateIntercept(startVec, endVec);
			if(intercept != null) return new MovingObjectPosition(x, y, z, intercept.sideHit, intercept.hitVec);
		}

		return null;
	}

	@Override
	public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
		int[] cell = getCellInfo(world, x, y, z);

		if(cell == null) {
			this.setBlockBounds(0F, 0F, 0F, 1F, 1F, 1F);
			return;
		}

		List<AxisAlignedBB> boxes = getCellBoxes(world, cell, true);
		if(boxes.isEmpty()) {
			this.setBlockBounds(0F, 0F, 0F, 0F, 0F, 0F);
			return;
		}

		double minX = Double.MAX_VALUE;
		double minY = Double.MAX_VALUE;
		double minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE;
		double maxY = -Double.MAX_VALUE;
		double maxZ = -Double.MAX_VALUE;

		for(AxisAlignedBB box : boxes) {
			minX = Math.min(minX, box.minX);
			minY = Math.min(minY, box.minY);
			minZ = Math.min(minZ, box.minZ);
			maxX = Math.max(maxX, box.maxX);
			maxY = Math.max(maxY, box.maxY);
			maxZ = Math.max(maxZ, box.maxZ);
		}

		this.setBlockBounds((float) (minX - x), (float) (minY - y), (float) (minZ - z), (float) (maxX - x), (float) (maxY - y), (float) (maxZ - z));
	}
}
