package com.hbm.tileentity.deco;

import com.hbm.blocks.BlockDummyable;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.gui.GUIScreenObservatory;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.energymk2.IEnergyReceiverMK2;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityObservatory extends TileEntityLoadedBase implements IEnergyReceiverMK2, IControlReceiver, IGUIProvider {

	public long power;
	public static final long maxPower = 100_000;

	public float azimuth;
	public float elevation = 50F;
	public float zoom = 1F;

	public float prevAzimuth;
	public float prevElevation = 50F;
	public float prevZoom = 1F;

	public float targetAzimuth;
	public float targetElevation = 50F;
	public float targetZoom = 1F;
	public int turnProgress;
	public boolean domeMoving;
	public boolean tubeMoving;
	public boolean tracking;
	public int zoomState;
	private boolean firstSync = true;

	public boolean scanActive;
	public int scanProgress;
	public byte scanResult;
	public String scanOwner = "";

	private int scanResultTime;
	private CelestialBody scanBody;
	private long scanLastContact;
	/** The reserved flash drive; outside of an active scan only set when loaded from NBT, then dropped on the next tick. */
	private ItemStack scanStack;

	private AudioWrapper audio;
	private AudioWrapper audioTube;
	private AudioWrapper audioZoom;
	private int zoomSoundState;

	public static final int KEY_LEFT = 1;
	public static final int KEY_RIGHT = 2;
	public static final int KEY_UP = 4;
	public static final int KEY_DOWN = 8;
	public static final int KEY_ZOOM_IN = 16;
	public static final int KEY_ZOOM_OUT = 32;

	public static final int SCAN_DURATION = 1200;
	public static final byte SCAN_RESULT_NONE = 0;
	public static final byte SCAN_RESULT_FAIL = 1;
	public static final byte SCAN_RESULT_SUCCESS = 2;

	private static final int SCAN_RESULT_TIME = 60;
	private static final int SCAN_CONTACT_TIMEOUT = 40;

	private static final long CONTROL_COST = 1_000L;
	private static final int CONTROL_TIMEOUT = 5;
	private static final float TRACK_MAX_STEP = 1F;
	// zoom exponent that keeps the step at 1 degree at zoom 1 and doubles it at zoom 100
	private static final double STEP_EXPONENT = -Math.log(50D) / Math.log(100D);

	protected int controlMask;
	protected long controlTime = -1000L;
	protected float trackAzimuth;
	protected float trackElevation;
	protected long trackTime = -1000L;

	private AxisAlignedBB bb = null;
	private PortDef[] cachedPorts = null;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection back = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset).getOpposite();
			cachedPorts = new PortDef[] {
					PortDef.make(xCoord + back.offsetX * 3, yCoord, zCoord + back.offsetZ * 3, back)
			};
		}
		return cachedPorts;
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			this.setupPowerPorts(getPorts());
			this.updateAllPorts();
			this.receivePower();
			this.updateControl();
			this.updateScan();
			this.networkPackNT(100);
		} else {
			this.prevAzimuth = this.azimuth;
			this.prevElevation = this.elevation;
			this.prevZoom = this.zoom;

			if(this.turnProgress > 0) {
				float delta = MathHelper.wrapAngleTo180_float(this.targetAzimuth - this.azimuth);
				this.azimuth += delta / this.turnProgress;
				this.azimuth %= 360F;
				if(this.azimuth < 0F) this.azimuth += 360F;

				this.elevation += (this.targetElevation - this.elevation) / this.turnProgress;
				this.zoom += (this.targetZoom - this.zoom) / this.turnProgress;

				this.turnProgress--;
			}

			this.audio = updateLoop(this.audio, this.domeMoving, NTMSounds.OBSERVATORY_DOME_MOVE, NTMSounds.OBSERVATORY_DOME_STOP);
			this.audioTube = updateLoop(this.audioTube, this.tubeMoving, NTMSounds.OBSERVATORY_TUBE_MOVE, NTMSounds.OBSERVATORY_TUBE_STOP);

			if(this.zoomState != 0) {
				if(this.audioZoom != null && this.zoomSoundState != this.zoomState) {
					this.audioZoom.stopSound();
					this.audioZoom = null;
				}
				if(this.audioZoom == null) {
					String sound = this.zoomState > 0 ? NTMSounds.OBSERVATORY_ZOOM_IN : NTMSounds.OBSERVATORY_ZOOM_OUT;
					this.audioZoom = MainRegistry.proxy.getLoopedSound(sound, xCoord, yCoord + 4, zCoord, 0.6F, 20F, 1F);
					this.audioZoom.startSound();
				}
				this.audioZoom.keepAlive();
				this.zoomSoundState = this.zoomState;
			} else if(this.audioZoom != null) {
				this.audioZoom.stopSound();
				this.audioZoom = null;
				this.zoomSoundState = 0;
			}
		}
	}

	protected void updateControl() {
		this.zoomState = 0;
		long now = worldObj.getTotalWorldTime();
		int mask = now - this.controlTime <= CONTROL_TIMEOUT ? this.controlMask : 0;
		boolean trackRequested = now - this.trackTime <= CONTROL_TIMEOUT;
		boolean manualDirection = (mask & (KEY_LEFT | KEY_RIGHT | KEY_UP | KEY_DOWN)) != 0;
		boolean active = mask != 0 || trackRequested;

		this.domeMoving = false;
		this.tubeMoving = false;
		this.tracking = trackRequested && !manualDirection && this.power >= CONTROL_COST;

		if(active && this.power >= CONTROL_COST) {
			float oldAzimuth = this.azimuth;
			float oldElevation = this.elevation;
			float oldZoom = this.zoom;

			if(mask != 0) {
				float step = (float) Math.pow(this.zoom, STEP_EXPONENT);

				if((mask & KEY_LEFT) != 0) this.azimuth -= step;
				if((mask & KEY_RIGHT) != 0) this.azimuth += step;

				if((mask & KEY_UP) != 0) this.elevation += step;
				if((mask & KEY_DOWN) != 0) this.elevation -= step;

				if((mask & KEY_ZOOM_IN) != 0) this.zoom *= 1.05F;
				if((mask & KEY_ZOOM_OUT) != 0) this.zoom /= 1.05F;
			}

			if(trackRequested && !manualDirection) {
				float targetElevation = MathHelper.clamp_float(this.trackElevation, 0F, 90F);

				float azimuthDelta = MathHelper.wrapAngleTo180_float(this.trackAzimuth - this.azimuth);
				azimuthDelta = MathHelper.clamp_float(azimuthDelta, -TRACK_MAX_STEP, TRACK_MAX_STEP);
				this.azimuth += azimuthDelta;

				float elevationDelta = MathHelper.clamp_float(targetElevation - this.elevation, -TRACK_MAX_STEP, TRACK_MAX_STEP);
				this.elevation += elevationDelta;
			}

			this.azimuth %= 360F;
			if(this.azimuth < 0F) this.azimuth += 360F;
			this.elevation = MathHelper.clamp_float(this.elevation, 0F, 90F);
			this.zoom = MathHelper.clamp_float(this.zoom, 1F, 100F);

			boolean domeMoved = this.azimuth != oldAzimuth;
			boolean tubeMoved = this.elevation != oldElevation;
			boolean zoomChanged = this.zoom != oldZoom;
			if(zoomChanged) this.zoomState = this.zoom > oldZoom ? 1 : 2;

			this.domeMoving = Math.abs(MathHelper.wrapAngleTo180_float(this.azimuth - oldAzimuth)) > 0.05F;
			this.tubeMoving = Math.abs(this.elevation - oldElevation) > 0.05F;

			if(domeMoved || tubeMoved || zoomChanged) {
				this.power -= CONTROL_COST;
				this.markDirty();
			}
		}
	}

	protected void updateScan() {
		if(this.scanResultTime > 0 && --this.scanResultTime == 0) {
			this.scanResult = SCAN_RESULT_NONE;
		}

		if(!this.scanActive) {
			// a flash drive loaded from NBT: its scan did not survive the reload
			if(this.scanStack != null) this.returnScanStack(null);
			return;
		}

		EntityPlayer player = this.worldObj.getPlayerEntityByName(this.scanOwner);

		if(player == null || !this.hasPermission(player) || this.worldObj.getTotalWorldTime() - this.scanLastContact > SCAN_CONTACT_TIMEOUT) {
			this.endScan(SCAN_RESULT_FAIL);
		} else {
			this.scanProgress++;

			if(this.scanProgress % 100 == 1) {
				this.worldObj.playSoundEffect(this.xCoord + 0.5D, this.yCoord + 4D, this.zCoord + 0.5D, "hbm:block.sonarPing", 5.0F, 1.0F);
			}

			if(this.scanProgress >= SCAN_DURATION) {
				PlanetaryData.makeScan(this.scanStack, this.scanBody);
				this.endScan(SCAN_RESULT_SUCCESS);
			}
		}
	}

	protected void startScan(EntityPlayer player, String bodyId) {
		if(this.scanActive) return;

		CelestialBody body = CelestialRegistry.byId(bodyId);
		if(!PlanetaryData.isScannable(body)) return;

		CelestialBody here = CelestialRegistry.getBody(this.worldObj);
		if(here == null || here.getStar() != body.getStar()) return;

		int slot = PlanetaryData.findEmptyFlash(player.inventory);
		if(slot < 0) return;

		this.scanStack = player.inventory.decrStackSize(slot, 1);
		this.scanBody = body;
		this.scanOwner = player.getCommandSenderName();
		this.scanLastContact = this.worldObj.getTotalWorldTime();
		this.scanActive = true;
		this.scanProgress = 0;
		this.scanResult = SCAN_RESULT_NONE;
		this.markDirty();
	}

	protected void endScan(byte result) {
		this.scanActive = false;
		this.scanResult = result;
		this.scanResultTime = SCAN_RESULT_TIME;
		this.returnScanStack(this.worldObj.getPlayerEntityByName(this.scanOwner));
	}

	/** Gives the reserved flash drive back to the player, or drops it at the observatory if the player is gone. */
	private void returnScanStack(EntityPlayer player) {
		ItemStack stack = this.scanStack;
		this.scanStack = null;

		if(player == null) {
			this.worldObj.spawnEntityInWorld(new EntityItem(this.worldObj, this.xCoord + 0.5D, this.yCoord + 1.0D, this.zCoord + 0.5D, stack));
		} else if(!player.inventory.addItemStackToInventory(stack)) {
			player.dropPlayerItemWithRandomChoice(stack, false);
		}
		this.markDirty();
	}

	private AudioWrapper updateLoop(AudioWrapper audio, boolean moving, String loop, String stop) {
		if(moving) {
			if(audio == null) {
				audio = MainRegistry.proxy.getLoopedSound(loop, xCoord, yCoord + 4, zCoord, 1F, 20F, 1F);
				audio.startSound();
			}
			audio.keepAlive();
		} else if(audio != null) {
			audio.stopSound();
			audio = null;
			this.worldObj.playSound(xCoord, yCoord + 4, zCoord, stop, 1F, 1F, false);
		}
		return audio;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(this.power);
		buf.writeFloat(this.azimuth);
		buf.writeFloat(this.elevation);
		buf.writeFloat(this.zoom);
		buf.writeBoolean(this.domeMoving);
		buf.writeBoolean(this.tubeMoving);
		buf.writeBoolean(this.tracking);
		buf.writeByte(this.zoomState);
		buf.writeBoolean(this.scanActive);
		buf.writeInt(this.scanProgress);
		buf.writeByte(this.scanResult);
		ByteBufUtils.writeUTF8String(buf, this.scanOwner);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.power = buf.readLong();
		this.targetAzimuth = buf.readFloat();
		this.targetElevation = buf.readFloat();
		this.targetZoom = buf.readFloat();
		this.domeMoving = buf.readBoolean();
		this.tubeMoving = buf.readBoolean();
		this.tracking = buf.readBoolean();
		this.zoomState = buf.readByte();
		this.scanActive = buf.readBoolean();
		this.scanProgress = buf.readInt();
		this.scanResult = buf.readByte();
		this.scanOwner = ByteBufUtils.readUTF8String(buf);

		if(this.firstSync) {
			this.azimuth = this.targetAzimuth;
			this.elevation = this.targetElevation;
			this.zoom = this.targetZoom;
			this.prevAzimuth = this.azimuth;
			this.prevElevation = this.elevation;
			this.prevZoom = this.zoom;
			this.firstSync = false;
		}

		this.turnProgress = 3;
	}

	@SideOnly(Side.CLIENT)
	public float getInterpAzimuth(float partialTicks) {
		float delta = MathHelper.wrapAngleTo180_float(this.azimuth - this.prevAzimuth);

		float value = (this.prevAzimuth + delta * partialTicks) % 360F;
		if(value < 0F) value += 360F;
		return value;
	}

	@SideOnly(Side.CLIENT)
	public float getInterpElevation(float partialTicks) {
		return this.prevElevation + (this.elevation - this.prevElevation) * partialTicks;
	}

	@SideOnly(Side.CLIENT)
	public float getInterpZoom(float partialTicks) {
		return this.prevZoom + (this.zoom - this.prevZoom) * partialTicks;
	}

	public float getFacingAngle() {
		switch(this.getBlockMetadata() - BlockDummyable.offset) {
		case 5: return 90F;
		case 2: return 180F;
		case 4: return 270F;
		default: return 0F;
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.power = nbt.getLong("power");
		this.azimuth = nbt.getFloat("azimuth");
		this.elevation = nbt.getFloat("elevation");
		this.zoom = nbt.getFloat("zoom");
		this.scanStack = ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("scanStack"));
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		nbt.setFloat("azimuth", azimuth);
		nbt.setFloat("elevation", elevation);
		nbt.setFloat("zoom", zoom);
		if(this.scanStack != null) nbt.setTag("scanStack", this.scanStack.writeToNBT(new NBTTagCompound()));
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) < 16D * 16D;
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data.hasKey("keys")) {
			this.controlMask = data.getInteger("keys");
			this.controlTime = this.worldObj.getTotalWorldTime();
		}
		if(data.hasKey("trackAz") && data.hasKey("trackEl")) {
			this.trackAzimuth = data.getFloat("trackAz");
			this.trackElevation = data.getFloat("trackEl");
			this.trackTime = this.worldObj.getTotalWorldTime();
		} else {
			this.trackTime = -1000L;
		}

		if(this.scanActive && player.getCommandSenderName().equals(this.scanOwner)) {
			if(data.hasKey("scanAbort")) {
				this.endScan(SCAN_RESULT_FAIL);
			} else {
				this.scanLastContact = this.worldObj.getTotalWorldTime();
			}
		}
		if(data.hasKey("scanStart")) {
			this.startScan(player, data.getString("scanStart"));
		}
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return null;
	}

	@Override
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIScreenObservatory(this);
	}

	@Override public long getPower() { return power; }
	@Override public void setPower(long power) { this.power = power; }
	@Override public long getMaxPower() { return maxPower; }

	@Override
	public boolean canConnect(ForgeDirection dir) {
		ForgeDirection back = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset).getOpposite();
		return dir == back;
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.stopAudio();
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.stopAudio();
		// the reserved flash drive only exists on the server
		if(this.scanStack != null) {
			if(this.scanActive) this.endScan(SCAN_RESULT_FAIL); else this.returnScanStack(null);
		}
	}

	private void stopAudio() {
		if(this.audio != null) {
			this.audio.stopSound();
			this.audio = null;
		}
		if(this.audioTube != null) {
			this.audioTube.stopSound();
			this.audioTube = null;
		}
		if(this.audioZoom != null) {
			this.audioZoom.stopSound();
			this.audioZoom = null;
		}
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {

		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
					xCoord - 3,
					yCoord,
					zCoord - 3,
					xCoord + 4,
					yCoord + 9,
					zCoord + 4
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
