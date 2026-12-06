package com.hbm.tileentity.machine;

import java.util.Arrays;

import com.hbm.config.SpaceConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.inventory.container.ContainerMachineSpaceElevator;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.gui.GUIMachineSpaceElevator;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.items.ModItems;
import com.hbm.items.machine.IItemFluidIdentifier;
import com.hbm.lib.Library;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.saveddata.SpaceElevatorSavedData;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.AstronomyUtil;
import com.hbm.util.BufferUtil;
import com.hbm.util.InventoryUtil;

import api.hbm.energymk2.IBatteryItem;
import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardTransceiverMK2;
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

public class TileEntityMachineSpaceElevator extends TileEntityMachineBase implements IEnergyReceiverMK2, IFluidStandardTransceiverMK2, IGUIProvider, IControlReceiver {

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

	public FluidTank[] sendTanks;
	public FluidTank[] recvTanks;
	private FluidTank[] capsuleTanks;
	public ItemStack[] capsuleItems = new ItemStack[8];

	private final FluidTank[] allTanks;

	protected ModulePortManFluidAdaptive moduleFluidPorts;
	protected ModulePortManPower modulePowerPorts;

	public TileEntityMachineSpaceElevator() {
		super(37);

		sendTanks = new FluidTank[4];
		recvTanks = new FluidTank[4];
		capsuleTanks = new FluidTank[4];

		for(int i = 0; i < 4; i++) {
			sendTanks[i] = new FluidTank(Fluids.NONE, 128_000);
			recvTanks[i] = new FluidTank(Fluids.NONE, 128_000);
			capsuleTanks[i] = new FluidTank(Fluids.NONE, 128_000);
		}

		allTanks = new FluidTank[8];
		System.arraycopy(sendTanks, 0, allTanks, 0, 4);
		System.arraycopy(recvTanks, 0, allTanks, 4, 4);

		moduleFluidPorts = new ModulePortManFluidAdaptive(this).setInputTanks(sendTanks).setOutputTanks(recvTanks);
		modulePowerPorts = new ModulePortManPower(this).onlyInput();
	}

	@Override
	public String getName() {
		return "container.spaceElevator";
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(slot <= 7) return true;
		if(slot <= 15) return false;
		if(slot == 16) return stack != null && (stack.getItem() instanceof IBatteryItem || stack.getItem() == ModItems.battery_creative);
		if(slot <= 20) return stack != null && stack.getItem() instanceof IItemFluidIdentifier;
		if(slot <= 24) return true;
		if(slot <= 28) return false;
		return slot <= 32;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] { 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15 };
	}

	@Override
	public boolean canInsertItem(int slot, ItemStack stack, int side) {
		return slot <= 7;
	}

	@Override
	public boolean canExtractItem(int slot, ItemStack stack, int side) {
		return slot >= 8 && slot <= 15;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			spawnTrail();
			return;
		}

		modulePowerPorts.update(getPorts());
		moduleFluidPorts.update(getPorts());

		power = Library.chargeTEFromItems(slots, 16, power, MAX_POWER);

		for(int k = 0; k < 4; k++) {
			sendTanks[k].setType(17 + k, 17 + k, slots);
			sendTanks[k].loadTank(21 + k, 25 + k, slots);
			recvTanks[k].unloadTank(29 + k, 33 + k, slots);
		}

		int dim = worldObj.provider.dimensionId;
		shotCost = shotCost(currentCargoMass(), escapeVelocity(dim));

		if(arriveIn > 0) {
			arriveIn--;
			if(arriveIn == 0) {
				worldObj.playSoundEffect(xCoord + 0.5, yCoord + 50, zCoord + 0.5, NTMSounds.SPACE_ELEVATOR_ARRIVE, 10F, 0.6F);
				arriveIn = -1;
			}
		}

		int[] partnerPos = SpaceElevatorSavedData.get().getPartner(dim, xCoord, yCoord, zCoord);
		TileEntityMachineSpaceElevator partner = getElevator(partnerPos);

		if(flight == -1) {
			idleTick(partnerPos, partner);
		} else {
			flyingTick(partnerPos, partner);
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

	private void idleTick(int[] partnerPos, TileEntityMachineSpaceElevator partner) {
		if(partner == null || partner.flight >= 0 || checkRoute(worldObj.provider.dimensionId, xCoord, zCoord, partnerPos[0], partnerPos[1], partnerPos[3]) != null || isSendEmpty() || power < shotCost || !fits(partner) || (lastSent && partner.readyToSend(this))) return;

		launch(partner);
	}

	private void launch(TileEntityMachineSpaceElevator partner) {
		power -= shotCost;

		for(int i = 0; i < 8; i++) {
			capsuleItems[i] = slots[i];
			slots[i] = null;
		}

		for(int k = 0; k < 4; k++) {
			FluidTank tank = sendTanks[k];
			capsuleTanks[k].setTankType(tank.getTankType());
			capsuleTanks[k].setFill(tank.getFill());
			tank.setFill(0);
		}

		flight = 0;
		lastSent = true;

		partner.lastSent = false;
		partner.arriveIn = FLIGHT;

		markDirty();
		partner.markDirty();

		worldObj.playSoundEffect(xCoord + 0.5, yCoord + 50, zCoord + 0.5, NTMSounds.GUN_COIL_FIRE, 4F, 0.4F + worldObj.rand.nextFloat() * 0.2F);
		worldObj.playSoundEffect(xCoord + 0.5, yCoord + 50, zCoord + 0.5, NTMSounds.GUN_SPINLAUNCHER_FIRE, 4F, 0.9F + worldObj.rand.nextFloat() * 0.3F);
	}

	private void flyingTick(int[] partnerPos, TileEntityMachineSpaceElevator partner) {
		if(flight < FLIGHT) {
			flight++;
			return;
		}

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
		for(int i = 0; i < 8; i++) {
			if(slots[i] != null) return false;
		}
		for(int k = 0; k < 4; k++) {
			if(sendTanks[k].getFill() > 0) return false;
		}
		return true;
	}

	private double currentCargoMass() {
		double mass = 0;

		for(int i = 0; i < 8; i++) {
			if(slots[i] != null) mass += slots[i].stackSize;
		}
		for(int k = 0; k < 4; k++) {
			mass += sendTanks[k].getFill() / 1000.0D;
		}

		return mass;
	}

	private boolean readyToSend(TileEntityMachineSpaceElevator to) {
		if(isSendEmpty()) return false;
		if(power < shotCost) return false;
		return fits(to);
	}

	private boolean fits(TileEntityMachineSpaceElevator target) {
		if(!InventoryUtil.doesArrayHaveSpace(target.slots, 8, 15, Arrays.copyOf(slots, 8))) return false;

		for(int k = 0; k < 4; k++) {
			int fill = sendTanks[k].getFill();
			if(fill <= 0) continue;

			FluidTank dst = target.recvTanks[k];
			if(dst.getFill() > 0 && dst.getTankType() != sendTanks[k].getTankType()) return false;
			if(dst.getMaxFill() - dst.getFill() < fill) return false;
		}

		return true;
	}

	private boolean deliver(TileEntityMachineSpaceElevator target) {
		boolean empty = true;

		for(int i = 0; i < capsuleItems.length; i++) {
			ItemStack item = capsuleItems[i];

			if(item == null || item.stackSize <= 0) {
				capsuleItems[i] = null;
				continue;
			}

			capsuleItems[i] = InventoryUtil.tryAddItemToInventory(target.slots, 8, 15, item);
			if(capsuleItems[i] != null) empty = false;
		}

		for(int k = 0; k < 4; k++) {
			FluidTank source = capsuleTanks[k];
			int remaining = source.getFill();
			if(remaining <= 0) continue;

			FluidTank dst = target.recvTanks[k];
			if(dst.getFill() > 0 && dst.getTankType() != source.getTankType()) {
				empty = false;
				continue;
			}

			if(dst.getFill() == 0) dst.setTankType(source.getTankType());

			int add = Math.min(dst.getMaxFill() - dst.getFill(), remaining);
			dst.setFill(dst.getFill() + add);
			remaining -= add;

			source.setFill(remaining);
			if(remaining > 0) empty = false;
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

		for(int k = 0; k < 4; k++) sendTanks[k].serialize(buf);
		for(int k = 0; k < 4; k++) recvTanks[k].serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		power = buf.readLong();
		flight = buf.readInt();
		arriveIn = buf.readInt();
		name = BufferUtil.readString(buf);

		for(int k = 0; k < 4; k++) sendTanks[k].deserialize(buf);
		for(int k = 0; k < 4; k++) recvTanks[k].deserialize(buf);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		power = nbt.getLong("power");

		for(int k = 0; k < 4; k++) sendTanks[k].readFromNBT(nbt, "s" + k);
		for(int k = 0; k < 4; k++) recvTanks[k].readFromNBT(nbt, "r" + k);
		for(int k = 0; k < 4; k++) capsuleTanks[k].readFromNBT(nbt, "c" + k);

		for(int i = 0; i < 8; i++) capsuleItems[i] = null;
		NBTTagList list = nbt.getTagList("capsuleItems", 10);
		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			int slot = tag.getByte("slot");
			if(slot >= 0 && slot < 8) capsuleItems[slot] = ItemStack.loadItemStackFromNBT(tag);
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

		for(int k = 0; k < 4; k++) sendTanks[k].writeToNBT(nbt, "s" + k);
		for(int k = 0; k < 4; k++) recvTanks[k].writeToNBT(nbt, "r" + k);
		for(int k = 0; k < 4; k++) capsuleTanks[k].writeToNBT(nbt, "c" + k);

		NBTTagList list = new NBTTagList();
		for(int i = 0; i < 8; i++) {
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
		this.moduleFluidPorts.destroy();
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.modulePowerPorts.destroy();
		this.moduleFluidPorts.destroy();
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

	@Override
	public FluidTank[] getReceivingTanks() {
		return sendTanks;
	}

	@Override
	public FluidTank[] getSendingTanks() {
		return recvTanks;
	}

	@Override
	public FluidTank[] getAllTanks() {
		return allTanks;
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
