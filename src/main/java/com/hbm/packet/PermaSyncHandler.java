package com.hbm.packet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.OrbitalStationSavedData;
import com.hbm.dim.state.SolarSystemSavedData;
import com.hbm.handler.CelestialNukeShockHandler;
import com.hbm.handler.ImpactWorldHandler;
import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionHandler.PollutionData;
import com.hbm.handler.pollution.PollutionHandler.PollutionType;
import com.hbm.potion.HbmPotion;
import com.hbm.saveddata.SatelliteConstellationIndex;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.TomSaveData;
import com.hbm.saveddata.satellites.SatelliteBase;
import com.hbm.saveddata.satellites.SatelliteConstellation;
import com.hbm.saveddata.satellites.SatelliteOrbit;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.util.AstronomyUtil;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

/**
 * Utility for permanently synchronizing values every tick with a player in the given context of a world.
 * Uses the Byte Buffer directly instead of NBT to cut back on unnecessary data.
 * @author hbm
 */
public class PermaSyncHandler {
	
	public static HashSet<Integer> boykissers = new HashSet();
	public static float[] pollution = new float[PollutionType.values().length];

	public static void writePacket(ByteBuf buf, World world, EntityPlayerMP player) {
		
		/// TOM IMPACT DATA ///
		TomSaveData data = TomSaveData.forWorld(world);
		buf.writeFloat(data.fire);
		buf.writeFloat(data.dust);
		buf.writeBoolean(data.impact);
		/// TOM IMPACT DATA ///

		/// SHITTY MEMES ///
		List<Integer> ids = new ArrayList();
		for(Object o : world.playerEntities) {
			EntityPlayer p = (EntityPlayer) o;
			if(p.isPotionActive(HbmPotion.astolfization.id)) {
				ids.add(p.getEntityId());
			}
		}
		buf.writeShort((short) ids.size());
		for(Integer i : ids) buf.writeInt(i);
		/// SHITTY MEMES ///

		/// POLLUTION ///
		PollutionData pollution = PollutionHandler.getPollutionData(world, (int) Math.floor(player.posX), (int) Math.floor(player.posY), (int) Math.floor(player.posZ));
		if(pollution == null) pollution = new PollutionData();
		for(int i = 0; i < PollutionType.values().length; i++) {
			buf.writeFloat(pollution.pollution[i]);
		}
		/// POLLUTION ///

		/// CELESTIAL NUKE SHOCKS ///
		CelestialNukeShockHandler.writeSync(buf, world);
		/// CELESTIAL NUKE SHOCKS ///

		/// CELESTIAL TIME MULTIPLIER ///
		SolarSystemSavedData solarSystem = SolarSystemSavedData.get();
		buf.writeLong(AstronomyUtil.TIME_MULTIPLIER);
		buf.writeLong(solarSystem != null ? solarSystem.celestialTicks : -1);
		/// CELESTIAL TIME MULTIPLIER ///

		/// SATELLITES ///
		if(world.getTotalWorldTime() % 20 == 0) {
			SatelliteSavedData satData = SatelliteSavedData.getData(world);
			buf.writeBoolean(true);
			String bodyId = CelestialRegistry.getBodyId(world);
			int orbitCount = 0;
			for(SatelliteBase sat : satData.sats.values()) {
				if(sat instanceof SatelliteConstellation) continue;
				if(!sat.servesBody(bodyId)) continue;
				orbitCount++;
			}
			buf.writeInt(orbitCount);
			for(Map.Entry<Integer, SatelliteBase> entry : satData.sats.entrySet()) {
				SatelliteBase sat = entry.getValue();
				if(sat instanceof SatelliteConstellation) continue;
				if(!sat.servesBody(bodyId)) continue;

				Integer typeId = XSatelliteRegistry.idToClass.inverse().get(sat.getClass());
				buf.writeInt(entry.getKey());
				buf.writeInt(typeId != null ? typeId : -1);
				sat.orbit.serialize(buf);
			}

			for(int slot = 0; slot < SatelliteSavedData.SLOT_COUNT; slot++) {
				buf.writeByte(satData.slotTypes[slot]);
			}

			Map<Integer, SatelliteConstellationIndex.ConstellationCounts> drawnCounts = SatelliteConstellationIndex.get().getDrawn();
			buf.writeShort(drawnCounts.size());
			for(Map.Entry<Integer, SatelliteConstellationIndex.ConstellationCounts> entry : drawnCounts.entrySet()) {
				SatelliteConstellationIndex.ConstellationCounts counts = entry.getValue();
				buf.writeInt(entry.getKey());
				buf.writeShort(counts.dataRelayCount);
				buf.writeShort(counts.kerboNetCount);
			}

			OrbitalStationSavedData stationData = OrbitalStationSavedData.get();
			List<OrbitalStation> stations = new ArrayList<OrbitalStation>();
			if(stationData != null) {
				CelestialBody body = CelestialRegistry.getBody(world);
				for(OrbitalStation station : stationData.getStations().values()) {
					if(station.orbits(body)) stations.add(station);
				}
			}
			buf.writeInt(stations.size());
			for(OrbitalStation station : stations) {
				buf.writeInt(station.dX);
				buf.writeInt(station.dZ);
			}
		} else {
			buf.writeBoolean(false);
		}
		/// SATELLITES ///
	}
	
	public static void readPacket(ByteBuf buf, World world, EntityPlayer player) {

		/// TOM IMPACT DATA ///
		ImpactWorldHandler.lastSyncWorld = player.worldObj;
		ImpactWorldHandler.fire = buf.readFloat();
		ImpactWorldHandler.dust = buf.readFloat();
		ImpactWorldHandler.impact = buf.readBoolean();
		/// TOM IMPACT DATA ///

		/// SHITTY MEMES ///
		boykissers.clear();
		int ids = buf.readShort();
		for(int i = 0; i < ids; i++) boykissers.add(buf.readInt());
		/// SHITTY MEMES ///

		/// POLLUTION ///
		for(int i = 0; i < PollutionType.values().length; i++) {
			pollution[i] = buf.readFloat();
		}
		/// POLLUTION ///

		/// CELESTIAL NUKE SHOCKS ///
		CelestialNukeShockHandler.readSync(buf);
		/// CELESTIAL NUKE SHOCKS ///

		/// CELESTIAL TIME MULTIPLIER ///
		AstronomyUtil.TIME_MULTIPLIER = buf.readLong();
		OrbitalMechanics.serverCelestialTicks = buf.readLong();
		/// CELESTIAL TIME MULTIPLIER ///

		/// SATELLITES ///
		if(buf.readBoolean()) {
			int satCount = buf.readInt();
			Map<Integer, SatelliteOrbit> orbits = new LinkedHashMap<>();
			for(int i = 0; i < satCount; i++) {
				int freq = buf.readInt();
				int typeId = buf.readInt();
				SatelliteOrbit orbit = new SatelliteOrbit();
				orbit.deserialize(buf);
				orbit.typeId = typeId;
				orbits.put(freq, orbit);
			}
			SatelliteSavedData.clientOrbits = orbits;

			int[] slotTypes = new int[SatelliteSavedData.SLOT_COUNT];
			for(int slot = 0; slot < SatelliteSavedData.SLOT_COUNT; slot++) slotTypes[slot] = buf.readByte();
			SatelliteSavedData.clientSlotTypes = slotTypes;

			int drawnDimensions = buf.readShort();
			Map<Integer, SatelliteConstellationIndex.ConstellationCounts> drawnCounts = new LinkedHashMap<>();
			for(int i = 0; i < drawnDimensions; i++) {
				int dimension = buf.readInt();
				int drawnDataRelay = buf.readShort();
				int drawnKerboNet = buf.readShort();
				drawnCounts.put(dimension, new SatelliteConstellationIndex.ConstellationCounts(drawnDataRelay, drawnKerboNet));
			}
			SatelliteConstellationIndex.setClientDrawn(drawnCounts);

			int stationCount = buf.readInt();
			List<Long> stations = new ArrayList<Long>(stationCount);
			for(int i = 0; i < stationCount; i++) {
				int dX = buf.readInt();
				int dZ = buf.readInt();
				stations.add(((long) dX << 32) ^ (dZ & 0xFFFFFFFFL));
			}
			OrbitalStationSavedData.clientStations = stations;
		}
		/// SATELLITES ///
	}
}
