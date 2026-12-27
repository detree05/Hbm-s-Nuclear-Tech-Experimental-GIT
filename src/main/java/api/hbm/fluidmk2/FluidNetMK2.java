package api.hbm.fluidmk2;

import java.util.Arrays;
import java.util.Iterator;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.uninos.NodeNet;

import api.hbm.energymk2.IEnergyReceiverMK2.ConnectionPriority;

public class FluidNetMK2 extends NodeNet<IFluidReceiverMK2, IFluidProviderMK2, FluidNode> {

	public long fluidTracker = 0L;
	
	protected static int timeout = 3_000;
	protected FluidType type;
	
	private int skippedUpdates = 0;
	
	public FluidNetMK2(FluidType type) {
		this.type = type;
		for(int i = 0; i < IFluidUserMK2.HIGHEST_VALID_PRESSURE + 1; i++) providers[i] = new EntryList<IFluidProviderMK2>();
		for(int i = 0; i < IFluidUserMK2.HIGHEST_VALID_PRESSURE + 1; i++) for(int j = 0; j < ConnectionPriority.VALUES.length; j++) receivers[i][j] = new EntryList<IFluidReceiverMK2>();
	}
	
	@Override public void resetTrackers() { this.fluidTracker = 0; }
	@Override public boolean canSkipUpdate() { return providerEntries.isEmpty() || receiverEntries.isEmpty(); }
	
	@Override
	public void update() {
		
		if(providerEntries.isEmpty()) return;
		if(receiverEntries.isEmpty()) return;

		setupFluidProviders();
		
		boolean hasFluid = false;
		for(int p = 0; p <= IFluidUserMK2.HIGHEST_VALID_PRESSURE; p++) {
			if(fluidAvailable[p] > 0) { hasFluid = true; break; }
		}
		
		if(!hasFluid) {
			if(++skippedUpdates >= 20) { // unloaded receivers would pile up otherwise
				skippedUpdates = 0;
				receiverEntries.removeIf(NodeNet::isBadLink);
			}
			cleanUp();
			return;
		}
		skippedUpdates = 0;
		
		setupFluidReceivers();
		transferFluid();
		cleanUp();
	}
	
	private static class EntryList<T> {
		private Object[] tiles = new Object[0];
		private long[] amounts = new long[0];
		private int size = 0;
		
		void add(T tile, long amount) {
			if(size == tiles.length) {
				int capacity = Math.max(4, size * 2);
				tiles = Arrays.copyOf(tiles, capacity);
				amounts = Arrays.copyOf(amounts, capacity);
			}
			tiles[size] = tile;
			amounts[size] = amount;
			size++;
		}
		
		int size() { return size; }
		
		@SuppressWarnings("unchecked")
		T tile(int i) { return (T) tiles[i]; }
		
		long amount(int i) { return amounts[i]; }
		
		void clear() {
			Arrays.fill(tiles, 0, size, null);
			size = 0;
		}
	}
	
	//this sucks ass, but it makes the code just a smidge more structured
	public long[] totalFluidInNetwork = new long[IFluidUserMK2.HIGHEST_VALID_PRESSURE + 1];
	public long[] fluidAvailable = new long[IFluidUserMK2.HIGHEST_VALID_PRESSURE + 1];
	private EntryList<IFluidProviderMK2>[] providers = new EntryList[IFluidUserMK2.HIGHEST_VALID_PRESSURE + 1];
	public long[][] fluidDemand = new long[IFluidUserMK2.HIGHEST_VALID_PRESSURE + 1][ConnectionPriority.VALUES.length];
	private EntryList<IFluidReceiverMK2>[][] receivers = new EntryList[IFluidUserMK2.HIGHEST_VALID_PRESSURE + 1][ConnectionPriority.VALUES.length];
	private int usedPressures = 0;
	
	public void setupFluidProviders() {
		
		Iterator<IFluidProviderMK2> iterator = providerEntries.iterator();
		
		while(iterator.hasNext()) {
			IFluidProviderMK2 provider = iterator.next();
			if(isBadLink(provider)) { iterator.remove(); continue; }
			int[] pressureRange = provider.getProvidingPressureRange(type);
			for(int p = pressureRange[0]; p <= pressureRange[1]; p++) {
				long fluid = provider.getFluidAvailable(type, p);
				long available = Math.min(fluid, provider.getProviderSpeed(type, p));
				providers[p].add(provider, available);
				fluidAvailable[p] += available;
				totalFluidInNetwork[p] += fluid;
				usedPressures |= 1 << p;
			}
		}
	}
	
	public void setupFluidReceivers() {
		Iterator<IFluidReceiverMK2> iterator = receiverEntries.iterator();
		
		while(iterator.hasNext()) {
			IFluidReceiverMK2 receiver = iterator.next();
			if(isBadLink(receiver)) { iterator.remove(); continue; }
			int[] pressureRange = receiver.getReceivingPressureRange(type);
			for(int p = pressureRange[0]; p <= pressureRange[1]; p++) {
				long required = Math.min(receiver.getDemand(type, p), receiver.getReceiverSpeed(type, p));
				if(required <= 0) continue;
				int priority = receiver.getFluidPriority().ordinal();
				receivers[p][priority].add(receiver, required);
				fluidDemand[p][priority] += required;
				usedPressures |= 1 << p;
			}
		}
	}
	
	public void transferFluid() {

		for(int p = 0; p <= IFluidUserMK2.HIGHEST_VALID_PRESSURE; p++) {
			
			long totalAvailable = fluidAvailable[p];
			
			for(int i = ConnectionPriority.VALUES.length - 1; i >= 0; i--) {
				
				long demandLeft = fluidDemand[p][i];
				long toTransfer = Math.min(demandLeft, totalAvailable);
				if(toTransfer <= 0) continue;

				EntryList<IFluidReceiverMK2> list = receivers[p][i];
				// shares are taken from what is left, so rounding never leaks fluid to a lower priority
				// random start, otherwise the same receivers would always get the rounded down shares
				int start = rand.nextInt(list.size());
				
				for(int j = 0; j < list.size(); j++) {
					int index = (start + j) % list.size();
					long amount = list.amount(index);
					double weight = (double) amount / (double) demandLeft;
					long toSend = (long) Math.min(toTransfer * weight, amount);
					toTransfer -= toSend;
					demandLeft -= amount;
					totalAvailable -= toSend - list.tile(index).transferFluid(type, p, toSend);
				}
			}
			
			long received = fluidAvailable[p] - totalAvailable;
			if(received == 0) continue;
			
			long notAccountedFor = received;
			EntryList<IFluidProviderMK2> list = providers[p];
			for(int j = 0; j < list.size(); j++) {
				double weight = (double) list.amount(j) / (double) fluidAvailable[p];
				long toUse = (long) Math.max(received * weight, 0D);
				list.tile(j).useUpFluid(type, p, toUse);
				notAccountedFor -= toUse;
			}
			
			int iterationsLeft = 100;
			while(iterationsLeft > 0 && notAccountedFor > 0 && list.size() > 0) {
				iterationsLeft--;
				
				IFluidProviderMK2 scapegoat = list.tile(rand.nextInt(list.size()));
				
				long toUse = Math.min(notAccountedFor, scapegoat.getFluidAvailable(type, p));
				scapegoat.useUpFluid(type, p, toUse);
				notAccountedFor -= toUse;
			}
			
			long totalAfterTransfer = 0;
			for(int j = 0; j < list.size(); j++) {
				totalAfterTransfer += list.tile(j).getFluidAvailable(type, p);
			}
			fluidTracker += totalFluidInNetwork[p] - totalAfterTransfer;
		}
	}
	
	public void cleanUp() {
		int mask = usedPressures;
		usedPressures = 0;
		while(mask != 0) {
			int i = Integer.numberOfTrailingZeros(mask);
			mask &= mask - 1;
			fluidAvailable[i] = 0;
			providers[i].clear();
			totalFluidInNetwork[i] = 0;
			
			for(int j = 0; j < ConnectionPriority.VALUES.length; j++) {
				fluidDemand[i][j] = 0;
				receivers[i][j].clear();
			}
		}
	}
}
