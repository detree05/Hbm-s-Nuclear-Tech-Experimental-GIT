package com.hbm.tileentity.machine;

import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerOrbitalStationComputer;
import com.hbm.inventory.gui.GUIOrbitalStationComputer;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

public class TileEntityOrbitalStationComputer extends TileEntityMachineBase implements IGUIProvider, IControlReceiver {

	public TileEntityOrbitalStationComputer() {
		super(0);
	}

	public boolean isTravelling() {
		OrbitalStation station = OrbitalStation.getStationFromPosition(xCoord, zCoord);

		return station.state != StationState.ORBIT;
	}

	@Override
	public void updateEntity() { }

	@Override
	public String getName() {
		return "container.orbitalStationComputer";
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerOrbitalStationComputer();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIOrbitalStationComputer(this);
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return true;
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		OrbitalStation station = OrbitalStation.getStationFromPosition(xCoord, zCoord);

		if(data.hasKey("name")) {
			station.name = data.getString("name");
		}

		if(data.hasKey("gravity")) {
			station.gravityMultiplier = data.getBoolean("gravity") ? 1 : 0;
		}
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
				xCoord,
				yCoord,
				zCoord,
				xCoord + 1,
				yCoord + 2,
				zCoord + 1
			);
		}

		return bb;
	}

}
