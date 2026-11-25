package com.hbm.saveddata.satellites;

import com.hbm.items.special.ItemSatellite.EnumSatType;

public class SatelliteKerboNetRelay extends SatelliteConstellation {

	@Override
	public String getType() {
		return "KERBONET_RELAY";
	}

	@Override
	protected EnumSatType getEnumType() {
		return EnumSatType.KERBONET_RELAY;
	}
}
