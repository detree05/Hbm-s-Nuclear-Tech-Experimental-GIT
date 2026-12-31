package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import api.hbm.energymk2.IBatteryItem;
import api.hbm.energymk2.IEnergyReceiverMK2;

import com.hbm.handler.CompatBaubles;
import com.hbm.main.NTMSounds;
import com.hbm.tileentity.IBufPacketReceiver;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TilePort.PortDef;

import cofh.api.energy.IEnergyContainerItem;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityCharger extends TileEntityLoadedBase implements IEnergyReceiverMK2, IBufPacketReceiver {

	private List<EntityPlayer> players = new ArrayList();
	private long charge = 0;
	private int lastOp = 0;

	boolean particles = false;

	public int usingTicks;
	public int lastUsingTicks;
	public static final int delay = 20;

	/** Default rate of the HE to RF converter */
	private static final int HE_PER_RF = 5;
	/** RF per tick an item may ask for, a single item gets a fifth of it (see transferPower) */
	private static final int RF_CHARGE_RATE = 10_000;

	protected PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata()).getOpposite();
			cachedPorts = new PortDef[] {
					PortDef.make(xCoord, yCoord, zCoord, dir)
			};
		}
		return cachedPorts;
	}

	@Override
	public void updateEntity() {

		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata()).getOpposite();

		if(!worldObj.isRemote) {
			
			this.setupPowerPorts(getPorts());
			this.updateAllPorts();
			this.receivePower();

			players = worldObj.getEntitiesWithinAABB(EntityPlayer.class, AxisAlignedBB.getBoundingBox(xCoord + 0.5, yCoord, zCoord + 0.5, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5).expand(0.5, 0.0, 0.5));

			charge = 0;

			for(EntityPlayer player : players)
				for(ItemStack stack : getItems(player)) charge += getDemand(stack);

			particles = lastOp > 0;

			if(particles) {

				lastOp--;

				boolean everySecond = worldObj.getTotalWorldTime() % 20 == 0;

				if(everySecond)
					worldObj.playSoundEffect(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, NTMSounds.VANILLA_HISS, 0.2F, 0.5F);

				if(everySecond || lastOp == 0)
					for(EntityPlayer player : players) CompatBaubles.syncBaubles(player);
			}

			networkPackNT(50);
		}

		lastUsingTicks = usingTicks;

		if((charge > 0 || particles) && usingTicks < delay) {
			usingTicks++;
			if(usingTicks == 2)
				worldObj.playSoundEffect(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, NTMSounds.VANILLA_PISTON_OUT, 0.5F, 0.5F);
		}
		if((charge <= 0 && !particles) && usingTicks > 0) {
			usingTicks--;
			if(usingTicks == 4)
				worldObj.playSoundEffect(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, NTMSounds.VANILLA_PISTON_IN, 0.5F, 0.5F);
		}

		if(particles) {
			Random rand = worldObj.rand;
			worldObj.spawnParticle("magicCrit",
					xCoord + 0.5 + rand.nextDouble() * 0.0625 + dir.offsetX * 0.75,
					yCoord + 0.1,
					zCoord + 0.5 + rand.nextDouble() * 0.0625 + dir.offsetZ * 0.75,
					-dir.offsetX + rand.nextGaussian() * 0.1,
					0,
					-dir.offsetZ + rand.nextGaussian() * 0.1);
		}
	}

	@Override
	public void serialize(ByteBuf buf) {
		buf.writeLong(this.charge);
		buf.writeBoolean(this.particles);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		this.charge = buf.readLong();
		this.particles = buf.readBoolean();
	}

	@Override
	public long getPower() {
		return 0;
	}

	@Override
	public long getMaxPower() {
		return charge;
	}

	@Override
	public void setPower(long power) { }

	@Override
	public long transferPower(long power) {

		if(this.usingTicks < delay || power == 0)
			return power;

		for(EntityPlayer player : players) {

			for(ItemStack stack : getItems(player)) {

				// at least one RF, otherwise the last few RF would never fit
				long toCharge = Math.min(getDemand(stack), Math.min(Math.max(power / 5, HE_PER_RF), power));
				if(toCharge <= 0) continue;

				if(stack.getItem() instanceof IBatteryItem) {
					((IBatteryItem) stack.getItem()).chargeBattery(stack, toCharge);
				} else {
					toCharge = (long) ((IEnergyContainerItem) stack.getItem()).receiveEnergy(stack, (int) (toCharge / HE_PER_RF), false) * HE_PER_RF;
				}

				power -= toCharge;
				if(toCharge > 0) lastOp = 4;
			}
		}

		return power;
	}

	/** Held item, armor and baubles */
	private static List<ItemStack> getItems(EntityPlayer player) {
		List<ItemStack> stacks = new ArrayList<>();

		for(int i = 0; i < 5; i++) {
			ItemStack stack = player.getEquipmentInSlot(i);
			if(stack != null) stacks.add(stack);
		}

		CompatBaubles.addBaubles(player, stacks);
		return stacks;
	}

	/** How much HE the item takes this tick, 0 if it can't be charged */
	private static long getDemand(ItemStack stack) {

		if(stack.getItem() instanceof IBatteryItem) {
			IBatteryItem battery = (IBatteryItem) stack.getItem();
			return Math.min(battery.getMaxCharge(stack) - battery.getCharge(stack), battery.getChargeRate(stack));
		}

		if(stack.getItem() instanceof IEnergyContainerItem)
			return (long) ((IEnergyContainerItem) stack.getItem()).receiveEnergy(stack, RF_CHARGE_RATE, true) * HE_PER_RF;

		return 0;
	}
}
