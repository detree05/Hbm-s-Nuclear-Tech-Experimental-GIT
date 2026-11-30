package com.hbm.tileentity.machine;

import java.util.HashMap;
import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.inventory.UpgradeManagerNT;
import com.hbm.inventory.container.ContainerMachineEuvLithography;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.gui.GUIMachineEuvLithography;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.items.machine.ItemMachineUpgrade;
import com.hbm.items.machine.ItemMachineUpgrade.UpgradeType;
import com.hbm.lib.Library;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.module.machine.ModuleMachineEuvLithography;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.IUpgradeInfoProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import api.hbm.redstoneoverradio.IRORValueProvider;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityMachineEuvLithography extends TileEntityMachineBase implements IEnergyReceiverMK2, IFluidStandardReceiverMK2, IUpgradeInfoProvider, IGUIProvider, IRORValueProvider {

	public FluidTank[] inputTanks;
	
	public long power;
	public long maxPower = 100_000;
	public boolean didProcess = false;
	public boolean cleanroom = false;
	
	private AudioWrapper audio;

	public ModuleMachineEuvLithography euvModule;
	public UpgradeManagerNT upgradeManager = new UpgradeManagerNT(this);

	public TileEntityMachineEuvLithography() {
		super(4);
		
		this.inputTanks = new FluidTank[2];
		this.inputTanks[0] = new FluidTank(Fluids.PHOTORESIST, 16_000);
		this.inputTanks[1] = new FluidTank(Fluids.HYDROGEN, 16_000);
		
		this.euvModule = new ModuleMachineEuvLithography(0, this, slots)
				.itemInput(1)
				.itemOutput(1)
				.fluidInput(inputTanks[0], inputTanks[1]);
	}
	
	protected PortDef[] cachedPowerPorts;
	public PortDef[] getPowerPorts() {
		if(cachedPowerPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
			cachedPowerPorts = new PortDef[2];
			int i = 0;
			for(int side = -1; side <= 1; side += 2) {
				ForgeDirection face = side == -1 ? rot.getOpposite() : rot;
				cachedPowerPorts[i++] = PortDef.make(
						xCoord + rot.offsetX * side * 3,
						yCoord,
						zCoord + rot.offsetZ * side * 3,
						face);
			}
		}
		return cachedPowerPorts;
	}

	protected PortDef[] cachedFluidPorts;
	public PortDef[] getFluidPorts() {
		if(cachedFluidPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
			cachedFluidPorts = new PortDef[4];
			int i = 0;
			for(int side = -1; side <= 1; side += 2) {
				ForgeDirection face = side == -1 ? rot.getOpposite() : rot;
				for(int depth = -1; depth <= 1; depth += 2) {
					cachedFluidPorts[i++] = PortDef.make(
							xCoord + rot.offsetX * side * 3 + dir.offsetX * depth,
							yCoord,
							zCoord + rot.offsetZ * side * 3 + dir.offsetZ * depth,
							face);
				}
			}
		}
		return cachedFluidPorts;
	}

	@Override
	public String getName() {
		return "container.machineEuvLithography";
	}

	@Override
	public void updateEntity() {
		
		if(!worldObj.isRemote) {

			this.setupPowerPorts(getPowerPorts());
			this.setupFluidInPorts(getReceivingTanks(), PortDef.combine(getFluidPorts()));
			this.updatePortPIFIFO();
			
			if(worldObj.getTotalWorldTime() % 20 == 0) this.cleanroom = checkCleanroom();
			
			GenericRecipe recipe = euvModule.getRecipe();
			if(recipe != null) {
				this.maxPower = recipe.power * 100;
			}
			this.maxPower = BobMathUtil.max(this.power, this.maxPower, 100_000);
			
			this.power = Library.chargeTEFromItems(slots, 0, power, maxPower);
			upgradeManager.checkSlots(slots, 2, 3);

			double speed = 1D;
			double pow = 1D;

			speed += Math.min(upgradeManager.getLevel(UpgradeType.SPEED), 3) / 3D;
			speed += Math.min(upgradeManager.getLevel(UpgradeType.OVERDRIVE), 3);

			pow -= Math.min(upgradeManager.getLevel(UpgradeType.POWER), 3) * 0.25D;
			pow += Math.min(upgradeManager.getLevel(UpgradeType.SPEED), 3) * 1D;
			pow += Math.min(upgradeManager.getLevel(UpgradeType.OVERDRIVE), 3) * 10D / 3D;
			
			this.euvModule.update(speed, pow, this.cleanroom, null);
			this.didProcess = this.euvModule.didProcess;
			if(this.euvModule.markDirty) this.markDirty();
			
			this.networkPackNT(100);
			
		} else {
			
			if(this.didProcess && MainRegistry.proxy.me().getDistance(xCoord , yCoord, zCoord) < 30) {
				if(audio == null) {
					audio = createAudioLoop();
					audio.startSound();
				} else if(!audio.isPlaying()) {
					audio = rebootAudio(audio);
				}
				audio.keepAlive();
				audio.updateVolume(this.getVolume(1F));
				
			} else {
				if(audio != null) {
					audio.stopSound();
					audio = null;
				}
			}
		}
	}

	private boolean checkCleanroom() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		
		for(int y = 0; y <= 1; y++) {
			for(int i = -3; i <= 3; i++) {
				if(isInWorkingCleanroom(
						xCoord + rot.offsetX * i + dir.offsetX * 2,
						yCoord + y,
						zCoord + rot.offsetZ * i + dir.offsetZ * 2)) return true;
			}
		}
		
		return isInWorkingCleanroom(xCoord, yCoord + 3, zCoord);
	}

	private boolean isInWorkingCleanroom(int x, int y, int z) {
		for(AtmosphereBlob blob : ChunkAtmosphereManager.proxy.getBlobs(worldObj, x, y, z)) {
			if(blob.getHandler() instanceof TileEntityCleanroomController) {
				TileEntityCleanroomController controller = (TileEntityCleanroomController) blob.getHandler();
				if(controller.status == TileEntityCleanroomController.Status.WORKING) return true;
			}
		}
		return false;
	}

	@Override public AudioWrapper createAudioLoop() {
		return MainRegistry.proxy.getLoopedSound(NTMSounds.FEL_LOOP, xCoord, yCoord, zCoord, 1F, 15F, 1.4F, 20);
	}

	@Override public void onChunkUnload() {
		super.onChunkUnload();
		if(audio != null) { audio.stopSound(); audio = null; }
	}

	@Override public void invalidate() {
		super.invalidate();
		if(audio != null) { audio.stopSound(); audio = null; }
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		for(FluidTank tank : inputTanks) tank.serialize(buf);
		buf.writeLong(power);
		buf.writeLong(maxPower);
		buf.writeBoolean(didProcess);
		this.euvModule.serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		for(FluidTank tank : inputTanks) tank.deserialize(buf);
		this.power = buf.readLong();
		this.maxPower = buf.readLong();
		this.didProcess = buf.readBoolean();
		this.euvModule.deserialize(buf);
	}
	
	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		
		for(int i = 0; i < inputTanks.length; i++) {
			this.inputTanks[i].readFromNBT(nbt, "i" + i);
		}

		this.power = nbt.getLong("power");
		this.maxPower = nbt.getLong("maxPower");
		this.euvModule.readFromNBT(nbt);
	}
	
	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		
		for(int i = 0; i < inputTanks.length; i++) {
			this.inputTanks[i].writeToNBT(nbt, "i" + i);
		}

		nbt.setLong("power", power);
		nbt.setLong("maxPower", maxPower);
		this.euvModule.writeToNBT(nbt);
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(slot == 0) return true; // battery
		if(slot >= 2 && slot <= 3 && stack.getItem() instanceof ItemMachineUpgrade) return true; // upgrades
		if(slot == 1) return slots[1] == null && this.euvModule.isItemValid(slot, stack); // wafer
		return false;
	}

	@Override
	public boolean canExtractItem(int i, ItemStack itemStack, int j) {
		if(i != 1) return false;
		GenericRecipe recipe = this.euvModule.getRecipe();
		if(recipe == null || recipe.outputItem == null || recipe.outputItem.length == 0) return false;
		ItemStack output = recipe.outputItem[0].getSingle();
		if(output == null) return false;
		return itemStack.getItem() == output.getItem() && itemStack.getItemDamage() == output.getItemDamage();
	}

	@Override
	public int getInventoryStackLimit() {
		return 1;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] {1};
	}

	@Override public long getPower() { return power; }
	@Override public void setPower(long power) { this.power = power; }
	@Override public long getMaxPower() { return maxPower; }

	@Override public FluidTank[] getReceivingTanks() { return inputTanks; }
	@Override public FluidTank[] getAllTanks() { return inputTanks; }

	@Override public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) { return new ContainerMachineEuvLithography(player.inventory, this); }
	@Override @SideOnly(Side.CLIENT) public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) { return new GUIMachineEuvLithography(player.inventory, this); }

	AxisAlignedBB bb = null;
	
	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) bb = AxisAlignedBB.getBoundingBox(xCoord - 4, yCoord, zCoord - 4, xCoord + 4, yCoord + 3.5, zCoord + 4);
		return bb;
	}
	
	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
	
	@Override
	public boolean canProvideInfo(UpgradeType type, int level, boolean extendedInfo) {
		return type == UpgradeType.SPEED || type == UpgradeType.POWER || type == UpgradeType.OVERDRIVE;
	}

	@Override
	public void provideInfo(UpgradeType type, int level, List<String> info, boolean extendedInfo) {
		info.add(IUpgradeInfoProvider.getStandardLabel(ModBlocks.machine_euv_lithography));
		if(type == UpgradeType.SPEED) {
			info.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey(KEY_SPEED, "+" + (level * 100 / 3) + "%"));
			info.add(EnumChatFormatting.RED + I18nUtil.resolveKey(KEY_CONSUMPTION, "+" + (level * 100) + "%"));
		}
		if(type == UpgradeType.POWER) {
			info.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey(KEY_CONSUMPTION, "-" + (level * 25) + "%"));
		}
		if(type == UpgradeType.OVERDRIVE) {
			info.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey(KEY_SPEED, "+" + (level * 100) + "%"));
			info.add(EnumChatFormatting.RED + I18nUtil.resolveKey(KEY_CONSUMPTION, "+" + (level * 1000 / 3) + "%"));
		}
	}

	@Override
	public HashMap<UpgradeType, Integer> getValidUpgrades() {
		HashMap<UpgradeType, Integer> upgrades = new HashMap<>();
		upgrades.put(UpgradeType.SPEED, 3);
		upgrades.put(UpgradeType.POWER, 3);
		upgrades.put(UpgradeType.OVERDRIVE, 3);
		return upgrades;
	}

	@Override
	public String[] getFunctionInfo() {
		return new String[] {
				PREFIX_VALUE + "progress",
				PREFIX_VALUE + "recipe",
				PREFIX_VALUE + "active",
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "progress").equals(name))	return "" + (int) Math.round(this.euvModule.progress * 100);
		if((PREFIX_VALUE + "recipe").equals(name))		return this.euvModule.getRecipeName();
		if((PREFIX_VALUE + "active").equals(name))		return "" + (this.didProcess ? 1 : 0);
		return null;
	}
}
