package com.hbm.entity.missile;

import java.util.UUID;

import com.hbm.dim.route.RouteLaunch;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.tileentity.machine.storage.TileEntityApolloLanded;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

/**
 * The Saturn V climbing out of the atmosphere with its crew. The seats it carries were handed over by the pad's
 * hatch and keep their riders; at the top the crew moves on to an {@link EntityApolloModule} in the orbit dimension.
 */
public class EntityRocketApollo extends EntityRocketBase implements EntityCrewSeat.CrewVehicle {

	private static final int DW_ROTATION = 8;
	/** The engine bells of the first stage in the stack's frame: the centre one and four on the diagonals. */
	public static final double[][] ENGINES = { {0, 0}, {1.41, 1.41}, {1.41, -1.41}, {-1.41, 1.41}, {-1.41, -1.41} };

	private final EntityCrewSeat[] seats = new EntityCrewSeat[EntityApolloModule.MAX_CREW];
	private final ApolloCrew crew = new ApolloCrew();
	private double[] groundExit;

	public EntityRocketApollo(World world) {
		super(world, TileEntityApolloLanded.SLOTS);
		this.setSize(5.0F, 50.0F);
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(DW_ROTATION, Float.valueOf(0F));
	}

	/** The pad's rotation in degrees, the stack is drawn turned like the pad. */
	public void setPadRotation(float rotation) {
		this.dataWatcher.updateObject(DW_ROTATION, Float.valueOf(rotation));
	}

	public float getPadRotation() {
		return this.dataWatcher.getWatchableObjectFloat(DW_ROTATION);
	}

	/** Takes a seat from the pad's hatch as slot {@code index}; its rider joins the crew. */
	public void takeSeat(int index, EntityCrewSeat seat, UUID id) {
		double[] offset = seatOffsetOf(index);
		seat.setOwner(this, offset[0], offset[1], offset[2]);
		seat.setLocked(true);

		if(this.groundExit != null) seat.setExit(this.groundExit[0], this.groundExit[1], this.groundExit[2]);

		seats[index] = seat;
		crew.add(id);
	}

	private double[] seatOffsetOf(int slot) {
		return EntityApolloModule.seatOffset(slot, getPadRotation(), false, false);
	}

	/** Ground beside the pad, handed over before lift-off; used when a seat or the whole rocket is lost. */
	public void setGroundExit(double[] exit) {
		this.groundExit = new double[] { exit[0], exit[1], exit[2] };
	}

	@Override
	protected ItemStack getRocketItem() {
		return new ItemStack(ModItems.missile_apollo);
	}

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(worldObj.isRemote) {
			for(double[] engine : ENGINES) {
				spawnKeroseneExhaust(worldObj, posX + engine[0], posY, posZ + engine[1]);
			}
			return;
		}

		if(this.isDead) return;

		exhaustDamage(6);

		if(crew.isEmpty()) return;

		updateSeats();
		crew.mount(worldObj, seats, posX, posY, posZ);

		// keep the login spot of offline members on the climbing rocket, never at the old pad or in mid-air
		if(this.ticksExisted % 10 == 0) {
			double[] offset = seatOffsetOf(0);
			crew.rememberOffline(worldObj.provider.dimensionId, posX + offset[0], posY + offset[1], posZ + offset[2]);
		}
	}

	/** Recreates any seat lost with its rider, locked and pointed at the ground beside the pad, like the module does. */
	private void updateSeats() {
		for(int i = 0; i < seats.length; i++) {
			EntityCrewSeat seat = seats[i];

			if(seat == null || seat.isDead) {
				double[] offset = seatOffsetOf(i);
				seat = new EntityCrewSeat(worldObj);
				seats[i] = seat;
				seat.setOwner(this, offset[0], offset[1], offset[2]);
				seat.setLocked(true);
				if(this.groundExit != null) seat.setExit(this.groundExit[0], this.groundExit[1], this.groundExit[2]);
				worldObj.spawnEntityInWorld(seat);
			}
		}
	}

	@Override
	protected void deployPayload() {
		// EntityRocketBase calls this on both sides, only the server knows the route board and the crew
		if(worldObj.isRemote) return;
		if(routePlate == null) return;

		long launchTick = Math.max(RouteLaunch.nowTick(worldObj), ItemRoutePlate.getDepartTick(routePlate));

		// only release the seats once the module exists, otherwise the setDead after this puts the riders on the ground exit
		if(EntityApolloModule.startTransit(crew, routePlate, launchTick, payload, getPadRotation())) {
			for(EntityCrewSeat seat : seats) {
				if(seat != null && !seat.isDead) seat.release();
			}

			crew.clear();
		}
	}

	@Override
	public void setDead() {
		if(!worldObj.isRemote && !this.isDead) {
			double[] exit = this.groundExit;

			for(EntityCrewSeat seat : seats) {
				if(seat == null || seat.isDead) continue;

				if(exit != null) seat.setExit(exit[0], exit[1], exit[2]);
				seat.setDead();
			}

			// offline members log in on the ground beside the pad, not at the tower or in mid-air
			if(exit != null) crew.rememberOffline(worldObj.provider.dimensionId, exit[0], exit[1], exit[2]);
		}

		super.setDead();
	}

	@Override
	public void removeCrewMember(UUID id) {
		crew.remove(id);
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		super.readEntityFromNBT(nbt);
		this.setPadRotation(nbt.getFloat("padRotation"));
		this.crew.readFromNBT(nbt, "crew");

		if(nbt.hasKey("groundExitX")) {
			this.groundExit = new double[] { nbt.getDouble("groundExitX"), nbt.getDouble("groundExitY"), nbt.getDouble("groundExitZ") };
		}
	}

	@Override
	public void writeEntityToNBT(NBTTagCompound nbt) {
		super.writeEntityToNBT(nbt);
		nbt.setFloat("padRotation", this.getPadRotation());
		crew.writeToNBT(nbt, "crew");

		if(this.groundExit != null) {
			nbt.setDouble("groundExitX", this.groundExit[0]);
			nbt.setDouble("groundExitY", this.groundExit[1]);
			nbt.setDouble("groundExitZ", this.groundExit[2]);
		}
	}
}
