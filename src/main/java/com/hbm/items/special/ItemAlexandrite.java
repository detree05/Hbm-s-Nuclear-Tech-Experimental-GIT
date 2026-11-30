package com.hbm.items.special;

import com.hbm.render.icon.TextureLightLevel;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.Item;

public class ItemAlexandrite extends Item {

	@SideOnly(Side.CLIENT)
	public void registerIcons(IIconRegister register) {
		if(register instanceof TextureMap) {
			TextureMap map = (TextureMap) register;
			TextureLightLevel gemTexture = new TextureLightLevel(this.getIconString());
			map.setTextureEntry(this.getIconString(), gemTexture);
			this.itemIcon = gemTexture;
		} else {
			this.itemIcon = register.registerIcon(this.getIconString());
		}
	}
}
