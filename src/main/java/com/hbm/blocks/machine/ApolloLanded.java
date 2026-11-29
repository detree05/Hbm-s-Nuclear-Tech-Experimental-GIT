package com.hbm.blocks.machine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.tileentity.machine.storage.TileEntityApolloLanded;

import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * A crew vehicle that has landed: the command module (a single block) or the lunar module (a multiblock of dummies that
 * only fills replaceable blocks of its hull, so it also stands on slopes and between trees). The core (ground under the
 * centre) holds the cargo the crew brought, the dummies forward clicks to it.
 */
public class ApolloLanded extends BlockDummyable {

	private final boolean lunar;

	public ApolloLanded(Material mat, boolean lunar) {
		super(mat);
		this.lunar = lunar;
	}

	/** Puts the landed vehicle with its core at the given position; the caller fills the cargo into the tile entity. */
	public static void land(World world, int x, int y, int z, boolean lunar, ForgeDirection facing) {
		ApolloLanded block = (ApolloLanded) (lunar ? ModBlocks.apollo_lunar_module : ModBlocks.apollo_command_module);

		world.setBlock(x, y, z, block, facing.ordinal() + offset, 3);
		block.fillSpace(world, x, y, z, facing, 0);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return meta >= 12 ? new TileEntityApolloLanded() : null;
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		return standardOpenBehavior(world, x, y, z, player, 0);
	}

	/** The landed vehicle only gives its cargo, not a block of itself. */
	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return null;
	}

	@Override
	public int[] getDimensions() {
		return new int[] { 0, 0, 0, 0, 0, 0 };
	}

	@Override
	public int getOffset() {
		return 0;
	}

	/**
	 * Grows the dummies outwards from the core, one block at a time through replaceable blocks, so every dummy is linked to the
	 * core by a chain of dummies (what findCore and the orphan check expect) whatever the terrain cuts out of the hull.
	 */
	@Override
	protected void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		if(!lunar) return;

		boolean[][][] placed = new boolean[2 * 2 + 1][5 + 1][2 * 2 + 1];
		Deque<int[]> queue = new ArrayDeque<int[]>();
		placed[2][0][2] = true;
		queue.add(new int[] { 0, 0, 0 });

		safeRem = true;

		while(!queue.isEmpty()) {
			int[] cell = queue.poll();

			for(ForgeDirection step : ForgeDirection.VALID_DIRECTIONS) {
				int dx = cell[0] + step.offsetX;
				int dy = cell[1] + step.offsetY;
				int dz = cell[2] + step.offsetZ;

				if(!inHull(dx, dy, dz) || placed[dx + 2][dy][dz + 2]) continue;

				int bx = x + dx;
				int by = y + dy;
				int bz = z + dz;

				if(!world.getBlock(bx, by, bz).isReplaceable(world, bx, by, bz)) continue;

				placed[dx + 2][dy][dz + 2] = true;
				world.setBlock(bx, by, bz, this, step.ordinal(), 3);
				queue.add(new int[] { dx, dy, dz });
			}
		}

		safeRem = false;
	}

	/** The descent stage and the ascent stage as octagons (y 1 to 4), the cabin roof as 3x3 (y 5). The legs are left out. */
	private static boolean inHull(int dx, int dy, int dz) {
		if(dy < 1 || dy > 5) return false;
		if(dy == 5) return Math.abs(dx) <= 1 && Math.abs(dz) <= 1;

		return Math.abs(dx) <= 2 && Math.abs(dz) <= 2 && !(Math.abs(dx) == 2 && Math.abs(dz) == 2);
	}
}
