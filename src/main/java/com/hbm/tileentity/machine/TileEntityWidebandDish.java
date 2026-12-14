package com.hbm.tileentity.machine;

import java.util.Random;

import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.saveddata.TriangulationSavedData.Job;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.BufferUtil;
import com.hbm.util.Compat;

import api.hbm.energymk2.IEnergyReceiverMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityWidebandDish extends TileEntityLoadedBase implements IEnergyReceiverMK2 {

	public static final long CONSUMPTION = 1_000_000L;
	public static final long maxPower = 20_000_000L;

	public long power;

	public boolean hasController;
	public int ctrlX;
	public int ctrlY;
	public int ctrlZ;

	public boolean sky;
	private boolean hubble;

	public String targetBody = "";

	private int skyTimer;

	// client only: random but stable sky point tracked while linked to a Hubble terminal
	private boolean skyPointReady;
	private double skyInclination;
	private double skyAngle;

	protected ModulePortManPower modulePowerPorts;
	private PortDef[] cachedPorts;

	// client only: yaw in degrees, pitch is the elevation above the horizon
	public float yaw;
	public float pitch = 90F;
	public float prevYaw;
	public float prevPitch = 90F;
	/** aimed: false until the next aim update, which snaps; synced: false until the first state packet arrives */
	private boolean aimed, synced;

	public TileEntityWidebandDish() {
		modulePowerPorts = new ModulePortManPower(this).onlyInput();
	}

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			cachedPorts = new PortDef[] {
					PortDef.make(xCoord + 3, yCoord, zCoord, ForgeDirection.EAST),
					PortDef.make(xCoord - 3, yCoord, zCoord, ForgeDirection.WEST),
					PortDef.make(xCoord, yCoord, zCoord + 3, ForgeDirection.SOUTH),
					PortDef.make(xCoord, yCoord, zCoord - 3, ForgeDirection.NORTH)
			};
		}
		return cachedPorts;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			this.prevYaw = this.yaw;
			this.prevPitch = this.pitch;
			this.updateAim();
			return;
		}

		modulePowerPorts.update(getPorts());

		if(++skyTimer % 20 == 0) {
			this.sky = checkSky();
			this.hubble = checkHubble();
		}

		String newBody = "";

		if(hasController) {
			TriangulationSavedData data = TriangulationSavedData.get();
			Job job = data.getJob(TriangulationSavedData.key(worldObj.provider.dimensionId, ctrlX, ctrlY, ctrlZ));

			if(job != null) {
				int index = TriangulationSavedData.indexOfDish(job, xCoord, yCoord, zCoord);

				if(index >= 0 && !TriangulationSavedData.isDone(job)) {
					data.setDishOk(job, index, isOk());

					if(TriangulationSavedData.isRunning(job)) {
						power -= CONSUMPTION;
					}

					newBody = job.body;
				}
			}
		}

		this.targetBody = newBody;

		this.networkPackNT(150);
	}

	private boolean checkSky() {
		for(int dx = -3; dx <= 3; dx += 3) {
			for(int dz = -3; dz <= 3; dz += 3) {
				int dy = dx == 0 && dz == 0 ? 10 : 5;
				if(!worldObj.canBlockSeeTheSky(xCoord + dx, yCoord + dy, zCoord + dz)) return false;
			}
		}
		return true;
	}

	private boolean checkHubble() {
		if(!hasController) return false;

		TileEntity tile = Compat.getTileStandard(worldObj, ctrlX, ctrlY, ctrlZ);
		return tile instanceof TileEntityHubbleTerminal && ((TileEntityHubbleTerminal) tile).isLinkedTo(xCoord, yCoord, zCoord);
	}

	@SideOnly(Side.CLIENT)
	private void updateAim() {
		float targetYaw = this.yaw;
		float targetPitch = 90F;

		double[] dir = null;

		if(!this.targetBody.isEmpty()) {
			dir = SkyTargets.getBodyDirection(worldObj, 0F, this.targetBody);
		} else if(this.hubble) {
			if(!this.skyPointReady) {
				this.skyPointReady = true;
				Random random = new Random((long) xCoord * 341873128712L + (long) yCoord * 132897987541L + (long) zCoord);
				this.skyInclination = random.nextDouble() * 120.0D - 60.0D;
				this.skyAngle = random.nextDouble() * 360.0D;
			}

			dir = SkyTargets.getSkyPointDirection(worldObj, 0F, this.skyInclination, this.skyAngle);
		}

		if(dir != null) {
			double dx = dir[0];
			double dy = dir[1];
			double dz = dir[2];

			if(dy < 0.0D) {
				dx = -dx;
				dy = -dy;
				dz = -dz;
			}

			targetYaw = (float) Math.toDegrees(Math.atan2(dx, dz));
			targetPitch = (float) Math.toDegrees(Math.asin(MathHelper.clamp_double(dy, -1.0D, 1.0D)));
		}

		targetPitch = MathHelper.clamp_float(targetPitch, 15F, 90F);

		if(!aimed) {
			// first update after the state arrived: jump to the target instead of slewing from the rest pose
			aimed = true;
			this.yaw = targetYaw;
			this.pitch = targetPitch;
			this.prevYaw = targetYaw;
			this.prevPitch = targetPitch;
			return;
		}

		this.yaw = slewAngle(this.yaw, targetYaw, 0.5F);
		this.pitch = slewAngle(this.pitch, targetPitch, 0.5F);
	}

	private static float slewAngle(float current, float target, float max) {
		return current + MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(target - current), -max, max);
	}

	public void setController(int x, int y, int z) {
		this.hasController = true;
		this.ctrlX = x;
		this.ctrlY = y;
		this.ctrlZ = z;
	}

	public void clearController() {
		this.hasController = false;
	}

	public boolean isLinkedTo(int x, int y, int z) {
		return hasController && ctrlX == x && ctrlY == y && ctrlZ == z;
	}

	public boolean hasSky() {
		return sky;
	}

	private boolean isOk() {
		return sky && power >= CONSUMPTION;
	}

	/** Returns 1 for OK, 2 for no power, 3 for no sky. */
	public int getStatusCode() {
		if(power < CONSUMPTION) return 2;
		return sky ? 1 : 3;
	}

	@Override
	public long getPower() {
		return power;
	}

	@Override
	public long getMaxPower() {
		return maxPower;
	}

	@Override
	public void setPower(long power) {
		this.power = power;
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		modulePowerPorts.destroy();
	}

	@Override
	public void invalidate() {
		super.invalidate();
		modulePowerPorts.destroy();
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeBoolean(hasController);
		BufferUtil.writeString(buf, targetBody);
		buf.writeLong(power);
		buf.writeBoolean(sky);
		buf.writeBoolean(hubble);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		hasController = buf.readBoolean();
		targetBody = BufferUtil.readString(buf);
		power = buf.readLong();
		sky = buf.readBoolean();
		hubble = buf.readBoolean();
		if(!synced) {
			synced = true;
			aimed = false;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		power = nbt.getLong("power");
		hasController = nbt.getBoolean("hasCtrl");
		ctrlX = nbt.getInteger("ctrlX");
		ctrlY = nbt.getInteger("ctrlY");
		ctrlZ = nbt.getInteger("ctrlZ");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		nbt.setBoolean("hasCtrl", hasController);
		nbt.setInteger("ctrlX", ctrlX);
		nbt.setInteger("ctrlY", ctrlY);
		nbt.setInteger("ctrlZ", ctrlZ);
	}

	private AxisAlignedBB bb;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(xCoord - 11, yCoord, zCoord - 11, xCoord + 12, yCoord + 22, zCoord + 12);
		}
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
