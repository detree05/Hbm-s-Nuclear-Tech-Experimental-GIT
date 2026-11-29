package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;

import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.entity.missile.EntityApolloHatch;
import com.hbm.entity.missile.EntityApolloModule;
import com.hbm.entity.missile.EntityCrewSeat;
import com.hbm.entity.missile.EntityRocketApollo;
import com.hbm.entity.missile.EntityRocketSoyuz;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerLaunchpadRocket;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.gui.GUILaunchpadRocket;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.special.ItemSatellite.EnumSatType;
import com.hbm.lib.Library;
import com.hbm.main.MainRegistry;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.util.BufferUtil;
import com.hbm.util.EnumUtil;
import com.hbm.util.Vec3NT;

import api.hbm.energymk2.IEnergyReceiverMK2;
import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import api.hbm.item.IDesignatorItem;
import api.hbm.redstoneoverradio.IRORInteractive;
import api.hbm.redstoneoverradio.IRORValueProvider;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityLaunchpadRocket extends TileEntityMachineBase implements IEnergyReceiverMK2, IFluidStandardReceiverMK2, IGUIProvider, IControlReceiver, IRORValueProvider, IRORInteractive {

	public long power;
	public static final long maxPower = 1_000_000;
	public static final long CONSUMPTION = 10_000;
	public FluidTank[] tanks;

	public static final int INDEX_STRUT1	= 0; // struts 1-5 on the support tower
	public static final int INDEX_STRUT2	= 1;
	public static final int INDEX_STRUT3	= 2;
	public static final int INDEX_STRUT4	= 3;
	public static final int INDEX_STRUT5	= 4;
	public static final int INDEX_CARRIAGE	= 5; // delivery carriage
	public static final int INDEX_ROTOR		= 6; // carriage deploy progress
	public static final int INDEX_TILT		= 7; // carriage tilt after ramming the buffer stops
	public static final int INDEX_GANGWAY	= 8; // access gangway
	public static final int INDEX_LIFT		= 9; // cargo lift in the tower centre
	public static final int INDEX_CAGE_FRONT	= 10; // lift cage gate on the tower side
	public static final int INDEX_CAGE_BACK	= 11; // lift cage gate on the ground entrance side
	public static final int INDEX_LIFT_GATE	= 12; // gate on the walkway-level shaft hole, facing the walkway

	//Strut1..5 stop on the Saturn V skin instead of the Soyuz core, must match the apollo model
	private static final float[] APOLLO_STRUT_STOP = {0.625F, 1.5625F, 2.3125F, 2.3125F, 0.9375F};

	public static final float LIFT_Y0 = 4.125F; // platform top at the bottom, pad-local y
	public static final float WALKWAY_Y = 51.625F; // walkway deck top = lift top stop = gangway hinge, pad-local y (Apollo command module level)
	public static final float LIFT_TRAVEL = WALKWAY_Y - LIFT_Y0;
	public static final float GANGWAY_HINGE_V = 1.5F; // gangway hinge at the front edge of the walkway, pad-local v (model z 5.5)
	public static final float GANGWAY_END_V = -3.15625F; // hull end of the lowered gangway, pad-local v (model z 0.84, at the Apollo hatch)
	public static final float GANGWAY_TILT_DEG = 6.1F; // the lowered gangway slopes down this much about its hinge: end top at 51.125 = hatch sill
	public static final float LIFT_U0 = -5.0F; // lift cage footprint, pad-local u
	public static final float LIFT_U1 = -3.0F;
	public static final float LIFT_V0 = 4.0F; // lift cage footprint, pad-local v
	public static final float LIFT_V1 = 6.0F;
	/** Ground exit columns tried around the lift's back gate. */
	private static final int GROUND_EXIT_TRIES = 9;
	private static final int LIFT_TICKS = 316; // same lift speed as 233 ticks over 35 blocks
	private static final int GATE_TICKS = 15;

	public float[] positions		= new float[13];
	public float[] prevPositions	= new float[13];
	public float[] speed			= new float[13];
	public float[] target			= new float[13];
	public float[] syncPositions	= new float[13];
	
	protected int turnProgress;

	public RocketStatus rocketStatus = RocketStatus.ABSENT;
	public ComponentStatus strutStatus = ComponentStatus.RETRACT;
	public ComponentStatus carriageStatus = ComponentStatus.RETRACT;
	public ComponentStatus rotorStatus = ComponentStatus.RETRACT;
	
	public static final int MODE_SATELLITE = 0;
	public static final int MODE_CARGO = 1;
	public int mode = MODE_SATELLITE;
	public int loadedType = -1;
	public boolean loadedApollo;
	public int fuelCountdown = 0;
	public static final int FUEL_DURATION = 15 * 20;

	public static final int COUNTDOWN_DURATION = 600;
	public int countdown;
	
	public static final int MAX_ROUTE_DELTA_V = 9_500;
	/** The Saturn V carries a little more than the Soyuz; fuel is spent in the same proportion (route delta-v / this x tank). */
	private static final int MAX_CREW_DELTA_V = 10_000;
	/** The gangway folds away when the countdown is this close to its end. */
	private static final int GANGWAY_RETRACT_TICKS = 100;
	/** Height of the hatch box's feet above the rocket's base; the box is 2.0 high and 1.6 wide, so it stays clear of the lowered gangway's end (0.84 from the axis) and still covers the hatch. */
	private static final double HATCH_Y = EntityApolloModule.CM_BASE_Y - 0.3D;
	private static final int CARGO_FUEL = 100_000;
	/** inventory slots for the four satellite payloads */
	public static final int[] SATELLITE_SLOTS = new int[] { 2, 28, 29, 30 };
	/** lang key of the reason the loaded plate can't be flown, synced for the GUI */
	public String routeError;
	
	private AudioWrapper[] audios;
	
	private EntityApolloHatch hatch;
	/** players seated in the command module, synced for the GUI */
	public int crewSeated;

	private Integer targetX;
	private Integer targetZ;

	protected ModulePortManFluidAdaptive moduleFluidPorts;
	protected ModulePortManPower modulePowerPorts;

	public TileEntityLaunchpadRocket() {
		super(31);
		tanks = new FluidTank[2];
		tanks[0] = new FluidTank(Fluids.KEROSENE_REFORM, 128_000);
		tanks[1] = new FluidTank(Fluids.OXYGEN, 128_000);
		
		this.audios = new AudioWrapper[3];

		moduleFluidPorts = new ModulePortManFluidAdaptive(this).setInputTanks(getReceivingTanks());
		modulePowerPorts = new ModulePortManPower(this);
	}

	protected PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10);
			ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
			
			cachedPorts = new PortDef[] {
					PortDef.make(xCoord + dir.offsetX * 2 + rot.offsetX * 1, yCoord + 1, zCoord + dir.offsetZ * 2 + rot.offsetZ * 1, dir),
					PortDef.make(xCoord + dir.offsetX * 2 - rot.offsetX * 1, yCoord + 1, zCoord + dir.offsetZ * 2 - rot.offsetZ * 1, dir),
					PortDef.make(xCoord + dir.offsetX * 2 - rot.offsetX * 7, yCoord + 1, zCoord + dir.offsetZ * 2 - rot.offsetZ * 7, dir),
					PortDef.make(xCoord + dir.offsetX * 2 - rot.offsetX * 9, yCoord + 1, zCoord + dir.offsetZ * 2 - rot.offsetZ * 9, dir),
					PortDef.make(xCoord - dir.offsetX * 10 + rot.offsetX * 1, yCoord + 1, zCoord - dir.offsetZ * 10 + rot.offsetZ * 1, dir.getOpposite()),
					PortDef.make(xCoord - dir.offsetX * 10 - rot.offsetX * 1, yCoord + 1, zCoord - dir.offsetZ * 10 - rot.offsetZ * 1, dir.getOpposite()),
					PortDef.make(xCoord - dir.offsetX * 10 - rot.offsetX * 7, yCoord + 1, zCoord - dir.offsetZ * 10 - rot.offsetZ * 7, dir.getOpposite()),
					PortDef.make(xCoord - dir.offsetX * 10 - rot.offsetX * 9, yCoord + 1, zCoord - dir.offsetZ * 10 - rot.offsetZ * 9, dir.getOpposite()),

					PortDef.make(xCoord + dir.offsetX * 1 - rot.offsetX * 10, yCoord + 1, zCoord + dir.offsetZ * 1 - rot.offsetZ * 10, rot.getOpposite()),
					PortDef.make(xCoord - dir.offsetX * 1 - rot.offsetX * 10, yCoord + 1, zCoord - dir.offsetZ * 1 - rot.offsetZ * 10, rot.getOpposite()),
					PortDef.make(xCoord - dir.offsetX * 7 - rot.offsetX * 10, yCoord + 1, zCoord - dir.offsetZ * 7 - rot.offsetZ * 10, rot.getOpposite()),
					PortDef.make(xCoord - dir.offsetX * 9 - rot.offsetX * 10, yCoord + 1, zCoord - dir.offsetZ * 9 - rot.offsetZ * 10, rot.getOpposite()),
			};
		}
		return cachedPorts;
	}

	@Override
	public String getName() {
		return "container.launchpadRocket";
	}

	@Override
	public void updateEntity() {
		
		if(!worldObj.isRemote) {

			moduleFluidPorts.update(getPorts());
			modulePowerPorts.update(getPorts());
			
			if(hasApolloLoaded()) {
				this.routeError = RouteLaunch.checkCrew(worldObj, slots[27], MAX_CREW_DELTA_V);
			} else {
				this.routeError = mode != MODE_SATELLITE || !hasSatelliteLoaded() ? null : RouteLaunch.check(worldObj, slots[27], getLoadedSatellites(), MAX_ROUTE_DELTA_V);
			}
			
			this.power = Library.chargeTEFromItems(slots, 8, power, maxPower);
			
			tanks[0].loadTank(4, 5, slots);
			tanks[1].loadTank(6, 7, slots);
			
			if(!hasRocketLoaded()) {
				
				boolean isMoving = false;
				for(int i = 0; i < this.positions.length; i++) {
					if(isLiftIndex(i)) continue;
					if(!this.finishedMoving(i)) {
						isMoving = true;
						break;
					}
				}
				
				// if all parts are currently idle, set the status back to absent and prepare new loading procedure
				if(!isMoving) this.rocketStatus = rocketStatus.ABSENT;
				
				this.loadedType = -1;
			} else {
				this.loadedType = this.slots[0].getItemDamage();
			}
			this.loadedApollo = hasApolloLoaded();
			
			// the lift runs independently of the power supply
			this.stepLift();
			
			if(this.power >= CONSUMPTION) {
				this.updateStates();
				this.setTarget(INDEX_GANGWAY, this.canBoard(), 60);
				this.move();
				this.power -= CONSUMPTION;
			}
			
			this.updateHatch();
			this.carryEntities();
			
			for(int i = 0; i <= INDEX_STRUT5; i++) {
				
				if(this.finishedMoving(i) && this.wasMoving(i)) {
					ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10);
					ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
					double x = xCoord + 0.5 - dir.offsetX * 4 + rot.offsetX * 2;
					double z = zCoord + 0.5 - dir.offsetZ * 4 + rot.offsetZ * 2;
					worldObj.playSoundEffect(x, yCoord + 25, z, "hbm:door.sliding_seal_stop", 35F, 0.75F);
				}
			}
			
			this.networkPackNT(300);
			
		} else {
			
			for(int i = 0; i < this.positions.length; i++) {

				this.prevPositions[i] = this.positions[i];

				if(this.turnProgress > 0) {
					this.positions[i] = this.positions[i] + ((this.syncPositions[i] - this.positions[i]) / (float) this.turnProgress);
					--this.turnProgress;
				} else {
					this.positions[i] = this.syncPositions[i];
				}
			}
			
			this.carryEntities();
			
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10);
			ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
			
			double x = xCoord + 0.5 - dir.offsetX * 4 - rot.offsetX * 4;
			double z = zCoord + 0.5 - dir.offsetZ * 4 - rot.offsetZ * 4;
			
			if((this.rocketStatus == RocketStatus.FUELING || this.rocketStatus == RocketStatus.READY || this.rocketStatus == RocketStatus.LAUNCHING) &&
					this.hasOxidizer() && MainRegistry.proxy.me().getDistanceSq(xCoord + 0.5, yCoord + 2, zCoord + 0.5) <= 100 * 100) {

				NBTTagCompound data = new NBTTagCompound();
				data.setString("type", "tower");
				data.setFloat("lift", 0F);
				data.setFloat("base", 0.5F);
				data.setFloat("max", 2F);
				data.setInteger("life", 70 + worldObj.rand.nextInt(30));
				data.setDouble("posX", x + worldObj.rand.nextGaussian() * 0.75);
				data.setDouble("posZ", z + worldObj.rand.nextGaussian() * 0.75);
				data.setDouble("posY", yCoord + 4);
				data.setBoolean("noWind", true);
				data.setFloat("alphaMod", 2F);
				data.setFloat("strafe", 0.075F);
				for(int i = 0; i < 3; i++) MainRegistry.proxy.effectNT(data);
			}
			
			List<EntityRocketSoyuz> entities = worldObj.getEntitiesWithinAABB(EntityRocketSoyuz.class, AxisAlignedBB.getBoundingBox(x - 1, yCoord + 4, z - 1, x + 1, yCoord + 14, z + 1));
			
			if(!entities.isEmpty() || (this.rocketStatus == RocketStatus.LAUNCHING && this.countdown <= 20)) {
				
				NBTTagCompound data = new NBTTagCompound();
				data.setString("type", "smoke");
				data.setString("mode", "shockRand");
				data.setInteger("count", 50);
				data.setDouble("strength", worldObj.rand.nextGaussian() * 3 + 6);
				data.setDouble("posX", x);
				data.setDouble("posY", yCoord + 1);
				data.setDouble("posZ", z);
				
				MainRegistry.proxy.effectNT(data);
			}
			
			handleSound(0, this.rocketStatus == rocketStatus.LAUNCHING);
			handleSound(1, this.power >= CONSUMPTION && this.positions[INDEX_CARRIAGE] > 0 && this.positions[INDEX_CARRIAGE] < 1);
			handleSound(2, this.power >= CONSUMPTION && this.positions[INDEX_ROTOR] > 0 && this.positions[INDEX_ROTOR] < 1);
		}
	}
	
	protected void handleSound(int index, boolean isRunning) {
		
		if(isRunning) {
			
			if(this.audios[index] == null) {
				this.audios[index] = createSound(index);
				this.audios[index].startSound();
				
			} else if(!this.audios[index].isPlaying()){
				this.audios[index].stopSound();
				this.audios[index] = createSound(index);
				this.audios[index].startSound();
			}

			Vec3NT pos = getSoundPosition(index);
			this.audios[index].keepAlive();
			this.audios[index].updatePosition((float) pos.xCoord, (float) pos.yCoord, (float) pos.zCoord);
			
		} else {
			if(this.audios[index] != null) {
				this.audios[index].stopSound();
				this.audios[index] = null;

				Vec3NT pos = getSoundPosition(index);
				if(index == 1) MainRegistry.proxy.playSoundClient((float) pos.xCoord, (float) pos.yCoord, (float) pos.zCoord, "hbm:door.garage_stop", 35F, 1F);
				if(index == 2) MainRegistry.proxy.playSoundClient((float) pos.xCoord, (float) pos.yCoord, (float) pos.zCoord, "hbm:door.wgh_big_stop", 35F, 0.75F);
			}
		}
	}
	
	protected AudioWrapper createSound(int index) {
		
		Vec3NT pos = getSoundPosition(index);
		
		if(index == 0) return MainRegistry.proxy.getLoopedSound("hbm:block.soyuzReady", (float) pos.xCoord, (float) pos.yCoord, (float) pos.zCoord, 2.0F, 100F, 1.0F, 10);
		if(index == 1) return MainRegistry.proxy.getLoopedSound("hbm:door.garage_move", (float) pos.xCoord, (float) pos.yCoord, (float) pos.zCoord, 2.0F, 35F, 1.0F, 10);
		if(index == 2) return MainRegistry.proxy.getLoopedSound("hbm:door.wgh_big_start", (float) pos.xCoord, (float) pos.yCoord, (float) pos.zCoord, 2.0F, 50F, 0.75F, 10);
		
		return null;
	}
	
	protected Vec3NT getSoundPosition(int index) {

		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10);
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		
		double x = xCoord + 0.5 - dir.offsetX * 4 - rot.offsetX * 4;
		double y = yCoord;
		double z = zCoord + 0.5 - dir.offsetZ * 4 - rot.offsetZ * 4;
		
		if(index == 1) {
			double dist = 24 + 20.5 * (1 - this.positions[INDEX_CARRIAGE]);
			x -= rot.offsetX * dist;
			z -= rot.offsetZ * dist;
		}
		
		if(index == 2) {
			double dist = 18 + 20.5 * (1 - this.positions[INDEX_CARRIAGE]);
			x -= rot.offsetX * dist;
			z -= rot.offsetZ * dist;
		}
		
		return new Vec3NT(x, y + 4, z);
	}
	
	public void updateStates() {
		
		if(this.rocketStatus == RocketStatus.ABSENT) {
			
			/// RETURN BEHAVIOR ///
			
			// retract all struts
			if(this.strutStatus == ComponentStatus.DEPLOY) {
				this.strutStatus = ComponentStatus.RETRACT;
				
				for(int i = 0; i <= INDEX_STRUT5; i++) {
					setTarget(i, false, 60 + worldObj.rand.nextInt(21)); // 3-4 seconds
				}
			}
			
			// first send away the carriage
			if(this.carriageStatus == ComponentStatus.DEPLOY) {
				this.carriageStatus = ComponentStatus.RETRACT;
				setTarget(INDEX_CARRIAGE, false, 100); // 5 seconds
			}
			
			// once carriage has stopped, tilt, then retract rotor
			if(this.carriageStatus == ComponentStatus.RETRACT && this.finishedMoving(INDEX_CARRIAGE)) {
				// if the carriage has hit the buffer stops, tilt
				if(wasMoving(INDEX_CARRIAGE)) setTarget(INDEX_TILT, true, 3);
				
				// after tilt has returned
				if(this.target[INDEX_TILT] == 0 && this.rotorStatus == ComponentStatus.DEPLOY) {
					this.rotorStatus = ComponentStatus.RETRACT;
					setTarget(INDEX_ROTOR, false, 100); // 5 seconds
				}
			}

			// return tilt
			if(this.target[INDEX_TILT] > 0 && this.finishedMoving(INDEX_TILT)) {
				setTarget(INDEX_TILT, false, 3);
			}
			
			/// DEPLOY BEHAVIOR ///
			
			// start if rocket is loaded and all relevant components are fully retracted
			if(this.hasRocketLoaded() &&
					this.carriageStatus == ComponentStatus.RETRACT && this.finishedMoving(INDEX_CARRIAGE) &&
					this.rotorStatus == ComponentStatus.RETRACT && this.finishedMoving(INDEX_ROTOR)) {
				
				// deploy carriage
				this.carriageStatus = ComponentStatus.DEPLOY;
				setTarget(INDEX_CARRIAGE, true, 200); // 10 seconds

				this.rocketStatus = RocketStatus.LOADING;
				return; // always return on status change
			}
		}
		
		if(this.rocketStatus == RocketStatus.LOADING) {
			
			// once carriage has returned, start rotor and lift the rocket onto the launch pad
			if(this.rotorStatus == ComponentStatus.RETRACT && this.finishedMoving(INDEX_CARRIAGE)) {
				this.rotorStatus = ComponentStatus.DEPLOY;
				setTarget(INDEX_ROTOR, true, 200); // 10 seconds
			}
			
			if(this.carriageStatus == ComponentStatus.DEPLOY && this.finishedMoving(INDEX_CARRIAGE) &&
					this.rotorStatus == ComponentStatus.DEPLOY && this.finishedMoving(INDEX_ROTOR)) {

				// once carriage and rotor are deployed, extend struts
				if(this.strutStatus == ComponentStatus.RETRACT) {
					this.strutStatus = ComponentStatus.DEPLOY;
					
					for(int i = 0; i <= INDEX_STRUT5; i++) {
						int duration = 60 + worldObj.rand.nextInt(21); // 3-4 seconds
						if(hasApolloLoaded()) {
							setTarget(i, 1F - APOLLO_STRUT_STOP[i] / strutExtension(i), duration);
						} else {
							setTarget(i, true, duration);
						}
					}
				} else {

					// if struts are fully deployed, the rocket is in place, start fueling
					boolean strutsDeployed = true;
					for(int i = 0; i <= INDEX_STRUT5; i++) {
						if(!this.finishedMoving(i)) strutsDeployed = false;
					}
					
					if(strutsDeployed) {
						this.fuelCountdown = FUEL_DURATION;
						this.rocketStatus = RocketStatus.FUELING;
						return; // always return on status change
					}
				}
			}
		}
		
		if(this.rocketStatus == RocketStatus.FUELING) {
			
			if(this.hasAllFuel()) {
				if(this.fuelCountdown > 0) {
					this.fuelCountdown--;
				} else {
					this.rocketStatus = RocketStatus.READY;
					return; // always return on status change
				}
			}
		}
		
		if(this.rocketStatus == RocketStatus.READY) {
			
			// should the fuel somehow not be present during this phase, reset phase back to fueling
			if(!this.hasAllFuel()) {
				this.fuelCountdown = FUEL_DURATION;
				this.rocketStatus = RocketStatus.FUELING;
				return; // always return on status change
			}
		}
		
		if(this.rocketStatus == RocketStatus.LAUNCHING) {
			
			// return carriage
			if(this.carriageStatus == ComponentStatus.DEPLOY) {
				this.carriageStatus = ComponentStatus.RETRACT;
				this.setTarget(INDEX_CARRIAGE, false, 100); // 5 seconds
				
			// return rotor
			}
			
			if(this.carriageStatus == ComponentStatus.RETRACT && this.finishedMoving(INDEX_CARRIAGE)) {
				if(wasMoving(INDEX_CARRIAGE)) setTarget(INDEX_TILT, true, 3);
				
				if(this.target[INDEX_TILT] == 0 && this.rotorStatus == ComponentStatus.DEPLOY) {
					this.rotorStatus = ComponentStatus.RETRACT;
					setTarget(INDEX_ROTOR, false, 100); // 5 seconds
				}
			}

			if(this.target[INDEX_TILT] > 0 && this.finishedMoving(INDEX_TILT)) {
				setTarget(INDEX_TILT, false, 3);
			}
			
			if(this.countdown > 0) {
				this.countdown--;
				
				if(countdown % 100 == 0 && countdown > 0) worldObj.playSoundEffect(xCoord, yCoord, zCoord, "hbm:alarm.hatch", 100F, 1.1F);

				if(countdown == 20) worldObj.playSoundEffect(xCoord, yCoord, zCoord, "hbm:entity.soyuzTakeoff", 100F, 1.1F);
				
			} else {
				
				if(canLaunch()) {
					this.rocketStatus = RocketStatus.ABSENT;
					this.liftOff();
				} else {
					this.rocketStatus = RocketStatus.READY;
				}
				
				for(int i = 0; i <= INDEX_STRUT5; i++) {
					setTarget(i, false, 18 + worldObj.rand.nextInt(8)); //1 second
				}
			}
		}
	}
	
	public boolean hasRocketLoaded() { return slots[0] != null && (slots[0].getItem() == ModItems.missile_soyuz || slots[0].getItem() == ModItems.missile_apollo); }
	/** The Apollo always flies its crew along the route board, whatever the mode buttons say. Reads the inventory, so only the server and an open GUI know it. */
	public boolean hasApolloLoaded() { return slots[0] != null && slots[0].getItem() == ModItems.missile_apollo; }
	
	/** Position of the rocket's base on the pad. */
	private Vec3 getRocketPos() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10);
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		
		return Vec3.createVectorHelper(xCoord + 0.5 - dir.offsetX * 4 - rot.offsetX * 4, yCoord + 4, zCoord + 0.5 - dir.offsetZ * 4 - rot.offsetZ * 4);
	}
	
	/** Rotation of the pad model in degrees, the stack is drawn turned the same way. */
	public float getPadRotation() {
		switch(this.getBlockMetadata() - 10) {
		case 2: return 90F;
		case 4: return 180F;
		case 3: return 270F;
		default: return 0F;
		}
	}
	
	/** World position of a seat in the command module. */
	public Vec3 getCrewSeatPos(int index) {
		Vec3 rocket = getRocketPos();
		double[] offset = EntityApolloModule.seatOffset(index, getPadRotation(), false, false);
		
		return Vec3.createVectorHelper(rocket.xCoord + offset[0], rocket.yCoord + offset[1], rocket.zCoord + offset[2]);
	}
	
	/** Seated crew look away from the hatch, which faces the tower. */
	public float getCrewYaw() {
		ForgeDirection rot = ForgeDirection.getOrientation(this.getBlockMetadata() - 10).getRotation(ForgeDirection.UP);
		return (float) Math.toDegrees(Math.atan2(rot.offsetX, -rot.offsetZ));
	}
	
	/**
	 * A free standing spot on the ground just outside the lift cage's back (ground-entrance) gate, where the crew
	 * waits beside the pad when the gangway is retracted or the rocket is lost. Tries a few neighbouring columns,
	 * then falls back to the highest ground of the first one.
	 */
	public double[] getGroundExit() {
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10);
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		double u = (LIFT_U0 + LIFT_U1) / 2D;

		double firstX = 0D;
		double firstZ = 0D;

		for(int i = 0; i < GROUND_EXIT_TRIES; i++) {
			double side = (i % 3 - 1) * 0.75D;
			double out = 1D + i / 3 * 0.75D;
			double x = xCoord + 0.5D + dir.offsetX * (u + side) + rot.offsetX * (LIFT_V1 + out);
			double z = zCoord + 0.5D + dir.offsetZ * (u + side) + rot.offsetZ * (LIFT_V1 + out);

			if(i == 0) {
				firstX = x;
				firstZ = z;
			}

			double y = standingHeight(x, z);
			if(!Double.isNaN(y)) return new double[] { x, y, z };
		}

		return new double[] { firstX, worldObj.getTopSolidOrLiquidBlock(MathHelper.floor_double(firstX), MathHelper.floor_double(firstZ)), firstZ };
	}

	/** Height a player can stand at on this column (the ground, no liquid, room for 0.6 x 1.8), or NaN. */
	private double standingHeight(double x, double z) {
		int blockX = MathHelper.floor_double(x);
		int blockZ = MathHelper.floor_double(z);
		int top = worldObj.getTopSolidOrLiquidBlock(blockX, blockZ);

		// stay on the ground beside the pad, never on top of the tower that shares these columns
		if(top <= 0 || top > yCoord + 3) return Double.NaN;
		if(worldObj.getBlock(blockX, top, blockZ).getMaterial().isLiquid()) return Double.NaN;
		if(worldObj.getBlock(blockX, top - 1, blockZ).getMaterial().isLiquid()) return Double.NaN;

		AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x - 0.3D, top, z - 0.3D, x + 0.3D, top + 1.8D, z + 0.3D);

		return worldObj.func_147461_a(box).isEmpty() ? top : Double.NaN;
	}

	/** The gangway reaches the hatch while a fuelled Apollo waits on the pad, until shortly before lift-off. */
	private boolean canBoard() {
		if(!hasApolloLoaded()) return false;
		
		return this.rocketStatus == RocketStatus.FUELING || this.rocketStatus == RocketStatus.READY
				|| (this.rocketStatus == RocketStatus.LAUNCHING && this.countdown > GANGWAY_RETRACT_TICKS);
	}
	
	public boolean isGangwayOut() {
		return this.positions[INDEX_GANGWAY] >= 1F;
	}
	
	public boolean isReadyToLaunch() {
		return this.rocketStatus == RocketStatus.READY && canLaunch();
	}
	
	/** Keeps the boarding hatch alive while the Apollo waits on the pad, lets the crew launch by jumping. */
	private void updateHatch() {
		boolean waiting = hasApolloLoaded() && this.rocketStatus != RocketStatus.ABSENT && this.rocketStatus != RocketStatus.LOADING;
		
		if(!waiting) {
			this.killHatch();
			this.crewSeated = 0;
			return;
		}
		
		if(this.hatch == null || this.hatch.isDead) {
			Vec3 rocket = getRocketPos();
			
			this.hatch = new EntityApolloHatch(worldObj, this);
			this.hatch.setPosition(rocket.xCoord, rocket.yCoord + HATCH_Y, rocket.zCoord);
			worldObj.spawnEntityInWorld(this.hatch);
		}
		
		List<EntityCrewSeat> occupied = this.hatch.getOccupiedSeats();
		this.crewSeated = occupied.size();
		
		if(this.rocketStatus == RocketStatus.READY) {
			for(EntityCrewSeat seat : occupied) {
				if(((EntityPlayer) seat.riddenByEntity).isJumping) {
					this.launch();
					break;
				}
			}
		}
	}
	
	private void killHatch() {
		if(!worldObj.isRemote && this.hatch != null) {
			this.hatch.setDead();
			this.hatch = null;
		}
	}

	public boolean hasSatelliteLoaded() {
		for(int slot : SATELLITE_SLOTS) if(slots[slot] != null) return true;
		return false;
	}
	public ItemStack[] getLoadedSatellites() {
		ItemStack[] loaded = new ItemStack[SATELLITE_SLOTS.length];
		for(int i = 0; i < SATELLITE_SLOTS.length; i++) loaded[i] = slots[SATELLITE_SLOTS[i]];
		return loaded;
	}
	private boolean isSatelliteSlot(int slot) {
		for(int satelliteSlot : SATELLITE_SLOTS) if(satelliteSlot == slot) return true;
		return false;
	}
	public boolean finishedMoving(int index) { return this.positions[index] == this.target[index]; }
	public boolean wasMoving(int index) { return this.positions[index] != this.prevPositions[index]; }
	
	public boolean hasAllFuel() {
		return hasJetFuel() && hasOxidizer();
	}

	public int getFuelRequired() {
		if(hasApolloLoaded()) return RouteLaunch.crewRouteFuel(slots[27], tanks[0].getMaxFill(), MAX_CREW_DELTA_V);
		if(mode == MODE_CARGO) return CARGO_FUEL;
		return RouteLaunch.routeFuel(slots[27], tanks[0].getMaxFill(), MAX_ROUTE_DELTA_V);
	}

	public boolean hasJetFuel() { return this.tanks[0].getFill() >= getFuelRequired(); }
	public boolean hasOxidizer() { return this.tanks[1].getFill() >= getFuelRequired(); }
	
	public static float strutExtension(int strut) {
		return strut == INDEX_STRUT5 ? 3F : 4.5F;
	}

	public void setTarget(int index, boolean deploy, int duration) {
		setTarget(index, deploy ? 1F : 0F, duration);
	}

	public void setTarget(int index, float target, int duration) {
		this.target[index] = target;
		this.speed[index] = 1F / duration;
	}
	
	public void move() {
		
		for(int i = 0; i < this.positions.length; i++) {
			if(isLiftIndex(i)) continue;
			this.step(i);
		}
	}

	private static boolean isLiftIndex(int i) {
		return i == INDEX_LIFT || i == INDEX_CAGE_FRONT || i == INDEX_CAGE_BACK || i == INDEX_LIFT_GATE;
	}
	
	private void step(int i) {
		
		this.prevPositions[i] = this.positions[i];
		
		if(Math.abs(this.positions[i] - this.target[i]) <= this.speed[i]) {
			this.positions[i] = this.target[i];
		} else if(this.positions[i] < this.target[i]) {
			this.positions[i] += this.speed[i];
		} else {
			this.positions[i] -= this.speed[i];
		}
	}
	
	public void toggleLift() {
		this.target[INDEX_LIFT] = this.target[INDEX_LIFT] > 0F ? 0F : 1F;
		this.speed[INDEX_LIFT] = 1F / LIFT_TICKS;
	}
	
	private void stepLift() {
		for(int i = 0; i < this.positions.length; i++) {
			if(isLiftIndex(i)) this.prevPositions[i] = this.positions[i];
		}

		boolean moving = this.positions[INDEX_LIFT] != this.target[INDEX_LIFT];

		if(moving) {
			// close the tower gate first, then the cage front once the tower gate is shut; the back gate closes right away
			setTarget(INDEX_LIFT_GATE, false, GATE_TICKS);
			if(this.positions[INDEX_LIFT_GATE] <= 0F) setTarget(INDEX_CAGE_FRONT, false, GATE_TICKS);
			setTarget(INDEX_CAGE_BACK, false, GATE_TICKS);

			// only move the lift while every gate is closed
			if(this.positions[INDEX_LIFT_GATE] <= 0F && this.positions[INDEX_CAGE_FRONT] <= 0F && this.positions[INDEX_CAGE_BACK] <= 0F) {
				this.step(INDEX_LIFT);
			}
		}

		// at the bottom the back gate opens, at the top the front and then the tower gate
		if(this.positions[INDEX_LIFT] <= 0F && this.target[INDEX_LIFT] <= 0F) {
			setTarget(INDEX_CAGE_FRONT, false, GATE_TICKS);
			setTarget(INDEX_LIFT_GATE, false, GATE_TICKS);
			setTarget(INDEX_CAGE_BACK, true, GATE_TICKS);
		} else if(this.positions[INDEX_LIFT] >= 1F && this.target[INDEX_LIFT] >= 1F) {
			setTarget(INDEX_CAGE_BACK, false, GATE_TICKS);
			setTarget(INDEX_CAGE_FRONT, true, GATE_TICKS);
			if(this.positions[INDEX_CAGE_FRONT] >= 1F) setTarget(INDEX_LIFT_GATE, true, GATE_TICKS);
		}

		this.step(INDEX_CAGE_FRONT);
		this.step(INDEX_CAGE_BACK);
		this.step(INDEX_LIFT_GATE);
	}
	
	private void carryEntities() {
		
		double oldTop = yCoord + LIFT_Y0 + LIFT_TRAVEL * this.prevPositions[INDEX_LIFT];
		double newTop = yCoord + LIFT_Y0 + LIFT_TRAVEL * this.positions[INDEX_LIFT];
		if(oldTop == newTop) return;
		
		double lower = Math.min(oldTop, newTop) - 0.75;
		double upper = Math.max(oldTop, newTop) + 0.05;
		
		ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - 10);
		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		double ax = xCoord + 0.5 + dir.offsetX * LIFT_U0 + rot.offsetX * LIFT_V0;
		double az = zCoord + 0.5 + dir.offsetZ * LIFT_U0 + rot.offsetZ * LIFT_V0;
		double bx = xCoord + 0.5 + dir.offsetX * LIFT_U1 + rot.offsetX * LIFT_V1;
		double bz = zCoord + 0.5 + dir.offsetZ * LIFT_U1 + rot.offsetZ * LIFT_V1;
		double minX = Math.min(ax, bx) + 0.01;
		double maxX = Math.max(ax, bx) - 0.01;
		double minZ = Math.min(az, bz) + 0.01;
		double maxZ = Math.max(az, bz) - 0.01;
		
		List<Entity> entities = worldObj.getEntitiesWithinAABB(Entity.class, AxisAlignedBB.getBoundingBox(minX, lower, minZ, maxX, upper, maxZ));
		
		for(Entity entity : entities) {
			if(entity instanceof EntityPlayer && !worldObj.isRemote) continue;
			if(entity.boundingBox.minY >= lower && entity.boundingBox.minY <= upper) {
				double delta = entity.boundingBox.minY - newTop;
				entity.moveEntity(0, -delta, 0);
				entity.onGround = true;
				entity.motionY = 0;
				entity.fallDistance = 0;
			}
		}
	}
	
	/** Top of the lowered gangway deck at pad-local v (GANGWAY_END_V..GANGWAY_HINGE_V). */
	public static float gangwayDeckY(float v) {
		return WALKWAY_Y - (GANGWAY_HINGE_V - v) * (float) Math.tan(Math.toRadians(GANGWAY_TILT_DEG));
	}

	public float getInterpPos(int index, float interp) {
		return prevPositions[index] + (positions[index] - prevPositions[index]) * interp;
	}

	private boolean confirmTarget() {
		if (slots[1] != null) {
			this.targetX = slots[1].stackTagCompound.getInteger("xCoord");
			this.targetZ = slots[1].stackTagCompound.getInteger("zCoord");
			
			return true;
		}
		
		return this.targetX != null && this.targetZ != null;
	}
	
	public boolean canLaunch() {
		
		// prerequisites for all modes
		if(this.loadedType < 0) return false;
		if(!this.hasAllFuel()) return false;
		if(this.power < CONSUMPTION) return false;
		
		// the Apollo flies one way along the route board and needs somebody aboard
		if(hasApolloLoaded()) return this.routeError == null && this.crewSeated > 0;
		
		// at least one cargo slot must be occupied
		if(this.mode == MODE_CARGO) {
			if(confirmTarget()) {
				for(int i = 9; i < 27; i++) {
					if(slots[i] != null) return true;
				}
			}

			return false;
			
		// checks for satellites and the optional orbital module
		} else {
			
			if(this.orbital() == 1) return false;
			if(!hasSatelliteLoaded()) return false;
			if(!CelestialRegistry.canHoldSatellites(worldObj)) return false;
			if(this.routeError != null) return false;

			return true;
		}
	}
	
	public void liftOff() {

		if(hasApolloLoaded()) {
			liftOffApollo();
			return;
		}
		
		Vec3 rocketPos = getRocketPos();
		double x = rocketPos.xCoord;
		double y = rocketPos.yCoord;
		double z = rocketPos.zCoord;
		
		EntityRocketSoyuz soyuz = new EntityRocketSoyuz(worldObj);
		soyuz.setSkin(this.loadedType);
		soyuz.mode = this.mode == MODE_CARGO ? 1 : 0;
		soyuz.setLocationAndAngles(x, y, z, 0, 0);
		worldObj.spawnEntityInWorld(soyuz);

		int fuel = getFuelRequired();
		tanks[0].setFill(tanks[0].getFill() - fuel);
		tanks[1].setFill(tanks[1].getFill() - fuel);
		
		if(this.mode == MODE_CARGO) {
			List<ItemStack> payload = new ArrayList<>();
			for(int i = 9; i < 27; i++) { payload.add(slots[i]); slots[i] = null; }
			soyuz.setPayload(payload);

			soyuz.targetX = this.targetX;
			soyuz.targetZ = this.targetZ;
			this.targetX = this.targetZ = null;
		} else {
			List<ItemStack> satellites = new ArrayList<>();
			boolean useOrbiter = this.orbital() == 2;

			for(int slot : SATELLITE_SLOTS) {
				if(slots[slot] != null) {
					satellites.add(slots[slot]);
					slots[slot] = null;
				}
			}

			soyuz.setPayload(satellites);
			soyuz.setRoutePlate(slots[27]);
			if(useOrbiter) slots[3] = null;
			slots[27] = null;
		}
		
		slots[0] = null;
		this.markChanged();
	}
	
	private void liftOffApollo() {
		
		Vec3 rocketPos = getRocketPos();
		
		EntityRocketApollo apollo = new EntityRocketApollo(worldObj);
		apollo.setPadRotation(getPadRotation());
		apollo.setLocationAndAngles(rocketPos.xCoord, rocketPos.yCoord, rocketPos.zCoord, 0, 0);
		apollo.setGroundExit(getGroundExit());
		worldObj.spawnEntityInWorld(apollo);
		
		// the crew stays in its seats, they now belong to the rocket
		if(this.hatch != null) this.hatch.transferSeats(apollo);
		this.killHatch();
		
		int fuel = getFuelRequired();
		tanks[0].setFill(tanks[0].getFill() - fuel);
		tanks[1].setFill(tanks[1].getFill() - fuel);
		
		List<ItemStack> cargo = new ArrayList<>();
		for(int i = 9; i < 27; i++) { cargo.add(slots[i]); slots[i] = null; }
		
		apollo.setPayload(cargo);
		apollo.setRoutePlate(slots[27]);
		slots[27] = null;
		slots[0] = null;
		this.markChanged();
	}
	
	/**
	 * Returns 0 if no orbital module is required, 1 if it is required and missing, 2 if the orbital module is required and loaded.
	 * Cargo mode and the Apollo never require one, satellite mode only for satellites that need an orbiter.
	 */
	public int orbital() {
		if(this.mode == MODE_CARGO || hasApolloLoaded()) return 0;

		boolean required = false;
		for(int slot : SATELLITE_SLOTS) {
			if(needsOrbiter(slots[slot])) {
				required = true;
				break;
			}
		}

		if(required) {
			if(slots[3] != null && slots[3].getItem() == ModItems.missile_soyuz_lander) return 2;
			return 1;
		}
		return 0;
	}
	
	public static boolean needsOrbiter(ItemStack stack) {
		return stack != null && (stack.getItem() == ModItems.sat_gerald || stack.getItemDamage() == EnumSatType.MINER_LUNAR.ordinal());
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(slot == 0) return stack.getItem() == ModItems.missile_soyuz || stack.getItem() == ModItems.missile_apollo;
		if(slot == 1) return stack.getItem() instanceof IDesignatorItem;
		if(isSatelliteSlot(slot)) return stack.getItem() instanceof ISatChip && mode == MODE_SATELLITE && !hasApolloLoaded();
		if(slot == 3) return stack.getItem() == ModItems.missile_soyuz_lander && mode != MODE_CARGO && !hasApolloLoaded();
		if(slot == 4) return this.isFluidContainer(stack, tanks[0]);
		if(slot == 5) return false;
		if(slot == 6) return this.isFluidContainer(stack, tanks[1]);
		if(slot == 7) return false;
		if(slot == 8) return this.isBattery(stack);
		if(slot == 27) return (mode != MODE_CARGO || hasApolloLoaded()) && stack.getItem() instanceof ItemRoutePlate;
		if(slot > 8) {
			if(mode != MODE_CARGO && !hasApolloLoaded()) return false;
			// only allow items not compatible with slots 0-3
			for(int i = 0; i <= 3; i++) if(isItemValidForSlot(i, stack)) return false;
			return true;
		}
		return true;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return new int[] {
				0, 2, 3,	// rocket, satellites, orbital module
				9, 10, 11,	// cargo
				12, 13, 14,
				15, 16, 17,
				18, 19, 20,
				21, 22, 23,
				24, 25, 26,
				28, 29, 30	// additional satellite slots
		};
	}
	
	@Override
	public String[] getFunctionInfo() {
		return new String[] {
			PREFIX_VALUE + "state",
			PREFIX_VALUE + "countdown",
			PREFIX_VALUE + "power",
			PREFIX_VALUE + "fuel",
			PREFIX_VALUE + "oxidizer",
			PREFIX_VALUE + "canlaunch",
			PREFIX_VALUE + "cargomode",
			PREFIX_FUNCTION + "launch",
			PREFIX_FUNCTION + "launch" + NAME_SEPARATOR + "x" + PARAM_SEPARATOR + "z",
			PREFIX_FUNCTION + "setcargomode" + NAME_SEPARATOR + "on/off",
		};
	}

	@Override
	public String provideRORValue(String name) {
		if((PREFIX_VALUE + "state").equals(name))		return "" + this.rocketStatus;
		if((PREFIX_VALUE + "countdown").equals(name))	return "" + this.countdown;
		if((PREFIX_VALUE + "power").equals(name))		return "" + this.power;
		if((PREFIX_VALUE + "fuel").equals(name))		return "" + this.tanks[0].getFill();
		if((PREFIX_VALUE + "oxidizer").equals(name))	return "" + this.tanks[1].getFill();
		if((PREFIX_VALUE + "canlaunch").equals(name))	return this.canLaunch() ? "1" : "0";
		if((PREFIX_VALUE + "cargomode").equals(name))	return this.mode == MODE_CARGO ? "1" : "0";
		return null;
	}

	@Override
	public String runRORFunction(String name, String[] params) {
		if((PREFIX_FUNCTION + "launch").equals(name)) {
			switch (params.length) {
				case 0:
					this.launch();
					return null;
				case 2:
					this.targetX = IRORInteractive.parseInt(params[0]);
					this.targetZ = IRORInteractive.parseInt(params[1]);
					this.launch();
					return null;
			}
		} else if ((PREFIX_FUNCTION + "setcargomode").equals(name) && params.length == 1) {
			this.mode = IRORInteractive.parseBool(params[0]) ? MODE_CARGO : MODE_SATELLITE;
			this.markChanged();
		}

		return null;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		tanks[0].serialize(buf);
		tanks[1].serialize(buf);
		buf.writeLong(power);
		buf.writeInt(loadedType);
		buf.writeBoolean(loadedApollo);
		buf.writeByte(crewSeated);
		buf.writeInt(mode);
		buf.writeInt(countdown);
		buf.writeByte((byte) this.rocketStatus.ordinal());
		BufferUtil.writeString(buf, routeError);
		
		for(int i = 0; i < this.positions.length; i++) {
			buf.writeFloat(this.positions[i]);
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		tanks[0].deserialize(buf);
		tanks[1].deserialize(buf);
		this.power = buf.readLong();
		this.loadedType = buf.readInt();
		this.loadedApollo = buf.readBoolean();
		this.crewSeated = buf.readByte();
		this.mode = buf.readInt();
		this.countdown = buf.readInt();
		this.rocketStatus = EnumUtil.grabEnumSafely(RocketStatus.class, buf.readByte());
		this.routeError = BufferUtil.readString(buf);

		for(int i = 0; i < this.positions.length; i++) {
			float newSync = buf.readFloat();
			if(this.syncPositions[i] != newSync) {
				this.syncPositions[i] = newSync;
				this.turnProgress = 3;
			}
		}
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		if(!nbt.hasKey("power")) return;
		this.power = nbt.getLong("power");
		tanks[0].readFromNBT(nbt, "tank0");
		tanks[1].readFromNBT(nbt, "tank1");
		for(int i = 0; i < positions.length; i++) {
			positions[i] = nbt.getFloat("p" + i);
			speed[i] = nbt.getFloat("s" + i);
			target[i] = nbt.getFloat("t" + i);
		}
		rocketStatus = EnumUtil.grabEnumSafely(RocketStatus.class, nbt.getInteger("rocketStatus"));
		strutStatus = EnumUtil.grabEnumSafely(ComponentStatus.class, nbt.getInteger("strutStatus"));
		carriageStatus = EnumUtil.grabEnumSafely(ComponentStatus.class, nbt.getInteger("carriageStatus"));
		rotorStatus = EnumUtil.grabEnumSafely(ComponentStatus.class, nbt.getInteger("rotorStatus"));
		mode = nbt.getInteger("mode");
		fuelCountdown = nbt.getInteger("fuelCountdown");
		countdown = nbt.getInteger("countdown");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setLong("power", power);
		tanks[0].writeToNBT(nbt, "tank0");
		tanks[1].writeToNBT(nbt, "tank1");
		for(int i = 0; i < positions.length; i++) {
			nbt.setFloat("p" + i, positions[i]);
			nbt.setFloat("s" + i, speed[i]);
			nbt.setFloat("t" + i, target[i]);
		}
		nbt.setInteger("rocketStatus", rocketStatus.ordinal());
		nbt.setInteger("strutStatus", strutStatus.ordinal());
		nbt.setInteger("carriageStatus", carriageStatus.ordinal());
		nbt.setInteger("rotorStatus", rotorStatus.ordinal());
		nbt.setInteger("mode", mode);
		nbt.setInteger("fuelCountdown", fuelCountdown);
		nbt.setInteger("countdown", countdown);
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.killHatch();
		this.modulePowerPorts.destroy();
		this.moduleFluidPorts.destroy();
	}
	
	@Override
	public void invalidate() {
		super.invalidate();
		this.killHatch();
		this.modulePowerPorts.destroy();
		this.moduleFluidPorts.destroy();
	}

	@Override public long getPower() { return this.power; }
	@Override public void setPower(long power) { this.power = power; }
	@Override public long getMaxPower() { return maxPower; }

	@Override public FluidTank[] getReceivingTanks() { return tanks; }
	@Override public FluidTank[] getAllTanks() { return tanks; }

	@Override public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) { return new ContainerLaunchpadRocket(player.inventory, this); }
	@Override public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) { return new GUILaunchpadRocket(player.inventory, this); }
	
	public static enum RocketStatus {
		ABSENT,		// no rocket is present, return all components to null position
		LOADING,	// rocket is moved to launch pad
		FUELING,	// rocket is on the launch pad, cooldown is active
		READY,		// rocket is ready to launch
		LAUNCHING	// countdown is active
	}
	
	public static enum ComponentStatus {
		DEPLOY, RETRACT
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		return TileEntity.INFINITE_EXTENT_AABB;
	}
	
	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

	@Override public double getUseRange() { return 50D; }
	@Override public boolean hasPermission(EntityPlayer player) { return this.isUseableByPlayer(player); }

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		
		if(data.hasKey("mode")) {
			int newMode = data.getInteger("mode");
			if(newMode >= MODE_SATELLITE && newMode <= MODE_CARGO) {
				this.mode = newMode;
				this.markChanged();
			}
		}
		
		if(data.hasKey("launch")) {
			launch();
		}
	}
	
	private void launch() {
		if(this.rocketStatus == RocketStatus.READY && canLaunch()) {
			this.rocketStatus = RocketStatus.LAUNCHING;
			this.countdown = COUNTDOWN_DURATION;
			this.markChanged();
		}
	}
}
