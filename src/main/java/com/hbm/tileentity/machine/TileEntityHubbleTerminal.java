package com.hbm.tileentity.machine;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.SolarSystem;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.gui.GUIScreenHubble;
import com.hbm.items.ISatChip;
import com.hbm.items.machine.ItemSatChip;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.saveddata.SatelliteConstellationIndex;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.deco.TileEntityObservatory;
import com.hbm.util.BufferUtil;
import com.hbm.util.Compat;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

public class TileEntityHubbleTerminal extends TileEntityMachineBase implements IControlReceiver, IGUIProvider {

	public static final int SLOT_FLASH = 0;
	public static final int SLOT_CHIP = 1;

	private static final int VIEW_TIMEOUT = 40;

	public float azimuth;
	public float elevation;
	public float zoom = 1F;

	public float exposure;
	public boolean photo;
	public double frozenCelestialTicks;
	public double frozenTotalWorldTicks;
	public double frozenWorldTicks;

	public float prevAzimuth;
	public float prevElevation;
	public float prevZoom = 1F;

	public float targetAzimuth;
	public float targetElevation;
	public float targetZoom = 1F;
	public int turnProgress;
	private boolean firstSync = true;

	public byte scanPhase;
	public int scanProgress;
	public byte scanResult;

	public boolean viewing;
	public boolean signal;
	public String hubbleBody = "";
	public byte flashState;
	public String flashBody = "";
	public boolean hasChip;

	public boolean hasDish;
	public int dishX;
	public int dishY;
	public int dishZ;

	private final Map<String, Long> viewers = new HashMap<String, Long>();

	private int scanResultTime;
	private CelestialBody scanBody;
	private int tick;

	private AudioWrapper audioFetching;

	protected int controlMask;
	protected long controlTime = -1000L;

	private AxisAlignedBB bb;

	public TileEntityHubbleTerminal() {
		super(2);
	}

	@Override
	public String getName() {
		return "container.hubbleTerminal";
	}

	public TileEntityWidebandDish getDish() {
		if(!hasDish) return null;

		TileEntity tile = Compat.getTileStandard(worldObj, dishX, dishY, dishZ);
		return tile instanceof TileEntityWidebandDish ? (TileEntityWidebandDish) tile : null;
	}

	public boolean isLinkedTo(int x, int y, int z) {
		return hasDish && dishX == x && dishY == y && dishZ == z;
	}

	public void linkDish(int x, int y, int z) {
		if(hasDish && !isLinkedTo(x, y, z)) {
			TileEntityWidebandDish old = getDish();
			if(old != null && old.isLinkedTo(xCoord, yCoord, zCoord)) {
				old.clearController();
				old.markDirty();
			}
		}

		this.hasDish = true;
		this.dishX = x;
		this.dishY = y;
		this.dishZ = z;
		markDirty();
	}

	public void unlinkDish(int x, int y, int z) {
		if(!isLinkedTo(x, y, z)) return;

		this.hasDish = false;
		markDirty();
	}

	private void updateViewing(long now) {
		Iterator<Map.Entry<String, Long>> iterator = this.viewers.entrySet().iterator();

		while(iterator.hasNext()) {
			if(now - iterator.next().getValue() > VIEW_TIMEOUT) iterator.remove();
		}

		this.viewing = !this.viewers.isEmpty();
	}

	private void updateDish() {
		TileEntityWidebandDish dish = getDish();
		boolean linked = dish != null && dish.isLinkedTo(xCoord, yCoord, zCoord);
		boolean sky = linked && dish.hasSky();
		boolean powered = linked && dish.getPower() >= TileEntityWidebandDish.CONSUMPTION;

		// the telescope needs the dish to run for as long as somebody is looking through it
		if(viewing && sky && powered) {
			dish.setPower(dish.getPower() - TileEntityWidebandDish.CONSUMPTION);
			dish.markDirty();
		}

		int frequency = slots[SLOT_CHIP] != null ? ISatChip.getFreqS(slots[SLOT_CHIP]) : -1;
		String body = frequency >= 0 ? SatelliteConstellationIndex.get().findHubble(frequency) : null;

		this.signal = linked && sky && powered && body != null;
		this.hubbleBody = body != null ? body : "";
	}

	protected void updateControl() {
		long now = worldObj.getTotalWorldTime();
		int mask = now - this.controlTime <= TileEntityObservatory.CONTROL_TIMEOUT ? this.controlMask : 0;

		if(mask == 0) return;

		float oldAzimuth = this.azimuth;
		float oldElevation = this.elevation;
		float oldZoom = this.zoom;

		float step = (float) Math.pow(this.zoom, TileEntityObservatory.STEP_EXPONENT);

		if((mask & TileEntityObservatory.KEY_LEFT) != 0) this.azimuth -= step;
		if((mask & TileEntityObservatory.KEY_RIGHT) != 0) this.azimuth += step;

		if((mask & TileEntityObservatory.KEY_UP) != 0) this.elevation += step;
		if((mask & TileEntityObservatory.KEY_DOWN) != 0) this.elevation -= step;

		if((mask & TileEntityObservatory.KEY_ZOOM_IN) != 0) this.zoom *= 1.05F;
		if((mask & TileEntityObservatory.KEY_ZOOM_OUT) != 0) this.zoom /= 1.05F;

		this.azimuth %= 360F;
		if(this.azimuth < 0F) this.azimuth += 360F;
		this.elevation = MathHelper.wrapAngleTo180_float(this.elevation);
		this.zoom = MathHelper.clamp_float(this.zoom, 1F, 1000F);

		if(this.azimuth != oldAzimuth || this.elevation != oldElevation || this.zoom != oldZoom) {
			this.markDirty();
		}
	}

	protected void updateScan() {
		if(this.scanResultTime > 0 && --this.scanResultTime == 0) {
			this.scanResult = TileEntityObservatory.SCAN_RESULT_NONE;
		}

		if(this.scanPhase == TileEntityObservatory.SCAN_PHASE_NONE) return;

		if(!this.signal) return;

		this.markDirty();

		this.scanProgress++;

		if(this.scanPhase == TileEntityObservatory.SCAN_PHASE_SEARCHING) {
			if(this.scanProgress >= TileEntityObservatory.SEARCH_DURATION) {
				if(this.scanBody != null) {
					this.scanPhase = TileEntityObservatory.SCAN_PHASE_FETCHING;
					this.scanProgress = 0;
					this.playConsoleSound(NTMSounds.OBSERVATORY_SCAN_FOUND);
					this.markDirty();
				} else {
					this.playConsoleSound(NTMSounds.OBSERVATORY_SCAN_FAIL);
					this.endScan(TileEntityObservatory.SCAN_RESULT_FAIL);
				}
			}
		} else if(this.scanPhase == TileEntityObservatory.SCAN_PHASE_FETCHING) {
			if(this.scanProgress >= TileEntityObservatory.FETCH_DURATION) {
				// a scan restored from NBT whose body id no longer resolves
				if(this.scanBody == null || !PlanetaryData.isEmptyFlash(slots[SLOT_FLASH])) {
					this.playConsoleSound(NTMSounds.OBSERVATORY_SCAN_FAIL);
					this.endScan(TileEntityObservatory.SCAN_RESULT_FAIL);
					return;
				}
				PlanetaryData.makeScan(slots[SLOT_FLASH], this.scanBody);
				this.updateFlash();
				this.markDirty();
				this.playConsoleSound(NTMSounds.OBSERVATORY_SCAN_SUCCESS);
				this.endScan(TileEntityObservatory.SCAN_RESULT_SUCCESS);
			}
		}
	}

	private void playConsoleSound(String sound) {
		this.worldObj.playSoundEffect(this.xCoord + 0.5D, this.yCoord + 1D, this.zCoord + 0.5D, sound, 1F, 1F);
	}

	protected void startScan(String bodyId) {
		if(this.scanPhase != TileEntityObservatory.SCAN_PHASE_NONE) return;
		if(!this.signal) return;
		if(!PlanetaryData.isEmptyFlash(slots[SLOT_FLASH])) return;

		if(bodyId.startsWith("star:")) bodyId = bodyId.substring("star:".length());
		else if(bodyId.startsWith("body:")) bodyId = bodyId.substring("body:".length());

		CelestialBody hubble = CelestialRegistry.byId(this.hubbleBody);
		CelestialBody body = CelestialRegistry.byId(bodyId);

		if(!isValidTarget(hubble, body)) body = null;

		this.scanBody = body;
		this.scanPhase = TileEntityObservatory.SCAN_PHASE_SEARCHING;
		this.scanProgress = 0;
		this.scanResult = TileEntityObservatory.SCAN_RESULT_NONE;
		this.playConsoleSound("hbm:block.sonarPing");
		this.markDirty();
	}

	/** Planets and moons of the Hubble's system, its star, and the star of the other system. */
	private static boolean isValidTarget(CelestialBody hubble, CelestialBody body) {
		if(hubble == null || body == null || body.isStandalone()) return false;
		if(body.getStar() == hubble.getStar()) return true;

		CelestialBody other = SolarSystem.getOtherStar(hubble.getStar());
		return other != null && body == other;
	}

	protected void endScan(byte result) {
		this.scanPhase = TileEntityObservatory.SCAN_PHASE_NONE;
		this.scanResult = result;
		this.scanResultTime = TileEntityObservatory.SCAN_RESULT_TIME;
		this.markDirty();
	}

	public void insert(EntityPlayer player, int slot) {
		if(slots[slot] != null) return;

		ItemStack held = player.getHeldItem();
		if(held == null) return;
		if(slot == SLOT_FLASH && !PlanetaryData.isEmptyFlash(held)) return;
		if(slot == SLOT_CHIP && !(held.getItem() instanceof ItemSatChip)) return;

		slots[slot] = held.splitStack(1);
		if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);

		this.worldObj.playSoundEffect(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D, "hbm:block.driveInsert", 1F, 1F);

		this.markDirty();
		if(slot == SLOT_FLASH) this.updateFlash();
	}

	public void extract(EntityPlayer player) {
		// a running scan holds the flash, so the chip comes out instead
		int slot = slots[SLOT_FLASH] != null && this.scanPhase == TileEntityObservatory.SCAN_PHASE_NONE ? SLOT_FLASH : SLOT_CHIP;
		if(slots[slot] == null) return;

		ItemStack stack = slots[slot];
		slots[slot] = null;

		player.inventory.setInventorySlotContents(player.inventory.currentItem, stack);

		this.worldObj.playSoundEffect(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D, "hbm:block.driveEject", 1F, 1F);

		this.markDirty();
		if(slot == SLOT_FLASH) this.updateFlash();
	}

	private void updateFlash() {
		ItemStack flash = slots[SLOT_FLASH];
		CelestialBody body = PlanetaryData.getBody(flash);

		this.flashBody = body != null ? body.id : "";
		this.flashState = body != null ? (byte) 2 : PlanetaryData.isEmptyFlash(flash) ? (byte) 1 : (byte) 0;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			this.prevAzimuth = this.azimuth;
			this.prevElevation = this.elevation;
			this.prevZoom = this.zoom;

			if(this.turnProgress > 0) {
				float delta = MathHelper.wrapAngleTo180_float(this.targetAzimuth - this.azimuth);
				this.azimuth += delta / this.turnProgress;
				this.azimuth %= 360F;
				if(this.azimuth < 0F) this.azimuth += 360F;

				float deltaElevation = MathHelper.wrapAngleTo180_float(this.targetElevation - this.elevation);
				this.elevation += deltaElevation / this.turnProgress;
				this.elevation = MathHelper.wrapAngleTo180_float(this.elevation);
				this.zoom += (this.targetZoom - this.zoom) / this.turnProgress;

				this.turnProgress--;
			}

			if(this.scanPhase == TileEntityObservatory.SCAN_PHASE_FETCHING && this.signal) {
				if(this.audioFetching == null) {
					this.audioFetching = MainRegistry.proxy.getLoopedSound(NTMSounds.OBSERVATORY_SCAN_FETCHING,
							(float) (this.xCoord + 0.5D),
							this.yCoord + 1,
							(float) (this.zCoord + 0.5D),
							1F, 10F, 1F);
					this.audioFetching.startSound();
				}
				this.audioFetching.keepAlive();
			} else if(this.audioFetching != null) {
				this.audioFetching.stopSound();
				this.audioFetching = null;
			}
			return;
		}

		long now = worldObj.getTotalWorldTime();
		this.updateViewing(now);
		this.updateDish();
		this.updateControl();
		this.updateScan();

		if(++tick % 5 == 0) {
			this.hasChip = slots[SLOT_CHIP] != null;
			this.updateFlash();
		}

		// every tick like the observatory: the client interpolates each update over 3 ticks
		this.networkPackNT(64);
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		long now = worldObj.getTotalWorldTime();
		String name = player.getCommandSenderName();

		if(data.getBoolean("keepAlive")) {
			this.viewers.put(name, now);
		}

		if(data.hasKey("close")) {
			this.viewers.remove(name);
			this.controlMask = 0;
		}

		if(this.viewers.containsKey(name)) {
			if(data.hasKey("keys")) {
				this.controlMask = data.getInteger("keys");
				this.controlTime = now;
			}

			if(data.hasKey("exposure")) {
				this.exposure = MathHelper.clamp_float(data.getFloat("exposure"), 0F, 8F);
				this.markDirty();
			}

			if(data.hasKey("photo")) {
				this.photo = data.getBoolean("photo");
				if(this.photo) {
					this.frozenCelestialTicks = data.getDouble("frozenCelestialTicks");
					this.frozenTotalWorldTicks = data.getDouble("frozenTotalWorldTicks");
					this.frozenWorldTicks = data.getDouble("frozenWorldTicks");
				}
				this.markDirty();
			}
		}

		if(data.hasKey("scanStart")) {
			this.startScan(data.getString("scanStart"));
		}
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return null;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIScreenHubble(this);
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return player.getDistanceSq(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D) < 16D * 16D;
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack itemStack) {
		if(slot == SLOT_FLASH) return PlanetaryData.isEmptyFlash(itemStack);
		if(slot == SLOT_CHIP) return itemStack != null && itemStack.getItem() instanceof ItemSatChip;
		return false;
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack itemStack, int side) {
		if(slot == SLOT_CHIP) return true;
		return this.scanPhase == TileEntityObservatory.SCAN_PHASE_NONE;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeFloat(this.azimuth);
		buf.writeFloat(this.elevation);
		buf.writeFloat(this.zoom);
		buf.writeFloat(this.exposure);
		buf.writeBoolean(this.photo);
		buf.writeDouble(this.frozenCelestialTicks);
		buf.writeDouble(this.frozenTotalWorldTicks);
		buf.writeDouble(this.frozenWorldTicks);
		buf.writeByte(this.scanPhase);
		buf.writeInt(this.scanProgress);
		buf.writeByte(this.scanResult);
		buf.writeBoolean(this.viewing);
		buf.writeBoolean(this.signal);
		BufferUtil.writeString(buf, this.hubbleBody);
		buf.writeByte(this.flashState);
		BufferUtil.writeString(buf, this.flashBody);
		buf.writeBoolean(this.hasChip);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.targetAzimuth = buf.readFloat();
		this.targetElevation = buf.readFloat();
		this.targetZoom = buf.readFloat();
		this.exposure = buf.readFloat();
		this.photo = buf.readBoolean();
		this.frozenCelestialTicks = buf.readDouble();
		this.frozenTotalWorldTicks = buf.readDouble();
		this.frozenWorldTicks = buf.readDouble();
		this.scanPhase = buf.readByte();
		this.scanProgress = buf.readInt();
		this.scanResult = buf.readByte();
		this.viewing = buf.readBoolean();
		this.signal = buf.readBoolean();
		this.hubbleBody = BufferUtil.readString(buf);
		this.flashState = buf.readByte();
		this.flashBody = BufferUtil.readString(buf);
		this.hasChip = buf.readBoolean();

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
		float delta = MathHelper.wrapAngleTo180_float(this.elevation - this.prevElevation);

		return MathHelper.wrapAngleTo180_float(this.prevElevation + delta * partialTicks);
	}

	@SideOnly(Side.CLIENT)
	public float getInterpZoom(float partialTicks) {
		return this.prevZoom + (this.zoom - this.prevZoom) * partialTicks;
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		this.azimuth = nbt.getFloat("azimuth");
		this.elevation = MathHelper.wrapAngleTo180_float(nbt.getFloat("elevation"));
		this.zoom = nbt.getFloat("zoom");
		this.exposure = MathHelper.clamp_float(nbt.getFloat("exposure"), 0F, 8F);
		this.photo = nbt.getBoolean("photo");
		this.frozenCelestialTicks = nbt.getDouble("frozenCelestialTicks");
		this.frozenTotalWorldTicks = nbt.getDouble("frozenTotalWorldTicks");
		this.frozenWorldTicks = nbt.getDouble("frozenWorldTicks");
		this.scanPhase = nbt.getByte("scanPhase");
		this.scanProgress = nbt.getInteger("scanProgress");
		String bodyId = nbt.getString("scanBody");
		this.scanBody = bodyId.isEmpty() ? null : CelestialRegistry.byId(bodyId);
		this.hasDish = nbt.getBoolean("hasDish");
		this.dishX = nbt.getInteger("dishX");
		this.dishY = nbt.getInteger("dishY");
		this.dishZ = nbt.getInteger("dishZ");
		this.updateFlash();
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setFloat("azimuth", this.azimuth);
		nbt.setFloat("elevation", this.elevation);
		nbt.setFloat("zoom", this.zoom);
		nbt.setFloat("exposure", this.exposure);
		nbt.setBoolean("photo", this.photo);
		nbt.setDouble("frozenCelestialTicks", this.frozenCelestialTicks);
		nbt.setDouble("frozenTotalWorldTicks", this.frozenTotalWorldTicks);
		nbt.setDouble("frozenWorldTicks", this.frozenWorldTicks);
		nbt.setByte("scanPhase", this.scanPhase);
		nbt.setInteger("scanProgress", this.scanProgress);
		nbt.setString("scanBody", this.scanBody != null ? this.scanBody.id : "");
		nbt.setBoolean("hasDish", this.hasDish);
		nbt.setInteger("dishX", this.dishX);
		nbt.setInteger("dishY", this.dishY);
		nbt.setInteger("dishZ", this.dishZ);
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
	}

	private void stopAudio() {
		if(this.audioFetching != null) {
			this.audioFetching.stopSound();
			this.audioFetching = null;
		}
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(xCoord - 1, yCoord, zCoord - 1, xCoord + 3, yCoord + 3, zCoord + 2);
		}
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
