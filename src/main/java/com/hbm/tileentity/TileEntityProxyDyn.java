package com.hbm.tileentity;

import net.minecraft.tileentity.TileEntity;

public class TileEntityProxyDyn extends TileEntityProxyCombo {
	
	@Override
	protected Object toCoreObject(TileEntity core) {
		
		if(core instanceof IProxyDelegateProvider) {
			Object delegate = ((IProxyDelegateProvider) core).getDelegateForPosition(xCoord, yCoord, zCoord);
			if(delegate != null) return delegate;
		}
		
		return core;
	}
	
	/** Based on the position of the proxy, produces a delegate instead of returning the core tile entity. God this fucking sucks. */
	public static interface IProxyDelegateProvider {
		
		/** Returns the delegate based on the proxy's position. Retunring NULL skips the delegate and reverts back to original core behavior */
		public Object getDelegateForPosition(int x, int y, int z);
	}
}
