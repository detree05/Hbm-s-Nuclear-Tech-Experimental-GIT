package com.hbm.inventory.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.opengl.GL11;

import com.hbm.lib.RefStrings;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.tileentity.machine.TileEntityIBMWorkstation;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class GUIScreenIBMWorkstation extends GuiScreen {

	protected static final ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_ibm_workstation.png");

	protected static final int GUI_WIDTH = 272;
	protected static final int GUI_HEIGHT = 198;
	protected static final int WINDOW_WIDTH = 184;
	protected static final int WINDOW_HEIGHT = 120;

	protected static final int ACTION_FLASH = 1;
	protected static final int ACTION_DISK = 2;
	protected static final int ACTION_DIR_12 = 3;
	protected static final int ACTION_DIR_21 = 4;
	protected static final int ACTION_CANCEL = 5;
	protected static final int ACTION_ACK = 6;

	protected final TileEntityIBMWorkstation te;
	protected int guiLeft;
	protected int guiTop;
	protected int screenLeft;
	protected int screenTop;
	protected int ticks;
	protected boolean choiceView;

	protected int windowX;
	protected int windowY;
	protected int bodyX;
	protected int bodyY;
	protected int bodyW;
	protected int closeX;
	protected int closeY;

	public GUIScreenIBMWorkstation(TileEntityIBMWorkstation te) {
		this.te = te;
	}

	@Override
	public void initGui() {
		super.initGui();

		this.guiLeft = (this.width - GUI_WIDTH) / 2;
		this.guiTop = (this.height - GUI_HEIGHT) / 2;
		this.screenLeft = this.guiLeft + 16;
		this.screenTop = this.guiTop + 16;

		this.windowX = this.screenLeft + 48;
		this.windowY = this.screenTop + 8;
		this.bodyX = this.windowX + 3;
		this.bodyY = this.windowY + 18;
		this.bodyW = WINDOW_WIDTH - 6;
		this.closeX = this.windowX + 166;
		this.closeY = this.windowY + 2;

		this.sendControl("ping", 0);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		this.drawDefaultBackground();

		GL11.glDisable(GL11.GL_LIGHTING);

		this.drawSprite(this.screenLeft, this.screenTop, 0, 200, 240, 150);

		String hoveredError = null;
		ItemStack hoveredStack = null;
		boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);

		for(int i = 0; i < 2; i++) {
			int x = this.screenLeft + 6;
			int y = this.screenTop + 4 + i * 54;
			ItemStack stack = this.te.dock[i];

			if(stack != null) {
				this.drawDockIcon(x, y, stack);
				if(mouseX >= x && mouseX < x + 32 && mouseY >= y && mouseY < y + 32) hoveredStack = stack;
			} else {
				this.drawSprite(x, y, 64, 352, 32, 32);
			}
		}

		GL11.glDisable(GL11.GL_DEPTH_TEST);
		for(int i = 0; i < 2; i++) {
			int x = this.screenLeft + 6;
			int y = this.screenTop + 4 + i * 54;
			String label = I18nUtil.resolveKey("ibm.workstation.dock" + (i + 1));
			this.fontRendererObj.drawStringWithShadow(label, x + 16 - this.fontRendererObj.getStringWidth(label) / 2, y + 36, 0xFFFFFF);
		}
		if(depth) GL11.glEnable(GL11.GL_DEPTH_TEST);

		this.drawTaskbar();
		this.drawWindow(mouseX, mouseY);

		for(ActionButton button : this.buildButtons()) {
			this.drawButton(button, mouseX, mouseY);
			if(button.errorKey != null && button.contains(mouseX, mouseY)) hoveredError = button.errorKey;
		}

		GL11.glDisable(GL11.GL_ALPHA_TEST);
		this.drawSprite(this.guiLeft, this.guiTop, 0, 0, GUI_WIDTH, GUI_HEIGHT);
		GL11.glEnable(GL11.GL_ALPHA_TEST);

		this.drawSprite(this.guiLeft + 231, this.guiTop + 187, 484, 0, 4, 3);
		if(this.te.op != 0 && this.ticks % 4 != 0) {
			this.drawSprite(this.guiLeft + 224, this.guiTop + 187, 488, 0, 4, 3);
		}

		if(hoveredError != null) {
			this.drawErrorTooltip(I18nUtil.resolveKey(hoveredError), mouseX, mouseY);
		} else if(hoveredStack != null) {
			this.func_146283_a(hoveredStack.getTooltip(this.mc.thePlayer, this.mc.gameSettings.advancedItemTooltips), mouseX, mouseY);
		}

		GL11.glEnable(GL11.GL_LIGHTING);
	}

	protected void drawWindow(int mouseX, int mouseY) {
		this.drawSprite(this.windowX, this.windowY, 272, 0, WINDOW_WIDTH, WINDOW_HEIGHT);

		String title = I18nUtil.resolveKey("ibm.workstation.title");
		this.fontRendererObj.drawStringWithShadow(title, this.windowX + 19, this.windowY + 5, 0xFFFFFF);

		this.drawSprite(this.closeX, this.closeY, this.isOverClose(mouseX, mouseY) ? 470 : 456, 0, 14, 14);

		if(this.te.op != 0) {
			this.drawBusy();
		} else if(this.te.resultCode != 0) {
			this.drawResult();
		} else if(this.choiceView) {
			this.fontRendererObj.drawString(I18nUtil.resolveKey("ibm.workstation.direction"), this.bodyX + 10, this.bodyY + 8, 0x000000);
		}
	}

	protected void drawBusy() {
		// 6 drain frames 4 ticks each, then 3 turn-over frames 2 ticks each
		int t = this.ticks % 30;
		int frame = t < 24 ? t / 4 : 6 + (t - 24) / 2;

		this.drawSprite(this.bodyX + 3, this.bodyY + 6, 240 + frame * 30, 232, 30, 30);

		this.fontRendererObj.drawString(I18nUtil.resolveKey("ibm.workstation.copying"), this.bodyX + 34, this.bodyY + 12, 0x000000);
		this.fontRendererObj.drawString(I18nUtil.resolveKey("ibm.workstation.please_wait"), this.bodyX + 34, this.bodyY + 24, 0x000000);

		int troughX = this.bodyX + (this.bodyW - 152) / 2;
		int troughY = this.bodyY + 48;

		this.drawSprite(troughX, troughY, 0, 388, 152, 12);

		int fill = (int) (148F * this.te.progress / TileEntityIBMWorkstation.COPY_TIME);
		for(int i = 0; i * 9 + 8 <= fill; i++) {
			this.drawSprite(troughX + 2 + i * 9, troughY + 2, 152, 388, 8, 8);
		}

		int seconds = (int) Math.ceil((TileEntityIBMWorkstation.COPY_TIME - this.te.progress) / 20.0D);
		String remaining = I18nUtil.resolveKey("ibm.workstation.seconds", seconds);
		this.fontRendererObj.drawString(remaining, this.bodyX + (this.bodyW - this.fontRendererObj.getStringWidth(remaining)) / 2, this.bodyY + 66, 0x000000);
	}

	protected void drawResult() {
		boolean success = this.te.resultCode == 1;

		this.drawSprite(this.bodyX + 10, this.bodyY + 8, success ? 160 : 128, 352, 32, 32);

		this.fontRendererObj.drawString(I18nUtil.resolveKey(success ? "ibm.workstation.complete" : "ibm.workstation.failed"), this.bodyX + 50, this.bodyY + 18, 0x000000);

		if(success) {
			if(this.te.resultBodies.isEmpty()) {
				this.fontRendererObj.drawString(I18nUtil.resolveKey("ibm.workstation.no_new_data"), this.bodyX + 10, this.bodyY + 48, 0x000000);
			} else {
				this.fontRendererObj.drawString(I18nUtil.resolveKey("ibm.workstation.new_data"), this.bodyX + 10, this.bodyY + 46, 0x000000);

				StringBuilder builder = new StringBuilder();
				for(int i = 0; i < this.te.resultBodies.size(); i++) {
					if(i > 0) builder.append(", ");
					builder.append(I18nUtil.resolveKey("body." + this.te.resultBodies.get(i)));
				}

				List<String> lines = this.fontRendererObj.listFormattedStringToWidth(builder.toString(), this.bodyW - 20);
				for(int i = 0; i < lines.size() && i < 2; i++) {
					this.fontRendererObj.drawString(lines.get(i), this.bodyX + 10, this.bodyY + 58 + i * 10, 0x000000);
				}
			}
		}
	}

	protected void drawTaskbar() {
		int x = this.screenLeft + 52;
		int y = this.screenTop + 137;
		int w = 100;

		this.drawSprite(x, y, 456, 32, 3, 12);

		int middle = w - 6;
		for(int i = 0; i < middle; i += 42) {
			int piece = Math.min(42, middle - i);
			this.drawSprite(x + 3 + i, y, 459, 32, piece, 12);
		}

		this.drawSprite(x + w - 3, y, 501, 32, 3, 12);

		String title = I18nUtil.resolveKey("ibm.workstation.title");
		String label = this.fontRendererObj.trimStringToWidth(title, 90);
		if(!label.equals(title)) {
			label = this.fontRendererObj.trimStringToWidth(title, 90 - this.fontRendererObj.getStringWidth("...")) + "...";
		}
		this.fontRendererObj.drawString(label, x + 5, y + 2, 0xFFFFFF);

		if(this.te.dock[0] != null || this.te.dock[1] != null) {
			this.drawSprite(this.screenLeft + 181, this.screenTop + 139, 456, 16, 8, 8);
			this.drawSprite(this.screenLeft + 190, this.screenTop + 139, 464, 16, 8, 8);
			this.drawSprite(this.screenLeft + 199, this.screenTop + 139, 472, 16, 8, 8);
		}

		this.drawClock();
	}

	protected void drawClock() {
		long time = this.mc.theWorld.getWorldTime();
		int hours = (int) ((time / 1000L + 6L) % 24L);
		int minutes = (int) ((time % 1000L) * 60L / 1000L);
		String clock = String.format(Locale.US, "%02d:%02d", hours, minutes);
		this.fontRendererObj.drawString(clock, this.screenLeft + 236 - this.fontRendererObj.getStringWidth(clock), this.screenTop + 139, 0xFFFFFF);
	}

	protected void drawErrorTooltip(String text, int mouseX, int mouseY) {
		int w = this.fontRendererObj.getStringWidth(text) + 6;
		int h = 12;
		int x = mouseX + 2;
		int y = mouseY + 16;

		if(x + w + 1 > this.width) x = this.width - w - 1;
		if(y + h + 1 > this.height) y = this.height - h - 1;
		if(x < 1) x = 1;
		if(y < 1) y = 1;

		this.drawRect(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF000000);
		this.drawRect(x, y, x + w, y + h, 0xFFFFFFE1);
		this.fontRendererObj.drawString(text, x + 3, y + 2, 0x000000);
	}

	protected void drawSprite(int x, int y, int u, int v, int w, int h) {
		GL11.glColor4f(1F, 1F, 1F, 1F);
		this.mc.getTextureManager().bindTexture(texture);
		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(770, 771, 1, 0);
		func_146110_a(x, y, u, v, w, h, 512, 512);
	}

	protected void drawDockIcon(int x, int y, ItemStack stack) {
		boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);

		GL11.glPushMatrix();
		GL11.glTranslatef(x, y, 0F);
		GL11.glScalef(2F, 2F, 1F);

		RenderHelper.enableGUIStandardItemLighting();
		GL11.glEnable(GL11.GL_DEPTH_TEST);

		this.itemRender.zLevel = 100F;
		this.itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, this.mc.getTextureManager(), stack, 0, 0);
		this.itemRender.zLevel = 0F;

		if(!depth) GL11.glDisable(GL11.GL_DEPTH_TEST);
		RenderHelper.disableStandardItemLighting();
		GL11.glColor4f(1F, 1F, 1F, 1F);

		GL11.glPopMatrix();
	}

	protected List<ActionButton> buildButtons() {
		List<ActionButton> buttons = new ArrayList<ActionButton>();
		if(this.te.op != 0) return buttons;

		if(this.te.resultCode != 0) {
			buttons.add(new ActionButton(this.bodyX + (this.bodyW - 60) / 2, this.bodyY + 80, 60, "ibm.workstation.ok", ACTION_ACK, null, true));
			return buttons;
		}

		// both copy directions (ops 2 and 3) have the same precondition: two hard drives
		String diskError = this.te.getStartError(2);

		if(this.choiceView) {
			buttons.add(new ActionButton(this.bodyX + 9, this.bodyY + 22, 160, "ibm.workstation.dock1_to_dock2", ACTION_DIR_12, diskError));
			buttons.add(new ActionButton(this.bodyX + 9, this.bodyY + 42, 160, "ibm.workstation.dock2_to_dock1", ACTION_DIR_21, diskError));
			buttons.add(new ActionButton(this.bodyX + 9, this.bodyY + 62, 160, "ibm.workstation.cancel", ACTION_CANCEL, null));
			return buttons;
		}

		buttons.add(new ActionButton(this.bodyX + 9, this.bodyY + 10, 160, "ibm.workstation.copy_disk", ACTION_DISK, diskError));
		buttons.add(new ActionButton(this.bodyX + 9, this.bodyY + 30, 160, "ibm.workstation.copy_flash", ACTION_FLASH, this.te.getStartError(1)));
		return buttons;
	}

	protected void drawButton(ActionButton button, int mouseX, int mouseY) {
		boolean hover = button.contains(mouseX, mouseY);
		int u;
		int v;

		if(!button.enabled) {
			u = 240;
			v = 216;
		} else if(hover) {
			u = 336;
			v = 200;
		} else if(button.isDefault) {
			u = 336;
			v = 216;
		} else {
			u = 240;
			v = 200;
		}

		this.drawSprite(button.x, button.y, u, v, 3, 16);

		int middle = button.w - 6;
		for(int i = 0; i < middle; i += 90) {
			int piece = Math.min(90, middle - i);
			this.drawSprite(button.x + 3 + i, button.y, u + 3, v, piece, 16);
		}

		this.drawSprite(button.x + button.w - 3, button.y, u + 93, v, 3, 16);

		String label = I18nUtil.resolveKey(button.labelKey);
		int color = button.enabled ? 0x000000 : 0xA1A192;
		this.fontRendererObj.drawString(label, button.x + (button.w - this.fontRendererObj.getStringWidth(label)) / 2, button.y + 4, color);
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
		if(mouseButton != 0) {
			super.mouseClicked(mouseX, mouseY, mouseButton);
			return;
		}

		if(this.isOverClose(mouseX, mouseY)) {
			this.playClick();
			this.mc.displayGuiScreen(null);
			return;
		}

		for(ActionButton button : this.buildButtons()) {
			if(button.contains(mouseX, mouseY)) {
				if(button.enabled) {
					this.playClick();
					this.handleAction(button.action);
				}
				return;
			}
		}

		super.mouseClicked(mouseX, mouseY, mouseButton);
	}

	protected boolean isOverClose(int mouseX, int mouseY) {
		return mouseX >= this.closeX && mouseX < this.closeX + 14 && mouseY >= this.closeY && mouseY < this.closeY + 14;
	}

	protected void handleAction(int action) {
		switch(action) {
		case ACTION_DISK: this.choiceView = true; break;
		case ACTION_CANCEL: this.choiceView = false; break;
		case ACTION_FLASH: this.sendStart(1); break;
		case ACTION_DIR_12: this.sendStart(2); break;
		case ACTION_DIR_21: this.sendStart(3); break;
		case ACTION_ACK: this.sendControl("ack", 0); break;
		}
	}

	protected void sendStart(int op) {
		this.choiceView = false;
		this.sendControl("start", op);
	}

	protected void sendControl(String cmd, int op) {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("cmd", cmd);
		if(op != 0) data.setInteger("op", op);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, this.te.xCoord, this.te.yCoord, this.te.zCoord));
	}

	protected void playClick() {
		this.mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
	}

	@Override
	public void updateScreen() {
		super.updateScreen();
		this.ticks++;

		if(this.ticks % 20 == 0) this.sendControl("ping", 0);
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) {
		if(keyCode == 1 || keyCode == this.mc.gameSettings.keyBindInventory.getKeyCode()) {
			this.mc.displayGuiScreen(null);
			return;
		}

		super.keyTyped(typedChar, keyCode);
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}

	protected static class ActionButton {

		protected final int x;
		protected final int y;
		protected final int w;
		protected final String labelKey;
		protected final int action;
		/** Lang key of the reason the button is disabled, null if it is enabled. */
		protected final String errorKey;
		protected final boolean enabled;
		protected final boolean isDefault;

		protected ActionButton(int x, int y, int w, String labelKey, int action, String errorKey) {
			this(x, y, w, labelKey, action, errorKey, false);
		}

		protected ActionButton(int x, int y, int w, String labelKey, int action, String errorKey, boolean isDefault) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.labelKey = labelKey;
			this.action = action;
			this.errorKey = errorKey;
			this.enabled = errorKey == null;
			this.isDefault = isDefault;
		}

		/** Buttons are always 16 px tall, the height of their sprite in the atlas. */
		protected boolean contains(int mouseX, int mouseY) {
			return mouseX >= this.x && mouseX < this.x + this.w && mouseY >= this.y && mouseY < this.y + 16;
		}
	}
}
