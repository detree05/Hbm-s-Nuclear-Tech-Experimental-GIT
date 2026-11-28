package com.hbm.handler;

import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.saveddata.SatelliteConstellationIndex;
import com.hbm.saveddata.SatelliteConstellationIndex.ConstellationCounts;
import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.saveddata.TriangulationSavedData.Job;
import com.hbm.util.AstronomyUtil;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public class TriangulationHandler {

	private static final float MAX_HOURS_BONUS = 20F;
	private static final float MAX_ACCURACY_BONUS = 0.25F;

	private int tick;

	@SubscribeEvent
	public void onServerTick(TickEvent.ServerTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;

		MinecraftServer server = MinecraftServer.getServer();
		WorldServer overworld = server.worldServerForDimension(0);

		boolean recompute = ++tick % 20 == 0;
		TriangulationSavedData data = TriangulationSavedData.get();

		for(Job job : data.jobs()) {
			if(recompute) updateBonuses(overworld, job);

			if(!TriangulationSavedData.isRunning(job)) continue;

			double delta = 24D / (24D - job.hoursBonus);
			job.progress += delta;
			job.accuracyBonusSum += job.accuracyBonus * delta;
			data.markDirty();
		}
	}

	private void updateBonuses(World world, Job job) {
		float hours = 0F;
		float accuracy = 0F;

		CelestialBody target = CelestialRegistry.byId(job.body);

		if(job.chipFreq >= 0 && target != null) {
			Map<String, ConstellationCounts> counts = SatelliteConstellationIndex.get().getCounts(job.chipFreq);

			for(Map.Entry<String, ConstellationCounts> entry : counts.entrySet()) {
				CelestialBody body = CelestialRegistry.byId(entry.getKey());
				if(body == null) continue;

				double factor = 1D;
				if(body != target) {
					double distance;
					if(PlanetaryData.isStar(target)) {
						// Relays only help with their own star, the other system is too far away for a bonus
						if(body.getStar() != target) continue;
						distance = OrbitalMechanics.calculateDistanceFromStar(world, body);
					} else {
						distance = OrbitalMechanics.calculateDistanceBetweenTwoBodies(world, body, target);
					}
					if(distance <= 0D) continue;
					factor = Math.min(1D, Math.pow(AstronomyUtil.KM_IN_AU / distance, 2D));
				}
				if(factor < 0.05D) continue;

				ConstellationCounts constellation = entry.getValue();
				hours += Math.min(4, constellation.dataRelayCount) * 0.5D * factor;
				accuracy += Math.min(4, constellation.kerboNetCount) * 0.01D * factor;
			}
		}

		hours = Math.min(MAX_HOURS_BONUS, hours);
		accuracy = Math.min(MAX_ACCURACY_BONUS, accuracy);

		job.hoursBonus = hours;
		job.accuracyBonus = accuracy;
	}
}
