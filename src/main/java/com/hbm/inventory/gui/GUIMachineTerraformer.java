package com.hbm.inventory.gui;

import java.util.Locale;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.container.ContainerMachineTerraformer;
import com.hbm.lib.RefStrings;
import com.hbm.tileentity.machine.TileEntityMachineTerraformer;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;

public class GUIMachineTerraformer extends GuiInfoContainer {

	private static ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_terraformer.png");
	private TileEntityMachineTerraformer terraformer;

	public GUIMachineTerraformer(InventoryPlayer invPlayer, TileEntityMachineTerraformer terraformer) {
		super(new ContainerMachineTerraformer(invPlayer, terraformer));
		this.terraformer = terraformer;
		
		this.xSize = 252;
		this.ySize = 208;
	}
	
	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);
		
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 8, guiTop + 18, 16, 62, terraformer.power, terraformer.getMaxPower());
		for(int k = 0; k < 4; k++) {
			terraformer.tanks[k].renderTankInfo(this, mouseX, mouseY, guiLeft + 174 + 18 * k, guiTop + 18, 16, 46);
		}
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int i, int j) {
		String name = I18nUtil.resolveKey(this.terraformer.getInventoryName());
		this.fontRendererObj.drawString(name, 99 - this.fontRendererObj.getStringWidth(name) / 2, 5, 4210752);
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), 46, this.ySize - 93, 4210752);

		String[] lines = new String[] {
			I18nUtil.resolveKey("gui.terraformer.gas", "N2", format(terraformer.n2, 2), format(TileEntityMachineTerraformer.TARGET_N2, 2)),
			I18nUtil.resolveKey("gui.terraformer.gas", "O2", format(terraformer.o2, 2), format(TileEntityMachineTerraformer.TARGET_O2, 2)),
			I18nUtil.resolveKey("gui.terraformer.gas", "CO2", format(terraformer.co2, 3), format(TileEntityMachineTerraformer.TARGET_CO2, 3)),
			I18nUtil.resolveKey("gui.terraformer.water", Integer.toString(Math.round(terraformer.water * 100))),
			I18nUtil.resolveKey("gui.terraformer.greening", Integer.toString(Math.round(terraformer.progress * 100))),
			I18nUtil.resolveKey("gui.terraformer.status." + terraformer.status)
		};

		GL11.glPushMatrix();
		GL11.glScaled(0.75, 0.75, 1);
		for(int k = 0; k < 5; k++) {
			this.fontRendererObj.drawString(lines[k], (int) (48 / 0.75), (int) ((21 + k * 7) / 0.75), 0x80FF80);
		}
		int statusColor = terraformer.status == TileEntityMachineTerraformer.STATUS_RUNNING ? 0x00FF00 : 0xFF5050;
		this.fontRendererObj.drawString(lines[5], (int) (48 / 0.75), (int) ((21 + 5 * 7) / 0.75), statusColor);
		GL11.glPopMatrix();
	}

	private String format(double value, int decimals) {
		return String.format(Locale.US, "%." + decimals + "f", value);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int x, int y) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, 252, 106);
		drawTexturedModalRect(guiLeft + 38, guiTop + 108, 38, 108, 175, 100);
		
		int p = (int) (terraformer.power * 62 / terraformer.getMaxPower());
		drawTexturedModalRect(guiLeft + 8, guiTop + 80 - p, 0, 110 + 62 - p, 16, p);
		
		for(int k = 0; k < 4; k++) {
			terraformer.tanks[k].renderTank(guiLeft + 174 + 18 * k, guiTop + 64, this.zLevel, 16, 46);
		}
	}
}
