package com.hbm.inventory.gui;

import java.util.List;

import com.hbm.inventory.container.ContainerMachineGroundLaser;
import com.hbm.inventory.gui.element.GUIElements;
import com.hbm.lib.RefStrings;
import com.hbm.tileentity.machine.TileEntityMachineGroundLaser;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;

public class GUIMachineGroundLaser extends GuiInfoContainer {

	private static ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_ground_laser.png");
	private TileEntityMachineGroundLaser laser;

	public GUIMachineGroundLaser(InventoryPlayer invPlayer, TileEntityMachineGroundLaser laser) {
		super(new ContainerMachineGroundLaser(invPlayer, laser));
		this.laser = laser;
		
		this.xSize = 237;
		this.ySize = 208;
	}
	
	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);
		
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 26, guiTop + 18, 16, 62, laser.power, laser.getMaxPower());
		laser.coolantTanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 196, guiTop + 46, 16, 52);
		laser.coolantTanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 214, guiTop + 46, 16, 52);
		
		drawCustomInfoStat(mouseX, mouseY, guiLeft + 96, guiTop + 81, 18, 18, mouseX, mouseY, EnumChatFormatting.GREEN + "-> " + EnumChatFormatting.RESET + BobMathUtil.getShortNumber(laser.plasmaEnergySync) + "TU / " + BobMathUtil.getShortNumber(TileEntityMachineGroundLaser.PLASMA_REQUIRED) + "TU");
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int i, int j) {
		String name = I18nUtil.resolveKey(this.laser.getInventoryName());
		this.fontRendererObj.drawString(name, 119 - this.fontRendererObj.getStringWidth(name) / 2, 5, 4210752);
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), 39, this.ySize - 93, 4210752);

		int y = 20;
		List<String> status = this.fontRendererObj.listFormattedStringToWidth(I18nUtil.resolveKey("gui.groundLaser.status." + laser.indicator), 106);
		int statusColor = laser.isRunning() ? 0x00FF00 : 0xFF5050;
		for(int k = 0; k < status.size() && k < 2; k++) {
			this.fontRendererObj.drawString(status.get(k), 66, y, statusColor);
			y += 11;
		}

		String freq = laser.chipFreq == -1 ? I18nUtil.resolveKey("gui.groundLaser.noChip") : I18nUtil.resolveKey("gui.groundLaser.frequency", laser.chipFreq);
		this.fontRendererObj.drawString(freq, 66, y, 0x80FF80);

		this.fontRendererObj.drawString(EnumChatFormatting.AQUA + "/123K", 198, 32, 4210752);
		int heat = (int) Math.ceil(laser.temperature);
		String label = (laser.isCool() ? EnumChatFormatting.AQUA : EnumChatFormatting.RED) + "" + heat + "K";
		this.fontRendererObj.drawString(label, 228 - this.fontRendererObj.getStringWidth(label), 22, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int x, int y) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft + 18, guiTop, 18, 0, 220, 106);
		drawTexturedModalRect(guiLeft + 31, guiTop + 108, 31, 108, 175, 100);
		
		int p = (int) (laser.power * 62 / laser.getMaxPower());
		drawTexturedModalRect(guiLeft + 26, guiTop + 80 - p, 0, 110 + 62 - p, 16, p);
		
		// power LED
		if(laser.power >= TileEntityMachineGroundLaser.CONSUMPTION) drawTexturedModalRect(guiLeft + 140, guiTop + 81, 18, 110, 8, 8);
		// coolant LED
		if(laser.isCool()) drawTexturedModalRect(guiLeft + 150, guiTop + 81, 18, 110, 8, 8);
		// sky LED
		if(laser.sky) drawTexturedModalRect(guiLeft + 160, guiTop + 81, 18, 110, 8, 8);
		// plasma LED
		if(laser.plasmaEnergySync >= TileEntityMachineGroundLaser.PLASMA_REQUIRED) drawTexturedModalRect(guiLeft + 170, guiTop + 81, 18, 110, 8, 8);
		
		double plasmaGauge = Math.min((double) laser.plasmaEnergySync / (double) TileEntityMachineGroundLaser.PLASMA_REQUIRED, 1.5D) / 1.5D;
		
		// plasma
		GUIElements.drawSmoothGauge(guiLeft + 105, guiTop + 90, this.zLevel, plasmaGauge, 5, 2, 1, 0xA00000);
		
		laser.coolantTanks[0].renderTank(guiLeft + 196, guiTop + 98, this.zLevel, 16, 52);
		laser.coolantTanks[1].renderTank(guiLeft + 214, guiTop + 98, this.zLevel, 16, 52);
	}
}
