package com.hbm.qmaw.components;

import com.hbm.qmaw.GuiQMAW;
import com.hbm.qmaw.ManualElement;
import com.hbm.qmaw.QMAWLoader;
import com.hbm.qmaw.QuickManualAndWiki;

import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

public class QComponentLink extends ManualElement {

	protected String link;
	protected ItemStack icon;
	protected String text;
	protected FontRenderer font;
	protected int color = 0x0094FF;
	protected int hoverColor = 0xFFD800;
	protected int occupiedColor = 0xA0A0A0;
	
	protected QComponentItemIcon itemIcon;
	
	public QComponentLink(String link, String text) {
		this.text = text;
		this.link = link;
		
		QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(link);
		if(qmaw == null) {
			this.color = this.hoverColor = 0xFF7F7F;
		} else {
			this.icon = qmaw.icon;
		}
		
		if(this.icon != null) this.itemIcon = new QComponentItemIcon(this.icon);
		
		this.font = Minecraft.getMinecraft().fontRenderer;
	}
	
	public QComponentLink setColor(int color, int hoverColor) {
		this.color = color;
		this.hoverColor = hoverColor;
		return this;
	}

	@Override
	public int getWidth() {
		return font.getStringWidth(text) + (icon != null ? 18 : 0);
	}

	@Override
	public int getHeight() {
		return Math.max(font.FONT_HEIGHT, icon != null ? 16 : 0);
	}

	@Override
	public void render(boolean isMouseOver, int x, int y, int mouseX, int mouseY, GuiQMAW parent) {
		
		if(this.itemIcon != null) {
			
			this.itemIcon.render(isMouseOver, x, y - 1, mouseX, mouseY, parent);
			
			x += 18;
			y += (16 - font.FONT_HEIGHT) / 2;
		}
		
		int color = this.color;
		if(isMouseOver) color = this.hoverColor;
		if(parent.qmawID.equals(link)) color = this.occupiedColor;
		
		font.drawString(text, x, y, color);
	}

	@Override public void onClick(GuiQMAW gui) {
		if(gui.qmawID.equals(link)) return;
		
		QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(link);
		if(qmaw != null) {
			Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			GuiQMAW screen = new GuiQMAW(qmaw);
			screen.back.addAll(gui.back);
			screen.back.add(gui.qmawID);
			FMLCommonHandler.instance().showGuiScreen(screen);
		}
	}
}
