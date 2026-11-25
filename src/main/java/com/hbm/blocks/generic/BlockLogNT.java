package com.hbm.blocks.generic;

import java.util.Random;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLog;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.util.IIcon;

public class BlockLogNT extends BlockLog {

	public static int renderID = RenderingRegistry.getNextAvailableRenderId();

	private String sideIcon;
	private String topIcon;
	private String glowIcon;
	private IIcon glowTexture;
	private Block drop;

	public BlockLogNT(String sideIcon, String topIcon) {
		this.sideIcon = sideIcon;
		this.topIcon = topIcon;
	}

	/** Overlays the bark faces with an emissive pass, drawn at max block light. Chain before the setters. */
	public BlockLogNT withGlow(String glowIcon) {
		this.glowIcon = glowIcon;
		return this;
	}

	/** Breaks into another log instead of itself. Chain before the setters. */
	public BlockLogNT dropsAs(Block drop) {
		this.drop = drop;
		return this;
	}

	@Override
	public Item getItemDropped(int meta, Random rand, int fortune) {
		return Item.getItemFromBlock(drop != null ? drop : this);
	}

	@Override
	public int damageDropped(int meta) {
		return drop != null ? 0 : super.damageDropped(meta);
	}

	@Override
	public int getRenderType() {
		return glowIcon != null ? renderID : super.getRenderType();
	}

	public IIcon getGlowIcon() {
		return glowTexture;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		// Roots pack a glow-gradient level into the low meta bits; select the icon on the axis bits alone.
		return super.getIcon(side, meta & 12);
	}

	/** Mirrors BlockLog.getIcon: which faces show bark rather than end grain. Meta 12 is bark all round. */
	public boolean isBarkFace(int side, int meta) {
		switch(meta & 12) {
		case 0: return side != 0 && side != 1;
		case 4: return side != 4 && side != 5;
		case 8: return side != 2 && side != 3;
		default: return true;
		}
	}

	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		this.field_150167_a = new IIcon[1];
		this.field_150166_b = new IIcon[1];
		this.field_150167_a[0] = reg.registerIcon(sideIcon);
		this.field_150166_b[0] = reg.registerIcon(topIcon);
		if(glowIcon != null) this.glowTexture = reg.registerIcon(glowIcon);
	}

}
