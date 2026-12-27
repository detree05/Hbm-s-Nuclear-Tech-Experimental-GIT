package api.hbm.energymk2;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.hbm.uninos.NodeNet;
import com.hbm.util.Tuple.Pair;

import api.hbm.energymk2.IEnergyReceiverMK2.ConnectionPriority;
import api.hbm.energymk2.Nodespace.PowerNode;

/**
 * Technically MK3 since it's now UNINOS compatible, although UNINOS was build out of 95% nodespace code
 * 
 * @author hbm
 */
public class PowerNetMK2 extends NodeNet<IEnergyReceiverMK2, IEnergyProviderMK2, PowerNode> {
	
	public long energyTracker = 0L;
	
	protected static int timeout = 3_000;
	
	@Override public void resetTrackers() { this.energyTracker = 0; }
	@Override public boolean canSkipUpdate() { return providerEntries.isEmpty() || receiverEntries.isEmpty(); }
	
	@Override
	public void update() {
		
		if(providerEntries.isEmpty()) return;
		if(receiverEntries.isEmpty()) return;
		
		List<Pair<IEnergyProviderMK2, Long>> providers = new ArrayList();
		long totalPowerInNetwork = 0;
		long powerAvailable = 0;
		
		// sum up available power
		Iterator<IEnergyProviderMK2> provIt = providerEntries.iterator();
		while(provIt.hasNext()) {
			IEnergyProviderMK2 entry = provIt.next();
			if(isBadLink(entry)) { provIt.remove(); continue; }
			long src = Math.min(entry.getPower(), entry.getProviderSpeed());
			if(src > 0) {
				providers.add(new Pair(entry, src));
				powerAvailable += src;
				totalPowerInNetwork += entry.getPower();
			}
		}
		
		// sum up total demand, categorized by priority
		List<Pair<IEnergyReceiverMK2, Long>>[] receivers = new ArrayList[ConnectionPriority.VALUES.length];
		for(int i = 0; i < receivers.length; i++) receivers[i] = new ArrayList();
		long[] demand = new long[ConnectionPriority.VALUES.length];

		Iterator<IEnergyReceiverMK2> recIt = receiverEntries.iterator();
		
		while(recIt.hasNext()) {
			IEnergyReceiverMK2 entry = recIt.next();
			if(isBadLink(entry)) { recIt.remove(); continue; }
			long rec = Math.min(entry.getMaxPower() - entry.getPower(), entry.getReceiverSpeed());
			if(rec > 0) {
				int p = entry.getPriority().ordinal();
				receivers[p].add(new Pair(entry, rec));
				demand[p] += rec;
			}
		}

		long powerLeft = powerAvailable;
		
		// add power to receivers, ordered by priority
		for(int i = ConnectionPriority.VALUES.length - 1; i >= 0; i--) {
			long demandLeft = demand[i];
			long toTransfer = Math.min(demandLeft, powerLeft);
			if(toTransfer <= 0) continue;
			
			List<Pair<IEnergyReceiverMK2, Long>> list = receivers[i];
			// same rounding rules as FluidNetMK2.transferFluid
			int start = rand.nextInt(list.size());
			
			for(int j = 0; j < list.size(); j++) {
				Pair<IEnergyReceiverMK2, Long> entry = list.get((start + j) % list.size());
				double weight = (double) entry.getValue() / (double) demandLeft;
				long toSend = (long) Math.min(toTransfer * weight, entry.getValue());
				toTransfer -= toSend;
				demandLeft -= entry.getValue();
				powerLeft -= toSend - entry.getKey().transferPower(toSend); //leftovers are not used up
			}
		}
		
		long energyUsed = powerAvailable - powerLeft;
		long leftover = energyUsed;

		// remove power from providers
		for(Pair<IEnergyProviderMK2, Long> entry : providers) {
			double weight = (double) entry.getValue() / (double) powerAvailable;
			long toUse = (long) Math.max(energyUsed * weight, 0D);
			entry.getKey().usePower(toUse);
			leftover -= toUse;
		}
		
		// rounding error compensation, detects surplus that hasn't been used and removes it from random providers
		int iterationsLeft = 100; // whiles without emergency brakes are a bad idea
		while(iterationsLeft > 0 && leftover > 0 && providers.size() > 0) {
			iterationsLeft--;
			
			Pair<IEnergyProviderMK2, Long> selected = providers.get(rand.nextInt(providers.size()));
			IEnergyProviderMK2 scapegoat = selected.getKey();
			
			long toUse = Math.min(leftover, scapegoat.getPower());
			scapegoat.usePower(toUse);
			leftover -= toUse;
		}
		
		long powerAvailableAfter = 0;
		
		// sum up available power
		Iterator<IEnergyProviderMK2> provIt2 = providerEntries.iterator();
		while(provIt2.hasNext()) {
			IEnergyProviderMK2 entry = provIt2.next();
			long src = Math.max(entry.getPower(), 0);
			if(src > 0) {
				powerAvailableAfter += src;
			}
		}
		
		this.energyTracker += totalPowerInNetwork - powerAvailableAfter;
		
		//System.out.println(this.hashCode() + ": " + totalPowerInNetwork + " " + powerAvailableAfter + " " + energyTracker);
	}
}
