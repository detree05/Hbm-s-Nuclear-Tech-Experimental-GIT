package com.hbm.tileentity.machine;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.entity.missile.EntityDropPod;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.fluid.trait.FT_Rocket;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityOrbitalStation extends TileEntityMachineBase implements IFluidStandardReceiverMK2 {

	private OrbitalStation station;
	private EntityDropPod docked;

	public boolean hasDocked;
	public boolean hasRider;
	public boolean hasFuel;

	public FluidTank tank = new FluidTank(Fluids.HYDRAZINE, 16_000);
	public ModulePortManFluidAdaptive moduleFluidPorts = new ModulePortManFluidAdaptive(this).setInputTanks(getReceivingTanks());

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
				moduleFluidPorts.update(getPorts());
				updateDocking();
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

	private void updateDocking() {
		if(station == null) return;

		if(this.docked == null) {
			this.docked = EntityDropPod.findDockedPod(worldObj, station);
		}

		if(this.docked != null) {
			int requirement = getFillRequirement();
			tank.changeTankSize(Math.max(requirement, tank.getFill()));

			if(this.docked.isDead || this.docked.getState() == EntityDropPod.State.UNDOCKING) {
				if(!this.docked.isDead) {
					tank.changeTankSize(Math.max(0, tank.getFill() - requirement));
				}
				this.docked = null;
			} else {
				this.hasFuel = tank.getFill() >= requirement;

				if(this.docked.getState() == EntityDropPod.State.DOCKED && !this.hasFuel) {
					this.docked.setState(EntityDropPod.State.NEEDSFUEL);
				} else if(this.docked.getState() == EntityDropPod.State.NEEDSFUEL && this.hasFuel) {
					this.docked.setState(EntityDropPod.State.DOCKED);
				}
			}
		}

		this.hasDocked = this.docked != null;
		this.hasRider = this.docked != null && this.docked.hasCrew();
	}

	private static final int FUEL_MULTIPLIER = 3;

	private int getFillRequirement() {
		CelestialBody body = station != null ? station.orbiting : null;
		if(body == null) return 0;

		FT_Rocket rocket = Fluids.HYDRAZINE.getTrait(FT_Rocket.class);
		return FUEL_MULTIPLIER * SolarSystem.getLiftoffFuelCost(body, EntityDropPod.POD_MASS, (int) rocket.getThrust(), rocket.getISP());
	}

	private PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			cachedPorts = new PortDef[] {
					PortDef.make(xCoord - 1, yCoord + 1, zCoord + 2, ForgeDirection.SOUTH),
					PortDef.make(xCoord, yCoord + 1, zCoord + 2, ForgeDirection.SOUTH),
					PortDef.make(xCoord + 1, yCoord + 1, zCoord + 2, ForgeDirection.SOUTH),
					PortDef.make(xCoord - 1, yCoord + 1, zCoord - 2, ForgeDirection.NORTH),
					PortDef.make(xCoord, yCoord + 1, zCoord - 2, ForgeDirection.NORTH),
					PortDef.make(xCoord + 1, yCoord + 1, zCoord - 2, ForgeDirection.NORTH),
					PortDef.make(xCoord + 2, yCoord + 1, zCoord - 1, ForgeDirection.EAST),
					PortDef.make(xCoord + 2, yCoord + 1, zCoord, ForgeDirection.EAST),
					PortDef.make(xCoord + 2, yCoord + 1, zCoord + 1, ForgeDirection.EAST),
					PortDef.make(xCoord - 2, yCoord + 1, zCoord - 1, ForgeDirection.WEST),
					PortDef.make(xCoord - 2, yCoord + 1, zCoord, ForgeDirection.WEST),
					PortDef.make(xCoord - 2, yCoord + 1, zCoord + 1, ForgeDirection.WEST),
			};
		}
		return cachedPorts;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);

		if(isCore()) {
			if(station == null) station = OrbitalStation.getStationFromPosition(xCoord, zCoord);
			station.serialize(buf);

			buf.writeBoolean(hasDocked);
			buf.writeBoolean(hasRider);
			buf.writeBoolean(hasFuel);
			tank.serialize(buf);
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);

		if(isCore()) {
			OrbitalStation.clientStation = station = OrbitalStation.deserialize(buf);

			hasDocked = buf.readBoolean();
			hasRider = buf.readBoolean();
			hasFuel = buf.readBoolean();
			tank.deserialize(buf);
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		tank.readFromNBT(nbt, "t0");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		tank.writeToNBT(nbt, "t0");
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.moduleFluidPorts.destroy();
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.moduleFluidPorts.destroy();
	}

	@Override public FluidTank[] getReceivingTanks() { return new FluidTank[] { tank }; }
	@Override public FluidTank[] getAllTanks() { return new FluidTank[] { tank }; }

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
