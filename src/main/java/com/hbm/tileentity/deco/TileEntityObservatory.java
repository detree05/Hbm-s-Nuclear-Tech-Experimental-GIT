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
	public int zoomState;
	private boolean firstSync = true;

	public byte scanPhase;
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

	public static final byte SCAN_PHASE_NONE = 0;
	public static final byte SCAN_PHASE_SEARCHING = 1;
	public static final byte SCAN_PHASE_FETCHING = 2;
	public static final int SEARCH_DURATION = 60;
	public static final int FETCH_DURATION = 412;
	public static final byte SCAN_RESULT_NONE = 0;
	public static final byte SCAN_RESULT_FAIL = 1;
	public static final byte SCAN_RESULT_SUCCESS = 2;

	private static final int SCAN_RESULT_TIME = 60;
	private static final int SCAN_CONTACT_TIMEOUT = 40;

	private static final long CONTROL_COST = 1_000L;
	private static final int CONTROL_TIMEOUT = 5;
	// zoom exponent that keeps the step at 1 degree at zoom 1 and doubles it at zoom 100
	private static final double STEP_EXPONENT = -Math.log(50D) / Math.log(100D);

	protected int controlMask;
	protected long controlTime = -1000L;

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

		this.domeMoving = false;
		this.tubeMoving = false;

		if(mask != 0 && this.power >= CONTROL_COST) {
			float oldAzimuth = this.azimuth;
			float oldElevation = this.elevation;
			float oldZoom = this.zoom;

			float step = (float) Math.pow(this.zoom, STEP_EXPONENT);

			if((mask & KEY_LEFT) != 0) this.azimuth -= step;
			if((mask & KEY_RIGHT) != 0) this.azimuth += step;

			if((mask & KEY_UP) != 0) this.elevation += step;
			if((mask & KEY_DOWN) != 0) this.elevation -= step;

			if((mask & KEY_ZOOM_IN) != 0) this.zoom *= 1.05F;
			if((mask & KEY_ZOOM_OUT) != 0) this.zoom /= 1.05F;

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

		if(this.scanPhase == SCAN_PHASE_NONE) {
			// a flash drive loaded from NBT: its scan did not survive the reload
			if(this.scanStack != null) this.returnScanStack(null);
			return;
		}

		EntityPlayer player = this.worldObj.getPlayerEntityByName(this.scanOwner);

		if(player == null || !this.hasPermission(player) || this.worldObj.getTotalWorldTime() - this.scanLastContact > SCAN_CONTACT_TIMEOUT) {
			this.endScan(SCAN_RESULT_FAIL);
		} else {
			this.scanProgress++;

			if(this.scanPhase == SCAN_PHASE_SEARCHING) {
				if(this.scanProgress >= SEARCH_DURATION) {
					if(this.scanBody != null) {
						this.scanPhase = SCAN_PHASE_FETCHING;
						this.scanProgress = 0;
					} else {
						this.endScan(SCAN_RESULT_FAIL);
					}
				}
			} else if(this.scanPhase == SCAN_PHASE_FETCHING) {
				if(this.scanProgress >= FETCH_DURATION) {
					PlanetaryData.makeScan(this.scanStack, this.scanBody);
					this.endScan(SCAN_RESULT_SUCCESS);
				}
			}
		}
	}

	protected void startScan(EntityPlayer player, String bodyId) {
		if(this.scanPhase != SCAN_PHASE_NONE) return;

		int slot = PlanetaryData.findEmptyFlash(player.inventory);
		if(slot < 0) return;

		CelestialBody body = CelestialRegistry.byId(bodyId);

		if(!PlanetaryData.isScannable(body)) {
			body = null;
		} else {
			CelestialBody here = CelestialRegistry.getBody(this.worldObj);
			if(here == null || here.getStar() != body.getStar()) body = null;
		}

		this.scanStack = player.inventory.decrStackSize(slot, 1);
		this.scanBody = body;
		this.scanOwner = player.getCommandSenderName();
		this.scanLastContact = this.worldObj.getTotalWorldTime();
		this.scanPhase = SCAN_PHASE_SEARCHING;
		this.scanProgress = 0;
		this.scanResult = SCAN_RESULT_NONE;
		this.markDirty();
	}

	protected void endScan(byte result) {
		this.scanPhase = SCAN_PHASE_NONE;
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
		buf.writeByte(this.zoomState);
		buf.writeByte(this.scanPhase);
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
		this.zoomState = buf.readByte();
		this.scanPhase = buf.readByte();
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

		if(this.scanPhase != SCAN_PHASE_NONE && player.getCommandSenderName().equals(this.scanOwner)) {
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
			if(this.scanPhase != SCAN_PHASE_NONE) this.endScan(SCAN_RESULT_FAIL); else this.returnScanStack(null);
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
