package com.hbm.render.item;

import org.lwjgl.opengl.GL11;

import com.hbm.main.ResourceManager;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

public class ItemRenderDropPod implements IItemRenderer {

	@Override
	public boolean handleRenderType(ItemStack item, ItemRenderType type) {
		switch(type) {
		case EQUIPPED:
		case EQUIPPED_FIRST_PERSON:
		case ENTITY:
		case INVENTORY:
			return true;
		default: return false;
		}
	}

	@Override
	public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
		return false;
	}

	@Override
	public void renderItem(ItemRenderType type, ItemStack item, Object... data) {

		GL11.glPushMatrix();

		switch(type) {
		case EQUIPPED:
		case EQUIPPED_FIRST_PERSON:
			GL11.glTranslated(0.5, 0, 0);

		case ENTITY:
			double s = 0.4;
			GL11.glScaled(s, s, s);

			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.drop_pod_tex);
			ResourceManager.drop_pod.renderAll();

			break;

		case INVENTORY:

			double height = 2.25D;

			double size = 10;
			double scale = size / height;

			GL11.glTranslated(height / 2 * scale, 0, 0);
			GL11.glRotated(135, 0, 0, 1);
			GL11.glRotated(145, 1, 0, 0);
			GL11.glTranslated(0, height / 8 * scale, 0);
			GL11.glTranslated(3.5, 14, 0);
			GL11.glScaled(-scale, -scale, -scale);

			GL11.glRotatef(System.currentTimeMillis() / 25 % 360, 0, -1, 0);
			Minecraft.getMinecraft().renderEngine.bindTexture(ResourceManager.drop_pod_tex);
			ResourceManager.drop_pod.renderAll();

			break;
		default: break;
		}

		GL11.glPopMatrix();
	}
}
