package com.hbm.entity.missile;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ILookOverlay;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

/**
 * The hatch of the Apollo command module on its launch pad: invisible, solid, right-click to take a seat inside
 * the module. Lives while the pad holds a fuelled rocket and hands its seats over to the rocket at lift-off.
 */
public class EntityApolloHatch extends Entity implements ILookOverlay {

	private static final int DW_READY = 2;

	private TileEntityLaunchpadRocket pad;
	private final EntityCrewSeat[] seats = new EntityCrewSeat[EntityApolloModule.MAX_CREW];
	/** Players who clicked the hatch, mounted once their seat is old enough to be known to every client. */
	private final EntityPlayer[] boarding = new EntityPlayer[EntityApolloModule.MAX_CREW];
	/** Where each player stood when he boarded, used as the seat's exit while the gangway is out. */
	private final double[][] boardingSpots = new double[EntityApolloModule.MAX_CREW][];
	/** Ground beside the pad, sampled when each seat is made and reused for every later tick and for setDead. */
	private final double[][] groundExits = new double[EntityApolloModule.MAX_CREW][];

	public EntityApolloHatch(World world) {
		this(world, null);
	}

	public EntityApolloHatch(World world, TileEntityLaunchpadRocket pad) {
		super(world);
		this.pad = pad;
		this.setSize(1.6F, 2.0F);
	}

	@Override
	protected void entityInit() {
		this.dataWatcher.addObject(DW_READY, Byte.valueOf((byte) 0));
	}

	@Override
	protected void writeEntityToNBT(NBTTagCompound nbt) { }

	@Override
	public boolean writeToNBTOptional(NBTTagCompound nbt) {
		return false;
	}

	@Override
	public void readEntityFromNBT(NBTTagCompound nbt) {
		this.setDead();
	}

	@Override
	public boolean attackEntityFrom(DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean canBePushed() {
		return false;
	}

	@Override
	public boolean canBeCollidedWith() {
		return true;
	}

	@Override
	public AxisAlignedBB getBoundingBox() {
		return this.boundingBox;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
		this.setPosition(x, y, z);
		this.setRotation(yaw, pitch);
	}

	@Override
	public void onUpdate() {
		super.onUpdate();

		if(worldObj.isRemote) return;

		if(pad == null || pad.isInvalid()) {
			this.setDead();
			return;
		}

		this.dataWatcher.updateObject(DW_READY, Byte.valueOf((byte) (pad.isReadyToLaunch() ? 1 : 0)));

		for(int i = 0; i < EntityApolloModule.MAX_CREW; i++) {
			EntityPlayer player = boarding[i];
			if(player == null || seats[i] == null || !seats[i].isReady()) continue;

			if(player.isEntityAlive() && player.ridingEntity == null && player.getDistanceSqToEntity(this) < 64D) player.mountEntity(seats[i]);
			boarding[i] = null;
		}

		// the gangway is the normal exit while it is out; once it retracts the crew leaves to the ground beside the pad
		for(int i = 0; i < EntityApolloModule.MAX_CREW; i++) {
			EntityCrewSeat seat = seats[i];
			if(seat == null || seat.isDead) continue;

			if(pad.isGangwayOut() && boardingSpots[i] != null) {
				seat.setExit(boardingSpots[i][0], boardingSpots[i][1], boardingSpots[i][2]);
			} else {
				seat.setExit(groundExits[i][0], groundExits[i][1], groundExits[i][2]);
			}
		}
	}

	@Override
	public boolean interactFirst(EntityPlayer player) {
		if(worldObj.isRemote) return true;
		if(player.ridingEntity instanceof EntityCrewSeat) return true;
		if(pad == null || pad.isInvalid() || !pad.isGangwayOut()) return true;

		int index = -1;
		for(int i = 0; i < EntityApolloModule.MAX_CREW; i++) {
			if(boarding[i] == player) return true;
		}

		for(int i = 0; i < EntityApolloModule.MAX_CREW; i++) {
			if(seats[i] == null || seats[i].isDead) {
				boarding[i] = null;
				index = i;
				break;
			}
		}

		if(index < 0) return true;

		Vec3 pos = pad.getCrewSeatPos(index);
		double[] groundExit = pad.getGroundExit();
		EntityCrewSeat seat = new EntityCrewSeat(worldObj);
		seat.setExit(player.posX, player.posY, player.posZ);
		seat.setLogoutExit(groundExit[0], groundExit[1], groundExit[2]);
		seat.setLocationAndAngles(pos.xCoord, pos.yCoord, pos.zCoord, pad.getCrewYaw(), 0F);
		seat.setOwner(this, pos.xCoord - this.posX, pos.yCoord - this.posY, pos.zCoord - this.posZ);
		seats[index] = seat;
		worldObj.spawnEntityInWorld(seat);
		boarding[index] = player;
		boardingSpots[index] = new double[] { player.posX, player.posY, player.posZ };
		groundExits[index] = groundExit;

		return true;
	}

	/** Seats that currently carry a player. */
	public List<EntityCrewSeat> getOccupiedSeats() {
		List<EntityCrewSeat> occupied = new ArrayList<EntityCrewSeat>();

		for(EntityCrewSeat seat : seats) {
			if(seat != null && !seat.isDead && seat.riddenByEntity instanceof EntityPlayer) occupied.add(seat);
		}

		return occupied;
	}

	/** Gives every occupied seat to the rocket as the same slot; the riders stay seated and this hatch forgets them. */
	public void transferSeats(EntityRocketApollo rocket) {
		for(int i = 0; i < EntityApolloModule.MAX_CREW; i++) {
			EntityCrewSeat seat = seats[i];
			if(seat == null || seat.isDead || !(seat.riddenByEntity instanceof EntityPlayer)) continue;

			rocket.takeSeat(i, seat, seat.riddenByEntity.getUniqueID());
			seats[i] = null;
			boardingSpots[i] = null;
			groundExits[i] = null;
		}
	}

	@Override
	public void setDead() {
		if(!worldObj.isRemote && !this.isDead) {
			// the pad may be broken already, but any seat left must still send its rider to the ground, not the tower
			double[] freshExit = null;

			for(int i = 0; i < EntityApolloModule.MAX_CREW; i++) {
				EntityCrewSeat seat = seats[i];
				if(seat == null || seat.isDead) continue;

				double[] exit = groundExits[i];

				if(exit == null && freshExit == null && pad != null) freshExit = pad.getGroundExit();
				if(exit == null) exit = freshExit;

				if(exit != null) seat.setExit(exit[0], exit[1], exit[2]);
				seat.setDead();
			}
		}

		super.setDead();
	}

	/** Client side: whether the pad can be launched by pressing jump. */
	@SideOnly(Side.CLIENT)
	public boolean isReadyToLaunch() {
		return this.dataWatcher.getWatchableObjectByte(DW_READY) != 0;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void printHook(RenderGameOverlayEvent.Pre event, World world, int x, int y, int z) {
		EntityPlayer player = MainRegistry.proxy.me();

		if(player != null && player.ridingEntity instanceof EntityCrewSeat) return;

		List<String> text = new ArrayList<String>();
		text.add(I18nUtil.resolveKey("desc.apollo.board"));
		ILookOverlay.printGeneric(event, I18nUtil.resolveKey("desc.apollo.title"), 0xffff00, 0x404000, text);
	}
}
