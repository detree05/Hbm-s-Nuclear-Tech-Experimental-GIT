package com.hbm.inventory.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.inventory.container.ContainerOrbitalStationComputer;
import com.hbm.lib.RefStrings;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.packet.PacketDispatcher;
import com.hbm.tileentity.machine.TileEntityOrbitalStationComputer;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

public class GUIOrbitalStationComputer extends GuiInfoContainer {

	private static ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_ship_computer.png");

	private static final int MAP_X = 101;
	private static final int MAP_Y = 88;
	private static final int MAP_W = 144;
	private static final int MAP_H = 104;

	private TileEntityOrbitalStationComputer computer;

	private GuiTextField stationName;

	private String selectedStar;

	public GUIOrbitalStationComputer(TileEntityOrbitalStationComputer station) {
		super(new ContainerOrbitalStationComputer());
		this.computer = station;

		xSize = 256;
		ySize = 210;
	}

	@Override
	public void initGui() {
		super.initGui();

		Keyboard.enableRepeatEvents(true);
		stationName = new GuiTextField(this.fontRendererObj, guiLeft + 52, guiTop + 26, 190, 12);
		stationName.setTextColor(0xffffff);
		stationName.setDisabledTextColour(0xdddddd);
		stationName.setEnableBackgroundDrawing(false);
		stationName.setText(OrbitalStation.clientStation.name);
		stationName.setFocused(true);
	}

	@Override
	public void onGuiClosed() {
		Keyboard.enableRepeatEvents(false);
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		drawTexturedModalRect(guiLeft + 52, guiTop + 84, OrbitalStation.clientStation.gravityMultiplier > 0 ? 0 : 12, 216, 11, 5);

		stationName.drawTextBox();

		drawGalaxyMap(mouseX, mouseY);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		super.drawScreen(mouseX, mouseY, partialTicks);

		drawJumpTooltip(mouseX, mouseY);
	}

	private void drawGalaxyMap(int mouseX, int mouseY) {
		CelestialBody currentStar = OrbitalStation.clientStation.orbiting.getStar();
		String hovered = getStarAt(mouseX, mouseY);

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);

		if(currentStar != null) {
			int[] pos = getMapPosition(currentStar);
			if(pos != null) {
				drawTexturedModalRect(guiLeft + MAP_X + pos[0] - 4, guiTop + MAP_Y + pos[1] - 4, 50, 216, 9, 9);
			}
		}

		if(!computer.hasDrive) {
			drawCenteredString(fontRendererObj, I18nUtil.resolveKey("station.nav.no_drive"), guiLeft + MAP_X + MAP_W / 2, guiTop + MAP_Y + MAP_H - 14, 0xFF5555);
			return;
		}

		if(computer.driveStars.isEmpty()) {
			drawCenteredString(fontRendererObj, I18nUtil.resolveKey("station.nav.no_data"), guiLeft + MAP_X + MAP_W / 2, guiTop + MAP_Y + MAP_H - 14, 0xFF5555);
			return;
		}

		for(int i = 0; i < computer.driveStars.size(); i++) {
			String id = computer.driveStars.get(i);
			CelestialBody body = CelestialRegistry.byId(id);
			if(body == null || body == currentStar) continue;

			int[] pos = getMapPosition(body);
			if(pos == null) continue;

			int u;
			if(id.equals(selectedStar)) {
				u = BobMathUtil.getBlink() ? 44 : 32;
			} else if(id.equals(hovered)) {
				u = 38;
			} else {
				u = 32;
			}

			drawTexturedModalRect(guiLeft + MAP_X + pos[0] - 2, guiTop + MAP_Y + pos[1] - 2, u, 216, 5, 5);
		}
	}

	private static int[] getMapPosition(CelestialBody star) {
		if(star == SolarSystem.kerbol) return new int[] { 110, 28 };
		if(star == SolarSystem.kerr) return new int[] { 121, 38 };
		return null;
	}

	private void drawJumpTooltip(int mouseX, int mouseY) {
		String id = getStarAt(mouseX, mouseY);
		if(id == null) return;

		CelestialBody star = CelestialRegistry.byId(id);
		if(star == null) return;

		List<String> lines = new ArrayList<String>();
		lines.add(I18nUtil.resolveKey("body." + id));

		CelestialBody currentStar = OrbitalStation.clientStation.orbiting.getStar();
		if(star == currentStar) {
			lines.add(I18nUtil.resolveKey("station.nav.here"));
		} else {
			CelestialBody arrival = SolarSystem.getFtlArrival(star);
			if(arrival != null) {
				lines.add(I18nUtil.resolveKey("station.nav.arrival", I18nUtil.resolveKey("body." + arrival.id)));
				lines.add(I18nUtil.resolveKey("station.nav.distance", String.format("%.1f", SolarSystem.getLightYearsBetweenSystems(OrbitalStation.clientStation.orbiting, star))));
			}
		}

		if(id.equals(selectedStar)) lines.add(I18nUtil.resolveKey("station.nav.confirm"));

		drawInfo(mouseX, mouseY, lines.toArray(new String[0]));
	}

	private String getStarAt(int mouseX, int mouseY) {
		CelestialBody currentStar = OrbitalStation.clientStation.orbiting.getStar();
		String nearest = null;
		int nearestDist = Integer.MAX_VALUE;

		if(currentStar != null) {
			int[] pos = getMapPosition(currentStar);
			if(pos != null) {
				int dx = mouseX - (guiLeft + MAP_X + pos[0]);
				int dy = mouseY - (guiTop + MAP_Y + pos[1]);
				if(Math.abs(dx) <= 4 && Math.abs(dy) <= 4) {
					nearest = currentStar.id;
					nearestDist = dx * dx + dy * dy;
				}
			}
		}

		for(int i = 0; i < computer.driveStars.size(); i++) {
			String id = computer.driveStars.get(i);
			CelestialBody body = CelestialRegistry.byId(id);
			if(body == null) continue;

			int[] pos = getMapPosition(body);
			if(pos == null) continue;

			int dx = mouseX - (guiLeft + MAP_X + pos[0]);
			int dy = mouseY - (guiTop + MAP_Y + pos[1]);
			if(Math.abs(dx) <= 4 && Math.abs(dy) <= 4) {
				int dist = dx * dx + dy * dy;
				if(dist < nearestDist) {
					nearest = id;
					nearestDist = dist;
				}
			}
		}

		return nearest;
	}

	@Override
	protected void mouseClicked(int x, int y, int i) {
		super.mouseClicked(x, y, i);

		// Toggle gravity
		if(checkClick(x, y, 50, 82, 15, 9)) {
			mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			setGravity(OrbitalStation.clientStation.gravityMultiplier == 0);
		}

		String star = getStarAt(x, y);
		if(star == null) return;

		CelestialBody body = CelestialRegistry.byId(star);
		if(body == null || body == OrbitalStation.clientStation.orbiting.getStar()) return;

		mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));

		if(star.equals(selectedStar)) {
			setJump(star);
			mc.thePlayer.closeScreen();
		} else {
			selectedStar = star;
		}
	}

	@Override
	protected void keyTyped(char c, int key) {
		if(stationName.textboxKeyTyped(c, key)) {
			setName(stationName.getText());
		} else {
			super.keyTyped(c, key);
		}

		if(key == 1) {
			mc.thePlayer.closeScreen();
		}
	}

	private void setName(String name) {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("name", name);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, computer.xCoord, computer.yCoord, computer.zCoord));
	}

	private void setGravity(boolean enabled) {
		NBTTagCompound data = new NBTTagCompound();
		data.setBoolean("gravity", enabled);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, computer.xCoord, computer.yCoord, computer.zCoord));
	}

	private void setJump(String star) {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("jump", star);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, computer.xCoord, computer.yCoord, computer.zCoord));
	}

}
