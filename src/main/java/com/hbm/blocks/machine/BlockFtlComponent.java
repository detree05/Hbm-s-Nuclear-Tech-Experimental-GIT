package com.hbm.blocks.machine;

import com.hbm.blocks.generic.BlockToolConversion;

import net.minecraft.block.material.Material;

public class BlockFtlComponent extends BlockToolConversion {

	public BlockFtlComponent() {
		super(Material.iron);
		this.addVariant(".casing", ".coil", ".rotor", ".emitter");
	}
}
