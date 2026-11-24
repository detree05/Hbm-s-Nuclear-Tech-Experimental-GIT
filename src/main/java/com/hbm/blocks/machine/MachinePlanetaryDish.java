package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.saveddata.TriangulationSavedData.Job;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityDishController;
import com.hbm.tileentity.machine.TileEntityPlanetaryDish;
import com.hbm.util.BobMathUtil;
import com.hbm.util.Compat;
import com.hbm.util.CompatExternal;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class MachinePlanetaryDish extends BlockDummyable implements ILookOverlay {

	public MachinePlanetaryDish() {
		super(Material.iron);
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityPlanetaryDish();
		if(meta >= 6) return new TileEntityProxyCombo().power();
		return null;
	}

	private static final int[] DIMENSIONS_COLUMN = new int[] {9, -1, 1, 1, 1, 1};

	@Override
	public int[] getDimensions() {
		return new int[] {0, 0, 3, 3, 3, 3};
	}

	@Override
	public int getOffset() {
		return 3;
	}

	@Override
	public int[][] getAllDimensions() {
		return new int[][] {
			getDimensions(),
			DIMENSIONS_COLUMN
		};
	}

	@Override
	public int[][] getAllPorts(ForgeDirection dir) {
		return rotatePorts(new int[][] {
			{3, 0, 0, ForgeDirection.EAST.ordinal()},
			{-3, 0, 0, ForgeDirection.WEST.ordinal()},
			{0, 0, 3, ForgeDirection.SOUTH.ordinal()},
			{0, 0, -3, ForgeDirection.NORTH.ordinal()}
		}, dir);
	}

	@Override
	protected boolean checkRequirement(World world, int x, int y, int z, ForgeDirection dir, int o) {
		return super.checkRequirement(world, x, y, z, dir, o) &&
				MultiblockHandlerXR.checkSpace(world, x + dir.offsetX * o, y + dir.offsetY * o, z + dir.offsetZ * o, DIMENSIONS_COLUMN, x, y, z, dir);
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		MultiblockHandlerXR.fillSpace(world, x + dir.offsetX * o, y + dir.offsetY * o, z + dir.offsetZ * o, DIMENSIONS_COLUMN, this, dir);

		int cx = x + dir.offsetX * o;
		int cz = z + dir.offsetZ * o;

		this.makeExtra(world, cx + 3, y, cz);
		this.makeExtra(world, cx - 3, y, cz);
		this.makeExtra(world, cx, y, cz + 3);
		this.makeExtra(world, cx, y, cz - 3);
	}

	@Override
	public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
		TileEntity tile = world.getTileEntity(x, y, z);

		if(!world.isRemote && tile instanceof TileEntityPlanetaryDish) {
			TileEntityPlanetaryDish dish = (TileEntityPlanetaryDish) tile;

			if(dish.hasController) {
				TriangulationSavedData data = TriangulationSavedData.get();
				Job job = data.getJob(TriangulationSavedData.key(world.provider.dimensionId, dish.ctrlX, dish.ctrlY, dish.ctrlZ));
				int index = TriangulationSavedData.indexOfDish(job, x, y, z);
				if(index >= 0) data.setDishOk(job, index, false);

				TileEntity ctrl = Compat.getTileStandard(world, dish.ctrlX, dish.ctrlY, dish.ctrlZ);
				if(ctrl instanceof TileEntityDishController) ((TileEntityDishController) ctrl).unlinkDish(x, y, z);
			}
		}

		super.breakBlock(world, x, y, z, block, meta);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(Pre event, World world, int x, int y, int z) {
		TileEntity tile = CompatExternal.getCoreFromPos(world, x, y, z);
		if(!(tile instanceof TileEntityPlanetaryDish)) return;

		TileEntityPlanetaryDish dish = (TileEntityPlanetaryDish) tile;

		List<String> text = new ArrayList<String>();
		text.add(I18nUtil.resolveKey("planetary_dish.power", BobMathUtil.getShortNumber(dish.getPower()), BobMathUtil.getShortNumber(dish.getMaxPower())));
		text.add(I18nUtil.resolveKey(dish.hasController ? "planetary_dish.linked" : "planetary_dish.not_linked"));
		text.add(I18nUtil.resolveKey(dish.hasSky() ? "planetary_dish.sky" : "planetary_dish.no_sky"));

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}
}
