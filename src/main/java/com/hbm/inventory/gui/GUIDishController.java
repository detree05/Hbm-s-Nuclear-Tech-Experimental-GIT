package com.hbm.inventory.gui;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.inventory.container.ContainerDishController;
import com.hbm.lib.RefStrings;
import com.hbm.main.ResourceManager;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.render.tileentity.RenderSpaceTerminal;
import com.hbm.saveddata.TriangulationSavedData;
import com.hbm.tileentity.machine.TileEntityDishController;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class GUIDishController extends GuiInfoContainer {

	private static final ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/machine/gui_dish_controller.png");
	private static final Map<ResourceLocation, ResourceLocation> greenTextures = new HashMap<ResourceLocation, ResourceLocation>();

	private static final int COLOR_BRIGHT = 0x8CFF9E;
	private static final int COLOR_HOVER = 0xD0FFD8;
	private static final int COLOR_DIM = 0x2E6B3A;
	private static final int TEXT_X = 12;
	private static final int TEXT_Y = 12;
	private static final int TEXT_LINE = 10;
	private static final int TEXT_LINES = 4;
	private static final int TEXT_BOTTOM = TEXT_Y + TEXT_LINE * (TEXT_LINES - 1) + 9;
	private static final int HOLO_X = 124;
	private static final int HOLO_VERTICAL_HALF = 40;
	private static final int HOLO_Y = TEXT_BOTTOM + 8 + HOLO_VERTICAL_HALF;
	private static final float HOLO_HALF = 18F;
	private static final double TRIANGLE_RADIUS = 70D;
	private static final float HOLO_ANIM_MS = 450F;
	private static final float HOLO_DOT_PHASE = 0.15F;
	private static final float HOLO_LINE_PHASE = 0.5F;
	private static final float HOLO_LINE_HALF = 75F;
	private static final int BUTTON_Y = HOLO_Y + HOLO_VERTICAL_HALF + 8;
	private static final int BUTTON_PAD = 2;

	private static final ResourceLocation openSound = new ResourceLocation("hbm:block.storageOpen");
	private static final ResourceLocation closeSound = new ResourceLocation("hbm:block.storageClose");

	private final TileEntityDishController te;
	private long lastRenderTime = -1L;
	private float holoPower = 0F;
	private String lastBodyId;
	private boolean firstInit = true;
	private byte lastJobState;

	public GUIDishController(InventoryPlayer inv, TileEntityDishController te) {
		super(new ContainerDishController(inv, te));
		this.te = te;
		this.xSize = 248;
		this.ySize = 168;
		this.lastJobState = te.jobState;
	}

	@Override
	public void initGui() {
		super.initGui();
		if(firstInit) {
			firstInit = false;
			if(te.jobState == 1) playSound(openSound);
		}
	}

	@Override
	public void updateScreen() {
		super.updateScreen();
		if(lastJobState != 1 && te.jobState == 1) {
			playSound(openSound);
		} else if(lastJobState == 1 && te.jobState != 1) {
			playSound(closeSound);
		}
		lastJobState = te.jobState;
	}

	@Override
	public void onGuiClosed() {
		super.onGuiClosed();
		if(te.jobState == 1) playSound(closeSound);
	}

	private void playSound(ResourceLocation sound) {
		mc.getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(sound, 1.0F));
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		GL11.glColor4f(1F, 1F, 1F, 1F);
		this.mc.getTextureManager().bindTexture(texture);

		drawTexturedModalRect(guiLeft, guiTop, 0, 0, xSize, ySize);

		drawHologram(guiLeft + HOLO_X, guiTop + HOLO_Y);
	}

	private boolean isClickable() {
		return te.jobState != 0 || (te.hasFlash() && !te.flashTriangulated);
	}

	private String buttonLabel() {
		return I18nUtil.resolveKey(te.jobState != 0 ? "dish_controller.cancel" : "dish_controller.triangulate");
	}

	private boolean isOverButton(int x, int y) {
		int width = this.fontRendererObj.getStringWidth(buttonLabel());
		return checkClick(x, y, HOLO_X - width / 2 - BUTTON_PAD, BUTTON_Y - BUTTON_PAD, width + BUTTON_PAD * 2, this.fontRendererObj.FONT_HEIGHT + BUTTON_PAD * 2);
	}

	@Override
	protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
		boolean idle = te.jobState == 0;

		String progressValue = idle ? "--" : String.format(Locale.US, "%.1f%%", 100.0D * te.progress / TriangulationSavedData.TOTAL_TICKS);
		if(te.jobState == 2) progressValue += " " + I18nUtil.resolveKey("dish_controller.state.paused");

		double rate = 24D / (24D - te.hoursBonus);
		long seconds = idle ? 0L : (long) (Math.max(0D, TriangulationSavedData.TOTAL_TICKS - te.progress) / rate / 20D);
		String etaValue = idle ? "--" : String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600L, (seconds % 3600L) / 60L, seconds % 60L);

		this.fontRendererObj.drawString(I18nUtil.resolveKey("dish_controller.progress", progressValue), TEXT_X, TEXT_Y, idle ? COLOR_DIM : COLOR_BRIGHT);
		this.fontRendererObj.drawString(I18nUtil.resolveKey("dish_controller.eta", etaValue), TEXT_X, TEXT_Y + TEXT_LINE, idle ? COLOR_DIM : COLOR_BRIGHT);

		if(te.hasChip) {
			this.fontRendererObj.drawString(I18nUtil.resolveKey("dish_controller.data_relay", String.format(Locale.US, "%.1f", te.hoursBonus)), TEXT_X, TEXT_Y + TEXT_LINE * 2, idle ? COLOR_DIM : COLOR_BRIGHT);
			this.fontRendererObj.drawString(I18nUtil.resolveKey("dish_controller.kerbonet", String.format(Locale.US, "%.1f", te.accuracyBonus * 100F)), TEXT_X, TEXT_Y + TEXT_LINE * 3, idle ? COLOR_DIM : COLOR_BRIGHT);
		} else {
			this.fontRendererObj.drawString(I18nUtil.resolveKey("dish_controller.no_chip"), TEXT_X, TEXT_Y + TEXT_LINE * 2, idle ? COLOR_DIM : COLOR_BRIGHT);
		}

		String name = te.getBodyName();
		this.fontRendererObj.drawString(name, this.xSize - TEXT_X - this.fontRendererObj.getStringWidth(name), TEXT_Y, COLOR_BRIGHT);

		String label = buttonLabel();
		boolean clickable = isClickable();
		boolean hovered = clickable && isOverButton(mouseX, mouseY);
		// idle button blinks between the normal and hover colours every 0.5 s, holds the bright hover colour while hovered
		boolean pulse = (Minecraft.getSystemTime() / 500L) % 2L == 0L;
		int color = !clickable ? COLOR_DIM : hovered || pulse ? COLOR_HOVER : COLOR_BRIGHT;
		this.fontRendererObj.drawString(label, HOLO_X - this.fontRendererObj.getStringWidth(label) / 2, BUTTON_Y, color);
	}

	private void drawHologram(int centerX, int centerY) {
		long now = Minecraft.getSystemTime();
		long delta = lastRenderTime < 0L ? 0L : Math.max(0L, now - lastRenderTime);
		lastRenderTime = now;

		float step = delta / HOLO_ANIM_MS;
		holoPower = te.jobState == 1 ? Math.min(1F, holoPower + step) : Math.max(0F, holoPower - step);

		if(holoPower <= 0F) {
			lastBodyId = null;
			return;
		}

		// the last body stays on screen while the hologram turns off
		if(!te.bodyId.isEmpty()) lastBodyId = te.bodyId;
		if(lastBodyId == null) return;

		CelestialBody body = CelestialRegistry.byId(lastBodyId);
		if(body == null) return;

		float dotAlpha;
		float lineAlpha;
		float lineHalf;
		float scaleY;

		if(holoPower <= HOLO_DOT_PHASE) {
			dotAlpha = holoPower / HOLO_DOT_PHASE;
			lineAlpha = 0F;
			lineHalf = 0F;
			scaleY = 0F;
		} else if(holoPower <= HOLO_LINE_PHASE) {
			float t = (holoPower - HOLO_DOT_PHASE) / (HOLO_LINE_PHASE - HOLO_DOT_PHASE);
			float inv = 1F - t;
			dotAlpha = 1F;
			lineAlpha = 1F;
			lineHalf = HOLO_LINE_HALF * (1F - inv * inv);
			scaleY = 0F;
		} else {
			float t = (holoPower - HOLO_LINE_PHASE) / (1F - HOLO_LINE_PHASE);
			float inv = 1F - t;
			dotAlpha = 0F;
			lineAlpha = inv;
			lineHalf = HOLO_LINE_HALF;
			scaleY = 1F - inv * inv;
		}

		double seconds = now / 1000.0D;
		float flicker = (float) (0.8D + 0.08D * Math.sin(seconds * 7D) + 0.04D * Math.sin(seconds * 23D));
		float planetSpin = (float) ((seconds * -15D) % 360D);
		float triangleSpin = (float) ((seconds * 10D) % 360D);

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_POINT_BIT | GL11.GL_CURRENT_BIT);
		GL11.glPushMatrix();
		GL11.glTranslatef(centerX, centerY, 100F);
		GL11.glScalef(1F, scaleY, 1F);

		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_ALPHA_TEST);

		drawCrtMarker(lineHalf, lineAlpha, dotAlpha);

		if(scaleY > 0F) {
			GL11.glScalef(1F, -1F, 1F);
			GL11.glRotatef(30F, 1F, 0F, 0F);

			drawTriangle(triangleSpin, flicker);

			GL11.glPushMatrix();
			if(body.blackHole) {
				GL11.glRotatef(planetSpin, 0F, 1F, 0F);
				RenderSpaceTerminal.drawBlackHoleWireframe(HOLO_HALF, 0.45F, 1F, 0.55F, flicker);
			} else {
				GL11.glEnable(GL11.GL_CULL_FACE);
				GL11.glEnable(GL11.GL_TEXTURE_2D);
				GL11.glColor4f(1F, 1F, 1F, flicker);

				RenderSpaceTerminal.rotateBody(body, planetSpin);
				GL11.glScalef(HOLO_HALF, HOLO_HALF, HOLO_HALF);

				this.mc.getTextureManager().bindTexture(greenTexture(RenderSpaceTerminal.holoTexture(body.id)));
				RenderSpaceTerminal.renderBodyModel(body);
			}
			GL11.glPopMatrix();

			double ringRatio = RenderSpaceTerminal.ringToBodyRatio(body);
			if(ringRatio > 0D) {
				GL11.glPushMatrix();
				GL11.glRotatef((float) body.ringTilt, 1F, 0F, 0F);
				float ringScale = (float) (HOLO_HALF * ringRatio);
				GL11.glScalef(ringScale, ringScale, ringScale);
				GL11.glEnable(GL11.GL_CULL_FACE);
				GL11.glEnable(GL11.GL_TEXTURE_2D);
				GL11.glColor4f(1F, 1F, 1F, flicker);

				this.mc.getTextureManager().bindTexture(greenTexture(RenderSpaceTerminal.RING_TEXTURE));
				ResourceManager.space_terminal_holo.renderPart("Ring");
				GL11.glPopMatrix();
			}
		}

		GL11.glPopMatrix();
		GL11.glPopAttrib();
	}

	private void drawCrtMarker(float halfWidth, float lineAlpha, float dotAlpha) {
		if(lineAlpha <= 0F && dotAlpha <= 0F) return;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);

		if(lineAlpha > 0F && halfWidth > 0F) {
			GL11.glLineWidth(2F);
			GL11.glColor4f(0.816F, 1F, 0.847F, lineAlpha);

			GL11.glBegin(GL11.GL_LINES);
			GL11.glVertex3f(-halfWidth, 0F, 0F);
			GL11.glVertex3f(halfWidth, 0F, 0F);
			GL11.glEnd();
		}

		if(dotAlpha > 0F) {
			GL11.glPointSize(3F);
			GL11.glColor4f(0.816F, 1F, 0.847F, dotAlpha);

			GL11.glBegin(GL11.GL_POINTS);
			GL11.glVertex3f(0F, 0F, 0F);
			GL11.glEnd();
		}
	}

	private void drawTriangle(float spin, float flicker) {
		GL11.glPushMatrix();
		GL11.glRotatef(spin, 0F, 1F, 0F);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glLineWidth(1.5F);
		GL11.glPointSize(3F);
		GL11.glColor4f(0.45F, 1F, 0.55F, 0.9F * flicker);

		// the outline, then the same three vertices again as dots
		for(int mode : new int[] {GL11.GL_LINE_LOOP, GL11.GL_POINTS}) {
			GL11.glBegin(mode);
			for(int i = 0; i < 3; i++) {
				double angle = Math.PI * 2D * i / 3D;
				GL11.glVertex3d(Math.cos(angle) * TRIANGLE_RADIUS, 0D, Math.sin(angle) * TRIANGLE_RADIUS);
			}
			GL11.glEnd();
		}

		GL11.glPopMatrix();
	}

	private ResourceLocation greenTexture(ResourceLocation original) {
		ResourceLocation cached = greenTextures.get(original);
		if(cached != null) return cached;

		ResourceLocation location = original;

		// a missing or unreadable texture (ImageIO.read returning null included) falls back to the original
		try(InputStream stream = Minecraft.getMinecraft().getResourceManager().getResource(original).getInputStream()) {
			BufferedImage source = ImageIO.read(stream);
			BufferedImage green = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);

			for(int y = 0; y < source.getHeight(); y++) {
				for(int x = 0; x < source.getWidth(); x++) {
					int argb = source.getRGB(x, y);
					int a = (argb >>> 24) & 0xFF;
					int r = (argb >>> 16) & 0xFF;
					int g = (argb >>> 8) & 0xFF;
					int b = argb & 0xFF;

					// blue holo -> green: blue becomes the green channel, the scaled channels stay within 0-255
					green.setRGB(x, y, (a << 24) | ((int) (r * 0.55F) << 16) | (b << 8) | (int) (g * 0.6F));
				}
			}

			String name = "hbm_dish_" + original.getResourcePath().replace('/', '_').replace(".png", "");
			location = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation(name, new DynamicTexture(green));
		} catch(Exception e) { }

		greenTextures.put(original, location);
		return location;
	}

	@Override
	protected void mouseClicked(int x, int y, int button) {
		if(button == 0 && isClickable() && isOverButton(x, y)) {
			click();
			sendControl(te.jobState != 0 ? "cancel" : "start");
			return;
		}
		super.mouseClicked(x, y, button);
	}

	private void sendControl(String cmd) {
		NBTTagCompound data = new NBTTagCompound();
		data.setBoolean(cmd, true);
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, te.xCoord, te.yCoord, te.zCoord));
	}
}
