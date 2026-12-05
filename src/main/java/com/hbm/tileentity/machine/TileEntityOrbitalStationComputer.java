package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerOrbitalStationComputer;
import com.hbm.inventory.gui.GUIOrbitalStationComputer;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.util.AchievementHandler;
import com.hbm.util.BufferUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

public class TileEntityOrbitalStationComputer extends TileEntityMachineBase implements IGUIProvider, IControlReceiver {

	public static final int SLOT_DRIVE = 0;

	public boolean hasDrive;
	public List<String> driveStars = new ArrayList<String>();

	public int jumpErrorTimer;

	public TileEntityOrbitalStationComputer() {
		super(1);
	}

	public boolean isTravelling() {
		OrbitalStation station = OrbitalStation.getStationFromPosition(xCoord, zCoord);

		return station.state != StationState.ORBIT;
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			if(this.jumpErrorTimer > 0) {
				this.jumpErrorTimer--;
			}
			this.hasDrive = slots[SLOT_DRIVE] != null;
			this.driveStars = PlanetaryData.getFtlStars(slots[SLOT_DRIVE]);
			this.networkPackNT(15);
		}
	}

	public void insert(EntityPlayer player) {
		if(slots[SLOT_DRIVE] != null) return;

		ItemStack held = player.getHeldItem();

		slots[SLOT_DRIVE] = held.splitStack(1);
		if(held.stackSize <= 0) player.inventory.setInventorySlotContents(player.inventory.currentItem, null);

		this.worldObj.playSoundEffect(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D, "hbm:block.driveInsert", 1F, 1F);

		this.markDirty();
	}

	public void extract(EntityPlayer player) {
		if(slots[SLOT_DRIVE] == null) return;

		ItemStack stack = slots[SLOT_DRIVE];
		slots[SLOT_DRIVE] = null;

		player.inventory.setInventorySlotContents(player.inventory.currentItem, stack);

		this.worldObj.playSoundEffect(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D, "hbm:block.driveEject", 1F, 1F);

		this.markDirty();
	}

	@Override
	public String getName() {
		return "container.orbitalStationComputer";
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeBoolean(this.hasDrive);

		buf.writeInt(this.driveStars.size());
		for(String star : this.driveStars) BufferUtil.writeString(buf, star);

		buf.writeInt(this.jumpErrorTimer);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.hasDrive = buf.readBoolean();

		this.driveStars = new ArrayList<String>();
		int starCount = buf.readInt();
		for(int i = 0; i < starCount; i++) this.driveStars.add(BufferUtil.readString(buf));

		this.jumpErrorTimer = buf.readInt();
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerOrbitalStationComputer();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIOrbitalStationComputer(this);
	}

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return true;
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		OrbitalStation station = OrbitalStation.getStationFromPosition(xCoord, zCoord);

		if(data.hasKey("name")) {
			station.name = data.getString("name");
		}

		if(data.hasKey("gravity")) {
			station.gravityMultiplier = data.getBoolean("gravity") ? 1 : 0;
		}

		if(data.hasKey("jump")) {
			String id = data.getString("jump");

			if(PlanetaryData.getFtlStars(slots[SLOT_DRIVE]).contains(id)) {
				CelestialBody arrival = SolarSystem.getFtlArrival(CelestialRegistry.byId(id));

				if(arrival != null) {
					OrbitalStation.TravelResult result = station.travelTo(worldObj, arrival);

					if(result == OrbitalStation.TravelResult.CANNOT_TRAVEL) {
						this.jumpErrorTimer = 100;
					}

					if(result == OrbitalStation.TravelResult.SUCCESS_FTL && "grav".equals(arrival.id)) {
						AchievementHandler.triggerNear(worldObj, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, 256, MainRegistry.achFtlJump);
					}
				}
			}
		}

		OrbitalStationSavedData savedData = OrbitalStationSavedData.get();
		if(savedData != null) savedData.markDirty();
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
				xCoord,
				yCoord,
				zCoord,
				xCoord + 1,
				yCoord + 2,
				zCoord + 1
			);
		}

		return bb;
	}

}
