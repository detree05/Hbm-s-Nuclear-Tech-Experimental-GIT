package com.hbm.handler.threading;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.hbm.main.MainRegistry;

public class ServerTasks {

	// Drained on the Server thread at ServerTickEvent START, while no world is ticking
	private static final Queue<Runnable> queue = new ConcurrentLinkedQueue<Runnable>();

	public static void add(Runnable task) {
		queue.add(task);
	}

	public static void run() {
		int count = queue.size();
		for(int i = 0; i < count; i++) {
			Runnable task = queue.poll();
			if(task == null) break;

			try {
				task.run();
			} catch(Exception ex) {
				MainRegistry.logger.error("Failed to run a queued server task", ex);
			}
		}
	}

	public static void clear() {
		queue.clear();
	}
}
