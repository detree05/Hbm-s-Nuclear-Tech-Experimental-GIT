package com.hbm.inventory.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.inventory.container.ContainerDishController;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.lib.RefStrings;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.tileentity.machine.TileEntityDishController;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class GUIDishController extends GuiInfoContainer {

	private static final ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_dish_controller.png");

	private final TileEntityDishController te;

	public GUIDishController(InventoryPlayer inv, TileEntityDishController te) {
		super(new ContainerDishController(inv, te));
		this.te = te;
		this.xSize = 176;
		this.ySize = 222;
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		GL11.glColor4f(1F, 1F, 1F, 1F);
		this.mc.getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, 176, 222);

		drawButton(guiLeft + 40, guiTop + 90, canStart(), mouseX, mouseY);
		drawButton(guiLeft + 106, guiTop + 90, te.jobState != 0, mouseX, mouseY);
	}

	private boolean canStart() {
		return te.jobState == 0 && PlanetaryData.isPlanetFlash(te.slots[0]);
	}

	private void drawButton(int x, int y, boolean enabled, int mouseX, int mouseY) {
		int v;
		if(!enabled) v = 40;
		else if(mouseX >= x && mouseX < x + 62 && mouseY >= y && mouseY < y + 20) v = 20;
		else v = 0;
		drawTexturedModalRect(x, y, 176, v, 62, 20);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.dishController"), 8, 6, 0x404040);
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), 8, 129, 0x404040);

		int y = 17;

		this.fontRendererObj.drawString(te.getBodyName(), 8, y, 0xFFFFFF);
		y += 9;

		this.fontRendererObj.drawString(te.getStateLine(), 8, y, te.errorKey.isEmpty() ? 0xFFFFFF : 0xFF5555);
		y += 9;

		this.fontRendererObj.drawString(te.getRemainingLine(), 8, y, 0xFFFFFF);
		y += 9;

		for(int i = 0; i < TileEntityDishController.MAX_DISHES; i++) {
			int status = te.dishStatus[i];
			String key;
			int color;

			switch(status) {
			case 1: key = "dish_controller.status.ok"; color = 0x55FF55; break;
			case 2: key = "dish_controller.status.no_power"; color = 0xFF5555; break;
			case 3: key = "dish_controller.status.no_sky"; color = 0xFF5555; break;
			case 4: key = "dish_controller.status.missing"; color = 0xAA0000; break;
			default: key = "dish_controller.status.not_linked"; color = 0x808080; break;
			}

			this.fontRendererObj.drawString(I18nUtil.resolveKey("dish_controller.dish", i + 1) + " " + I18nUtil.resolveKey(key), 8, y, color);
			y += 9;
		}

		String triangulate = I18nUtil.resolveKey("dish_controller.triangulate");
		String cancel = I18nUtil.resolveKey("dish_controller.cancel");
		this.fontRendererObj.drawString(triangulate, 40 + (62 - this.fontRendererObj.getStringWidth(triangulate)) / 2, 96, 0xFFFFFF);
		this.fontRendererObj.drawString(cancel, 106 + (62 - this.fontRendererObj.getStringWidth(cancel)) / 2, 96, 0xFFFFFF);
	}

	@Override
	protected void mouseClicked(int x, int y, int button) {
		if(button == 0) {
			if(checkClick(x, y, 40, 90, 62, 20) && canStart()) {
				click();
				sendControl("start");
				return;
			}
			if(checkClick(x, y, 106, 90, 62, 20) && te.jobState != 0) {
				click();
				sendControl("cancel");
				return;
			}
		}
		super.mouseClicked(x, y, button);
	}

	private void sendControl(String cmd) {
		NBTTagCompound data = new NBTTagCompound();
		data.setBoolean(cmd, true);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, te.xCoord, te.yCoord, te.zCoord));
	}
}
