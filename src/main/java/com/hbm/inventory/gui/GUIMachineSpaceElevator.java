package com.hbm.inventory.gui;

import org.lwjgl.input.Keyboard;

import com.hbm.inventory.container.ContainerMachineSpaceElevator;
import com.hbm.lib.RefStrings;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.tileentity.machine.TileEntityMachineSpaceElevator;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

public class GUIMachineSpaceElevator extends GuiInfoContainer {

	private static ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_space_elevator.png");
	private TileEntityMachineSpaceElevator elevator;
	private GuiTextField nameField;

	public GUIMachineSpaceElevator(InventoryPlayer invPlayer, TileEntityMachineSpaceElevator elevator) {
		super(new ContainerMachineSpaceElevator(invPlayer, elevator));
		this.elevator = elevator;

		this.xSize = 304;
		this.ySize = 243;
	}

	@Override
	public void initGui() {
		super.initGui();
		Keyboard.enableRepeatEvents(true);

		this.nameField = new GuiTextField(this.fontRendererObj, guiLeft + 78, guiTop + 9, 148, 12);
		this.nameField.setTextColor(0x00ff00);
		this.nameField.setEnableBackgroundDrawing(false);
		this.nameField.setMaxStringLength(32);
		this.nameField.setText(elevator.name);
	}

	@Override
	public void onGuiClosed() {
		super.onGuiClosed();
		Keyboard.enableRepeatEvents(false);
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		super.mouseClicked(mouseX, mouseY, button);
		this.nameField.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	protected void keyTyped(char c, int key) {
		if(this.nameField.textboxKeyTyped(c, key)) {
			NBTTagCompound data = new NBTTagCompound();
			data.setString("name", this.nameField.getText());
			PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, elevator.xCoord, elevator.yCoord, elevator.zCoord));
		} else {
			super.keyTyped(c, key);
		}
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float interp) {
		super.drawScreen(mouseX, mouseY, interp);

		for(int k = 0; k < 4; k++) {
			elevator.sendTanks[k].renderTankInfo(this, mouseX, mouseY, guiLeft + 9 + 18 * k, guiTop + 56, 16, 40);
			elevator.recvTanks[k].renderTankInfo(this, mouseX, mouseY, guiLeft + 181 + 18 * k, guiTop + 56, 16, 40);
		}

		this.drawCustomInfoStat(mouseX, mouseY, guiLeft + 144, guiTop + 49, 16, 62, mouseX, mouseY, BobMathUtil.getShortNumber(elevator.power) + "/" + BobMathUtil.getShortNumber(elevator.getMaxPower()) + "HE");
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int i, int j) {
		this.fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), 73, 150, 4210752);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int x, int y) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		func_146110_a(guiLeft, guiTop, 0, 0, 304, 243, 512, 256);

		int p = (int) (elevator.power * 62 / elevator.getMaxPower());
		func_146110_a(guiLeft + 144, guiTop + 49 + 62 - p, 320, 62 - p, 16, p, 512, 256);

		for(int k = 0; k < 4; k++) {
			elevator.sendTanks[k].renderTank(guiLeft + 9 + 18 * k, guiTop + 96, this.zLevel, 16, 40);
			elevator.recvTanks[k].renderTank(guiLeft + 181 + 18 * k, guiTop + 96, this.zLevel, 16, 40);
		}

		this.nameField.drawTextBox();
	}
}
