package com.hbm.tileentity.machine;

import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.config.SpaceConfig;
import com.hbm.tileentity.TileEntityLoadedBase;

import api.hbm.tile.IPropulsion;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityFtlWarpThruster extends TileEntityLoadedBase implements IPropulsion {

	private boolean isOn;
	private boolean hasRegistered;
	private float speed;

	public float lastSpin;
	public float spin;

	public float lastRingSpin;
	public float ringSpin;

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			lastRingSpin = ringSpin;
			ringSpin += 1F;
		}

		if(!SpaceConfig.inOrbit(worldObj)) return;

		if(!worldObj.isRemote) {
			if(!hasRegistered) {
				if(isFacingPrograde()) registerPropulsion();
				hasRegistered = true;
				isOn = false;
			}

			networkPackNT(250);
		} else {
			if(isOn) {
				speed += 0.05F;
				if(speed > 1F) speed = 1F;
			} else {
				speed -= 0.05F;
				if(speed < 0F) speed = 0F;
			}

			lastSpin = spin;
			spin += speed * 15F;
		}
	}

	@Override
	public void invalidate() {
		super.invalidate();

		if(hasRegistered) {
			unregisterPropulsion();
			hasRegistered = false;
		}
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();

		if(hasRegistered) {
			unregisterPropulsion();
			hasRegistered = false;
		}
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeBoolean(isOn);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		isOn = buf.readBoolean();
	}

	public boolean isOn() {
		return isOn;
	}

	public boolean isFacingPrograde() {
		return ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset) == ForgeDirection.EAST;
	}

	private AxisAlignedBB bb;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) bb = AxisAlignedBB.getBoundingBox(xCoord - 11, yCoord - 2, zCoord - 11, xCoord + 12, yCoord + 7, zCoord + 12);
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

	@Override
	public TileEntity getTileEntity() {
		return this;
	}

	@Override
	public boolean canPerformBurn(int shipMass) {
		return true;
	}

	@Override
	public void addErrors(List<String> errors) { }

	@Override
	public float getThrust() {
		return 1_000_000_000F;
	}

	@Override
	public boolean isFtlCapable() {
		return true;
	}

	@Override
	public int startBurn() {
		isOn = true;
		return 20;
	}

	@Override
	public int endBurn() {
		isOn = false;
		return 40;
	}
}
