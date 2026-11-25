package com.hbm.blocks;

import com.hbm.blocks.generic.BlockHangingVine;
import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;

/** Glowing vine hanging from the underside of extraterrestrial canopies, in the blue of their leaves. */
public class BlockExtraterrestrialHangingVine extends BlockHangingVine {

	public BlockExtraterrestrialHangingVine(Material mat) {
		super(mat);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.iconItem = reg.registerIcon(RefStrings.MODID + ":extraterrestrial_vine_glowing_item");
		this.blockIcon = reg.registerIcon(RefStrings.MODID + ":extraterrestrial_vine_glowing");
		this.iconGround = reg.registerIcon(RefStrings.MODID + ":extraterrestrial_vine_glowing_ground");
		this.iconHang = reg.registerIcon(RefStrings.MODID + ":extraterrestrial_vine_glowing_hang");
		this.iconGlow = reg.registerIcon(RefStrings.MODID + ":extraterrestrial_vine_glowing_spots");
		this.iconHangGlow = reg.registerIcon(RefStrings.MODID + ":extraterrestrial_vine_glowing_spots_hang");
	}
}
