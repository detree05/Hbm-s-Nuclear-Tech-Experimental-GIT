package com.hbm.tileentity.machine;

import java.util.Arrays;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.handler.threading.ServerTasks;
import com.hbm.inventory.container.ContainerMachineSpaceElevator;
import com.hbm.inventory.gui.GUIMachineSpaceElevator;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.items.ModItems;
import com.hbm.lib.Library;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.saveddata.SpaceElevatorSavedData;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.AchievementHandler;
import com.hbm.util.AstronomyUtil;
import com.hbm.util.BufferUtil;
import com.hbm.util.InventoryUtil;

import api.hbm.energymk2.IBatteryItem;
import api.hbm.energymk2.IEnergyReceiverMK2;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StringUtils;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityMachineSpaceElevator extends TileEntityMachineBase implements IEnergyReceiverMK2, IGUIProvider, IControlReceiver {

	private static final long MAX_POWER = 100_000_000L;
	private static final long SHOT_BASE = 100_000L;
	private static final long SHOT_SCALE = 3_400L;
	private static final int FLIGHT = 80;
	public static final int FALL_TICKS = 30;
	public static final double LAUNCH_SPEED = 2.5D;
	public static final int LAUNCH_TICKS = (int) (FALL_TICKS / LAUNCH_SPEED);

	public long power = 0;
	private long shotCost = 0;
	public int flight = -1;
	public int arriveIn = -1;
	private boolean lastSent = false;
	public String name = "Space Elevator";

	public ItemStack[] capsuleItems = new ItemStack[16];

	protected ModulePortManPower modulePowerPorts;

	public TileEntityMachineSpaceElevator() {
		super(33);

		modulePowerPorts = new ModulePortManPower(this).onlyInput();
	}

	@Override
	public String getName() {
		return "container.spaceElevator";
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(slot < 16) return true;
		if(slot < 32) return false;
		return slot == 32 && stack != null && (stack.getItem() instanceof IBatteryItem || stack.getItem() == ModItems.battery_creative);
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31 };
	}

	@Override
	public boolean canInsertItem(int slot, ItemStack stack, int side) {
		return slot < 16;
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		return slot >= 16 && slot < 32;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			spawnTrail();
			return;
		}

		modulePowerPorts.update(getPorts());

		power = Library.chargeTEFromItems(slots, 32, power, MAX_POWER);

		int dim = worldObj.provider.dimensionId;
		shotCost = shotCost(currentCargoMass(), escapeVelocity(dim));

		if(arriveIn > 0) {
			arriveIn--;
			if(arriveIn == 0) {
				worldObj.playSoundEffect(xCoord + 0.5, yCoord + 50, zCoord + 0.5, NTMSounds.SPACE_ELEVATOR_ARRIVE, 10F, 0.6F);
				arriveIn = -1;
			}
		}

		if(flight == -1 && !isSendEmpty() && power >= shotCost) {
			ServerTasks.add(this::tryLaunch);
		} else if(flight >= 0 && flight < FLIGHT) {
			flight++;
		} else if(flight >= FLIGHT) {
			ServerTasks.add(this::tryDeliver);
		}

		networkPackNT(150);
	}

	@SideOnly(Side.CLIENT)
	private void spawnTrail() {
		double y = -1;
		double prevY = -1;

		if(flight >= 0 && flight <= LAUNCH_TICKS) {
			y = capsuleY(flight * LAUNCH_SPEED);
			prevY = capsuleY(Math.max(flight - 1, 0) * LAUNCH_SPEED);
		}

		if(arriveIn >= 0 && arriveIn <= FALL_TICKS) {
			y = capsuleY(arriveIn);
			prevY = capsuleY(arriveIn + 1);
		}

		if(y <= 50) return;

		int puffs = Math.max(3, (int) Math.ceil(Math.abs(y - prevY) / 6.0D));
		for(int i = 1; i <= puffs; i++) {
			double trailY = prevY + (y - prevY) * (i / (puffs + 1.0D));

			NBTTagCompound data = new NBTTagCompound();
			data.setDouble("posX", xCoord + 0.5D);
			data.setDouble("posY", yCoord + trailY);
			data.setDouble("posZ", zCoord + 0.5D);
			data.setString("type", "launchSmoke");
			data.setDouble("moX", (worldObj.rand.nextDouble() - 0.5D) * 0.2D);
			data.setDouble("moY", 0);
			data.setDouble("moZ", (worldObj.rand.nextDouble() - 0.5D) * 0.2D);

			MainRegistry.proxy.effectNT(data);
		}
	}

	private void tryLaunch() {
		// partner access runs on the Server thread
		if(flight != -1) return;
		if(getElevator(new int[] { worldObj.provider.dimensionId, xCoord, yCoord, zCoord }) != this) return;

		int[] partnerPos = SpaceElevatorSavedData.get().getPartner(worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
		TileEntityMachineSpaceElevator partner = getElevator(partnerPos);

		if(partner == null || partner.flight >= 0 || checkRoute(worldObj.provider.dimensionId, xCoord, zCoord, partnerPos[0], partnerPos[1], partnerPos[3]) != null || isSendEmpty() || power < shotCost || !fits(partner) || (lastSent && partner.readyToSend(this))) return;

		launch(partner);
	}

	private void launch(TileEntityMachineSpaceElevator partner) {
		power -= shotCost;

		for(int i = 0; i < 16; i++) {
			capsuleItems[i] = slots[i];
			slots[i] = null;
		}

		flight = 0;
		lastSent = true;

		partner.lastSent = false;
		partner.arriveIn = FLIGHT;

		markDirty();
		partner.markDirty();

		AchievementHandler.triggerNear(worldObj, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, 64, MainRegistry.achSpaceElevator);

		worldObj.playSoundEffect(xCoord + 0.5, yCoord + 50, zCoord + 0.5, NTMSounds.GUN_COIL_FIRE, 4F, 0.4F + worldObj.rand.nextFloat() * 0.2F);
		worldObj.playSoundEffect(xCoord + 0.5, yCoord + 50, zCoord + 0.5, NTMSounds.GUN_SPINLAUNCHER_FIRE, 4F, 0.9F + worldObj.rand.nextFloat() * 0.3F);
	}

	private void tryDeliver() {
		if(flight < FLIGHT) return;
		if(getElevator(new int[] { worldObj.provider.dimensionId, xCoord, yCoord, zCoord }) != this) return;

		int[] partnerPos = SpaceElevatorSavedData.get().getPartner(worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
		TileEntityMachineSpaceElevator partner = getElevator(partnerPos);

		TileEntityMachineSpaceElevator target = partner;
		if(target == null && partnerPos != null) {
			World world = DimensionManager.getWorld(partnerPos[0]);
			if(world == null || !world.getChunkProvider().chunkExists(partnerPos[1] >> 4, partnerPos[3] >> 4)) return;
			SpaceElevatorSavedData.get().unlink(worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
		}

		if(target == null) target = this;

		if(deliver(target)) flight = -1;
		markDirty();
	}

	private boolean isSendEmpty() {
		for(int i = 0; i < 16; i++) {
			if(slots[i] != null) return false;
		}
		return true;
	}

	private double currentCargoMass() {
		double mass = 0;

		for(int i = 0; i < 16; i++) {
			if(slots[i] != null) mass += slots[i].stackSize;
		}

		return mass;
	}

	private boolean readyToSend(TileEntityMachineSpaceElevator to) {
		if(isSendEmpty()) return false;
		if(power < shotCost) return false;
		return fits(to);
	}

	private boolean fits(TileEntityMachineSpaceElevator target) {
		return InventoryUtil.doesArrayHaveSpace(target.slots, 16, 31, Arrays.copyOf(slots, 16));
	}

	private boolean deliver(TileEntityMachineSpaceElevator target) {
		boolean empty = true;

		for(int i = 0; i < capsuleItems.length; i++) {
			ItemStack item = capsuleItems[i];

			if(item == null || item.stackSize <= 0) {
				capsuleItems[i] = null;
				continue;
			}

			capsuleItems[i] = InventoryUtil.tryAddItemToInventory(target.slots, 16, 31, item);
			if(capsuleItems[i] != null) empty = false;
		}

		target.markDirty();
		return empty;
	}

	private static TileEntityMachineSpaceElevator getElevator(int[] pos) {
		if(pos == null) return null;

		World world = DimensionManager.getWorld(pos[0]);
		if(world == null) return null;
		if(!world.getChunkProvider().chunkExists(pos[1] >> 4, pos[3] >> 4)) return null;

		TileEntity tile = world.getTileEntity(pos[1], pos[2], pos[3]);
		return tile instanceof TileEntityMachineSpaceElevator ? (TileEntityMachineSpaceElevator) tile : null;
	}

	public static CelestialBody resolveBody(int dim, int x, int z) {
		if(dim == SpaceConfig.orbitDimension) {
			OrbitalStation station = OrbitalStation.getStationFromPosition(x, z);
			return station != null ? station.orbiting : null;
		}

		CelestialBody body = CelestialRegistry.getBody(dim);
		return body != null && !body.isStandalone() ? body : null;
	}

	private static final class Place {
		final String key;
		final CelestialBody body;
		final boolean warping;

		Place(String key, CelestialBody body, boolean warping) {
			this.key = key;
			this.body = body;
			this.warping = warping;
		}
	}

	private static Place getPlace(int dim, int x, int z) {
		CelestialBody body = resolveBody(dim, x, z);
		if(body == null) return null;

		if(dim == SpaceConfig.orbitDimension) {
			OrbitalStation station = OrbitalStation.getStationFromPosition(x, z);
			return new Place("orbit:" + station.dX + ":" + station.dZ, body, station.isWarping());
		}

		return new Place("dim:" + dim, body, false);
	}

	private static String checkRoute(int dimA, int xA, int zA, int dimB, int xB, int zB) {
		Place a = getPlace(dimA, xA, zA);
		Place b = getPlace(dimB, xB, zB);

		if(a == null || b == null) return "item.space_elevator_linker.bad_place";
		if(a.key.equals(b.key)) return "item.space_elevator_linker.same_place";
		if(a.body.getStar() != b.body.getStar() || a.warping || b.warping) return "item.space_elevator_linker.other_system";

		return null;
	}

	public static double capsuleY(double t) {
		return 42.5 + 0.35 * t * t;
	}

	@Override
	public double getUseRange() {
		return 50D;
	}

	private static double escapeVelocity(int dim) {
		if(dim == SpaceConfig.orbitDimension) return 0;

		CelestialBody body = resolveBody(dim, 0, 0);
		if(body == null) return 0;

		double radius = body.radiusKm * 1000.0D;
		if(radius <= 0) return 0;

		return Math.sqrt(2.0D * AstronomyUtil.GRAVITATIONAL_CONSTANT * body.massKg / radius);
	}

	private static long shotCost(double mass, double v) {
		double ratio = v / 1000.0D;
		return Math.min(MAX_POWER, SHOT_BASE + Math.round(SHOT_SCALE * mass * ratio * ratio));
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeLong(power);
		buf.writeInt(flight);
		buf.writeInt(arriveIn);
		BufferUtil.writeString(buf, name);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		power = buf.readLong();
		flight = buf.readInt();
		arriveIn = buf.readInt();
		name = BufferUtil.readString(buf);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		power = nbt.getLong("power");

		for(int i = 0; i < 16; i++) capsuleItems[i] = null;
		NBTTagList list = nbt.getTagList("capsuleItems", 10);
		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			int slot = tag.getByte("slot");
			if(slot >= 0 && slot < 16) capsuleItems[slot] = ItemStack.loadItemStackFromNBT(tag);
		}

		flight = nbt.getInteger("flight");
		arriveIn = nbt.getInteger("arriveIn");
		lastSent = nbt.getBoolean("lastSent");
		name = nbt.getString("name");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);

		nbt.setLong("power", power);

		NBTTagList list = new NBTTagList();
		for(int i = 0; i < 16; i++) {
			if(capsuleItems[i] != null) {
				NBTTagCompound tag = new NBTTagCompound();
				tag.setByte("slot", (byte) i);
				capsuleItems[i].writeToNBT(tag);
				list.appendTag(tag);
			}
		}
		nbt.setTag("capsuleItems", list);

		nbt.setInteger("flight", flight);
		nbt.setInteger("arriveIn", arriveIn);
		nbt.setBoolean("lastSent", lastSent);
		nbt.setString("name", name);
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.modulePowerPorts.destroy();
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.modulePowerPorts.destroy();
	}

	@Override
	public void setPower(long power) {
		this.power = power;
	}

	@Override
	public long getPower() {
		return power;
	}

	@Override
	public long getMaxPower() {
		return MAX_POWER;
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerMachineSpaceElevator(player.inventory, this);
	}

	@Override
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIMachineSpaceElevator(player.inventory, this);
	}

	protected PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			cachedPorts = new PortDef[] {
				PortDef.make(xCoord + 12, yCoord, zCoord - 1, ForgeDirection.EAST),
				PortDef.make(xCoord + 12, yCoord, zCoord, ForgeDirection.EAST),
				PortDef.make(xCoord + 12, yCoord, zCoord + 1, ForgeDirection.EAST),
				PortDef.make(xCoord - 12, yCoord, zCoord - 1, ForgeDirection.WEST),
				PortDef.make(xCoord - 12, yCoord, zCoord, ForgeDirection.WEST),
				PortDef.make(xCoord - 12, yCoord, zCoord + 1, ForgeDirection.WEST),
				PortDef.make(xCoord - 1, yCoord, zCoord + 12, ForgeDirection.SOUTH),
				PortDef.make(xCoord, yCoord, zCoord + 12, ForgeDirection.SOUTH),
				PortDef.make(xCoord + 1, yCoord, zCoord + 12, ForgeDirection.SOUTH),
				PortDef.make(xCoord - 1, yCoord, zCoord - 12, ForgeDirection.NORTH),
				PortDef.make(xCoord, yCoord, zCoord - 12, ForgeDirection.NORTH),
				PortDef.make(xCoord + 1, yCoord, zCoord - 12, ForgeDirection.NORTH)
			};
		}
		return cachedPorts;
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return this.isUseableByPlayer(player);
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data.hasKey("name")) {
			String newName = StringUtils.stripControlCodes(data.getString("name")).trim();
			if(newName.length() > 32) newName = newName.substring(0, 32);
			if(!newName.isEmpty()) {
				this.name = newName;
				this.markDirty();
				SpaceElevatorSavedData.get().setName(worldObj.provider.dimensionId, xCoord, yCoord, zCoord, name);
			}
		}

		if(data.hasKey("unlink")) {
			SpaceElevatorSavedData.get().unlink(worldObj.provider.dimensionId, xCoord, yCoord, zCoord);
			chat(player, EnumChatFormatting.YELLOW, "item.space_elevator_linker.unlinked");
		}

		if(data.hasKey("link")) {
			int[] target = data.getIntArray("link");
			if(target.length != 4) return;

			SpaceElevatorSavedData savedData = SpaceElevatorSavedData.get();
			if(savedData.getName(target[0], target[1], target[2], target[3]) == null) {
				chat(player, EnumChatFormatting.RED, "item.space_elevator_linker.missing");
				return;
			}

			int dim = worldObj.provider.dimensionId;
			String route = checkRoute(dim, xCoord, zCoord, target[0], target[1], target[3]);

			if(route != null) {
				chat(player, EnumChatFormatting.RED, route);
				return;
			}

			savedData.link(new int[] { dim, xCoord, yCoord, zCoord }, target);
			chat(player, EnumChatFormatting.GREEN, "item.space_elevator_linker.linked");
		}
	}

	public static void chat(EntityPlayer player, EnumChatFormatting color, String key) {
		player.addChatComponentMessage(new ChatComponentTranslation(key).setChatStyle(new ChatStyle().setColor(color)));
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		return AxisAlignedBB.getBoundingBox(xCoord - 12, yCoord, zCoord - 12, xCoord + 13, yCoord + 330, zCoord + 13);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
