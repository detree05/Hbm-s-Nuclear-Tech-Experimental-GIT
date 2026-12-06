package com.hbm.inventory.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemSpaceElevatorLinker.ElevatorInfo;
import com.hbm.lib.RefStrings;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.render.util.CelestialBodyIconRenderer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class GUISpaceElevatorLinker extends GuiScreen {

	private static final ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/tool/gui_space_elevator_linker.png");

	private final ElevatorInfo from;
	private ElevatorInfo linkTo;
	private final List<ElevatorInfo> all;
	private final List<ElevatorInfo> visible = new ArrayList<ElevatorInfo>();
	private int index;
	private GuiTextField search;

	private int xSize = 218;
	private int ySize = 201;
	private int guiLeft;
	private int guiTop;

	public GUISpaceElevatorLinker(ElevatorInfo from, List<ElevatorInfo> all) {
		this.from = from;
		this.all = all;
	}

	@Override
	public void initGui() {
		super.initGui();

		this.guiLeft = (this.width - this.xSize) / 2;
		this.guiTop = (this.height - this.ySize) / 2;

		Keyboard.enableRepeatEvents(true);

		this.search = new GuiTextField(this.fontRendererObj, guiLeft + 59, guiTop + 46, 98, 12);
		this.search.setTextColor(0x00ff00);
		this.search.setEnableBackgroundDrawing(false);
		this.search.setFocused(true);

		this.linkTo = null;
		if(from.partner != null) {
			for(ElevatorInfo info : all) {
				if(info.at(from.partner[0], from.partner[1], from.partner[2], from.partner[3])) {
					this.linkTo = info;
					break;
				}
			}
		}

		this.updateSearch();
	}

	@Override
	public void onGuiClosed() {
		super.onGuiClosed();
		Keyboard.enableRepeatEvents(false);
	}

	@Override
	public void updateScreen() {
		super.updateScreen();

		ItemStack held = mc.thePlayer.getHeldItem();
		if(held == null || held.getItem() != ModItems.space_elevator_linker) {
			mc.thePlayer.closeScreen();
		}
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}

	private void updateSearch() {
		visible.clear();

		String query = search.getText().toLowerCase(Locale.US);

		for(ElevatorInfo info : all) {
			if(info.at(from.dim, from.x, from.y, from.z)) continue;
			if(info.partner != null && !from.at(info.partner[0], info.partner[1], info.partner[2], info.partner[3])) continue;
			if(!info.name.toLowerCase(Locale.US).contains(query)) continue;

			visible.add(info);
		}

		this.index = 0;
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		this.drawDefaultBackground();

		this.drawBackgroundLayer();
		this.drawForegroundLayer(mouseX, mouseY);
	}

	private void drawBackgroundLayer() {
		GL11.glColor4f(1F, 1F, 1F, 1F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize - (visible.size() <= 5 ? 20 : 0), ySize);

		this.search.drawTextBox();

		this.drawInfo(from, guiTop + 14, guiTop + 13, guiTop + 23);

		for(int r = 0; r < 5; r++) {
			int pos = index + r;
			if(pos >= visible.size()) break;

			int y = guiTop + 70 + 26 * r;
			this.drawInfo(visible.get(pos), y, y - 1, y + 9);
		}
	}

	private void drawInfo(ElevatorInfo info, int iconY, int nameY, int coordsY) {
		CelestialBody body = CelestialRegistry.byId(info.bodyId);
		if(body != null) {
			CelestialBodyIconRenderer.drawBodyIcon(body, guiLeft + 37, iconY, 16);
		}

		this.fontRendererObj.drawStringWithShadow(info.name, guiLeft + 62, nameY, 0x00ff00);

		String coords = "x: " + info.x + ", z: " + info.z;
		this.fontRendererObj.drawStringWithShadow(coords, guiLeft + 188 - this.fontRendererObj.getStringWidth(coords), coordsY, 0x00ff00);
	}

	private void drawForegroundLayer(int mouseX, int mouseY) {
		GL11.glColor4f(1F, 1F, 1F, 1F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);

		if(isInBox(mouseX, mouseY, guiLeft + 10, guiTop + 13, 18, 18)) {
			drawTexturedModalRect(guiLeft + 10, guiTop + 13, xSize + 18, 0, 18, 18);
		}

		for(int r = 0; r < 5; r++) {
			int pos = index + r;
			if(pos >= visible.size()) break;

			ElevatorInfo info = visible.get(pos);
			int boxX = guiLeft + 10;
			int boxY = guiTop + 69 + 26 * r;
			boolean hover = isInBox(mouseX, mouseY, boxX, boxY, 18, 18);
			boolean selected = linkTo != null && info.at(linkTo.dim, linkTo.x, linkTo.y, linkTo.z);

			if(selected) {
				drawTexturedModalRect(boxX, boxY, xSize, 18, 18, 18);
			}
			if(hover) {
				drawTexturedModalRect(boxX, boxY, xSize + (selected ? 18 : 0), 0, 18, 18);
			}
		}

		int count = visible.size();
		if(count > 5) {
			int scrollY = guiTop + 68 + (int) Math.floor(index / (float) (count - 5) * 114);
			drawTexturedModalRect(guiLeft + 202, scrollY, xSize, 54, 14, 15);
		}
	}

	private boolean isInBox(int mouseX, int mouseY, int x, int y, int width, int height) {
		return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
	}

	@Override
	public void handleMouseInput() {
		super.handleMouseInput();

		int scroll = Mouse.getEventDWheel();

		if(scroll > 0 && index > 0) {
			index--;
		} else if(scroll < 0 && index < visible.size() - 5) {
			index++;
		}
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		super.mouseClicked(mouseX, mouseY, button);

		this.search.mouseClicked(mouseX, mouseY, button);

		if(isInBox(mouseX, mouseY, guiLeft + 10, guiTop + 13, 18, 18)) {
			if(select(null)) Minecraft.getMinecraft().displayGuiScreen(null);
			return;
		}

		for(int r = 0; r < 5; r++) {
			int pos = index + r;
			if(pos >= visible.size()) break;

			int boxX = guiLeft + 10;
			int boxY = guiTop + 69 + 26 * r;

			if(isInBox(mouseX, mouseY, boxX, boxY, 18, 18)) {
				if(select(visible.get(pos))) Minecraft.getMinecraft().displayGuiScreen(null);
				return;
			}
		}
	}

	@Override
	protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
		super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);

		int count = visible.size();

		if(count > 5 && isInBox(mouseX, mouseY, guiLeft + 198, guiTop + 64, 22, 137)) {
			index = MathHelper.clamp_int((int) Math.floor((mouseY - (guiTop + 68)) / 114F * (count - 5)), 0, count - 5);
		}
	}

	@Override
	protected void keyTyped(char c, int key) {
		if(this.search.textboxKeyTyped(c, key)) {
			this.updateSearch();
		} else {
			super.keyTyped(c, key);
		}
	}

	private boolean select(ElevatorInfo info) {
		if(info != null && from.at(info.dim, info.x, info.y, info.z)) return false;

		NBTTagCompound data = new NBTTagCompound();

		if(info == null || (linkTo != null && info.at(linkTo.dim, linkTo.x, linkTo.y, linkTo.z))) {
			data.setBoolean("unlink", true);
		} else {
			data.setIntArray("link", new int[] { info.dim, info.x, info.y, info.z });
		}

		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, from.x, from.y, from.z));
		return true;
	}
}
