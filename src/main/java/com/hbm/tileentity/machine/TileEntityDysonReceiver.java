package com.hbm.tileentity.machine;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.SkyFrameState;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStation.StationState;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.handler.threading.ServerTasks;
import com.hbm.items.ISatChip;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.StarRingsSavedData;
import com.hbm.saveddata.StarRingsSavedData.Star;
import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.saveddata.satellites.SatelliteStarRelay;
import com.hbm.sound.AudioWrapper;
import com.hbm.tileentity.TileEntityLoadedBase;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.machine.fusion.IFusionPowerReceiver;
import com.hbm.tileentity.machine.fusion.TileEntityFusionTorus;
import com.hbm.uninos.GenNode;
import com.hbm.uninos.NodeNet;
import com.hbm.uninos.UniNodespace;
import com.hbm.uninos.networkproviders.PlasmaNetworkProvider;
import com.hbm.util.fauxpointtwelve.BlockPos;
import com.hbm.util.fauxpointtwelve.DirPos;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityDysonReceiver extends TileEntityMachineBase {

	public int status = 1;
	public long share;
	private GenNode[] plasmaNodes = new GenNode[4];

	private volatile boolean relay;
	private boolean scanned, sky, daylight;
	private CelestialBody body;
	private String receiverId;

	public boolean artificial;
	public int trackedFreq;
	private SolarSystem.DistantStar artificialStar;
	private int artificialStarFreq;
	private CelestialBody artificialStarSystem;

	public float yaw, pitch = 90F, prevYaw, prevPitch = 90F;
	public float fan, prevFan;
	private boolean aimed;

	private AudioWrapper audio;
	private float magnetSpeed;

	private AxisAlignedBB bb;

	public TileEntityDysonReceiver() {
		super(1);
	}

	@Override
	public String getName() {
		return "container.dysonReceiver";
	}

	@Override
	public void updateEntity() {
		if(worldObj.isRemote) {
			updateClient();
			return;
		}

		StarRingsSavedData data = StarRingsSavedData.get();
		boolean hasChip = slots[0] != null;
		int freq = ISatChip.getFreqS(slots[0]);
		String starKey = data.getOwnedKey(freq);
		artificial = StarRingsSavedData.isArtificial(starKey);
		if(!scanned || worldObj.getTotalWorldTime() % 20 == 0) { scanned = true; scan(freq); }

		Star star = data.get(starKey);
		trackedFreq = freq;

		CelestialBody systemStar = body == null ? null : body.getStar();

		if(!hasChip) status = 1;
		else if(systemStar != SolarSystem.kerbol && !(artificial && systemStar == SolarSystem.kerr)) status = artificial ? 9 : 2;
		else if(star == null || !star.isBurning()) status = 3;
		else if(!sky) status = 4;
		else if(!daylight && !relay) status = artificial ? (worldObj.provider instanceof WorldProviderOrbit ? 8 : 7) : 5;
		else status = 0;

		int receiverCount = 0;
		for(int i = 0; i < 4; i++) {
			if(plasmaNodes[i] == null || plasmaNodes[i].expired) plasmaNodes[i] = createNode(ForgeDirection.getOrientation(i + 2));
			NodeNet plasmaNet = plasmaNodes[i].net;
			if(plasmaNet != null) plasmaNet.addProvider(this);

			if(plasmaNet != null && plasmaNet.isValid() && !plasmaNet.receiverEntries.isEmpty()) {
				for(Object thing : plasmaNet.receiverEntries) {
					if(thing instanceof TileEntityLoadedBase && !((TileEntityLoadedBase) thing).isLoaded()) continue;
					if(thing instanceof IFusionPowerReceiver && ((IFusionPowerReceiver) thing).receivesFusionPower()) receiverCount++;
					break;
				}
			}
		}

		if(status == 0 && receiverCount == 0) {
			status = 6;
			share = 0;
		} else if(status == 0) {
			if(receiverId == null) receiverId = worldObj.provider.dimensionId + ":" + xCoord + ":" + yCoord + ":" + zCoord;
			share = data.takeReceiverShare(starKey, receiverId);

			double intensity = TileEntityFusionTorus.getOuputIntensity(receiverCount);
			float[] tint = StarRingsSavedData.getFuelTint(star.fuel[0], star.fuel[1]);

			for(int i = 0; i < 4; i++) {
				NodeNet plasmaNet = plasmaNodes[i].net;
				if(plasmaNet != null && plasmaNet.isValid() && !plasmaNet.receiverEntries.isEmpty()) {
					for(Object o : plasmaNet.receiverEntries) {
						if(o instanceof IFusionPowerReceiver) {
							long powerReceived = (long) Math.ceil(share * intensity);
							((IFusionPowerReceiver) o).receiveFusionPower(powerReceived, 0D, tint[0], tint[1], tint[2]);
						}
					}
				}
			}
		} else {
			share = 0;
		}
		networkPackNT(250);
	}

	private GenNode createNode(ForgeDirection dir) {
		GenNode node = UniNodespace.getNode(worldObj, xCoord + dir.offsetX * 7, yCoord + 2, zCoord + dir.offsetZ * 7, PlasmaNetworkProvider.THE_PROVIDER);
		if(node != null) return node;

		node = new GenNode(PlasmaNetworkProvider.THE_PROVIDER,
				new BlockPos(xCoord + dir.offsetX * 7, yCoord + 2, zCoord + dir.offsetZ * 7))
				.setConnections(new DirPos(xCoord + dir.offsetX * 8, yCoord + 2, zCoord + dir.offsetZ * 8, dir));

		UniNodespace.createNode(worldObj, node);

		return node;
	}

	private void scan(int freq) {
		if(worldObj.provider instanceof WorldProviderOrbit) {
			OrbitalStation station = OrbitalStation.getStationFromPosition(xCoord, zCoord);
			body = station.state == StationState.FTL ? null : station.orbiting;
			if(artificial) {
				SolarSystem.DistantStar distant = body != null ? getArtificialStar(freq, body.getStar()) : null;
				daylight = distant != null && !station.hidesDistantStar(worldObj, distant);
			} else {
				daylight = ((WorldProviderOrbit) worldObj.provider).getSunPower(xCoord, zCoord) > 0;
			}
		} else {
			body = CelestialRegistry.getBody(worldObj);
			daylight = artificial ? body != null && sunAboveHorizon(freq) : worldObj.isDaytime();
		}
		sky = worldObj.canBlockSeeTheSky(xCoord, yCoord + 31, zCoord);
		if(slots[0] == null || body == null) { relay = false; return; }
		final String bodyId = body.id;
		// the relay may sit in any dimension, which only the server thread may read
		ServerTasks.add(() -> {
			boolean found = false;
			for(World world : DimensionManager.getWorlds()) {
				SatelliteBase sat = SatelliteSavedData.getData(world).getSatFromFreq(freq);
				if(sat instanceof SatelliteStarRelay && sat.servesBody(bodyId)) { found = true; break; }
			}
			relay = found;
		});
	}

	private boolean sunAboveHorizon(int freq) {
		SolarSystem.DistantStar distant = getArtificialStar(freq, body.getStar());
		if(distant == null) return false;

		double[] direction = SolarSystem.getDistantStarDirection(worldObj, 0F, body, distant);
		return direction[1] > 0;
	}

	private SolarSystem.DistantStar getArtificialStar(int freq, CelestialBody star) {
		if(artificialStarFreq != freq || artificialStarSystem != star) {
			artificialStar = SolarSystem.getArtificialStar(freq, star);
			artificialStarFreq = freq;
			artificialStarSystem = star;
		}
		return artificialStar;
	}

	@SideOnly(Side.CLIENT)
	private void updateClient() {
		this.prevYaw = this.yaw;
		this.prevPitch = this.pitch;
		this.updateAim();

		if(this.status == 0) this.magnetSpeed += TileEntityFusionTorus.MAGNET_ACCELERATION;
		else this.magnetSpeed -= TileEntityFusionTorus.MAGNET_ACCELERATION;

		this.magnetSpeed = MathHelper.clamp_float(this.magnetSpeed, 0F, 30F);

		this.prevFan = this.fan;
		this.fan += this.magnetSpeed;

		if(this.fan >= 360F) {
			this.fan -= 360F;
			this.prevFan -= 360F;
		}

		if(this.magnetSpeed > 0 && MainRegistry.proxy.me().getDistanceSq(xCoord + 0.5, yCoord + 2.5, zCoord + 0.5) < 50 * 50) {

			float speed = this.magnetSpeed / 30F;

			if(audio == null) {
				audio = MainRegistry.proxy.getLoopedSound(NTMSounds.FUSION_REACTOR_LOOP, xCoord + 0.5F, yCoord + 2.5F, zCoord + 0.5F, getVolume(speed), 30F, speed, 20);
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
	}

	@SideOnly(Side.CLIENT)
	private void updateAim() {
		float targetYaw = this.yaw;
		float targetPitch = 90F;

		double[] d;
		if(artificial) {
			CelestialBody skyBody = SkyFrameState.get(worldObj, 0F).getBody();
			SolarSystem.DistantStar distant = skyBody != null ? getArtificialStar(trackedFreq, skyBody.getStar()) : null;
			d = distant != null ? SkyTargets.getArtificialStarDirection(worldObj, 0F, distant) : null;
		} else {
			d = SkyTargets.getStarDirection(worldObj, 0F);
		}

		if(d != null && d[1] > 0) {
			targetYaw = (float) Math.toDegrees(Math.atan2(d[0], d[2]));
			targetPitch = (float) Math.toDegrees(Math.asin(MathHelper.clamp_double(d[1], -1.0D, 1.0D)));
		} else if(d != null && d[1] < 0 && (status == 0 || status == 6)) {
			targetYaw = (float) Math.toDegrees(Math.atan2(-d[0], -d[2]));
			targetPitch = (float) Math.toDegrees(Math.asin(MathHelper.clamp_double(-d[1], -1.0D, 1.0D)));
		}

		targetPitch = MathHelper.clamp_float(targetPitch, 30F, 90F);

		if(!aimed) {
			aimed = true;
			this.yaw = targetYaw;
			this.pitch = targetPitch;
			this.prevYaw = targetYaw;
			this.prevPitch = targetPitch;
			return;
		}

		this.yaw = slewAngle(this.yaw, targetYaw, 0.5F);
		this.pitch = slewAngle(this.pitch, targetPitch, 0.5F);
	}

	private static float slewAngle(float current, float target, float max) {
		return current + MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(target - current), -max, max);
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeInt(this.status);
		buf.writeLong(this.share);
		buf.writeBoolean(this.artificial);
		buf.writeInt(this.trackedFreq);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.status = buf.readInt();
		this.share = buf.readLong();
		this.artificial = buf.readBoolean();
		this.trackedFreq = buf.readInt();
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();

		if(audio != null) {
			audio.stopSound();
			audio = null;
		}
	}

	@Override
	public void invalidate() {
		super.invalidate();

		if(audio != null) {
			audio.stopSound();
			audio = null;
		}

		if(!worldObj.isRemote) {
			for(GenNode node : plasmaNodes) if(node != null) UniNodespace.destroyNode(worldObj, node);
		}
	}

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(xCoord - 16, yCoord, zCoord - 16, xCoord + 16, yCoord + 32, zCoord + 16);
		}
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}
}
