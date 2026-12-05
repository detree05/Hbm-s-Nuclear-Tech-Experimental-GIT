package com.hbm.qmaw.components;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.qmaw.GuiQMAW;
import com.hbm.qmaw.ManualElement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;

public class QComponentItemIcon extends ManualElement {

	protected ItemStack icon;
	protected static RenderItem itemRender = new RenderItem();

	public QComponentItemIcon(ItemStack icon) {
		this.icon = icon;
	}

	@Override
	public int getWidth() {
		return 18;
	}

	@Override
	public int getHeight() {
		return 16;
	}

	@Override
	public void render(boolean isMouseOver, int x, int y, int mouseX, int mouseY, GuiQMAW parent) {
		GL11.glPushMatrix();
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glEnable(GL12.GL_RESCALE_NORMAL);
		Minecraft mc = Minecraft.getMinecraft();
		GL11.glRotated(180, 1, 0, 0);
		RenderHelper.enableStandardItemLighting();
		GL11.glRotated(-180, 1, 0, 0);
		itemRender.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.renderEngine, this.icon, x, y);
		itemRender.renderItemOverlayIntoGUI(mc.fontRenderer, mc.renderEngine, this.icon, x, y, null);
		RenderHelper.disableStandardItemLighting();
		GL11.glDisable(GL12.GL_RESCALE_NORMAL);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glPopMatrix();
	}

	@Override public void onClick(GuiQMAW gui) { }
}
