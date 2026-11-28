package com.hbm.handler;

import java.util.Iterator;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.saveddata.RouteTransitSavedData;
import com.hbm.saveddata.RouteTransitSavedData.Flight;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

public class RouteTransitHandler {

	@SubscribeEvent
	public void onServerTick(TickEvent.ServerTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;

		MinecraftServer server = MinecraftServer.getServer();
		if(server == null) return;

		WorldServer overworld = server.worldServerForDimension(0);
		if(overworld == null) return;

		long now = RouteLaunch.nowTick(overworld);
		RouteTransitSavedData data = RouteTransitSavedData.get();
		Iterator<Flight> iterator = data.flights().iterator();

		while(iterator.hasNext()) {
			Flight flight = iterator.next();
			if(now < flight.arrivalTick) continue;

			CelestialBody target = CelestialRegistry.byId(flight.targetBody);
			WorldServer launchWorld = server.worldServerForDimension(flight.launchDimension);

			if(target != null && launchWorld != null) {
				for(ItemStack satellite : flight.satellites) {
					RouteLaunch.arrive(launchWorld, satellite, target, flight.x, flight.y, flight.z);
				}
			}

			iterator.remove();
			data.markDirty();
		}
	}
}
