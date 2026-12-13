package com.hbm.dim.state;

import java.util.List;

import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.CelestialSyncPacket;
import com.hbm.packet.toclient.StarRingsSyncPacket;
import com.hbm.saveddata.StarRingsSavedData;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

public class CelestialSyncHandler {

	private static final int SYNC_INTERVAL = 10;

	private int tickCounter;

	@SubscribeEvent
	public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
		sendFullSync(event.player);
		PacketDispatcher.wrapper.sendTo(new StarRingsSyncPacket(StarRingsSavedData.get().snapshot()), (EntityPlayerMP) event.player);
	}

	@SubscribeEvent
	public void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
		sendFullSync(event.player);
	}

	@SubscribeEvent
	public void onPlayerRespawn(PlayerRespawnEvent event) {
		sendFullSync(event.player);
	}

	@SubscribeEvent
	public void onServerTick(TickEvent.ServerTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;
		if(++tickCounter < SYNC_INTERVAL) return;
		tickCounter = 0;

		StarRingsSavedData stars = StarRingsSavedData.get();
		stars.update();
		if(stars.takeSyncDirty()) {
			PacketDispatcher.wrapper.sendToAll(new StarRingsSyncPacket(stars.snapshot()));
		}

		SolarSystemSavedData data = SolarSystemSavedData.get();
		if(data == null) return;

		List<BodyState> dirty = data.clearDirty();
		if(dirty.isEmpty()) return;

		PacketDispatcher.wrapper.sendToAll(new CelestialSyncPacket(false, dirty));
	}

	private static void sendFullSync(EntityPlayer player) {
		if(!(player instanceof EntityPlayerMP)) return;

		SolarSystemSavedData data = SolarSystemSavedData.get();
		if(data == null) return;

		PacketDispatcher.wrapper.sendTo(new CelestialSyncPacket(true, data.getStates()), (EntityPlayerMP) player);
	}
}
