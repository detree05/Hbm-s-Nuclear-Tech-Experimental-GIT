package com.hbm.blocks.machine;

import java.util.ArrayDeque;

import com.hbm.blocks.BlockDummyable;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.saveddata.SpaceElevatorSavedData;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityMachineSpaceElevator;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineSpaceElevator extends BlockDummyable {

	public MachineSpaceElevator(Material mat) {
		super(mat);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityMachineSpaceElevator();
		if(meta >= 6) return new TileEntityProxyCombo(true, true, true);
		return null;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		return this.standardOpenBehavior(world, x, y, z, player, 0);
	}

	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int coreX = x + dir.offsetX * o;
		int coreY = y + dir.offsetY * o;
		int coreZ = z + dir.offsetZ * o;
		if(coreY + 49 > 255) return false;

		for(int[] dim : this.getAllDimensions()) if(!MultiblockHandlerXR.checkSpace(world, coreX, coreY, coreZ, dim, x, y, z, dir)) return false;
		return true;
	}

	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		int coreX = x + dir.offsetX * o;
		int coreY = y + dir.offsetY * o;
		int coreZ = z + dir.offsetZ * o;

		for(int[] dim : this.getAllDimensions()) MultiblockHandlerXR.fillSpace(world, coreX, coreY, coreZ, dim, this, dir);

		// fillSpace points dummies straight at the core, but the shrunken footprint has rings over the shaft and offset cabinets with gaps around the core, so relink them along the actual block layout.
		this.linkToCore(world, coreX, coreY, coreZ, dir);

		for(int[] port : this.getAllPorts(dir)) {
			this.makeExtra(world, x + port[0], y + port[1], z + port[2]);
		}
	}

	private void linkToCore(World world, int coreX, int coreY, int coreZ, ForgeDirection direction) {
		boolean[][][] mask = new boolean[25][50][25];

		for(int[] dim : this.getAllDimensions()) {
			int[] rot = MultiblockHandlerXR.rotate(dim, direction);

			for(int a = -rot[4]; a <= rot[5]; a++) {
				for(int b = -rot[1]; b <= rot[0]; b++) {
					for(int c = -rot[2]; c <= rot[3]; c++) {
						mask[a + 12][b][c + 12] = true;
					}
				}
			}
		}

		ArrayDeque<int[]> queue = new ArrayDeque<int[]>();
		BlockDummyable.safeRem = true;
		mask[12][0][12] = false;
		queue.add(new int[] { coreX, coreY, coreZ });

		while(!queue.isEmpty()) {
			int[] pos = queue.poll();

			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				int x = pos[0] + dir.offsetX;
				int y = pos[1] + dir.offsetY;
				int z = pos[2] + dir.offsetZ;
				int dx = x - coreX;
				int dy = y - coreY;
				int dz = z - coreZ;

				if(dx < -12 || dx > 12 || dy < 0 || dy > 49 || dz < -12 || dz > 12) continue;
				if(!mask[dx + 12][dy][dz + 12]) continue;
				if(world.getBlock(x, y, z) != this) continue;

				mask[dx + 12][dy][dz + 12] = false;
				world.setBlockMetadataWithNotify(x, y, z, dir.ordinal(), 3);
				queue.add(new int[] { x, y, z });
			}
		}

		BlockDummyable.safeRem = false;
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block b, int i) {
		if(!world.isRemote && !BlockDummyable.safeRem) {
			int[] core = this.findCore(world, x, y, z);

			if(core != null) {
				TileEntity tile = world.getTileEntity(core[0], core[1], core[2]);

				if(tile instanceof TileEntityMachineSpaceElevator) {
					TileEntityMachineSpaceElevator elevator = (TileEntityMachineSpaceElevator) tile;

					for(int slot = 0; slot < elevator.capsuleItems.length; slot++) {
						ItemStack stack = elevator.capsuleItems[slot];
						if(stack != null) {
							world.spawnEntityInWorld(new EntityItem(world, core[0] + 0.5D, core[1] + 0.5D, core[2] + 0.5D, stack));
							elevator.capsuleItems[slot] = null;
						}
					}

					SpaceElevatorSavedData.get().remove(world.provider.dimensionId, core[0], core[1], core[2]);
				}
			}
		}

		super.breakBlock(world, x, y, z, b, i);
	}

	@Override
	public int[] getDimensions() {
		return new int[] {1, 0, 10, 10, 10, 10};
	}

	@Override
	public int getOffset() {
		return 12;
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{ 12, 0, -1, ForgeDirection.EAST.ordinal() },
			{ 12, 0, 0, ForgeDirection.EAST.ordinal() },
			{ 12, 0, 1, ForgeDirection.EAST.ordinal() },
			{ -12, 0, -1, ForgeDirection.WEST.ordinal() },
			{ -12, 0, 0, ForgeDirection.WEST.ordinal() },
			{ -12, 0, 1, ForgeDirection.WEST.ordinal() },
			{ -1, 0, 12, ForgeDirection.SOUTH.ordinal() },
			{ 0, 0, 12, ForgeDirection.SOUTH.ordinal() },
			{ 1, 0, 12, ForgeDirection.SOUTH.ordinal() },
			{ -1, 0, -12, ForgeDirection.NORTH.ordinal() },
			{ 0, 0, -12, ForgeDirection.NORTH.ordinal() },
			{ 1, 0, -12, ForgeDirection.NORTH.ordinal() }
		}, dir);
	}

	/** the boxes are the model's per-layer footprint (a cell is solid when the model covers its centre), generated by tools/space_elevator/hitbox.py; corner cabinets are the offset boxes. The corner cabinet cells use a 40 % coverage rule (and the cans on their lids 50 %) so the camera cannot clip into a cabinet. */
	@Override
	public int[][] getAllDimensions() {
		return new int[][] {
			new int[] {1, 0, 10, 10, 10, 10},
			new int[] {1, 0, 6, 6, 11, 11},
			new int[] {1, 0, 11, 11, 6, 6},
			new int[] {1, 0, 12, 12, 4, 4},
			new int[] {1, 0, 4, 4, 12, 12},
			new int[] {2, 0, 8, 8, 8, 8},
			new int[] {2, 0, 6, 6, 9, 9},
			new int[] {2, 0, 9, 9, 6, 6},
			new int[] {2, 0, 5, 5, 10, 10},
			new int[] {2, 0, 10, 10, 5, 5},
			new int[] {3, 0, 6, 6, 8, 8},
			new int[] {3, 0, 8, 8, 6, 6},
			new int[] {3, 0, 5, 5, 9, 9},
			new int[] {3, 0, 9, 9, 5, 5},
			new int[] {3, 0, 3, 3, 10, 10},
			new int[] {3, 0, 10, 10, 3, 3},
			new int[] {3, 0, -9, 11, -8, 10},
			new int[] {3, 0, -9, 11, 10, -8},
			new int[] {3, 0, 10, -8, 11, -9},
			new int[] {3, 0, 11, -9, -8, 10},
			new int[] {3, 0, 11, -9, 10, -8},
			new int[] {3, 0, -8, 10, 11, -9},
			new int[] {3, 0, -8, 10, -9, 11},
			new int[] {3, 0, 10, -8, -9, 11},
			new int[] {3, 0, 12, -8, -9, 9},
			new int[] {3, 0, 12, -8, 9, -9},
			new int[] {3, 0, 9, -9, -12, 12},
			new int[] {3, 0, -9, 9, 12, -12},
			new int[] {3, 0, 9, -9, 12, -12},
			new int[] {3, 0, -9, 9, -12, 12},
			new int[] {3, 0, -12, 12, -9, 9},
			new int[] {3, 0, -12, 12, 9, -9},
			new int[] {4, 0, 7, 7, 7, 7},
			new int[] {4, 0, 5, 5, 8, 8},
			new int[] {4, 0, 8, 8, 5, 5},
			new int[] {4, 0, 9, 9, 3, 3},
			new int[] {4, 0, 3, 3, 9, 9},
			new int[] {4, 0, 10, -10, 10, -9},
			new int[] {4, 0, -10, 11, -9, 9},
			new int[] {4, 0, -9, 9, 11, -10},
			new int[] {4, 0, -9, 9, -10, 11},
			new int[] {4, 0, 10, -9, -10, 10},
			new int[] {4, 0, -10, 10, 10, -9},
			new int[] {4, 0, 9, -9, 11, -10},
			new int[] {4, 0, 11, -10, -9, 9},
			new int[] {4, 0, 11, -10, 9, -9},
			new int[] {4, 0, 9, -9, -11, 11},
			new int[] {4, 0, -10, 10, -10, 10},
			new int[] {4, 0, -11, 11, 9, -9},
			new int[] {5, 0, 7, 7, 5, 5},
			new int[] {5, 0, 5, 5, 7, 7},
			new int[] {5, 0, 8, 8, 4, 4},
			new int[] {5, 0, 4, 4, 8, 8},
			new int[] {5, 0, 9, 9, 1, 1},
			new int[] {5, 0, 1, 1, 9, 9},
			new int[] {6, 0, 6, 6, 6, 6},
			new int[] {6, 0, 7, 7, 4, 4},
			new int[] {6, 0, 4, 4, 7, 7},
			new int[] {6, 0, 2, 2, 8, 8},
			new int[] {6, 0, 8, 8, 2, 2},
			new int[] {7, 0, 4, 4, 6, 6},
			new int[] {7, 0, 6, 6, 4, 4},
			new int[] {7, 0, 7, 7, 3, 3},
			new int[] {7, 0, 3, 3, 7, 7},
			new int[] {8, 0, 3, 3, 6, 6},
			new int[] {8, 0, 6, 6, 3, 3},
			new int[] {8, 0, 7, 7, 2, 2},
			new int[] {8, 0, 2, 2, 7, 7},
			new int[] {9, 0, 5, 5, 5, 5},
			new int[] {9, 0, 6, 6, 2, 2},
			new int[] {9, 0, 2, 2, 6, 6},
			new int[] {10, 0, 5, 5, 3, 3},
			new int[] {10, 0, 3, 3, 5, 5},
			new int[] {10, 0, 6, 6, 1, 1},
			new int[] {10, 0, 1, 1, 6, 6},
			new int[] {11, 0, 2, 2, 5, 5},
			new int[] {11, 0, 5, 5, 2, 2},
			new int[] {12, 0, 4, 4, 4, 4},
			new int[] {12, 0, 1, 1, 5, 5},
			new int[] {12, 0, 5, 5, 1, 1},
			new int[] {13, 0, 4, 4, 3, 3},
			new int[] {13, 0, 3, 3, 4, 4},
			new int[] {14, 0, 4, 4, 2, 2},
			new int[] {14, 0, 2, 2, 4, 4},
			new int[] {15, 0, 1, 1, 4, 4},
			new int[] {15, 0, 4, 4, 1, 1},
			new int[] {17, 0, 3, 3, 3, 3},
			new int[] {24, 0, 3, 3, 2, 2},
			new int[] {24, 0, 2, 2, 3, 3},
			new int[] {49, 0, 2, 2, 2, 2},
			new int[] {49, 0, 1, 1, 3, 3},
			new int[] {49, 0, 3, 3, 1, 1},
			new int[] {24, -22, 4, 4, 3, 3},
			new int[] {24, -22, 3, 3, 4, 4},
			new int[] {24, -22, 1, 1, 5, 5},
			new int[] {24, -22, 5, 5, 1, 1},
			new int[] {23, -23, 4, 4, 4, 4},
			new int[] {23, -23, 2, 2, 5, 5},
			new int[] {23, -23, 5, 5, 2, 2},
			new int[] {26, -26, 4, 4, 4, 4},
			new int[] {27, -26, 4, 4, 3, 3},
			new int[] {27, -26, 3, 3, 4, 4},
			new int[] {27, -26, 2, 2, 5, 5},
			new int[] {27, -26, 5, 5, 2, 2},
			new int[] {31, -31, 4, 4, 4, 4},
			new int[] {32, -31, 3, 3, 4, 4},
			new int[] {32, -31, 4, 4, 3, 3},
			new int[] {32, -31, 5, 5, 2, 2},
			new int[] {32, -31, 2, 2, 5, 5},
			new int[] {39, -37, 4, 4, 3, 3},
			new int[] {39, -37, 3, 3, 4, 4},
			new int[] {39, -37, 5, 5, 1, 1},
			new int[] {39, -37, 1, 1, 5, 5},
			new int[] {38, -38, 4, 4, 4, 4},
			new int[] {38, -38, 2, 2, 5, 5},
			new int[] {38, -38, 5, 5, 2, 2},
			new int[] {47, -45, 3, 3, 4, 4},
			new int[] {47, -45, 4, 4, 3, 3},
			new int[] {47, -45, 1, 1, 5, 5},
			new int[] {47, -45, 5, 5, 1, 1},
			new int[] {46, -46, 4, 4, 4, 4},
			new int[] {46, -46, 2, 2, 5, 5},
			new int[] {46, -46, 5, 5, 2, 2}
		};
	}
}
