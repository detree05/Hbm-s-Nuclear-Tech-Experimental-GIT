package com.hbm.inventory.gui;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.inventory.container.ContainerLaunchpadRocket;
import com.hbm.lib.RefStrings;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket.RocketStatus;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

public class GUILaunchpadRocket extends GuiInfoContainer {

	private static ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_launchpad_rocket.png");
	private TileEntityLaunchpadRocket launcher;
	
	public GUILaunchpadRocket(InventoryPlayer invPlayer, TileEntityLaunchpadRocket tedf) {
		super(new ContainerLaunchpadRocket(invPlayer, tedf));
		launcher = tedf;
		
		this.xSize = 212;
		this.ySize = 244;
	}
	
	@Override
	public void drawScreen(int mouseX, int mouseY, float f) {
		super.drawScreen(mouseX, mouseY, f);

		launcher.tanks[0].renderTankInfo(this, mouseX, mouseY, guiLeft + 170, guiTop + 44, 16, 52);
		launcher.tanks[1].renderTankInfo(this, mouseX, mouseY, guiLeft + 188, guiTop + 44, 16, 52);
		this.drawElectricityInfo(this, mouseX, mouseY, guiLeft + 152, guiTop + 44, 16, 52, launcher.power, launcher.maxPower);
		
		this.drawCustomInfoStat(mouseX, mouseY, guiLeft + 87, guiTop + 78, 18, 18, mouseX, mouseY, I18nUtil.resolveKeyArray("desc.gui.soyuz.cargo"));
		this.drawCustomInfoStat(mouseX, mouseY, guiLeft + 105, guiTop + 78, 18, 18, mouseX, mouseY, I18nUtil.resolveKeyArray("desc.gui.soyuz.satellite"));
		if(launcher.routeError != null) this.drawCustomInfoStat(mouseX, mouseY, guiLeft + 80, guiTop + 119, 50, 18, mouseX, mouseY, I18nUtil.resolveKey(launcher.routeError));
	}

	@Override
	protected void mouseClicked(int x, int y, int i) {
		super.mouseClicked(x, y, i);
		
		NBTTagCompound data = null;

		// the Apollo always flies its crew, the mode buttons only matter for the Soyuz
		boolean selectMode = !launcher.loadedApollo;
		if(selectMode && guiLeft + 87 <= x && guiLeft + 87 + 18 > x && guiTop + 78 < y && guiTop + 78 + 18 >= y) {
			data = new NBTTagCompound();
			data.setInteger("mode", TileEntityLaunchpadRocket.MODE_CARGO);
		}

		if(selectMode && guiLeft + 105 <= x && guiLeft + 105 + 18 > x && guiTop + 78 < y && guiTop + 78 + 18 >= y) {
			data = new NBTTagCompound();
			data.setInteger("mode", TileEntityLaunchpadRocket.MODE_SATELLITE);
		}

		if(guiLeft + 114 <= x && guiLeft + 114 + 18 > x && guiTop + 98 < y && guiTop + 98 + 18 >= y
				&& launcher.rocketStatus == RocketStatus.READY) {
			data = new NBTTagCompound();
			data.setBoolean("launch", true);
		}
		
		if(data != null) {
			this.click();
			PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, launcher.xCoord, launcher.yCoord, launcher.zCoord));
		}
	}

	@Override
	protected void drawGuiContainerForegroundLayer( int i, int j) {
		String name = this.launcher.hasCustomInventoryName() ? this.launcher.getInventoryName() : I18n.format(this.launcher.getInventoryName());
		
		this.fontRendererObj.drawString(name, this.xSize / 2 - this.fontRendererObj.getStringWidth(name) / 2, 4, 0xffffff);
		this.fontRendererObj.drawString(I18n.format("container.inventory"), 26, this.ySize - 96 + 2, 4210752);
		
		if(launcher.rocketStatus == RocketStatus.LAUNCHING) {
			
			int countdown = launcher.countdown;
			
			String secs = "" + countdown / 20;
			String cents = "" + (countdown % 20) * 5;
			if(secs.length() == 1) secs = "0" + secs;
			if(cents.length() == 1) cents += "0";
			
			String text = secs + ":" + cents;
			this.fontRendererObj.drawString(text, 105 - this.fontRendererObj.getStringWidth(text) / 2, 124, 0xff0000);
			
		} else if(!launcher.loadedApollo && launcher.mode != TileEntityLaunchpadRocket.MODE_CARGO && launcher.hasPayload() && !CelestialRegistry.canHoldSatellites(launcher.getWorldObj())) {
			drawConstrainedLabel(I18nUtil.resolveKey("commands.satellite.cannot_orbit"), 105, 128, 0xff0000, 1F, 46F);
		} else if(launcher.rocketStatus == RocketStatus.ABSENT) {
			drawConstrainedLabel(I18nUtil.resolveKey("desc.gui.soyuz.idle"), 105, 128, 0xff0000, 1F, 46F);
		} else if(launcher.rocketStatus == RocketStatus.LOADING) {
			drawConstrainedLabel(I18nUtil.resolveKey("desc.gui.soyuz.loading"), 105, 128, 0xff8000, 1F, 46F);
		} else if(launcher.rocketStatus == RocketStatus.FUELING) {
			drawConstrainedLabel(I18nUtil.resolveKey("desc.gui.soyuz.fueling"), 105, 128, 0xffff00, 1F, 46F);
		} else if(launcher.rocketStatus == RocketStatus.READY) {
			if(RouteLaunch.ERROR_STATION_ORBIT.equals(launcher.routeError) || RouteLaunch.ERROR_LUNAR_MINER.equals(launcher.routeError) || RouteLaunch.ERROR_NO_SURFACE.equals(launcher.routeError) || RouteLaunch.ERROR_PLATE.equals(launcher.routeError)) {
				drawConstrainedLabel("ERR DST", 105, 128, 0xff0000, 1F, 46F);
			} else if(launcher.loadedApollo && launcher.crewSeated == 0) {
				drawConstrainedLabel(I18nUtil.resolveKey("desc.gui.soyuz.no_crew"), 105, 128, 0xff0000, 1F, 46F);
			} else if(launcher.routeError != null) {
				drawConstrainedLabel(I18nUtil.resolveKey("desc.gui.soyuz.idle"), 105, 128, 0xff0000, 1F, 46F);
			} else {
				drawConstrainedLabel(I18nUtil.resolveKey("desc.gui.soyuz.ready"), 105, 128, 0x00ff00, 1F, 46F);
			}
		}
	}
	
	@Override
	protected void drawGuiContainerBackgroundLayer(float interp, int x, int y) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);
		
		int power = (int) (launcher.power * 52 / launcher.maxPower);
		drawTexturedModalRect(guiLeft + 152, guiTop + 96 - power, 212, 52 - power, 16, power);
		
		// the Apollo selects no mode
		boolean selectMode = !launcher.loadedApollo;
		if(selectMode) {
			if(launcher.mode == TileEntityLaunchpadRocket.MODE_CARGO) {
				drawTexturedModalRect(guiLeft + 87, guiTop + 78, 212, 70, 18, 18);
			} else {
				drawTexturedModalRect(guiLeft + 105, guiTop + 78, 230, 70, 18, 18);
			}
		}
		
		drawTexturedModalRect(guiLeft + 175, guiTop + 31, launcher.hasJetFuel() ? 228 : 234, 0, 6, 8);
		drawTexturedModalRect(guiLeft + 193, guiTop + 31, launcher.hasOxidizer() ? 228 : 234, 0, 6, 8);
		drawTexturedModalRect(guiLeft + 157, guiTop + 31, launcher.power >= launcher.CONSUMPTION ? 228 : 234, 0, 6, 8);
		
		int l = launcher.orbital();
		if(l > 0) drawTexturedModalRect(guiLeft + 96, guiTop + 21, 212 + (l - 1) * 18, 52, 18, 18);
		if(launcher.hasModulePayload()) drawTexturedModalRect(guiLeft + 96, guiTop + 21, 230, 52, 18, 18);
		
		if(launcher.loadedType == -1)
			drawTexturedModalRect(guiLeft + 96, guiTop + 98, 212, 52, 18, 18);
		else
			drawTexturedModalRect(guiLeft + 96, guiTop + 98, 230, 52, 18, 18);
		
		if(selectMode && launcher.mode == TileEntityLaunchpadRocket.MODE_SATELLITE && !launcher.hasModulePayload()) {
			for(int i = 0; i < TileEntityLaunchpadRocket.SATELLITE_SLOTS.length; i++) {
				int slot = TileEntityLaunchpadRocket.SATELLITE_SLOTS[i];
				int slotX = i % 2 == 0 ? 85 : 107;
				int slotY = i < 2 ? 39 : 57;
				drawTexturedModalRect(guiLeft + slotX, guiTop + slotY, launcher.slots[slot] == null ? 212 : 230, 52, 18, 18);
			}
		} else if(selectMode && launcher.mode == TileEntityLaunchpadRocket.MODE_CARGO) {
			if(launcher.slots[1] == null)
				drawTexturedModalRect(guiLeft + 78, guiTop + 98, 212, 52, 18, 18);
			else
				drawTexturedModalRect(guiLeft + 78, guiTop + 98, 230, 52, 18, 18);
		}
		
		if(launcher.rocketStatus == RocketStatus.LAUNCHING)
			drawTexturedModalRect(guiLeft + 114, guiTop + 98, 212, 88, 18, 18);
		
		launcher.tanks[0].renderTank(guiLeft + 170, guiTop + 96, this.zLevel, 16, 52);
		launcher.tanks[1].renderTank(guiLeft + 188, guiTop + 96, this.zLevel, 16, 52);
	}
}
