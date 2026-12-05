package com.hbm.tileentity.machine;

import java.util.List;

import com.hbm.blocks.BlockDummyable;
import com.hbm.dim.CelestialRegistry;
import com.hbm.entity.logic.IChunkLoader;
import com.hbm.inventory.container.ContainerMachineGroundLaser;
import com.hbm.inventory.gui.GUIMachineGroundLaser;
import com.hbm.items.ISatChip;
import com.hbm.items.ModItems;
import com.hbm.lib.Library;
import com.hbm.lib.ModDamageSource;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.saveddata.GroundLaserSavedData;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.machine.albion.TileEntityCooledBase;
import com.hbm.tileentity.machine.fusion.IFusionPowerReceiver;
import com.hbm.uninos.GenNode;
import com.hbm.uninos.UniNodespace;
import com.hbm.uninos.networkproviders.PlasmaNetworkProvider;
import com.hbm.util.BobMathUtil;
import com.hbm.util.fauxpointtwelve.BlockPos;
import com.hbm.util.fauxpointtwelve.DirPos;

import api.hbm.energymk2.IBatteryItem;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.ForgeChunkManager.Ticket;
import net.minecraftforge.common.ForgeChunkManager.Type;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityMachineGroundLaser extends TileEntityCooledBase implements IFusionPowerReceiver, IChunkLoader, IGUIProvider {

	public static final long MAX_POWER = 100_000_000L;
	public static final long CONSUMPTION = 1_000_000L;
	public static final long PLASMA_REQUIRED = 3_750_000L;
	private static final float MAX_RING_SPEED = 1.5F;
	/** Model-frame offset of the beam from the core block centre. */
	public static final double BEAM_X = 3.5D, BEAM_Z = -0.5D;

	protected GenNode plasmaNode;

	public float plasmaRed;
	public float plasmaGreen;
	public float plasmaBlue;
	public long plasmaEnergy;
	public long plasmaEnergySync;
	public int indicator;
	public int chipFreq = -1;

	public float ringSpin, lastRingSpin, ringSpeed;

	public boolean sky;

	private Ticket loaderTicket;

	private AudioWrapper audio;
	private AudioWrapper laserAudio;

	public TileEntityMachineGroundLaser() {
		super(2);
	}

	protected PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
			ForgeDirection right = dir.getRotation(ForgeDirection.DOWN);

			cachedPorts = new PortDef[5];
			int i = 0;
			for(int x = -5; x <= 5; x += 5) {
				cachedPorts[i++] = PortDef.make(xCoord + right.offsetX * x + dir.offsetX * 4, yCoord, zCoord + right.offsetZ * x + dir.offsetZ * 4, dir);
				if(x != 0) cachedPorts[i++] = PortDef.make(xCoord + right.offsetX * x - dir.offsetX * 5, yCoord, zCoord + right.offsetZ * x - dir.offsetZ * 5, dir.getOpposite());
			}
		}
		return cachedPorts;
	}

	@Override
	public String getName() {
		return "container.groundLaser";
	}

	@Override
	public int getInventoryStackLimit() {
		return 1;
	}

	@Override
	public boolean isItemValidForSlot(int slot, ItemStack stack) {
		if(slot == 0) return stack.getItem() instanceof ISatChip;
		if(slot == 1) return stack.getItem() instanceof IBatteryItem || stack.getItem() == ModItems.battery_creative;
		return false;
	}

	@Override
	public void updateEntity() {

		if(worldObj.isRemote) {
			lastRingSpin = ringSpin;
			float target = isRunning() ? MAX_RING_SPEED : 0F;
			if(ringSpeed < target) {
				ringSpeed = Math.min(ringSpeed + 0.05F, target);
			} else if(ringSpeed > target) {
				ringSpeed = Math.max(ringSpeed - 0.05F, target);
			}
			ringSpin += ringSpeed;

			double[] window = rotateOffset(-4.0D, 2.5D);
			double wx = xCoord + 0.5D + window[0];
			double wy = yCoord + 28D;
			double wz = zCoord + 0.5D + window[1];

			if(ringSpeed > 0 && MainRegistry.proxy.me().getDistanceSq(wx, wy, wz) < 50 * 50) {

				float speed = ringSpeed / MAX_RING_SPEED;

				if(audio == null) {
					audio = MainRegistry.proxy.getLoopedSound(NTMSounds.FUSION_REACTOR_LOOP, (float) wx, (float) wy, (float) wz, getVolume(speed), 30F, speed, 20);
					audio.startSound();
				} else {
					audio.updateVolume(getVolume(speed));
					audio.updatePitch(speed);
					audio.keepAlive();
				}

			} else {

				if(audio != null) {
					if(audio.isPlaying()) audio.stopSound();
					audio = null;
				}
			}

			double[] lens = rotateOffset(BEAM_X, BEAM_Z);
			double lx = xCoord + 0.5D + lens[0];
			double ly = yCoord + 49D;
			double lz = zCoord + 0.5D + lens[1];

			if(ringSpeed > 0 && MainRegistry.proxy.me().getDistanceSq(lx, ly, lz) < 70 * 70) {

				float speed = ringSpeed / MAX_RING_SPEED;

				if(laserAudio == null) {
					laserAudio = MainRegistry.proxy.getLoopedSound("hbm:block.fel", (float) lx, (float) ly, (float) lz, getVolume(4F / 3F * speed), 60F, 0.5F + 0.5F * speed, 20);
					laserAudio.startSound();
				} else {
					laserAudio.updateVolume(getVolume(4F / 3F * speed));
					laserAudio.updatePitch(0.5F + 0.5F * speed);
					laserAudio.keepAlive();
				}

			} else {

				if(laserAudio != null) {
					if(laserAudio.isPlaying()) laserAudio.stopSound();
					laserAudio = null;
				}
			}
		} else {

			this.setupAllPorts(getPorts());
			this.updatePortPIFIFO();

			this.temperature += this.temp_passive_heating;
			if(this.temperature > KELVIN + 20) this.temperature = KELVIN + 20;

			if(this.temperature > this.temperature_target) {
				int cyclesTemp = (int) Math.ceil((Math.min(this.temperature - temperature_target, temp_change_max)) / temp_change_per_mb);
				int cyclesCool = coolantTanks[0].getFill();
				int cyclesHot = coolantTanks[1].getMaxFill() - coolantTanks[1].getFill();
				int cycles = BobMathUtil.min(cyclesTemp, cyclesCool, cyclesHot);

				coolantTanks[0].setFill(coolantTanks[0].getFill() - cycles);
				coolantTanks[1].setFill(coolantTanks[1].getFill() + cycles);
				this.temperature -= this.temp_change_per_mb * cycles;
			}

			this.power = Library.chargeTEFromItems(slots, 1, power, this.getMaxPower());

			if(worldObj.getTotalWorldTime() % 20 == 0) {
				sky = checkSky();
			}

			this.plasmaEnergySync = this.plasmaEnergy;
			this.plasmaEnergy = 0;

			if(plasmaNode == null || plasmaNode.expired) {
				ForgeDirection dir = ForgeDirection.getOrientation(this.getBlockMetadata() - BlockDummyable.offset);
				plasmaNode = UniNodespace.getNode(worldObj, xCoord - dir.offsetX * 5, yCoord + 2, zCoord - dir.offsetZ * 5, PlasmaNetworkProvider.THE_PROVIDER);

				if(plasmaNode == null) {
					plasmaNode = new GenNode(PlasmaNetworkProvider.THE_PROVIDER,
							new BlockPos(xCoord - dir.offsetX * 5, yCoord + 2, zCoord - dir.offsetZ * 5))
							.setConnections(new DirPos(xCoord - dir.offsetX * 6, yCoord + 2, zCoord - dir.offsetZ * 6, dir.getOpposite()));

					UniNodespace.createNode(worldObj, plasmaNode);
				}
			}

			if(plasmaNode != null && plasmaNode.hasValidNet()) plasmaNode.net.addReceiver(this);

			ItemStack chip = slots[0];
			boolean hasChip = chip != null && chip.getItem() instanceof ISatChip;
			this.chipFreq = hasChip ? ISatChip.getFreqS(chip) : -1;
			String body = CelestialRegistry.getBodyId(worldObj);
			boolean validBody = "mun".equals(body) || "grav".equals(body);

			this.updateChunkLoader(hasChip, validBody);

			if(!hasChip) {
				indicator = 1;
			} else if(!validBody) {
				indicator = 5;
			} else {
				if(!sky) {
					indicator = 4;
				} else if(power < CONSUMPTION) {
					indicator = 3;
				} else if(!isCool()) {
					if(coolantTanks[0].getFill() == 0) {
						indicator = 6;
					} else if(coolantTanks[1].getFill() >= coolantTanks[1].getMaxFill()) {
						indicator = 7;
					} else {
						indicator = 8;
					}
				} else if(plasmaEnergySync < PLASMA_REQUIRED) {
					indicator = 2;
				} else {
					power -= CONSUMPTION;
					GroundLaserSavedData.get().beat(chipFreq, body);
					indicator = 0;
				}
			}

			if(this.isRunning()) {
				this.hurtBeam();
			}

			this.networkPackNT(150);
		}
	}

	private void hurtBeam() {
		double[] offset = rotateOffset(BEAM_X, BEAM_Z);
		double bx = xCoord + 0.5D + offset[0];
		double bz = zCoord + 0.5D + offset[1];
		double y0 = yCoord + 49D;
		double y1 = y0 + 256D;
		double halfWidth = 0.70D;

		AxisAlignedBB beam = AxisAlignedBB.getBoundingBox(bx - halfWidth, y0, bz - halfWidth, bx + halfWidth, y1, bz + halfWidth);
		List<EntityLivingBase> entities = worldObj.getEntitiesWithinAABB(EntityLivingBase.class, beam);

		for(EntityLivingBase entity : entities) {
			if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.disableDamage) continue;

			worldObj.newExplosion(null, entity.posX, entity.posY + entity.height * 0.5D, entity.posZ, 3F, false, false);
			entity.attackEntityFrom(ModDamageSource.groundLaser, 1_000_000F);

			if(entity.isEntityAlive()) {
				entity.setHealth(0F);
				entity.onDeath(ModDamageSource.groundLaser);
			}
		}
	}

	private boolean checkSky() {
		double[] offset = rotateOffset(BEAM_X, BEAM_Z);
		int px = (int) Math.round(xCoord + 0.5D + offset[0]);
		int pz = (int) Math.round(zCoord + 0.5D + offset[1]);

		return worldObj.canBlockSeeTheSky(px - 1, yCoord + 49, pz - 1)
				&& worldObj.canBlockSeeTheSky(px, yCoord + 49, pz - 1)
				&& worldObj.canBlockSeeTheSky(px - 1, yCoord + 49, pz)
				&& worldObj.canBlockSeeTheSky(px, yCoord + 49, pz);
	}

	private double[] rotateOffset(double mx, double mz) {
		switch(worldObj.getBlockMetadata(xCoord, yCoord, zCoord) - BlockDummyable.offset) {
		case 2: return new double[] { -mx, -mz };
		case 4: return new double[] { -mz, mx };
		case 5: return new double[] { mz, -mx };
		default: return new double[] { mx, mz };
		}
	}

	public boolean isRunning() {
		return indicator == 0;
	}

	private void updateChunkLoader(boolean hasChip, boolean validBody) {
		boolean shouldLoad = hasChip && validBody;

		if(shouldLoad) {
			if(loaderTicket == null) {
				Ticket ticket = ForgeChunkManager.requestTicket(MainRegistry.instance, worldObj, Type.NORMAL);
				if(ticket != null) this.init(ticket);
			}
		} else if(loaderTicket != null) {
			ForgeChunkManager.releaseTicket(loaderTicket);
			loaderTicket = null;
		}
	}

	private void forceChunks(Ticket ticket) {
		int minX = (xCoord - 12) >> 4;
		int maxX = (xCoord + 12) >> 4;
		int minZ = (zCoord - 12) >> 4;
		int maxZ = (zCoord + 12) >> 4;

		for(int cx = minX; cx <= maxX; cx++) {
			for(int cz = minZ; cz <= maxZ; cz++) {
				ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
			}
		}
	}

	@Override
	public void init(Ticket ticket) {
		if(!worldObj.isRemote && ticket != null) {
			if(loaderTicket != null && loaderTicket != ticket) {
				ForgeChunkManager.releaseTicket(ticket);
				return;
			}

			if(loaderTicket == null) {
				loaderTicket = ticket;
				loaderTicket.getModData().setInteger("x", xCoord);
				loaderTicket.getModData().setInteger("y", yCoord);
				loaderTicket.getModData().setInteger("z", zCoord);
			}

			this.forceChunks(loaderTicket);
		}
	}

	private void stopSounds() {
		if(audio != null) {
			audio.stopSound();
			audio = null;
		}

		if(laserAudio != null) {
			laserAudio.stopSound();
			laserAudio = null;
		}
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.stopSounds();
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.stopSounds();

		if(!worldObj.isRemote && loaderTicket != null) {
			ForgeChunkManager.releaseTicket(loaderTicket);
			loaderTicket = null;
		}

		if(!worldObj.isRemote && this.plasmaNode != null) {
			UniNodespace.destroyNode(worldObj, plasmaNode);
		}
	}

	@Override public boolean receivesFusionPower() { return true; }

	@Override
	public void receiveFusionPower(long fusionPower, double neutronPower, float r, float g, float b) {
		this.plasmaEnergy = fusionPower;
		this.plasmaRed = r;
		this.plasmaGreen = g;
		this.plasmaBlue = b;
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeFloat(this.plasmaRed);
		buf.writeFloat(this.plasmaGreen);
		buf.writeFloat(this.plasmaBlue);
		buf.writeLong(this.plasmaEnergySync);
		buf.writeInt(this.indicator);
		buf.writeInt(this.chipFreq);
		buf.writeBoolean(this.sky);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.plasmaRed = buf.readFloat();
		this.plasmaGreen = buf.readFloat();
		this.plasmaBlue = buf.readFloat();
		this.plasmaEnergySync = buf.readLong();
		this.indicator = buf.readInt();
		this.chipFreq = buf.readInt();
		this.sky = buf.readBoolean();
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {

		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
					xCoord - 13,
					yCoord,
					zCoord - 13,
					xCoord + 14,
					yCoord + 305,
					zCoord + 14
					);
		}

		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

	@Override
	public long getMaxPower() {
		return MAX_POWER;
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new ContainerMachineGroundLaser(player.inventory, this);
	}

	@Override
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return new GUIMachineGroundLaser(player.inventory, this);
	}
}
