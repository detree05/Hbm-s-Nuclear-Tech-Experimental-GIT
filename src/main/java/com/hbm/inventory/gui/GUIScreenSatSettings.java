package com.hbm.inventory.gui;

import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ISatChip;
import com.hbm.items.special.ItemSatellite;
import com.hbm.items.special.ItemSatellite.EnumSatType;
import com.hbm.lib.RefStrings;
import com.hbm.main.NTMSounds;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTItemControlPacket;
import com.hbm.saveddata.satellites.SatelliteOrbit;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.util.AstronomyUtil;
import com.hbm.util.Clock;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class GUIScreenSatSettings extends GuiScreen {

	private static final ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/satellites/gui_sat_settings.png");
	private static final ResourceLocation starmapTexture = new ResourceLocation(RefStrings.MODID + ":textures/gui/starmap3.png");

	private static final int PREVIEW_X = 9;
	private static final int PREVIEW_Y = 8;
	private static final int PREVIEW_SIZE = 116;
	private static final int ORBIT_SEGMENTS = 72;
	private static final float BASE_ORBIT_RADIUS = 30F;
	private static final float PLANET_RADIUS = 9F;
	private static final float MARKER_SIZE = 8F;
	private static final float STARMAP_U = (1024F * 0.5F - PREVIEW_SIZE * 0.5F) / 1024F;
	private static final float STARMAP_U2 = STARMAP_U + PREVIEW_SIZE / 1024F;

	private final EntityPlayer player;
	private int guiLeft;
	private int guiTop;
	private int draggedSlider = -1;
	private SatelliteOrbit edit = new SatelliteOrbit();
	private boolean showSatelliteDetails = true;

	public GUIScreenSatSettings(EntityPlayer player) {
		this.player = player;
	}

	@Override
	public void initGui() {
		super.initGui();
		guiLeft = (width - 134) / 2;
		guiTop = (height - 221) / 2;
		mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation(NTMSounds.BLOCK_FALLOUT_3_POPUP), 1.0F));
		ItemStack held = getHeldSatellite();
		if(held != null) edit = SatelliteOrbit.fromStack(held);
	}

	@Override
	public void updateScreen() {
		if(getHeldSatellite() == null) {
			player.closeScreen();
		}
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		drawDefaultBackground();
		GL11.glColor4f(1F, 1F, 1F, 1F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		func_146110_a(guiLeft, guiTop, 0, 0, 134, 221, 152, 221);

		ItemStack held = getHeldSatellite();
		if(held == null) return;

		if(showSatelliteDetails) {
			drawBatterySlice();
			drawOrbitPreview(held, partialTicks);
			drawLeftAligned(10, 130, 140, I18nUtil.resolveKey("item.sat.desc.speed") + ": " + ItemSatellite.formatValue(edit.orbitSpeed) + I18nUtil.resolveKey("gui.sat.settings.unit.km_per_second"), 0x00FF00);
			drawLeftAligned(10, 145, 155, I18nUtil.resolveKey("item.sat.desc.inclination") + ": " + ItemSatellite.formatValue(edit.inclination) + "\u00B0", 0x00FF00);
			drawLeftAligned(10, 160, 170, I18nUtil.resolveKey("item.sat.desc.phase") + ": " + ItemSatellite.formatValue(edit.phaseOffset) + "\u00B0", 0x00FF00);
			drawRect(guiLeft + 81, guiTop + 177, guiLeft + 110, guiTop + 199, 0xFF000000 | edit.color);
			drawRightAligned(108, 204, 213, ItemSatellite.formatValue(edit.blinkPeriod) + I18nUtil.resolveKey("gui.sat.settings.unit.seconds"), 0xFFFFFF, 2F / 3F);
		}

		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		drawSlider((edit.color >> 16) & 0xFF, 180, 17);
		drawSlider((edit.color >> 8) & 0xFF, 187, 24);
		drawSlider(edit.color & 0xFF, 194, 31);
		if(showSatelliteDetails && edit.isBlinking) {
			func_146110_a(guiLeft + 114, guiTop + 202, 136, 3, 13, 13, 152, 221);
		}

		if(showSatelliteDetails) {
			if(isResetButtonAt(mouseX, mouseY)) {
				drawCreativeTabHoveringText(I18nUtil.resolveKey("gui.sat.settings.tooltip.reset"), mouseX, mouseY);
			} else {
				int scrollField = getScrollFieldAt(mouseX, mouseY);
				if(scrollField == 0) {
					drawCreativeTabHoveringText(I18nUtil.resolveKey("gui.sat.settings.tooltip.scroll_speed"), mouseX, mouseY);
				} else if(scrollField == 1) {
					drawCreativeTabHoveringText(I18nUtil.resolveKey("gui.sat.settings.tooltip.scroll_inclination"), mouseX, mouseY);
				} else if(scrollField == 2) {
					drawCreativeTabHoveringText(I18nUtil.resolveKey("gui.sat.settings.tooltip.scroll_phase"), mouseX, mouseY);
				} else if(scrollField == 3) {
					drawCreativeTabHoveringText(I18nUtil.resolveKey("gui.sat.settings.tooltip.scroll_blink"), mouseX, mouseY);
				}
			}
		}
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}

	@Override
	protected void keyTyped(char c, int key) {
		if(key == 1 || key == mc.gameSettings.keyBindInventory.getKeyCode()) {
			mc.thePlayer.closeScreen();
			return;
		}

		super.keyTyped(c, key);
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		super.mouseClicked(mouseX, mouseY, button);

		if(button != 0) return;

		if(isBatteryToggleAt(mouseX, mouseY)) {
			boolean removeBattery = showSatelliteDetails;
			mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation(RefStrings.MODID, removeBattery ? "item.unpackRemove" : "item.unpackInsert"), 1.0F));
			showSatelliteDetails = !showSatelliteDetails;
			return;
		}

		if(isBlinkButtonAt(mouseX, mouseY)) {
			mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			edit.isBlinking = !edit.isBlinking;
			return;
		}

		if(isResetButtonAt(mouseX, mouseY)) {
			mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			resetSettings();
			return;
		}

		draggedSlider = getSliderAt(mouseX, mouseY);
		if(draggedSlider >= 0) {
			updateSlider(draggedSlider, mouseX);
		}
	}

	@Override
	protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
		super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);

		if(clickedMouseButton == 0 && draggedSlider >= 0) {
			updateSlider(draggedSlider, mouseX);
		}
	}

	@Override
	protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
		super.mouseMovedOrUp(mouseX, mouseY, button);

		if(button == 0 && draggedSlider >= 0) {
			draggedSlider = -1;
		}
	}

	@Override
	public void handleMouseInput() {
		super.handleMouseInput();

		if(mc == null || Mouse.getEventButton() != -1) return;

		int scroll = Mouse.getEventDWheel();
		if(scroll == 0) return;

		int mouseX = Mouse.getEventX() * width / mc.displayWidth;
		int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
		int scrollField = getScrollFieldAt(mouseX, mouseY);
		if(scrollField < 0) return;

		adjustScrollField(scrollField, scroll > 0 ? 1 : -1);
	}

	private void drawLeftAligned(int x, int y1, int y2, String text, int color) {
		drawScaledString(text, guiLeft + x, getCenteredY(y1, y2, 2F / 3F), color, 2F / 3F);
	}

	private void drawRightAligned(int x, int y1, int y2, String text, int color, float scale) {
		drawScaledString(text, guiLeft + x - Math.round(fontRendererObj.getStringWidth(text) * scale), getCenteredY(y1, y2, scale), color, scale);
	}

	private int getCenteredY(int y1, int y2, float scale) {
		return guiTop + y1 + ((y2 - y1 + 1) - Math.round(fontRendererObj.FONT_HEIGHT * scale)) / 2;
	}

	private void drawScaledString(String text, int x, int y, int color, float scale) {
		GL11.glPushMatrix();
		GL11.glScalef(scale, scale, 1F);
		fontRendererObj.drawString(text, Math.round(x / scale), Math.round(y / scale), color);
		GL11.glPopMatrix();
	}

	private void drawSlider(int value, int y, int v) {
		func_146110_a(guiLeft + 12 + Math.round(value * 62 / 255F), guiTop + y - 2, 136, v, 2, 6, 152, 221);
	}

	private int getSliderAt(int mouseX, int mouseY) {
		int x = mouseX - guiLeft;
		int y = mouseY - guiTop;

		if(x < 12 || x >= 12 + 64) return -1;
		if(y >= 180 - 2 && y < 180 - 2 + 6) return 0;
		if(y >= 187 - 2 && y < 187 - 2 + 6) return 1;
		if(y >= 194 - 2 && y < 194 - 2 + 6) return 2;
		return -1;
	}

	private void drawBatterySlice() {
		float u1 = 136F / 152F;
		float v1 = 38F / 221F;
		float u2 = 149F / 152F;
		float v2 = 67F / 221F;
		float x = guiLeft + 15;
		float y = guiTop + 200;
		drawPartialTexRotated90(x, y, 29F, 13F, u1, v1, u2, v2);
	}

	private void drawPartialTexRotated90(float x, float y, float w, float h, float u1, float v1, float u2, float v2) {
		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.addVertexWithUV(x, y + h, this.zLevel, u2, v2);
		tess.addVertexWithUV(x + w, y + h, this.zLevel, u2, v1);
		tess.addVertexWithUV(x + w, y, this.zLevel, u1, v1);
		tess.addVertexWithUV(x, y, this.zLevel, u1, v2);
		tess.draw();
	}

	private void updateSlider(int slider, int mouseX) {
		int value = Math.round(MathHelper.clamp_int(mouseX - guiLeft - 12, 0, 62) * 255F / 62);

		if(slider == 0) {
			edit.color = (edit.color & 0xFF00FFFF) | (value << 16);
		} else if(slider == 1) {
			edit.color = (edit.color & 0xFFFF00FF) | (value << 8);
		} else if(slider == 2) {
			edit.color = (edit.color & 0xFFFFFF00) | value;
		}
	}

	private void adjustScrollField(int field, int delta) {
		switch(field) {
		case 0: adjustOrbitSpeed(delta); break;
		case 1: adjustInclination(delta); break;
		case 2: adjustPhaseOffset(delta); break;
		case 3: adjustBlinkPeriod(delta); break;
		}
	}

	private void adjustOrbitSpeed(int delta) {
		float step = isShiftDown() ? 1.0F : 0.1F;
		float newValue = MathHelper.clamp_float(edit.orbitSpeed + (delta > 0 ? step : -step), SatelliteOrbit.MIN_ORBIT_SPEED, SatelliteOrbit.MAX_ORBIT_SPEED);
		edit.orbitSpeed = Math.round(newValue * 10.0F) / 10.0F;
	}

	private void adjustInclination(int delta) {
		float step = isShiftDown() ? 15.0F : 1.0F;
		edit.inclination = MathHelper.clamp_float(edit.inclination + (delta > 0 ? step : -step), SatelliteOrbit.MIN_INCLINATION, SatelliteOrbit.MAX_INCLINATION);
	}

	private void adjustPhaseOffset(int delta) {
		float step = isShiftDown() ? 15.0F : 1.0F;
		float newValue = (edit.phaseOffset + (delta > 0 ? step : -step)) % 360F;
		if(newValue < 0F) newValue += 360F;
		edit.phaseOffset = newValue;
	}

	private void adjustBlinkPeriod(int delta) {
		float newValue = Math.round((edit.blinkPeriod + (delta > 0 ? 0.1F : -0.1F)) * 10F) / 10F;
		edit.blinkPeriod = MathHelper.clamp_float(newValue, SatelliteOrbit.MIN_BLINK_PERIOD, SatelliteOrbit.MAX_BLINK_PERIOD);
	}

	private void resetSettings() {
		ItemStack held = getHeldSatellite();
		if(held == null) return;

		edit = new SatelliteOrbit();
		edit.color = XSatelliteRegistry.getDefaultColor(held);
	}

	private boolean isShiftDown() {
		return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
	}

	private int getScrollFieldAt(int mouseX, int mouseY) {
		int x = mouseX - guiLeft;
		int y = mouseY - guiTop;

		if(x >= 9 && x < 110) {
			if(y >= 130 && y <= 139) return 0;
			if(y >= 145 && y <= 154) return 1;
			if(y >= 160 && y <= 169) return 2;
		}
		if(x >= 81 && x < 110 && y >= 204 && y <= 212) return 3;
		return -1;
	}

	private boolean isBlinkButtonAt(int mouseX, int mouseY) {
		int x = mouseX - guiLeft;
		int y = mouseY - guiTop;
		return x >= 114 && x < 127 && y >= 202 && y < 215;
	}

	private boolean isBatteryToggleAt(int mouseX, int mouseY) {
		int x = mouseX - guiLeft;
		int y = mouseY - guiTop;
		return x >= 15 && x < 44 && y >= 200 && y < 213;
	}

	private boolean isResetButtonAt(int mouseX, int mouseY) {
		int x = mouseX - guiLeft;
		int y = mouseY - guiTop;
		return x >= 113 && x < 127 && y >= 128 && y < 142;
	}

	private ItemStack getHeldSatellite() {
		ItemStack held = player.getHeldItem();
		return ItemSatellite.isRegisteredSatellite(held) ? held : null;
	}

	@Override
	public void onGuiClosed() {
		ItemStack held = getHeldSatellite();
		if(held != null) {
			edit.writeToStack(held);
			NBTTagCompound data = new NBTTagCompound();
			edit.writeToNBT(data);
			PacketDispatcher.wrapper.sendToServer(new NBTItemControlPacket(data));
		}
		super.onGuiClosed();
	}

	private void drawOrbitPreview(ItemStack held, float partialTicks) {
		double worldTicks = mc.theWorld != null ? mc.theWorld.getTotalWorldTime() + partialTicks : 0D;
		float centerX = guiLeft + PREVIEW_X + PREVIEW_SIZE * 0.5F;
		float centerY = guiTop + PREVIEW_Y + PREVIEW_SIZE * 0.5F;

		pushScissor(PREVIEW_X, PREVIEW_Y, PREVIEW_SIZE, PREVIEW_SIZE);
		drawStarmapBackground();

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDisable(GL11.GL_ALPHA_TEST);

		float alpha = 0.35F * edit.getBlinkAlpha(worldTicks);
		float angle = edit.getAngle(worldTicks, ISatChip.getFreqS(held));
		ResourceLocation icon = getSatelliteIcon(held);

		drawOrbitLine(centerX, centerY, false, alpha);
		drawSatelliteMarker(centerX, centerY, angle, false, icon);
		drawPlanet(centerX, centerY);

		drawOrbitLine(centerX, centerY, true, alpha);
		drawSatelliteMarker(centerX, centerY, angle, true, icon);
		GL11.glPopAttrib();

		GL11.glDisable(GL11.GL_SCISSOR_TEST);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	private void drawStarmapBackground() {
		GL11.glColor4f(1F, 1F, 1F, 1F);
		mc.getTextureManager().bindTexture(starmapTexture);
		drawPartialTex(guiLeft + PREVIEW_X, guiTop + PREVIEW_Y, PREVIEW_SIZE, PREVIEW_SIZE, STARMAP_U, STARMAP_U, STARMAP_U2, STARMAP_U2);
	}

	private void drawOrbitLine(float centerX, float centerY, boolean frontHalf, float alpha) {
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glLineWidth(1F);

		Tessellator tess = Tessellator.instance;
		float lineR = ((edit.color >> 16) & 0xFF) / 255F;
		float lineG = ((edit.color >> 8) & 0xFF) / 255F;
		float lineB = (edit.color & 0xFF) / 255F;

		OrbitPoint previous = null;
		boolean previousSelected = false;
		boolean drawing = false;

		for(int i = 0; i <= ORBIT_SEGMENTS; i++) {
			double orbitAngle = 2D * Math.PI * ((double) i / ORBIT_SEGMENTS);
			OrbitPoint current = getOrbitPoint(edit.inclination, orbitAngle);
			boolean currentSelected = (current.depth >= 0F) == frontHalf;

			if(previous == null) {
				previous = current;
				previousSelected = currentSelected;
				continue;
			}

			if(previousSelected && currentSelected) {
				if(!drawing) {
					tess.startDrawing(GL11.GL_LINE_STRIP);
					tess.setColorRGBA_F(lineR, lineG, lineB, alpha);
					tess.addVertex(centerX + previous.x, centerY + previous.y, this.zLevel);
					drawing = true;
				}
				tess.addVertex(centerX + current.x, centerY + current.y, this.zLevel);
			} else if(previousSelected != currentSelected) {
				float depthDelta = current.depth - previous.depth;
				float t = depthDelta == 0F ? 0.5F : -previous.depth / depthDelta;
				t = MathHelper.clamp_float(t, 0F, 1F);
				float crossX = centerX + previous.x + (current.x - previous.x) * t;
				float crossY = centerY + previous.y + (current.y - previous.y) * t;

				if(previousSelected) {
					if(!drawing) {
						tess.startDrawing(GL11.GL_LINE_STRIP);
						tess.setColorRGBA_F(lineR, lineG, lineB, alpha);
						tess.addVertex(centerX + previous.x, centerY + previous.y, this.zLevel);
						drawing = true;
					}
					tess.addVertex(crossX, crossY, this.zLevel);
					tess.draw();
					drawing = false;
				} else {
					tess.startDrawing(GL11.GL_LINE_STRIP);
					tess.setColorRGBA_F(lineR, lineG, lineB, alpha);
					tess.addVertex(crossX, crossY, this.zLevel);
					tess.addVertex(centerX + current.x, centerY + current.y, this.zLevel);
					drawing = true;
				}
			}

			previous = current;
			previousSelected = currentSelected;
		}

		if(drawing) tess.draw();
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	private void drawSatelliteMarker(float centerX, float centerY, float angle, boolean frontHalf, ResourceLocation icon) {
		OrbitPoint point = getOrbitPoint(edit.inclination, Math.toRadians(angle));
		if((point.depth >= 0F) != frontHalf) return;

		float half = MARKER_SIZE * 0.5F;
		float screenX = centerX + point.x;
		float screenY = centerY + point.y;
		float minX = guiLeft + PREVIEW_X;
		float minY = guiTop + PREVIEW_Y;
		float maxX = minX + PREVIEW_SIZE;
		float maxY = minY + PREVIEW_SIZE;

		if(screenX + half < minX || screenX - half > maxX || screenY + half < minY || screenY - half > maxY) return;

		GL11.glColor4f(1F, 1F, 1F, 1F);
		mc.getTextureManager().bindTexture(icon);
		drawPartialTex(screenX - half, screenY - half, MARKER_SIZE, MARKER_SIZE, 0F, 0F, 1F, 1F);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	private void drawPlanet(float centerX, float centerY) {
		CelestialBody body = mc.theWorld != null ? CelestialRegistry.getBody(mc.theWorld) : null;

		if(body != null && body.texture != null) {
			GL11.glColor4f(1F, 1F, 1F, 1F);
			mc.getTextureManager().bindTexture(body.texture);
			if(mc.getTextureManager().getTexture(body.texture) != TextureUtil.missingTexture) {
				double uvOffset = (double) (Clock.get_ms() % 4000) / 4000;
				drawPartialTex(centerX - PLANET_RADIUS, centerY - PLANET_RADIUS, PLANET_RADIUS * 2F, PLANET_RADIUS * 2F, (float) (0 + uvOffset), 0F, (float) (1 + uvOffset), 1F);
				GL11.glColor4f(1F, 1F, 1F, 1F);
				return;
			}
		}

		float r = 0.35F;
		float g = 0.35F;
		float b = 0.35F;

		if(body != null && body.color != null && body.color.length >= 3) {
			r = body.color[0];
			g = body.color[1];
			b = body.color[2];
		}

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		Tessellator tess = Tessellator.instance;
		tess.startDrawing(GL11.GL_TRIANGLE_FAN);
		tess.setColorRGBA_F(r, g, b, 1F);
		tess.addVertex(centerX, centerY, this.zLevel);
		for(int i = 0; i <= 48; i++) {
			double angle = 2D * Math.PI * ((double) i / 48D);
			tess.addVertex(centerX + Math.cos(angle) * PLANET_RADIUS, centerY + Math.sin(angle) * PLANET_RADIUS, this.zLevel);
		}
		tess.draw();
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	private static ResourceLocation getEnumSatelliteIcon(int meta) {
		EnumSatType[] types = EnumSatType.values();
		if(meta < 0 || meta >= types.length) return null;
		return new ResourceLocation(RefStrings.MODID, "textures/items/satellite." + types[meta].name().toLowerCase(Locale.US) + ".png");
	}

	private static ResourceLocation getSatelliteIcon(ItemStack stack) {
		return getEnumSatelliteIcon(stack.getItemDamage());
	}

	private OrbitPoint getOrbitPoint(float inclination, double orbitAngle) {
		double radius = BASE_ORBIT_RADIUS * edit.getRadius() / AstronomyUtil.DEFAULT_ALTITUDE_KM;
		double x = radius * Math.cos(orbitAngle);
		double y = radius * Math.sin(orbitAngle);
		double tilt = Math.toRadians(inclination);

		return new OrbitPoint((float) x, (float) (y * Math.cos(tilt)), (float) (y * Math.sin(tilt)));
	}

	private void drawPartialTex(float x, float y, float w, float h, float u1, float v1, float u2, float v2) {
		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tess.addVertexWithUV(x, y + h, this.zLevel, u1, v2);
		tess.addVertexWithUV(x + w, y + h, this.zLevel, u2, v2);
		tess.addVertexWithUV(x + w, y, this.zLevel, u2, v1);
		tess.addVertexWithUV(x, y, this.zLevel, u1, v1);
		tess.draw();
	}

	private void pushScissor(int x, int y, int w, int h) {
		ScaledResolution res = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight);
		int scale = res.getScaleFactor();
		int scissorX = (guiLeft + x) * scale;
		int scissorY = mc.displayHeight - (guiTop + y + h) * scale;
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(scissorX, scissorY, w * scale, h * scale);
	}

	private static class OrbitPoint {
		private final float x;
		private final float y;
		private final float depth;

		private OrbitPoint(float x, float y, float depth) {
			this.x = x;
			this.y = y;
			this.depth = depth;
		}
	}
}
