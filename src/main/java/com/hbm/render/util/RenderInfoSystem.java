package com.hbm.render.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import com.hbm.config.ClientConfig;
import com.hbm.main.ServerProxy;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;

public class RenderInfoSystem {
	
	private static int nextID = 1000;
	private static HashMap<Integer, InfoEntry> inbox = new HashMap();
	private static HashMap<Integer, InfoEntry> messages = new HashMap();
	
	@SubscribeEvent
	public void clientTick(ClientTickEvent event) {
		// an empty row clears its id (ItemAtmosphereScanner wipes unused lines this way)
		for(Map.Entry<Integer, InfoEntry> entry : inbox.entrySet()) {
			Integer id = entry.getKey();
			InfoEntry value = entry.getValue();
			if(value.text.isEmpty()) {
				messages.remove(id);
			} else {
				messages.put(id, value);
			}
		}
		inbox.clear();
		
		List<Integer> keys = new ArrayList(messages.keySet());
		
		for(int i = 0; i < keys.size(); i++) {
			Integer key = keys.get(i);
			InfoEntry entry = messages.get(key);
			
			if(entry.start + entry.millis < System.currentTimeMillis()) {
				messages.remove(key);
				keys = new ArrayList(messages.keySet());
				i--;
			}
		}
	}
	
	@SubscribeEvent(receiveCanceled = true)
	public void onOverlayRender(RenderGameOverlayEvent.Pre event) {
		
		if(event.type != ElementType.CROSSHAIRS)
			return;

		//this.messages.put(-666, new InfoEntry(Minecraft.getMinecraft().theWorld.getCelestialAngle(0) + "", 666_666));
		//this.messages.put(-665, new InfoEntry(Minecraft.getMinecraft().theWorld.getMoonPhase() + "", 666_666));
		
		if(this.messages.isEmpty()) 
			return;
		
		List<InfoEntry> atmosphere = new ArrayList();
		List<InfoEntry> ores = new ArrayList();
		List<InfoEntry> other = new ArrayList();

		for(Map.Entry<Integer, InfoEntry> entry : messages.entrySet()) {
			int id = entry.getKey();
			if(id >= ServerProxy.ID_ORE_SCANNER_DYN && id < ServerProxy.ID_ATMOSPHERE_DYN) ores.add(entry.getValue());
			else if(id >= ServerProxy.ID_ATMOSPHERE_DYN && id < ServerProxy.ID_PAGER_DYN) atmosphere.add(entry.getValue());
			else other.add(entry.getValue());
		}

		Collections.sort(other);

		GL11.glPushMatrix();
		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(770, 771, 1, 0);

		int mode = ClientConfig.INFO_POSITION.get();
		int pZ = (mode == 0 || mode == 1 ? 15 : event.resolution.getScaledHeight() / 2 + 7) + ClientConfig.INFO_OFFSET_VERTICAL.get();

		// other messages come and go, so they sit below the scanners instead of pushing them around
		pZ = drawWindow(event.resolution, mode, pZ, atmosphere);
		pZ = drawWindow(event.resolution, mode, pZ, ores);
		drawWindow(event.resolution, mode, pZ, other);

		/*mc.fontRenderer.drawString(title, pX + 1, pZ - 9, bgCol);
		mc.fontRenderer.drawString(title, pX, pZ - 10, titleCol);

		try {
			for(String line : text) {
	
				int color = 0xFFFFFF;
				if(line.startsWith("&[")) {
					int end = line.lastIndexOf("&]");
					color = Integer.parseInt(line.substring(2, end));
					line = line.substring(end + 2);
				}
				
				mc.fontRenderer.drawStringWithShadow(line, pX, pZ, color);
				pZ += 10;
			}
		} catch(Exception ex) {
			mc.fontRenderer.drawStringWithShadow(ex.getClass().getSimpleName(), pX, pZ + 10, 0xff0000);
		}*/

		GL11.glColor3f(1F, 1F, 1F);

		GL11.glPopMatrix();
		Minecraft.getMinecraft().renderEngine.bindTexture(Gui.icons);
	}
	
	/** Draws a window unless it's empty, returns the Y position for the next one below */
	private static int drawWindow(ScaledResolution resolution, int mode, int pZ, List<InfoEntry> entries) {

		if(entries.isEmpty()) return pZ;

		FontRenderer font = Minecraft.getMinecraft().fontRenderer;
		int longest = 0;
		for(InfoEntry entry : entries) longest = Math.max(longest, font.getStringWidth(entry.text));

		int pX = mode == 0 ? 15 : mode == 1 ? (resolution.getScaledWidth() - longest - 15) : mode == 2 ? (resolution.getScaledWidth() / 2 + 7) : (resolution.getScaledWidth() / 2 - longest - 6);
		pX += ClientConfig.INFO_OFFSET_HORIZONTAL.get();

		int side = pX + 5 + longest;
		int height = entries.size() * 10 + pZ + 2;
		int z = 0;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.setColorRGBA_F(0.25F, 0.25F, 0.25F, 0.5F);
		tess.addVertex(pX - 5, pZ - 5, z);
		tess.addVertex(pX - 5, height, z);
		tess.addVertex(side, height, z);
		tess.addVertex(side, pZ - 5, z);
		tess.draw();
		GL11.glEnable(GL11.GL_TEXTURE_2D);

		int off = 0;
		long now = System.currentTimeMillis();

		for(InfoEntry entry : entries) {

			int elapsed = (int) (now - entry.start);

			int alpha = Math.max(Math.min(510 * (entry.millis - elapsed) / entry.millis, 255), 5); //smoothly scales down from 510 to 0, then caps at 255
			int color = entry.color + (alpha << 24 & -0xffffff);
			font.drawString(entry.text, pX, pZ + off, color);

			off += 10;
		}

		return height + 10; // 5px gap plus the next window's 5px padding
	}

	public static void push(InfoEntry entry) {
		push(entry, nextID++); //range is so large, collisions are unlikely and if they do occur, not a big deal
	}
	
	public static void push(InfoEntry entry, int id) {
		inbox.put(id, entry);
	}

	public static class InfoEntry implements Comparable {
		
		String text;
		int color = 0xffffff;
		long start;
		int millis;
		
		public InfoEntry(String text) {
			this(text, 3000);
		}
		
		public InfoEntry(String text, int millis) {
			this.text = text;
			this.millis = millis;
			this.start = System.currentTimeMillis();
		}
		
		public InfoEntry withColor(int color) {
			this.color = color;
			return this;
		}

		@Override
		public int compareTo(Object o) {
			if(!(o instanceof InfoEntry)) { return 0; }
			InfoEntry other = (InfoEntry) o;
			return this.millis < other.millis ? -1 : this.millis > other.millis ? 1 : 0;
		}
	}
}
