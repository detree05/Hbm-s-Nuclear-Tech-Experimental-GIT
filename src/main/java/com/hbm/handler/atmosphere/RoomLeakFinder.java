package com.hbm.handler.atmosphere;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.blocks.BlockDummyable;
import com.hbm.util.fauxpointtwelve.BlockPos;

import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * Finds the blocks an unsealed room leaks through: the smallest opening that, once plugged, closes off a room.
 *
 * It is a minimum cut between the room and the outside. Right around the root a few blocks always cut it off, so the
 * root grows step by step into a ball, and out of all the cuts on the way the smallest one for its volume wins.
 */
public class RoomLeakFinder {

	// Blocks searched from the root, the last ones found count as the outside
	private static final int MAX_CELLS = 65536;
	private static final int MAX_OPENING = 256;
	// Anything above is no room, just open space
	private static final double MAX_SCORE = 10D;

	private final World world;
	// Whether blocks that stand in the wall but don't seal, like slabs, close it off. They are leaks of their own then
	private final boolean weakWalls;

	// In the order of distance from the root
	private final List<Cell> cells = new ArrayList<>();
	private final Map<BlockPos, Cell> cellMap = new HashMap<>();
	private int searchRound;
	private boolean metWeakWalls;

	private double score = MAX_SCORE;
	private Set<BlockPos> room = Collections.emptySet();
	private Set<BlockPos> leak = Collections.emptySet();

	private RoomLeakFinder(World world, boolean weakWalls) {
		this.world = world;
		this.weakWalls = weakWalls;
	}

	/**
	 * @param roots blocks the room may be searched from, the clearest opening of all is returned
	 * @return the leaking blocks, empty if the room is closed or there is no room at all
	 */
	public static Set<BlockPos> find(World world, BlockPos... roots) {
		double score = MAX_SCORE;
		Set<BlockPos> leak = Collections.emptySet();

		for(BlockPos root : roots) {
			for(boolean weakWalls : new boolean[] {false, true}) {
				RoomLeakFinder finder = new RoomLeakFinder(world, weakWalls);
				finder.search(root);

				if(!finder.leak.isEmpty() && finder.score < score) {
					score = finder.score;
					leak = finder.leak;
				}
			}
		}

		return leak;
	}

	private void search(BlockPos root) {
		flood(root);

		// The same search as without them
		if(weakWalls && !metWeakWalls) return;

		if(cells.size() > MAX_CELLS) {
			findOpening();
		} else {
			score = 0;
			room = cellMap.keySet();
		}

		if(weakWalls && !room.isEmpty()) addWeakWalls();
	}

	private boolean isSealed(BlockPos pos) {
		return AtmosphereBlob.isBlockSealed(world, pos.getX(), pos.getY(), pos.getZ());
	}

	/** Machines are left out, they stand in the room far more often than in its wall */
	private boolean isWeak(BlockPos pos) {
		Block block = world.getBlock(pos.getX(), pos.getY(), pos.getZ());
		return block.getMaterial().isSolid() && !(block instanceof BlockDummyable) && !isSealed(pos);
	}

	private void flood(BlockPos root) {
		addCell(root, 0);

		for(int i = 0; i < cells.size() && i < MAX_CELLS; i++) {
			Cell cell = cells.get(i);

			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				if(cell.neighbours[dir.ordinal()] != null) continue;

				BlockPos pos = cell.pos.offset(dir);
				Cell neighbour = cellMap.get(pos);
				if(neighbour == null) {
					if(isSealed(pos)) continue;
					if(weakWalls && isWeak(pos)) {
						metWeakWalls = true;
						continue;
					}
					neighbour = addCell(pos, cell.depth + 1);
				}

				cell.neighbours[dir.ordinal()] = neighbour;
				neighbour.neighbours[dir.getOpposite().ordinal()] = cell;
			}
		}
	}

	private Cell addCell(BlockPos pos, int depth) {
		Cell cell = new Cell(pos, depth);
		cells.add(cell);
		cellMap.put(pos, cell);
		return cell;
	}

	/**
	 * Air only moves straight, but straight steps alone make a bulging opening as cheap as the flat one in the wall.
	 * A step to a diagonal neighbour is there if both ways around the corner are free.
	 */
	private void linkDiagonals() {
		for(Cell cell : cells.subList(0, MAX_CELLS)) {
			int index = 6;
			for(int i = 0; i < 4; i++) {
				for(int j = (i / 2 + 1) * 2; j < 6; j++) {
					if(cell.neighbours[i] != null && cell.neighbours[j] != null) cell.neighbours[index] = cell.neighbours[i].neighbours[j];
					index++;
				}
			}
		}
	}

	private void findOpening() {
		linkDiagonals();
		measureDistanceOutside();

		int rootSize = 0;
		int flow = 0;

		for(int depth = 0; true; depth++) {
			for(; cells.get(rootSize).depth == depth; rootSize++) {
				if(rootSize == MAX_CELLS - 1) return;
				cells.get(rootSize).joinRoot();
			}

			while(augment(rootSize)) {
				flow++;
				// It only grows from here, so no later opening can beat the best one
				if(flow > MAX_OPENING || flow >= score * Math.sqrt(MAX_CELLS)) return;
			}

			rateOpening();
		}
	}

	private void measureDistanceOutside() {
		ArrayDeque<Cell> queue = new ArrayDeque<>();

		for(Cell cell : cells.subList(MAX_CELLS, cells.size())) {
			cell.outsideDistance = 0;
			queue.add(cell);
		}

		while(!queue.isEmpty()) {
			Cell cell = queue.poll();
			for(Cell neighbour : cell.neighbours) {
				if(neighbour == null || neighbour.outsideDistance >= 0) continue;
				neighbour.outsideDistance = cell.outsideDistance + 1;
				queue.add(neighbour);
			}
		}
	}

	/**
	 * Adds one more path from the root to the outside, which shares no block with the others but may reroute them.
	 * A block on a path can only be entered to follow that path back, so it is searched in two halves, in and out.
	 * @return false if there is none; the blocks that were entered but not left are the opening then
	 */
	private boolean augment(int rootSize) {
		searchRound++;
		ArrayDeque<Cell> stack = new ArrayDeque<>(); // cells to leave

		for(Cell cell : cells.subList(0, rootSize)) {
			cell.leftRound = searchRound;
			stack.push(cell);
		}

		while(!stack.isEmpty()) {
			Cell cell = stack.pop();

			// Dropping the cell from its path
			if(cell.previous != null && cell.enteredRound != searchRound) enter(cell, cell, stack);

			// Neighbours closer to the outside go on top
			for(int closer = 0; closer < 2; closer++) {
				for(Cell neighbour : cell.neighbours) {
					if(neighbour == null || neighbour.isRoot || neighbour.enteredRound == searchRound) continue;
					if(neighbour.outsideDistance < cell.outsideDistance != (closer == 1)) continue;

					if(neighbour.outsideDistance == 0) {
						neighbour.enteredFrom = cell;
						applyPath(neighbour);
						return true;
					}

					enter(neighbour, cell, stack);
				}
			}
		}

		return false;
	}

	private void enter(Cell cell, Cell from, ArrayDeque<Cell> stack) {
		cell.enteredRound = searchRound;
		cell.enteredFrom = from;

		Cell next = cell.previous == null ? cell : cell.previous;
		if(next.leftRound == searchRound) return;
		next.leftRound = searchRound;
		next.leftFrom = cell;
		stack.push(next);
	}

	private void applyPath(Cell outside) {
		Cell entered = outside;

		while(true) {
			Cell left = entered.enteredFrom;
			if(entered != outside) entered.previous = left == entered ? null : left;
			if(left.isRoot) return;
			entered = left.leftFrom;
		}
	}

	private void rateOpening() {
		List<Cell> opening = new ArrayList<>();
		for(Cell cell : cells) if(isOpening(cell)) opening.add(cell);
		moveIntoWall(opening);

		opening.clear();
		int volume = 0;
		for(Cell cell : cells) {
			if(cell.leftRound == searchRound) volume++;
			else if(isOpening(cell)) opening.add(cell);
		}

		double size = 0;
		// In open space the opening is a bubble around the root instead of a hole in a wall
		for(Cell cell : opening) size += isHole(cell) ? 1 : 4;

		double newScore = size / Math.sqrt(volume);
		if(newScore >= score) return;

		score = newScore;
		room = new HashSet<>();
		leak = new HashSet<>();
		for(Cell cell : cells) if(cell.leftRound == searchRound) room.add(cell.pos);
		for(Cell cell : opening) leak.add(cell.pos);
	}

	private boolean isOpening(Cell cell) {
		return cell.enteredRound == searchRound && cell.leftRound != searchRound;
	}

	/** The cells right in front of a hole block it just as well, and the search stops at the first ones it meets */
	private void moveIntoWall(List<Cell> opening) {
		Map<Cell, Cell> moves = new HashMap<>();

		for(Cell cell : opening) {
			if(isHole(cell)) continue;

			Cell exit = null;
			int exits = 0;
			for(int side = 0; side < 6; side++) {
				Cell neighbour = cell.neighbours[side];
				if(neighbour == null || neighbour.leftRound == searchRound || neighbour.enteredRound == searchRound) continue;
				exit = neighbour;
				exits++;
			}
			if(exits == 1) moves.put(cell, exit);
		}

		for(Map.Entry<Cell, Cell> move : moves.entrySet()) {
			move.getKey().leftRound = searchRound;
			move.getValue().enteredRound = searchRound;
		}
	}

	/** Whether the cell is framed by walls or the rest of the opening in any plane */
	private boolean isHole(Cell cell) {
		for(int axis = 0; axis < 3; axis++) {
			boolean framed = true;
			for(int side = 0; side < 6; side++) {
				Cell neighbour = cell.neighbours[side];
				if(side / 2 != axis && neighbour != null && !isOpening(neighbour)) framed = false;
			}
			if(framed) return true;
		}
		return false;
	}

	/** Adds the blocks in the wall of the room that don't seal and have the outside behind them */
	private void addWeakWalls() {
		Set<BlockPos> walls = new HashSet<>();
		for(BlockPos pos : room) {
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				BlockPos wall = pos.offset(dir);
				if(!cellMap.containsKey(wall) && isWeak(wall)) walls.add(wall);
			}
		}

		Set<BlockPos> outside = new HashSet<>(cellMap.keySet());
		outside.removeAll(room);
		outside.removeAll(leak);

		Set<BlockPos> blocked = new HashSet<>(room);
		blocked.addAll(leak);
		blocked.addAll(walls);

		Set<BlockPos> newLeak = new HashSet<>(leak);
		for(BlockPos wall : walls) {
			if(leadsOutside(wall, outside, blocked)) newLeak.add(wall);
		}

		// Half the weight of a hole: the player did put a block there to close the room
		score += (newLeak.size() - leak.size()) * 0.5D / Math.sqrt(room.size());
		leak = newLeak;
	}

	/** Searches on from a wall block, and adds what it went through to the outside, or to the blocked if it is a dead end */
	private boolean leadsOutside(BlockPos wall, Set<BlockPos> outside, Set<BlockPos> blocked) {
		Set<BlockPos> visited = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(wall);

		while(!queue.isEmpty()) {
			BlockPos pos = queue.poll();

			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				BlockPos next = pos.offset(dir);

				if(outside.contains(next) || visited.size() > MAX_CELLS) {
					outside.addAll(visited);
					return true;
				}

				if(!blocked.contains(next) && !isSealed(next) && visited.add(next)) queue.add(next);
			}
		}

		blocked.addAll(visited);
		return false;
	}

	private static class Cell {

		private final BlockPos pos;
		private final int depth;
		private final Cell[] neighbours = new Cell[18]; // by direction, then the diagonals; null where a wall is
		private int outsideDistance = -1;

		private boolean isRoot;
		private Cell previous; // on the path through this cell, null if there is none

		private int enteredRound;
		private int leftRound;
		private Cell enteredFrom;
		private Cell leftFrom;

		private Cell(BlockPos pos, int depth) {
			this.pos = pos;
			this.depth = depth;
		}

		/** Paths into the root are pointless, so the one through this cell starts here now */
		private void joinRoot() {
			isRoot = true;

			Cell cell = this;
			while(cell != null) {
				Cell before = cell.previous;
				cell.previous = null;
				cell = before;
			}
		}
	}
}
