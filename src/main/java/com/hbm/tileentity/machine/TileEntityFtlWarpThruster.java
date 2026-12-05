package com.hbm.tileentity.machine;

import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.config.SpaceConfig;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.items.ISatChip;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.GroundLaserSavedData;
import com.hbm.saveddata.LagrangeLaserSavedData;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.BufferUtil;
import com.hbm.util.i18n.I18nUtil;

import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import api.hbm.tile.IPropulsion;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityFtlWarpThruster extends TileEntityMachineBase implements IPropulsion, IFluidStandardReceiverMK2 {

	private static final int JUMP_FLUX = 16_000;

	private static final String[] KERBOL_POINTS = { "neidon", "sarnus" };
	private static final String[] KERR_POINTS = { "thehub", "theall" };
	private static final String[] NO_POINTS = new String[0];

	public FluidTank tank = new FluidTank(Fluids.STELLAR_FLUX, 64_000);

	private boolean isOn;
	private boolean hasRegistered;
	private float speed;

	public int chipFreq = -1;
	public String[] points = NO_POINTS;
	public float[] laserProgress = new float[0];
	public boolean[] laserReady = new boolean[0];
	public boolean groundRunning;

	public float lastSpin;
	public float spin;

	public float lastRingSpin;
	public float ringSpin;
	public float ringSpeed;

	public boolean ready;

	private PortDef[] cachedPorts;

	@SideOnly(Side.CLIENT)
	private AudioWrapper audio;
	@SideOnly(Side.CLIENT)
	private boolean lastOn;

	public TileEntityFtlWarpThruster() {
		super(1);
	}

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			ForgeDirection side = dir.getRotation(ForgeDirection.UP);

			cachedPorts = new PortDef[8];
			int i = 0;
			for(int along : new int[] {4, 7}) {
				for(int height : new int[] {1, 3}) {
					for(int s : new int[] {-1, 1}) {
						cachedPorts[i++] = PortDef.make(
								xCoord + dir.offsetX * along + side.offsetX * 2 * s,
								yCoord + height,
								zCoord + dir.offsetZ * along + side.offsetZ * 2 * s,
								s == 1 ? side : side.getOpposite());
					}
				}
			}
		}
		return cachedPorts;
	}

	public void insert(EntityPlayer player) {
		if(slots[0] != null) return;

		ItemStack held = player.getHeldItem();
		slots[0] = held.splitStack(1);
		if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.driveInsert", 1F, 1F);
		this.markDirty();
	}

	public void extract(EntityPlayer player) {
		if(slots[0] == null) return;

		ItemStack stack = slots[0];
		slots[0] = null;

		if(!player.inventory.addItemStackToInventory(stack)) player.dropPlayerItemWithRandomChoice(stack, false);

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.driveEject", 1F, 1F);
		this.markDirty();
	}

	@Override
	public String getName() {
		return "container.ftlWarpThruster";
	}

	@Override
	public int getInventoryStackLimit() {
		return 1;
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		return slot == 0 && stack != null && stack.getItem() instanceof ISatChip;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			lastRingSpin = ringSpin;

			float target = ready || isOn ? 1F : 0F;
			if(ringSpeed < target) {
				ringSpeed = Math.min(ringSpeed + 0.05F, target);
			} else if(ringSpeed > target) {
				ringSpeed = Math.max(ringSpeed - 0.05F, target);
			}
			ringSpin += ringSpeed;

			if(isOn) {
				speed += 0.05F;
				if(speed > 1F) speed = 1F;
			} else {
				speed -= 0.05F;
				if(speed < 0F) speed = 0F;
			}

			lastSpin = spin;
			spin += speed * 15F;

			updateClientEffects();
		}

		if(!SpaceConfig.inOrbit(worldObj)) return;

		if(!worldObj.isRemote) {
			if(!hasRegistered) {
				if(isFacingPrograde()) registerPropulsion();
				hasRegistered = true;
				isOn = false;
			}

			this.setupFluidPorts(getPorts());
			this.updatePortFIFO();

			updateChain();
			this.ready = canPerformBurn(0);

			networkPackNT(250);
		}
	}

	private void updateChain() {
		ItemStack chip = slots[0];
		boolean hasChip = chip != null && chip.getItem() instanceof ISatChip;
		this.chipFreq = hasChip ? ISatChip.getFreqS(chip) : -1;

		String star = "";
		OrbitalStation station = OrbitalStation.getStationFromPosition(xCoord, zCoord);
		if(station != null && station.orbiting != null) star = station.orbiting.getStar().id;

		this.points = getPoints(star);
		this.laserProgress = new float[points.length];
		this.laserReady = new boolean[points.length];
		this.groundRunning = false;

		if(!hasChip || points.length == 0) return;

		LagrangeLaserSavedData lagrange = LagrangeLaserSavedData.get();
		for(int i = 0; i < points.length; i++) {
			this.laserProgress[i] = lagrange.getProgress(chipFreq, points[i]);
			this.laserReady[i] = lagrange.isReady(chipFreq, points[i]);
		}

		this.groundRunning = GroundLaserSavedData.get().isRunning(chipFreq, getGroundBodyId());
	}

	private static String[] getPoints(String star) {
		if("kerbol".equals(star)) return KERBOL_POINTS;
		if("kerr".equals(star)) return KERR_POINTS;
		return NO_POINTS;
	}

	public String getGroundBodyId() {
		if(points.length == 0) return "";
		if("neidon".equals(points[0])) return "mun";
		if("thehub".equals(points[0])) return "grav";
		return "";
	}

	@SideOnly(Side.CLIENT)
	private void updateClientEffects() {
		if(isOn) {
			if(!lastOn) {
				worldObj.playSound(xCoord, yCoord, zCoord, "hbm:misc.ftlEngineStart", 1.5F, 1F, false);
			}

			if(audio == null) {
				audio = createAudioLoop();
				audio.startSound();
			} else if(!audio.isPlaying()) {
				audio = rebootAudio(audio);
			}

			audio.updateVolume(getVolume(1F));
			audio.keepAlive();

			spawnExhaust();
		} else {
			stopAudio();

			if(lastOn) {
				worldObj.playSound(xCoord, yCoord, zCoord, "hbm:misc.ftlEngineStop", 2F, 1F, false);
			}
		}

		lastOn = isOn;
	}

	@SideOnly(Side.CLIENT)
	private void spawnExhaust() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);

		NBTTagCompound data = new NBTTagCompound();
		data.setDouble("posX", xCoord + 0.5 - dir.offsetX * 11);
		data.setDouble("posY", yCoord + 2.5);
		data.setDouble("posZ", zCoord + 0.5 - dir.offsetZ * 11);
		data.setString("type", "missileContrail");
		data.setFloat("scale", 3F);
		data.setDouble("moX", -dir.offsetX * 10);
		data.setDouble("moY", 0);
		data.setDouble("moZ", -dir.offsetZ * 10);
		data.setInteger("maxAge", 20 + worldObj.rand.nextInt(20));
		data.setInteger("color", 0x3070FF);

		MainRegistry.proxy.effectNT(data);
	}

	@Override
	public AudioWrapper createAudioLoop() {
		return MainRegistry.proxy.getLoopedSound("hbm:misc.ftlEngineLoop", xCoord, yCoord, zCoord, 0.25F, 27.5F, 1.0F, 20);
	}

	@SideOnly(Side.CLIENT)
	private void stopAudio() {
		if(audio != null) {
			audio.stopSound();
			audio = null;
		}
	}

	@Override
	public void invalidate() {
		super.invalidate();

		if(worldObj != null && worldObj.isRemote) stopAudio();

		if(hasRegistered) {
			unregisterPropulsion();
			hasRegistered = false;
		}
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();

		if(worldObj != null && worldObj.isRemote) stopAudio();

		if(hasRegistered) {
			unregisterPropulsion();
			hasRegistered = false;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		tank.readFromNBT(nbt, "flux");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		tank.writeToNBT(nbt, "flux");
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeBoolean(isOn);
		buf.writeInt(chipFreq);
		buf.writeInt(points.length);
		for(String point : points) BufferUtil.writeString(buf, point);
		for(float progress : laserProgress) buf.writeFloat(progress);
		for(boolean laserOk : laserReady) buf.writeBoolean(laserOk);
		buf.writeBoolean(groundRunning);
		buf.writeBoolean(ready);
		tank.serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		isOn = buf.readBoolean();
		chipFreq = buf.readInt();

		int length = buf.readInt();
		points = new String[length];
		for(int i = 0; i < points.length; i++) points[i] = BufferUtil.readString(buf);

		laserProgress = new float[length];
		for(int i = 0; i < laserProgress.length; i++) laserProgress[i] = buf.readFloat();

		laserReady = new boolean[length];
		for(int i = 0; i < laserReady.length; i++) laserReady[i] = buf.readBoolean();

		groundRunning = buf.readBoolean();
		ready = buf.readBoolean();
		tank.deserialize(buf);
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
		return isFacingPrograde() && chipFreq != -1 && points.length == 2
				&& laserReady[0] && laserReady[1] && groundRunning && tank.getFill() >= JUMP_FLUX;
	}

	@Override
	public void addErrors(List<String> errors) {
		if(points.length == 0) {
			errors.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.thruster.noChain"));
			return;
		}

		if(chipFreq == -1) {
			errors.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.thruster.noChip"));
		}

		for(int i = 0; i < points.length; i++) {
			if(!laserReady[i]) {
				errors.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.thruster.laser", I18nUtil.resolveKey("body." + points[i])));
			}
		}

		if(!groundRunning) {
			errors.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.thruster.ground", I18nUtil.resolveKey("body." + getGroundBodyId())));
		}

		if(tank.getFill() < JUMP_FLUX) {
			errors.add(EnumChatFormatting.RED + I18nUtil.resolveKey("station.thruster.flux", tank.getFill(), JUMP_FLUX));
		}
	}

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
		tank.setFill(Math.max(0, tank.getFill() - JUMP_FLUX));
		isOn = true;
		return 20;
	}

	@Override
	public int endBurn() {
		isOn = false;
		return 40;
	}

	@Override
	public FluidTank[] getAllTanks() {
		return new FluidTank[] { tank };
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return new FluidTank[] { tank };
	}
}
