package com.hbm.render.icon;

import com.hbm.main.MainRegistry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.EnumSkyBlock;

@SideOnly(Side.CLIENT)
public class TextureLightLevel extends TextureAtlasSprite {

	private int lastLight = 0;

	public TextureLightLevel(String texture) {
		super(texture);
	}

	@Override
	public void updateAnimation() {
		
		if(Minecraft.getMinecraft().theWorld == null)
			return;
		
		EntityPlayer player = MainRegistry.proxy.me();
		
		if(player == null)
			return;
		
		int x = (int) Math.floor(player.posX);
		int y = (int) Math.floor(player.posY);
		int z = (int) Math.floor(player.posZ);
		
		int light = player.worldObj.getSavedLightValue(EnumSkyBlock.Block, x, y, z);

		if(light != lastLight) {
			lastLight = light;

			this.frameCounter = light;
			TextureUtil.uploadTextureMipmap((int[][]) this.framesTextureData.get(this.frameCounter), this.width, this.height, this.originX, this.originY, false, false);
		}
	}
}
