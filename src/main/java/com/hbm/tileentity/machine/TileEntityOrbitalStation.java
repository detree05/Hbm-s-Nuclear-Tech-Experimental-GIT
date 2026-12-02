package com.hbm.tileentity.machine;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.tileentity.TileEntityMachineBase;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.AxisAlignedBB;

public class TileEntityOrbitalStation extends TileEntityMachineBase {

	private OrbitalStation station;

	public float rot;
	public float prevRot;

	public TileEntityOrbitalStation() {
		super(0);
	}

	@Override
	public String getName() {
		return "container.orbitalStation";
	}

	@Override
	public void updateEntity() {
		if(!SpaceConfig.inOrbit(worldObj)) return;

		if(!worldObj.isRemote) {
			station = OrbitalStation.getStationFromPosition(xCoord, zCoord);

			if(isCore()) {
				station.update(worldObj);
			}

			this.networkPackNT(OrbitalStation.STATION_SIZE / 2);
		} else {
			if(isCore()) {
				prevRot = rot;

				if(station != null && station.moduleDocked) {
					rot += 2.25F;
					if(rot > 90F) rot = 90F;
				} else {
					rot -= 2.25F;
					if(rot < 0F) rot = 0F;
				}

				if(station != null) station.update(worldObj);
			}
		}
	}

	public boolean isCore() {
		return getBlockType() == ModBlocks.orbital_station;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);

		if(isCore()) {
			if(station == null) station = OrbitalStation.getStationFromPosition(xCoord, zCoord);
			station.serialize(buf);
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);

		if(isCore()) {
			OrbitalStation.clientStation = station = OrbitalStation.deserialize(buf);
		}
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
				xCoord - 2,
				yCoord - 2,
				zCoord - 2,
				xCoord + 3,
				yCoord + 2,
				zCoord + 3
			);
		}

		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

}
