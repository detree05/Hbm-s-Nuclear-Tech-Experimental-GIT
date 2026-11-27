package com.hbm.inventory.gui;

import java.util.List;
import java.util.Locale;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.render.util.ObservatoryCamera;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.render.world.sky.SkyTargets.SkyTarget;
import com.hbm.tileentity.deco.TileEntityObservatory;
import com.hbm.util.BobMathUtil;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.nbt.NBTTagCompound;

@SideOnly(Side.CLIENT)
public class GUIScreenObservatory extends GuiScreen {

	protected static final int RETICLE_RADIUS = 16;
	protected static final int RETICLE_SEGMENTS = 48;
	protected static final int RETICLE_COLOR = 0xFFFFFF;
	protected static final int RETICLE_SHADOW_COLOR = (RETICLE_COLOR & 0xFCFCFC) >> 2;
	protected static final int RIPPLE_LIFETIME = 20;

	protected final TileEntityObservatory telescope;
	protected int lastMask;
	protected SkyTarget hoveredTarget;
	protected int rippleTicks = -1;

	public GUIScreenObservatory(TileEntityObservatory telescope) {
		this.telescope = telescope;
	}

	@Override
	public void initGui() {
		super.initGui();
		ObservatoryCamera.activate(this.telescope);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		// no drawDefaultBackground: the HUD is drawn over the normal camera
		drawVignette(this.width, this.height);

		GL11.glPushMatrix();
		GL11.glTranslatef(0.0F, this.height - 48, 0.0F);
		this.mc.ingameGUI.getChatGUI().drawChat(this.mc.ingameGUI.getUpdateCounter());
		GL11.glPopMatrix();

		int x = 4;
		int y = 4;

		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.observatory.azimuth", decimal2(telescope.azimuth)), x, y, 0xFFFFFF);
		y += 10;
		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.observatory.elevation", decimal2(telescope.elevation)), x, y, 0xFFFFFF);
		y += 10;
		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.observatory.zoom", decimal(telescope.zoom)), x, y, 0xFFFFFF);
		y += 10;
		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.observatory.power", BobMathUtil.getShortNumber(telescope.power), BobMathUtil.getShortNumber(TileEntityObservatory.maxPower)), x, y, 0xFFFFFF);

		this.drawReticle(partialTicks);
	}

	protected static void drawVignette(int width, int height) {
		int centerX = width / 2;
		int centerY = height / 2;
		double inner = 0.45D * Math.min(width, height);
		double middle = inner * 1.08D;
		double outer = Math.sqrt(centerX * centerX + centerY * centerY) + 4D;
		int segments = 96;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glShadeModel(GL11.GL_SMOOTH);
		GL11.glDisable(GL11.GL_ALPHA_TEST);

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawing(GL11.GL_QUADS);

		for(int i = 0; i < segments; i++) {
			double angle0 = Math.PI * 2.0D * i / segments;
			double angle1 = Math.PI * 2.0D * (i + 1) / segments;
			double cos0 = Math.cos(angle0);
			double sin0 = Math.sin(angle0);
			double cos1 = Math.cos(angle1);
			double sin1 = Math.sin(angle1);

			tessellator.setColorRGBA_I(0x000000, 0);
			tessellator.addVertex(centerX + cos0 * inner, centerY + sin0 * inner, 0.0D);
			tessellator.addVertex(centerX + cos1 * inner, centerY + sin1 * inner, 0.0D);
			tessellator.setColorRGBA_I(0x000000, 255);
			tessellator.addVertex(centerX + cos1 * middle, centerY + sin1 * middle, 0.0D);
			tessellator.addVertex(centerX + cos0 * middle, centerY + sin0 * middle, 0.0D);

			tessellator.addVertex(centerX + cos0 * middle, centerY + sin0 * middle, 0.0D);
			tessellator.addVertex(centerX + cos1 * middle, centerY + sin1 * middle, 0.0D);
			tessellator.addVertex(centerX + cos1 * outer, centerY + sin1 * outer, 0.0D);
			tessellator.addVertex(centerX + cos0 * outer, centerY + sin0 * outer, 0.0D);
		}

		tessellator.draw();

		GL11.glPopAttrib();
	}

	protected void drawReticle(float partialTicks) {
		if(this.mc.theWorld == null) return;

		float azimuth = this.telescope.getInterpAzimuth(partialTicks);
		float elevation = this.telescope.getInterpElevation(partialTicks);
		float zoom = this.telescope.getInterpZoom(partialTicks);
		float facing = this.telescope.getFacingAngle();

		this.hoveredTarget = findNearestTarget(SkyTargets.get(this.mc.theWorld, partialTicks), azimuth - facing, elevation, this.width, this.height, zoom, this.mc);

		drawReticleOverlay(partialTicks, this.rippleTicks, this.width, this.height);

		int centerX = this.width / 2;
		int centerY = this.height / 2;

		drawScanStatus(this.fontRendererObj, centerX, centerY, this.telescope.scanResult, this.telescope.scanPhase, this.telescope.scanProgress, this.telescope.flashState);
	}

	protected static SkyTarget findNearestTarget(List<SkyTarget> targets, float yawDegrees, float pitchDegrees, int width, int height, float zoom, Minecraft mc) {
		double yaw = Math.toRadians(yawDegrees);
		double pitch = Math.toRadians(pitchDegrees);
		double lookX = -Math.sin(yaw) * Math.cos(pitch);
		double lookY = Math.sin(pitch);
		double lookZ = Math.cos(yaw) * Math.cos(pitch);

		List<SkyTarget> visible = SkyTargets.filterVisible(targets);
		SkyTarget nearest = null;

		double bestAngle = Double.MAX_VALUE;

		for(SkyTarget target : visible) {
			double dot = lookX * target.x + lookY * target.y + lookZ * target.z;
			if(dot > 1.0D) dot = 1.0D;
			if(dot < -1.0D) dot = -1.0D;

			double angle = Math.acos(dot);
			if(angle < bestAngle) {
				bestAngle = angle;
				nearest = target;
			}
		}

		double fov = mc.gameSettings.fovSetting / Math.max(1F, zoom);
		double halfHeight = Math.max(1.0D, height / 2.0D);
		double maxAngle = Math.atan(Math.tan(Math.toRadians(fov / 2.0D)) * RETICLE_RADIUS / halfHeight);

		return bestAngle > maxAngle ? null : nearest;
	}

	protected static int drawScanStatus(FontRenderer fontRenderer, int centerX, int centerY, byte scanResult, byte scanPhase, int scanProgress, byte flashState) {
		String status = getScanStatus(scanResult, scanPhase, scanProgress, flashState);
		int statusX = (int) (centerX + RETICLE_RADIUS * 1.25D + 2);
		int statusY = (int) (centerY + RETICLE_RADIUS * 1.25D);
		fontRenderer.drawStringWithShadow(status, statusX, statusY, RETICLE_COLOR);
		return statusY;
	}

	protected static void drawReticleOverlay(float partialTicks, int rippleTicks, int width, int height) {
		int centerX = width / 2;
		int centerY = height / 2;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glLineWidth(2F);
		GL11.glDisable(GL11.GL_CULL_FACE);

		Tessellator tessellator = Tessellator.instance;

		setColor(RETICLE_SHADOW_COLOR, 1F);
		drawReticleShape(tessellator, centerX + 1, centerY + 1);
		setColor(RETICLE_COLOR, 1F);
		drawReticleShape(tessellator, centerX, centerY);

		if(rippleTicks >= 0) {
			double progress = (rippleTicks + partialTicks) / (double) RIPPLE_LIFETIME;
			if(progress > 1.0D) progress = 1.0D;

			double radius = RETICLE_RADIUS * (1.0D + 5.0D * progress);
			float alpha = (float) (1.0D - progress);

			setColor(RETICLE_SHADOW_COLOR, alpha);
			drawCircle(tessellator, centerX + 1, centerY + 1, radius);
			setColor(RETICLE_COLOR, alpha);
			drawCircle(tessellator, centerX, centerY, radius);
		}

		GL11.glPopAttrib();
	}

	protected static String getScanStatus(byte scanResult, byte scanPhase, int scanProgress, byte flashState) {
		if(scanResult == TileEntityObservatory.SCAN_RESULT_FAIL) return I18nUtil.resolveKey("gui.observatory.scan.failed");
		if(scanResult == TileEntityObservatory.SCAN_RESULT_SUCCESS) return I18nUtil.resolveKey("gui.observatory.scan.success");
		if(scanPhase == TileEntityObservatory.SCAN_PHASE_FETCHING) return I18nUtil.resolveKey("gui.observatory.scan.fetching", scanProgress * 100 / TileEntityObservatory.FETCH_DURATION);
		if(scanPhase == TileEntityObservatory.SCAN_PHASE_SEARCHING) return I18nUtil.resolveKey("gui.observatory.scan.searching");
		if(flashState == 1) return I18nUtil.resolveKey("gui.observatory.scan.ready");
		if(flashState == 2) return I18nUtil.resolveKey("gui.observatory.scan.used");
		return I18nUtil.resolveKey("gui.observatory.scan.not_inserted");
	}

	protected static void setColor(int color, float alpha) {
		GL11.glColor4f(((color >> 16) & 0xFF) / 255F, ((color >> 8) & 0xFF) / 255F, (color & 0xFF) / 255F, alpha);
	}

	protected static void drawReticleShape(Tessellator tessellator, double centerX, double centerY) {
		drawCircle(tessellator, centerX, centerY, RETICLE_RADIUS);

		double[] axisX = { 0.0D, 0.0D, -1.0D, 1.0D };
		double[] axisY = { -1.0D, 1.0D, 0.0D, 0.0D };

		double stemOuter = RETICLE_RADIUS * 1.75D;
		tessellator.startDrawing(GL11.GL_LINES);
		for(int i = 0; i < 4; i++) {
			tessellator.addVertex(centerX + axisX[i] * RETICLE_RADIUS, centerY + axisY[i] * RETICLE_RADIUS, 0.0D);
			tessellator.addVertex(centerX + axisX[i] * stemOuter, centerY + axisY[i] * stemOuter, 0.0D);
		}
		tessellator.draw();

		double ringRadius = RETICLE_RADIUS * 1.45D;
		double ringHalf = Math.toRadians(40.0D);
		for(int i = 0; i < 4; i++) {
			double arcCenter = Math.PI * 0.5D * i;
			tessellator.startDrawing(GL11.GL_LINE_STRIP);
			for(int j = 0; j <= 12; j++) {
				double angle = arcCenter - ringHalf + ringHalf * 2.0D * j / 12.0D;
				tessellator.addVertex(centerX + Math.cos(angle) * ringRadius, centerY + Math.sin(angle) * ringRadius, 0.0D);
			}
			tessellator.draw();
		}
	}

	protected static void drawCircle(Tessellator tessellator, double centerX, double centerY, double radius) {
		tessellator.startDrawing(GL11.GL_LINE_LOOP);
		for(int i = 0; i < RETICLE_SEGMENTS; i++) {
			double angle = Math.PI * 2.0D * i / RETICLE_SEGMENTS;
			tessellator.addVertex(centerX + Math.cos(angle) * radius, centerY + Math.sin(angle) * radius, 0.0D);
		}
		tessellator.draw();
	}

	protected static String decimal(float value) {
		return String.format(Locale.US, "%.1f", value);
	}

	protected static String decimal2(float value) {
		return String.format(Locale.US, "%.2f", value);
	}

	@Override
	public void updateScreen() {
		super.updateScreen();

		if(this.telescope.isInvalid() || this.mc.theWorld != this.telescope.getWorldObj()
				|| this.mc.thePlayer == null
				|| this.mc.thePlayer.getDistanceSq(this.telescope.xCoord + 0.5D, this.telescope.yCoord + 0.5D, this.telescope.zCoord + 0.5D) > 16D * 16D) {
			this.mc.displayGuiScreen(null);
			return;
		}

		if(this.rippleTicks >= 0) {
			this.rippleTicks++;
			if(this.rippleTicks > RIPPLE_LIFETIME) this.rippleTicks = -1;
		}

		int mask = buildMask(this.mc);

		if(mask != 0 || mask != this.lastMask) {
			NBTTagCompound data = new NBTTagCompound();
			data.setInteger("keys", mask);
			PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, this.telescope.xCoord, this.telescope.yCoord, this.telescope.zCoord));
			this.lastMask = mask;
		}
	}

	protected static int buildMask(Minecraft mc) {
		int mask = 0;

		if(Keyboard.isKeyDown(mc.gameSettings.keyBindLeft.getKeyCode())) mask |= TileEntityObservatory.KEY_LEFT;
		if(Keyboard.isKeyDown(mc.gameSettings.keyBindRight.getKeyCode())) mask |= TileEntityObservatory.KEY_RIGHT;
		if(Keyboard.isKeyDown(mc.gameSettings.keyBindForward.getKeyCode())) mask |= TileEntityObservatory.KEY_UP;
		if(Keyboard.isKeyDown(mc.gameSettings.keyBindBack.getKeyCode())) mask |= TileEntityObservatory.KEY_DOWN;
		if(Keyboard.isKeyDown(mc.gameSettings.keyBindSneak.getKeyCode())) mask |= TileEntityObservatory.KEY_ZOOM_IN;
		if(Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)) mask |= TileEntityObservatory.KEY_ZOOM_OUT;

		return mask;
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) {
		if(keyCode == this.mc.gameSettings.keyBindInventory.getKeyCode()) {
			this.mc.displayGuiScreen(null);
			return;
		}

		if(keyCode == Keyboard.KEY_F) {
			if(this.telescope.scanPhase == TileEntityObservatory.SCAN_PHASE_NONE
					&& this.telescope.flashState == 1) {
				String body = "";
				if(this.hoveredTarget != null && this.hoveredTarget.id.startsWith("body:")) {
					body = this.hoveredTarget.id.substring("body:".length());
				}

				NBTTagCompound data = new NBTTagCompound();
				data.setString("scanStart", body);
				PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, this.telescope.xCoord, this.telescope.yCoord, this.telescope.zCoord));

				// the ping itself is played by the observatory once the server starts the scan
				this.rippleTicks = 0;
			}
			return;
		}

		super.keyTyped(typedChar, keyCode);
	}

	@Override
	public void onGuiClosed() {
		if(!this.telescope.isInvalid()) {
			NBTTagCompound data = new NBTTagCompound();
			data.setInteger("keys", 0);
			PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, this.telescope.xCoord, this.telescope.yCoord, this.telescope.zCoord));
		}

		ObservatoryCamera.deactivate();
	}

	@Override public boolean doesGuiPauseGame() { return false; }
}
