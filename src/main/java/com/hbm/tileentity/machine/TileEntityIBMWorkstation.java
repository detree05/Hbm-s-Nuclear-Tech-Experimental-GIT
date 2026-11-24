package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.gui.GUIScreenIBMWorkstation;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.util.BufferUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

public class TileEntityIBMWorkstation extends TileEntityLoadedBase implements IGUIProvider, IControlReceiver {

	public static final int COPY_TIME = 300;
	private static final int[] HDD_LENGTHS = {28, 12, 26, 20, 25, 18, 15};

	public ItemStack[] dock = new ItemStack[2];
	public int op = 0;
	public int progress = 0;
	public int resultCode = 0;
	public List<String> resultBodies = new ArrayList<String>();
	private long lastPing;
	public boolean powered;
	private int hddTimer;
	private int hddVariant;
	private int bootClicks;
	private AudioWrapper audio;

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			if(this.powered) {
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

		if(!this.powered && this.isActive()) {
			this.bootClicks = 2 + worldObj.rand.nextInt(2);
		}

		if(op != 0) {
			progress++;

			if(progress >= COPY_TIME) {
				this.finishCopy();
				this.op = 0;
				this.progress = 0;
				this.markDirty();
			}
		}

		if(op != 0 || bootClicks > 0) {
			if(hddTimer > 0) hddTimer--;

			if(hddTimer <= 0) {
				int variant;
				do {
					variant = 1 + worldObj.rand.nextInt(7);
				} while(variant == hddVariant);
				hddVariant = variant;
				worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.workstationHdd" + variant, 0.8F, 1.0F);
				hddTimer = HDD_LENGTHS[variant - 1];
				if(op == 0) bootClicks--;
			}
		} else {
			hddTimer = 0;
			hddVariant = 0;
		}

		this.powered = this.isActive();
		if(!this.powered) this.bootClicks = 0;

		this.networkPackNT(16);
	}

	private boolean isActive() {
		return this.op != 0 || worldObj.getTotalWorldTime() - this.lastPing < 40;
	}

	private void finishCopy() {
		this.resultCode = 2;
		this.resultBodies = new ArrayList<String>();

		if(op == 1) {
			ItemStack flash = this.getFlash();
			ItemStack disk = this.getDisk();

			if(flash != null && disk != null) {
				this.resultBodies = PlanetaryData.writeFlashToDisk(flash, disk, worldObj.rand);
				this.resultCode = 1;
			}
		} else if(dock[0] != null && dock[1] != null) {
			int from = op == 2 ? 0 : 1;
			this.resultBodies = PlanetaryData.copyDisk(dock[from], dock[1 - from]);
			this.resultCode = 1;
		}
	}

	/** Only called with a held stack that passes {@link PlanetaryData#isDisk} or {@link PlanetaryData#isPlanetFlash}. */
	public void insert(EntityPlayer player) {
		if(op != 0) return;

		ItemStack held = player.getHeldItem();
		if(PlanetaryData.isPlanetFlash(held) && this.getFlash() != null) return;

		int slot = dock[0] == null ? 0 : dock[1] == null ? 1 : -1;
		if(slot < 0) return;

		dock[slot] = held.splitStack(1);
		if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.workstationInsert", 1F, 1F);

		this.markDirty();
	}

	public void extractLast(EntityPlayer player) {
		if(op != 0) return;

		int slot = dock[1] != null ? 1 : dock[0] != null ? 0 : -1;
		if(slot < 0) return;

		ItemStack stack = dock[slot];
		dock[slot] = null;

		if(player.getHeldItem() == null) {
			player.inventory.setInventorySlotContents(player.inventory.currentItem, stack);
		} else if(!player.inventory.addItemStackToInventory(stack)) {
			player.dropPlayerItemWithRandomChoice(stack, false);
		}

		worldObj.playSoundEffect(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D, "hbm:block.workstationEject", 1F, 1F);

		this.markDirty();
	}

	public String getStartError(int op) {
		if(this.op != 0) return "ibm.workstation.err.busy";

		if(op == 1) {
			ItemStack flash = this.getFlash();

			if(this.getDisk() == null) return "ibm.workstation.err.no_disk";
			if(flash == null) return "ibm.workstation.err.no_flash";
			if(PlanetaryData.getStage(flash) != PlanetaryData.STAGE_TRIANGULATION || PlanetaryData.getBody(flash) == null) return "ibm.workstation.err.not_triangulated";
		} else if(!PlanetaryData.isDisk(dock[0]) || !PlanetaryData.isDisk(dock[1])) {
			return "ibm.workstation.err.two_disks";
		}

		return null;
	}

	public ItemStack getFlash() {
		for(ItemStack stack : dock) {
			if(PlanetaryData.isPlanetFlash(stack)) return stack;
		}
		return null;
	}

	public ItemStack getDisk() {
		for(ItemStack stack : dock) {
			if(PlanetaryData.isDisk(stack)) return stack;
		}
		return null;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);

		for(ItemStack stack : dock) BufferUtil.writeItemStack(buf, stack);
		buf.writeInt(this.op);
		buf.writeInt(this.progress);
		buf.writeInt(this.resultCode);
		buf.writeBoolean(this.powered);
		buf.writeInt(this.resultBodies.size());
		for(String id : this.resultBodies) BufferUtil.writeString(buf, id);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);

		for(int i = 0; i < dock.length; i++) dock[i] = BufferUtil.readItemStack(buf);
		this.op = buf.readInt();
		this.progress = buf.readInt();
		this.resultCode = buf.readInt();
		this.powered = buf.readBoolean();

		int count = buf.readInt();
		this.resultBodies = new ArrayList<String>();
		for(int i = 0; i < count; i++) this.resultBodies.add(BufferUtil.readString(buf));
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		for(int i = 0; i < dock.length; i++) dock[i] = nbt.hasKey("dock" + i) ? ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("dock" + i)) : null;
		this.op = nbt.getInteger("op");
		this.progress = nbt.getInteger("progress");
		this.resultCode = nbt.getInteger("resultCode");

		this.resultBodies = new ArrayList<String>();
		NBTTagList list = nbt.getTagList("resultBodies", 8);
		for(int i = 0; i < list.tagCount(); i++) this.resultBodies.add(list.getStringTagAt(i));
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);

		for(int i = 0; i < dock.length; i++) {
			if(dock[i] != null) nbt.setTag("dock" + i, dock[i].writeToNBT(new NBTTagCompound()));
		}
		nbt.setInteger("op", this.op);
		nbt.setInteger("progress", this.progress);
		nbt.setInteger("resultCode", this.resultCode);

		NBTTagList list = new NBTTagList();
		for(String id : this.resultBodies) list.appendTag(new NBTTagString(id));
		nbt.setTag("resultBodies", list);
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		String cmd = data.getString("cmd");

		if("ping".equals(cmd)) {
			this.lastPing = worldObj.getTotalWorldTime();
		}

		if("start".equals(cmd)) {
			int requested = data.getInteger("op");

			if(requested >= 1 && requested <= 3 && this.getStartError(requested) == null) {
				this.op = requested;
				this.progress = 0;
				this.resultCode = 0;
				this.resultBodies.clear();
				this.markDirty();
			}
		}

		if("ack".equals(cmd)) {
			this.resultCode = 0;
			this.resultBodies.clear();
			this.markDirty();
		}
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) < 16D * 16D;
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return null;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIScreenIBMWorkstation(this);
	}

	@Override
	public AudioWrapper createAudioLoop() {
		return MainRegistry.proxy.getLoopedSound("hbm:block.workstationRunning", xCoord, yCoord, zCoord, 0.5F, 10F, 1F);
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

	private AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 2, yCoord + 2, zCoord + 2);
		}
		return bb;
	}
}
