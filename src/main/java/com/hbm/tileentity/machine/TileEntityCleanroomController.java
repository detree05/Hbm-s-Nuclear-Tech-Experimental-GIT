package com.hbm.tileentity.machine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.machine.ICleanroomBlock;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Atmosphere.FluidEntry;
import com.hbm.handler.ThreeInts;
import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.handler.atmosphere.IAtmosphereProvider;
import com.hbm.handler.atmosphere.IBlockSealable;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.tileentity.TileEntityMachineBase;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityCleanroomController extends TileEntityMachineBase implements IAtmosphereProvider {

	public enum Status {
		UNSEALED,
		BAD_SHELL,
		LOW_OXYGEN,
		IMPURE,
		WORKING
	}

	public static final double BLOCKS_PER_ATM = 5.0D;
	private static final int SHELL_CHECK_INTERVAL = 20;
	private static final int MAX_SOLID_GROUP = 512;
	public static final double DEPRESS_PRESSURE_DIFF = 0.25D; // Minimum inside/outside pressure difference (atm) before a leak plays the depressurisation effect
	public static final double MIN_OXYGEN = 0.5D;
	private static final double LEAK_RATE = 0.00005D; // Oxygen lost by a working room per tick (atm)

	private AtmosphereBlob currentBlob;
	private boolean registered = false;
	private int registerWait = 10;
	private int lastSize = 0;
	private double co2OxygenRemainder = 0;

	private final Map<FluidType, Double> composition = new LinkedHashMap<>();
	private volatile double totalPressure;
	private volatile boolean rootFront;

	public Status status = Status.UNSEALED;
	public ThreeInts badShellPos;

	public TileEntityCleanroomController() {
		super(0);
	}

	@Override
	public World getWorld() {
		return worldObj;
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) return;

		if(!registered) {
			if(registerWait > 0) {
				registerWait--;
				return;
			}

			ChunkAtmosphereManager.proxy.registerAtmosphere(this);
			registered = true;
		}

		boolean sizeChanged = updateBlob();

		if(worldObj.getTotalWorldTime() % 20 == 0) {
			boolean noRoom = currentBlob == null || currentBlob.getBlobSize() <= 0;
			boolean probeOtherSide = !noRoom && badShellPos != null && worldObj.getTotalWorldTime() % 200 == 0;
			if(noRoom || probeOtherSide) {
				if(probeOtherSide) resetBlob();
				rootFront = !rootFront;
				ChunkAtmosphereManager.proxy.unregisterAtmosphere(this);
				ChunkAtmosphereManager.proxy.registerAtmosphere(this);
			}
		}

		if(sizeChanged || worldObj.getTotalWorldTime() % SHELL_CHECK_INTERVAL == 0) {
			checkShell();
		}

		double total = 0;
		int roomSize = getRoomSize();
		if(currentBlob != null) {
			for(double amount : composition.values()) total += amount;
			totalPressure = total / (roomSize * BLOCKS_PER_ATM);
		} else {
			totalPressure = 0;
		}

		status = computeStatus();
		if(status == Status.WORKING) {
			removeGas(Fluids.OXYGEN, LEAK_RATE * roomSize * BLOCKS_PER_ATM);
		}

		this.networkPackNT(100);
	}

	private boolean updateBlob() {
		int size = currentBlob != null ? currentBlob.getBlobSize() : 0;

		if(size <= 0) {
			if(currentBlob != null) {
				resetBlob();
				return true;
			}
			return false;
		}

		if(lastSize <= 0) {
			// First seal, or the room was re-sealed after a leak
			composition.clear();
			addPlanetAtmosphere(size);
			lastSize = size;
			return true;
		}

		if(size > lastSize) {
			// New blocks bring the planet's air with them
			addPlanetAtmosphere(size - lastSize);
			lastSize = size;
			return true;
		}

		if(size < lastSize) {
			double ratio = (double) size / (double) lastSize;
			for(Map.Entry<FluidType, Double> entry : composition.entrySet()) {
				entry.setValue(entry.getValue() * ratio);
			}
			lastSize = size;
			return true;
		}

		return false;
	}

	private void resetBlob() {
		currentBlob = null;
		composition.clear();
		lastSize = 0;
		co2OxygenRemainder = 0;
		badShellPos = null;
	}

	private void addPlanetAtmosphere(int blocks) {
		if(blocks <= 0) return;

		CBT_Atmosphere atmosphere = ChunkAtmosphereManager.proxy.getCelestialAtmosphere(worldObj);

		for(FluidEntry entry : atmosphere.fluids) {
			addGas(entry.fluid, entry.pressure * BLOCKS_PER_ATM * blocks);
		}
	}

	private void checkShell() {
		badShellPos = null;
		if(currentBlob == null) return;

		Set<ThreeInts> interior = new HashSet<>();

		for(ThreeInts pos : currentBlob.getLocationsSnapshot()) {
			if(!currentBlob.contains(pos)) continue;

			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				ThreeInts neighbour = pos.getPositionAtOffset(dir);
				if(currentBlob.contains(neighbour)) continue;

				if(!AtmosphereBlob.isBlockSealed(worldObj, neighbour)) {
					currentBlob.addBlock(neighbour);
					return;
				}

				if(!isAllowedShell(worldObj, neighbour) && !interior.contains(neighbour)) {
					ThreeInts shellPos = findShellSolid(neighbour, interior);
					if(shellPos != null) {
						badShellPos = shellPos;
						return;
					}
				}
			}
		}
	}

	private ThreeInts findShellSolid(ThreeInts start, Set<ThreeInts> interior) {
		Set<ThreeInts> group = new HashSet<>();
		ArrayDeque<ThreeInts> queue = new ArrayDeque<>();
		queue.add(start);

		while(!queue.isEmpty()) {
			ThreeInts pos = queue.poll();
			if(!group.add(pos)) continue;

			if(group.size() > MAX_SOLID_GROUP) return start;

			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				ThreeInts neighbour = pos.getPositionAtOffset(dir);
				if(currentBlob.contains(neighbour)) continue;
				if(group.contains(neighbour) || interior.contains(neighbour)) continue;

				if(!worldObj.getChunkProvider().chunkExists(neighbour.x >> 4, neighbour.z >> 4)) {
					return pos;
				}

				if(isAllowedShell(worldObj, neighbour)) continue;
				if(!AtmosphereBlob.isBlockSealed(worldObj, neighbour)) return pos;

				queue.add(neighbour);
			}
		}

		interior.addAll(group);
		return null;
	}

	private static boolean isAllowedShell(World world, ThreeInts pos) {
		Block block = world.getBlock(pos.x, pos.y, pos.z);

		if(block == ModBlocks.cleanroom_plating || block instanceof ICleanroomBlock) return true;
		if(block instanceof IBlockSealable) return true;

		return false;
	}

	private Status computeStatus() {
		int size = getRoomSize();
		if(size <= 0 || currentBlob == null) return Status.UNSEALED;
		if(badShellPos != null) return Status.BAD_SHELL;

		double oxygen = getGasPressure(Fluids.OXYGEN, size);
		if(oxygen < MIN_OXYGEN - 1.0E-9) return Status.LOW_OXYGEN;

		double other = 0;
		for(Map.Entry<FluidType, Double> entry : composition.entrySet()) {
			if(entry.getKey() != Fluids.OXYGEN) other += entry.getValue();
		}

		double otherPressure = other / (size * BLOCKS_PER_ATM);
		if(otherPressure > totalPressure * 0.01D + 1.0E-9) return Status.IMPURE;

		return Status.WORKING;
	}

	private double getGasPressure(FluidType type, int size) {
		if(size <= 0) return 0;
		return getGasAmount(type) / (size * BLOCKS_PER_ATM);
	}

	public double getGasAmount(FluidType type) {
		Double amount = composition.get(type);
		return amount != null ? amount : 0;
	}

	public List<FluidType> getGasTypes() {
		return new ArrayList<>(composition.keySet());
	}

	public void addGas(FluidType type, double units) {
		if(type == null || type == Fluids.NONE || units <= 0) return;
		composition.merge(type, units, Double::sum);
		this.markChanged();
	}

	public double removeGas(FluidType type, double units) {
		if(type == null || units <= 0) return 0;

		double have = getGasAmount(type);
		double removed = Math.min(have, units);
		if(removed <= 0) return 0;

		double left = have - removed;
		if(left <= 1.0E-9) {
			composition.remove(type);
		} else {
			composition.put(type, left);
		}

		this.markChanged();
		return removed;
	}

	public int getRoomSize() {
		if(currentBlob != null && currentBlob.getBlobSize() > 0) return currentBlob.getBlobSize();
		return lastSize;
	}

	public double getTotalPressure() {
		return totalPressure;
	}

	public CBT_Atmosphere getCompositionAtmosphere() {
		CBT_Atmosphere atmosphere = new CBT_Atmosphere();
		int size = getRoomSize();
		if(size <= 0) return atmosphere;

		for(Map.Entry<FluidType, Double> entry : composition.entrySet()) {
			if(entry.getValue() > 0) {
				atmosphere.add(entry.getKey(), entry.getValue() / (size * BLOCKS_PER_ATM));
			}
		}

		return atmosphere;
	}

	private void unregister() {
		if(registered) {
			ChunkAtmosphereManager.proxy.unregisterAtmosphere(this);
			registered = false;
		}
		currentBlob = null;
	}

	@Override
	public void invalidate() {
		super.invalidate();
		unregister();
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		unregister();
	}

	@Override
	public void onBlobCreated(AtmosphereBlob blob) {
		if(!blob.contains(getRootPosition())) return;
		currentBlob = blob;
	}

	@Override
	public int getMaxBlobRadius() {
		return 256;
	}

	@Override
	public ThreeInts getRootPosition() {
		int meta = getBlockMetadata();
		ForgeDirection dir = meta < 2 || meta > 5 ? ForgeDirection.NORTH : ForgeDirection.getOrientation(meta);
		// The controller tries both sides
		if(!rootFront) dir = dir.getOpposite();
		return new ThreeInts(xCoord + dir.offsetX, yCoord + dir.offsetY, zCoord + dir.offsetZ);
	}

	@Override
	public FluidType getFluidType() {
		FluidType main = Fluids.NONE;
		double most = 0;

		for(Map.Entry<FluidType, Double> entry : composition.entrySet()) {
			if(entry.getValue() > most) {
				most = entry.getValue();
				main = entry.getKey();
			}
		}

		return main;
	}

	@Override
	public double getFluidPressure() {
		return getGasPressure(getFluidType(), getRoomSize());
	}

	@Override
	public void consume(int amount) {
		removeGas(Fluids.OXYGEN, amount);
	}

	@Override
	public void produce(int amount) {
		addGas(Fluids.OXYGEN, amount);
	}

	@Override
	public void addCO2(double units) {
		if(units <= 0) return;

		int size = getRoomSize();
		if(size <= 0) return;

		// The room can't hold more CO2 than its volume allows (0.2 atm)
		double accepted = Math.min(units, size - getGasAmount(Fluids.CARBONDIOXIDE));
		if(accepted <= 0) return;

		addGas(Fluids.CARBONDIOXIDE, accepted);

		// Burning consumes room air 1:1; only whole air units can be consumed
		co2OxygenRemainder += accepted;
		int whole = (int) co2OxygenRemainder;
		if(whole > 0) {
			co2OxygenRemainder -= whole;
			consume(whole);
		}
	}

	@Override
	public double getCO2Pressure() {
		return getGasPressure(Fluids.CARBONDIOXIDE, getRoomSize());
	}

	@Override
	public double absorbCO2(double units) {
		return removeGas(Fluids.CARBONDIOXIDE, units);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		lastSize = nbt.getInteger("size");
		rootFront = nbt.getBoolean("rootFront");
		co2OxygenRemainder = nbt.getDouble("co2OxygenRemainder");

		composition.clear();
		NBTTagList list = nbt.getTagList("composition", Constants.NBT.TAG_COMPOUND);
		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			FluidType type = Fluids.fromID(tag.getInteger("type"));
			double units = tag.getDouble("units");
			if(type != null && type != Fluids.NONE && units > 0) {
				composition.put(type, units);
			}
		}
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setInteger("size", lastSize);
		nbt.setBoolean("rootFront", rootFront);
		nbt.setDouble("co2OxygenRemainder", co2OxygenRemainder);

		NBTTagList list = new NBTTagList();
		for(Map.Entry<FluidType, Double> entry : composition.entrySet()) {
			NBTTagCompound tag = new NBTTagCompound();
			tag.setInteger("type", entry.getKey().getID());
			tag.setDouble("units", entry.getValue());
			list.appendTag(tag);
		}
		nbt.setTag("composition", list);
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);

		int size = getRoomSize();
		buf.writeInt(size);
		buf.writeInt(composition.size());
		for(Map.Entry<FluidType, Double> entry : composition.entrySet()) {
			buf.writeInt(entry.getKey().getID());
			buf.writeFloat((float) (size > 0 ? entry.getValue() / (size * BLOCKS_PER_ATM) : 0));
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		lastSize = buf.readInt();
		int count = buf.readInt();
		composition.clear();
		for(int i = 0; i < count; i++) {
			FluidType type = Fluids.fromID(buf.readInt());
			float pressure = buf.readFloat();
			if(type != null && lastSize > 0) {
				composition.put(type, (double) pressure * lastSize * BLOCKS_PER_ATM);
			}
		}
	}

	@Override
	public String getName() {
		return "container.cleanroomController";
	}

	public void sendStatus(EntityPlayer player) {
		player.addChatMessage(new ChatComponentText("===== ").appendSibling(new ChatComponentTranslation("cleanroom.title")).appendSibling(new ChatComponentText(" =====")).setChatStyle(new ChatStyle().setColor(EnumChatFormatting.GOLD)));
		double pressure = getTotalPressure();
		player.addChatMessage(new ChatComponentTranslation("cleanroom.pressure").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.YELLOW))
				.appendSibling(new ChatComponentText(" " + String.format("%.3f", pressure) + " atm").setChatStyle(new ChatStyle().setColor(pressure >= MIN_OXYGEN - 1.0E-9 ? EnumChatFormatting.GREEN : EnumChatFormatting.RED))));

		ChatComponentTranslation state;
		if(status == Status.BAD_SHELL && badShellPos != null) state = new ChatComponentTranslation("cleanroom.status.bad_shell", Block.blockRegistry.getNameForObject(worldObj.getBlock(badShellPos.x, badShellPos.y, badShellPos.z)) + ":" + worldObj.getBlockMetadata(badShellPos.x, badShellPos.y, badShellPos.z), badShellPos.x, badShellPos.y, badShellPos.z);
		else state = new ChatComponentTranslation("cleanroom.status." + status.name().toLowerCase(Locale.US));
		state.setChatStyle(new ChatStyle().setColor(status == Status.WORKING ? EnumChatFormatting.GREEN : EnumChatFormatting.RED));
		player.addChatMessage(new ChatComponentTranslation("cleanroom.state").setChatStyle(new ChatStyle().setColor(EnumChatFormatting.YELLOW))
				.appendSibling(new ChatComponentText(" ")).appendSibling(state));
	}
}
