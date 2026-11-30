package com.hbm.inventory.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.container.ContainerMachineEuvLithography;
import com.hbm.lib.RefStrings;
import com.hbm.tileentity.machine.TileEntityMachineEuvLithography;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

public class GUIMachineEuvLithography extends GuiInfoContainer {

	private static final ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/processing/gui_euv_lithography.png");

	private TileEntityMachineEuvLithography euvLithography;

	public GUIMachineEuvLithography(InventoryPlayer invPlayer, TileEntityMachineEuvLithography tile) {
		super(new ContainerMachineEuvLithography(invPlayer, tile));
		this.euvLithography = tile;

		this.xSize = 176;
		this.ySize = 198;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float f) {
		super.drawScreen(mouseX, mouseY, f);

		euvLithography.inputTanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 7, guiTop + 15, 16, 52);
		euvLithography.inputTanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 117, guiTop + 15, 16, 52);
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 152, guiTop + 18, 16, 52, euvLithography.power, euvLithography.maxPower);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int i, int j) {
		String name = this.euvLithography.hasCustomInventoryName() ? this.euvLithography.getInventoryName() : I18nUtil.resolveKey(this.euvLithography.getInventoryName());

		this.fontRendererObj.drawString(name, 70 - this.fontRendererObj.getStringWidth(name) / 2, 4, 4210752);
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), 8, this.ySize - 96 + 2, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		int p = (int) (euvLithography.power * 52 / euvLithography.maxPower);
		drawTexturedModalRect(guiLeft + 152, guiTop + 70 - p, 176, 52 - p, 16, p);

		if(euvLithography.euvModule.progress > 0) {
			int h = (int) (57 * euvLithography.euvModule.progress);
			drawTexturedModalRect(guiLeft + 49, guiTop + 15, 200, 0, 42, h);
		}

		euvLithography.inputTanks[0].renderTank(guiLeft + 7, guiTop + 67, this.zLevel, 16, 52);
		euvLithography.inputTanks[1].renderTank(guiLeft + 117, guiTop + 67, this.zLevel, 16, 52);
	}
}
