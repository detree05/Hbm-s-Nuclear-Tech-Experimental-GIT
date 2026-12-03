package com.hbm.inventory.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.container.ContainerMachineThermalWell;
import com.hbm.lib.RefStrings;
import com.hbm.tileentity.machine.oil.TileEntityMachineThermalWell;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

public class GUIMachineThermalWell extends GuiInfoContainer {

	private static ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_thermal_well.png");
	private TileEntityMachineThermalWell well;

	public GUIMachineThermalWell(InventoryPlayer invPlayer, TileEntityMachineThermalWell tedf) {
		super(new ContainerMachineThermalWell(invPlayer, tedf));
		well = tedf;

		this.xSize = 184;
		this.ySize = 190;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float f) {
		super.drawScreen(mouseX, mouseY, f);

		well.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 76, guiTop + 74 - 52, 16, 52);
		well.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 112, guiTop + 74 - 52, 16, 52);
		well.tanks[2].renderTankInfo(this, mouseX, mouseY, guiLeft + 49, guiTop + 45, 6, 32);
		well.tanks[3].renderTankInfo(this, mouseX, mouseY, guiLeft + 59, guiTop + 45, 6, 32);

		if(well.indicator != 0) {
			this.drawCustomInfoStat(mouseX, mouseY, guiLeft + 50, guiTop + 6, 14, 14, mouseX, mouseY, I18nUtil.resolveKey("gui.thermalWell.status." + well.indicator));
		}

		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 8, guiTop + 22, 16, 34, well.power, well.getMaxPower());
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int i, int j) {
		String name = this.well.hasCustomInventoryName() ? this.well.getInventoryName() : I18nUtil.resolveKey(this.well.getInventoryName());

		this.fontRendererObj.drawString(name, 111 - this.fontRendererObj.getStringWidth(name) / 2, 10, 4210752);
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), 12, this.ySize - 96 + 2, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float p_146976_1_, int p_146976_2_, int p_146976_3_) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		int i = (int)(well.getPower() * 34 / well.getMaxPower());
		drawTexturedModalRect(guiLeft + 8, guiTop + 56 - i, 184, 34 - i, 16, i);

		int k = well.indicator;

		if(k != 0)
			drawTexturedModalRect(guiLeft + 50, guiTop + 6, 184 + (k - 1) * 14, 34, 14, 14);

		well.tanks[0].renderTank(guiLeft + 76, guiTop + 74, this.zLevel, 16, 52);
		well.tanks[1].renderTank(guiLeft + 112, guiTop + 74, this.zLevel, 16, 52);
		well.tanks[2].renderTank(guiLeft + 49, guiTop + 77, this.zLevel, 6, 32);
		well.tanks[3].renderTank(guiLeft + 59, guiTop + 77, this.zLevel, 6, 32);
	}
}
