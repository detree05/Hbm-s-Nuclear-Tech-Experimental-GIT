package com.hbm.saveddata.satellites;

import com.hbm.items.special.ItemSatellite.EnumSatType;

public class SatelliteDataRelay extends SatelliteConstellation {

	@Override
	public String getType() {
		return "DATA_RELAY";
	}

	@Override
	protected EnumSatType getEnumType() {
		return EnumSatType.DATA_RELAY;
	}
}
