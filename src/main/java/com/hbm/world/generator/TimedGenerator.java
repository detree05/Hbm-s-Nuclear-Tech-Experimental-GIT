package com.hbm.world.generator;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.hbm.interfaces.NotableComments;
import com.hbm.interfaces.Spaghetti;

import net.minecraft.world.World;

@NotableComments
@Deprecated
@Spaghetti("this class should be destroyed")
public class TimedGenerator {
	
	// addOp runs from worldgen on any thread while automaton drains per-dimension queues under Spool
	private static final ConcurrentHashMap<Integer, ConcurrentLinkedQueue<ITimedJob>> operations = new ConcurrentHashMap();
	
	public static void automaton(World world, int amount) {

		ConcurrentLinkedQueue<ITimedJob> queue = operations.get(world.provider.dimensionId);
		
		if(queue == null)
			return;
		
		long start = System.currentTimeMillis();
		
		while(start + 10 > System.currentTimeMillis()) {
			
			ITimedJob job = queue.poll();
			
			if(job == null)
				return;
			
			job.work();
		}
	}
	
	public static void addOp(World world, ITimedJob job) {
		
		operations.computeIfAbsent(world.provider.dimensionId, k -> new ConcurrentLinkedQueue<>()).add(job);
	}
	
	//should i be doing this? probably not, but watch me go // no for the love of fucking god don't do this
	public interface ITimedJob {
		
		public void work();
		
	}
}
