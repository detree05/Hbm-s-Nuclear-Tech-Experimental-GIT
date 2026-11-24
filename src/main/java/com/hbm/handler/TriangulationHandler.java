package com.hbm.handler;

import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.saveddata.TriangulationSavedData.Job;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public class TriangulationHandler {

	@SubscribeEvent
	public void onServerTick(TickEvent.ServerTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;

		TriangulationSavedData data = TriangulationSavedData.get();

		for(Job job : data.jobs()) {
			if(!TriangulationSavedData.isRunning(job)) continue;

			job.progress++;
			data.markDirty();
		}
	}
}
