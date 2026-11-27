package com.hbm.tileentity.machine;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerDishController;
import com.hbm.inventory.gui.GUIDishController;
import com.hbm.items.ISatChip;
import com.hbm.items.machine.ItemSatChip;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.saveddata.TriangulationSavedData.Job;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.util.BufferUtil;
import com.hbm.util.Compat;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

public class TileEntityDishController extends TileEntityMachineBase implements IGUIProvider, IControlReceiver {

	public static final int MAX_DISHES = 4;

	public int dishCount;
	public int[][] dishes = new int[MAX_DISHES][3];

	public byte[] dishStatus = new byte[MAX_DISHES];
	public byte jobState;
	public double progress;
	public float hoursBonus;
	public float accuracyBonus;
	public boolean hasChip;
	public String bodyId = "";
	// synced for the renderer, the client has no slot contents without an open GUI
	public String flashBody = "";
	public boolean flashTriangulated;

	private int tick;
	private AudioWrapper audio;

	public TileEntityDishController() {
		super(2);
	}

	@Override
	public String getName() {
		return "container.dishController";
	}

	public boolean linkDish(int x, int y, int z) {
		if(indexOfDish(x, y, z) >= 0) return true;

		// drop stale entries so a broken dish does not permanently occupy a slot
		if(getJob() == null) {
			for(int i = dishCount - 1; i >= 0; i--) {
				// never force-load the dish chunks
				if(!Compat.isPositionLoaded(worldObj, dishes[i][0], dishes[i][2])) continue;

				TileEntity te = worldObj.getTileEntity(dishes[i][0], dishes[i][1], dishes[i][2]);
				if(te instanceof TileEntityWidebandDish && ((TileEntityWidebandDish) te).isLinkedTo(xCoord, yCoord, zCoord)) continue;

				removeDish(i);
			}
		}

		if(dishCount >= MAX_DISHES) return false;

		dishes[dishCount++] = new int[] {x, y, z};
		markDirty();
		return true;
	}

	public void unlinkDish(int x, int y, int z) {
		int index = indexOfDish(x, y, z);
		if(index >= 0) removeDish(index);
	}

	private int indexOfDish(int x, int y, int z) {
		for(int i = 0; i < dishCount; i++) {
			if(dishes[i][0] == x && dishes[i][1] == y && dishes[i][2] == z) return i;
		}
		return -1;
	}

	private void removeDish(int index) {
		for(int i = index; i < dishCount - 1; i++) dishes[i] = dishes[i + 1];
		dishes[--dishCount] = new int[3];
		markDirty();
	}

	public Job getJob() {
		return TriangulationSavedData.get().getJob(key());
	}

	/** Whether a job holds the flash drive; the client only knows the synced job state. */
	public boolean isBusy() {
		return worldObj.isRemote ? jobState != 0 : getJob() != null;
	}

	public boolean hasFlash() {
		return !flashBody.isEmpty();
	}

	public void insert(EntityPlayer player, int slot) {
		if(slots[slot] != null) return;
		if(slot == 0 && isBusy()) return;

		ItemStack held = player.getHeldItem();
		if(held == null) return;
		if(slot == 1 && !(held.getItem() instanceof ItemSatChip)) return;

		slots[slot] = held.splitStack(1);
		if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.driveInsert", 1F, 1F);

		this.markDirty();
		if(slot == 0) this.updateFlash();
	}

	public void extract(EntityPlayer player) {
		// a running job holds the flash, so the chip comes out instead
		int slot = slots[0] != null && !isBusy() ? 0 : 1;
		if(slots[slot] == null) return;

		ItemStack stack = slots[slot];
		slots[slot] = null;

		player.inventory.setInventorySlotContents(player.inventory.currentItem, stack);

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.driveEject", 1F, 1F);

		this.markDirty();
		if(slot == 0) this.updateFlash();
	}

	private void updateJobChip(Job job) {
		int chipFreq = slots[1] == null ? -1 : ISatChip.getFreqS(slots[1]);
		if(job.chipFreq == chipFreq) return;

		job.chipFreq = chipFreq;
		TriangulationSavedData.get().markDirty();
	}

	@SideOnly(Side.CLIENT)
	public String getBodyName() {
		String body = jobState != 0 ? bodyId : flashBody;
		return body.isEmpty() ? I18nUtil.resolveKey("dish_controller.no_flash") : I18nUtil.resolveKey("body." + body);
	}

	private String key() {
		return TriangulationSavedData.key(worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			if(this.jobState == 1) {
				if(this.audio == null) {
					this.audio = this.createAudioLoop();
					this.audio.startSound();
				} else if(!this.audio.isPlaying()) {
					this.audio = this.rebootAudio(this.audio);
				}

				this.audio.keepAlive();
			} else if(this.audio != null) {
				this.audio.stopSound();
				this.audio = null;
			}
			return;
		}

		Job job = getJob();

		if(job != null) updateJobChip(job);

		if(job != null && TriangulationSavedData.isDone(job)) {
			ItemStack flash = slots[0];
			if(PlanetaryData.isPlanetFlash(flash)) {
				float accuracy = 0.05F + worldObj.rand.nextFloat() * 0.10F + (float) (job.accuracyBonusSum / TriangulationSavedData.TOTAL_TICKS);
				PlanetaryData.setTriangulated(flash, Math.min(1F, accuracy));
			}
			TriangulationSavedData.get().removeJob(key());
			markDirty();
		}

		if(++tick % 5 == 0) {
			updateStatus(job);
			networkPackNT(64);
		}

		if(jobState == 1 && worldObj.getTotalWorldTime() % 20 == 0 && worldObj.rand.nextFloat() < 0.05F) {
			worldObj.playSoundEffect(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, "hbm:block.dishControllerServer", 1.0F, 1.0F);
		}
	}

	private void updateStatus(Job job) {
		for(int i = 0; i < MAX_DISHES; i++) {
			if(i >= dishCount) {
				dishStatus[i] = 0;
				continue;
			}

			int x = dishes[i][0];
			int y = dishes[i][1];
			int z = dishes[i][2];

			TileEntity te = Compat.getTileStandard(worldObj, x, y, z);
			int jobIndex = TriangulationSavedData.indexOfDish(job, x, y, z);

			if(te instanceof TileEntityWidebandDish) {
				dishStatus[i] = (byte) ((TileEntityWidebandDish) te).getStatusCode();
			} else if(jobIndex >= 0) {
				dishStatus[i] = job.dishOk[jobIndex] ? (byte) 1 : (byte) 2;
			} else {
				dishStatus[i] = 4;
			}
		}

		updateFlash();

		hasChip = slots[1] != null;

		if(job == null || TriangulationSavedData.isDone(job)) {
			jobState = 0;
		} else if(TriangulationSavedData.isRunning(job)) {
			jobState = 1;
		} else {
			jobState = 2;
		}

		progress = job == null ? 0 : job.progress;
		hoursBonus = job == null ? 0F : job.hoursBonus;
		accuracyBonus = job == null ? 0F : job.accuracyBonus;
		bodyId = job == null ? "" : job.body;
	}

	private void updateFlash() {
		CelestialBody flashCelestial = PlanetaryData.getBody(slots[0]);
		flashBody = flashCelestial != null ? flashCelestial.id : "";
		flashTriangulated = flashCelestial != null && PlanetaryData.getStage(slots[0]) == PlanetaryData.STAGE_TRIANGULATION;
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack itemStack) {
		if(slot == 0) return PlanetaryData.isPlanetFlash(itemStack);
		if(slot == 1) return itemStack != null && itemStack.getItem() instanceof ItemSatChip;
		return false;
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack itemStack, int side) {
		if(slot == 1) return true;
		return !isBusy();
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data.getBoolean("start")) {
			tryStart();
		}

		if(data.getBoolean("cancel") && getJob() != null) {
			TriangulationSavedData.get().removeJob(key());
		}
	}

	private void tryStart() {
		if(getJob() != null) return;

		ItemStack flash = slots[0];
		CelestialBody body = PlanetaryData.getBody(flash);

		if(!canStart(flash, body)) return;

		TriangulationSavedData.get().startJob(key(), body.id, dishes);
	}

	private boolean canStart(ItemStack flash, CelestialBody body) {
		if(body == null) return false;

		if(PlanetaryData.getStage(flash) != PlanetaryData.STAGE_SCAN) return false;

		CelestialBody worldBody = CelestialRegistry.getBody(worldObj);
		if(worldBody == null) return false;

		// Stars may be triangulated from any body, planets still need a shared system and a different body
		if(!PlanetaryData.isStar(body)) {
			if(body == worldBody) return false;
			if(body.getStar() != worldBody.getStar()) return false;
		}
		if(dishCount != MAX_DISHES) return false;

		double cx = 0;
		double cz = 0;
		for(int i = 0; i < MAX_DISHES; i++) {
			cx += dishes[i][0];
			cz += dishes[i][2];
		}
		cx /= MAX_DISHES;
		cz /= MAX_DISHES;

		boolean[] signs = new boolean[MAX_DISHES];
		for(int i = 0; i < MAX_DISHES; i++) {
			double dx = dishes[i][0] - cx;
			double dz = dishes[i][2] - cz;

			if(Math.abs(Math.abs(dx) - 50) > 5 || Math.abs(Math.abs(dz) - 50) > 5) return false;

			int idx = (dx >= 0 ? 2 : 0) + (dz >= 0 ? 1 : 0);
			if(signs[idx]) return false;
			signs[idx] = true;
		}

		for(int i = 0; i < MAX_DISHES; i++) {
			TileEntity te = Compat.getTileStandard(worldObj, dishes[i][0], dishes[i][1], dishes[i][2]);

			if(!(te instanceof TileEntityWidebandDish)) return false;

			TileEntityWidebandDish dish = (TileEntityWidebandDish) te;

			if(!dish.isLinkedTo(xCoord, yCoord, zCoord)) return false;

			if(!dish.hasSky()) return false;
			if(dish.getPower() < TileEntityWidebandDish.CONSUMPTION) return false;
		}

		return true;
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return this.isUseableByPlayer(player);
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerDishController(player.inventory, this);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIDishController(player.inventory, this);
	}

	@Override
	public AudioWrapper createAudioLoop() {
		return MainRegistry.proxy.getLoopedSound("hbm:block.dishControllerTriangulating", xCoord, yCoord, zCoord, 1F, 10F, 1F);
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();

		if(this.audio != null) {
			this.audio.stopSound();
			this.audio = null;
		}
	}

	@Override
	public void invalidate() {
		super.invalidate();

		if(this.audio != null) {
			this.audio.stopSound();
			this.audio = null;
		}
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		for(int i = 0; i < MAX_DISHES; i++) buf.writeByte(dishStatus[i]);
		buf.writeByte(jobState);
		buf.writeDouble(progress);
		buf.writeFloat(hoursBonus);
		buf.writeFloat(accuracyBonus);
		buf.writeBoolean(hasChip);
		BufferUtil.writeString(buf, bodyId);
		BufferUtil.writeString(buf, flashBody);
		buf.writeBoolean(flashTriangulated);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		for(int i = 0; i < MAX_DISHES; i++) dishStatus[i] = buf.readByte();
		jobState = buf.readByte();
		progress = buf.readDouble();
		hoursBonus = buf.readFloat();
		accuracyBonus = buf.readFloat();
		hasChip = buf.readBoolean();
		bodyId = BufferUtil.readString(buf);
		flashBody = BufferUtil.readString(buf);
		flashTriangulated = buf.readBoolean();
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		int[] arr = nbt.getIntArray("dishes");
		dishCount = arr.length / 3;
		for(int i = 0; i < dishCount; i++) dishes[i] = new int[] {arr[i * 3], arr[i * 3 + 1], arr[i * 3 + 2]};
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);

		int[] arr = new int[dishCount * 3];
		for(int i = 0; i < dishCount; i++) {
			arr[i * 3] = dishes[i][0];
			arr[i * 3 + 1] = dishes[i][1];
			arr[i * 3 + 2] = dishes[i][2];
		}
		nbt.setIntArray("dishes", arr);
	}

	private AxisAlignedBB bb;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(xCoord - 2, yCoord, zCoord - 2, xCoord + 3, yCoord + 3, zCoord + 3);
		}
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
