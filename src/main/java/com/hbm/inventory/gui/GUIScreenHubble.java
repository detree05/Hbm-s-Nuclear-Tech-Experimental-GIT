package com.hbm.inventory.gui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.SkyFrameState;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.render.util.HubbleCamera;
import com.hbm.render.world.sky.SkyTargets.SkyTarget;
import com.hbm.tileentity.deco.TileEntityObservatory;
import com.hbm.tileentity.machine.TileEntityHubbleTerminal;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.nbt.NBTTagCompound;

@SideOnly(Side.CLIENT)
public class GUIScreenHubble extends GuiScreen {

	protected final TileEntityHubbleTerminal telescope;
	protected SkyTarget hoveredTarget;
	protected boolean photo;
	protected float exposure;
	protected float prevExposure;
	protected SkyFrameState.FrozenTime photoTime;
	protected float lastSentExposure;
	protected int rippleTicks = -1;
	protected List<SkyTarget> targets = new ArrayList<SkyTarget>();

	public GUIScreenHubble(TileEntityHubbleTerminal telescope) {
		this.telescope = telescope;
		this.exposure = telescope.exposure;
		this.prevExposure = telescope.exposure;
		this.lastSentExposure = telescope.exposure;
		this.photo = telescope.photo;
		if(this.photo) {
			this.photoTime = new SkyFrameState.FrozenTime(telescope.frozenCelestialTicks,
					telescope.frozenTotalWorldTicks, telescope.frozenWorldTicks);
		}
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		drawRect(0, 0, this.width, this.height, 0xFF000000);

		CelestialBody body = CelestialRegistry.byId(this.telescope.hubbleBody);

		float azimuth = this.telescope.getInterpAzimuth(partialTicks);
		float elevation = this.telescope.getInterpElevation(partialTicks);
		float zoom = this.telescope.getInterpZoom(partialTicks);
		float exposure = this.prevExposure + (this.exposure - this.prevExposure) * partialTicks;

		if(this.photo && this.photoTime == null && this.telescope.signal && body != null && this.mc.theWorld != null) {
			this.photoTime = SkyFrameState.captureFrozenTime(this.mc.theWorld, partialTicks);
		}

		if(this.telescope.signal && body != null) {
			this.targets = HubbleCamera.render(partialTicks, this.mc, body, azimuth, elevation, zoom, exposure, this.photoTime);
		}

		GUIScreenObservatory.drawVignette(this.width, this.height);

		// The sky pass restores GL state, but make sure the HUD always draws untinted and textured
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		GL11.glPushMatrix();
		GL11.glTranslatef(0.0F, this.height - 48, 0.0F);
		this.mc.ingameGUI.getChatGUI().drawChat(this.mc.ingameGUI.getUpdateCounter());
		GL11.glPopMatrix();

		int x = 4;
		int y = 4;

		if(!this.telescope.hubbleBody.isEmpty()) {
			this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.hubble.orbiting", I18nUtil.resolveKey("body." + this.telescope.hubbleBody)), x, y, 0xFFFFFF);
			y += 10;
		}

		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.observatory.azimuth", GUIScreenObservatory.decimal2(azimuth)), x, y, 0xFFFFFF);
		y += 10;
		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.observatory.elevation", GUIScreenObservatory.decimal2(elevation)), x, y, 0xFFFFFF);
		y += 10;
		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.observatory.zoom", GUIScreenObservatory.decimal(zoom)), x, y, 0xFFFFFF);
		y += 10;
		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.hubble.exposure", GUIScreenObservatory.decimal(exposure)), x, y, 0xFFFFFF);
		y += 10;
		this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.hubble.signal",
				I18nUtil.resolveKey(this.telescope.signal ? "gui.hubble.signal.ok" : "gui.hubble.signal.none")), x, y, 0xFFFFFF);

		if(this.telescope.signal && body != null) {
			this.drawReticle(azimuth, elevation, zoom, partialTicks);
		} else {
			this.drawNoSignal();
		}
	}

	protected void drawNoSignal() {
		int centerX = this.width / 2;
		int centerY = this.height / 2;
		String status = I18nUtil.resolveKey("gui.hubble.signal.none");

		this.fontRendererObj.drawStringWithShadow(status, centerX - this.fontRendererObj.getStringWidth(status) / 2, centerY + 24, GUIScreenObservatory.RETICLE_COLOR);
	}

	protected void drawReticle(float azimuth, float elevation, float zoom, float partialTicks) {
		if(this.mc.theWorld == null) return;

		this.hoveredTarget = GUIScreenObservatory.findNearestTarget(this.targets, azimuth, elevation, this.width, this.height, zoom, this.mc);

		GUIScreenObservatory.drawReticleOverlay(partialTicks, this.rippleTicks, this.width, this.height);

		int centerX = this.width / 2;
		int centerY = this.height / 2;
		int statusY = GUIScreenObservatory.drawScanStatus(this.fontRendererObj, centerX, centerY, this.telescope.scanResult, this.telescope.scanPhase, this.telescope.scanProgress, this.telescope.flashState);

		if(this.photo) {
			int statusX = (int) (centerX + GUIScreenObservatory.RETICLE_RADIUS * 1.25D + 2);
			this.fontRendererObj.drawStringWithShadow(I18nUtil.resolveKey("gui.hubble.photo"), statusX, statusY + 10, GUIScreenObservatory.RETICLE_COLOR);
		}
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
			if(this.rippleTicks > GUIScreenObservatory.RIPPLE_LIFETIME) this.rippleTicks = -1;
		}

		this.prevExposure = this.exposure;

		if(Keyboard.isKeyDown(Keyboard.KEY_E)) {
			this.exposure = Math.min(8.0F, this.exposure + 0.1F);
		} else if(Keyboard.isKeyDown(Keyboard.KEY_Q)) {
			this.exposure = Math.max(0.0F, this.exposure - 0.1F);
		}

		int mask = GUIScreenObservatory.buildMask(this.mc);

		NBTTagCompound data = new NBTTagCompound();
		data.setBoolean("keepAlive", true);
		data.setInteger("keys", mask);

		if(this.exposure != this.lastSentExposure) {
			data.setFloat("exposure", this.exposure);
			this.lastSentExposure = this.exposure;
		}

		this.send(data);
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) {
		if(!Keyboard.isRepeatEvent() && keyCode == Keyboard.KEY_V) {
			this.photo = !this.photo;

			NBTTagCompound data = new NBTTagCompound();
			data.setBoolean("photo", this.photo);

			if(this.photo && this.mc.theWorld != null) {
				this.photoTime = SkyFrameState.captureFrozenTime(this.mc.theWorld, 0F);
				data.setDouble("frozenCelestialTicks", this.photoTime.getCelestialTicks());
				data.setDouble("frozenTotalWorldTicks", this.photoTime.getTotalWorldTicks());
				data.setDouble("frozenWorldTicks", this.photoTime.getWorldTicks());
			} else if(!this.photo) {
				this.photoTime = null;
			}

			this.send(data);
			return;
		}

		if(keyCode == Keyboard.KEY_F) {
			if(this.telescope.signal
					&& this.telescope.scanPhase == TileEntityObservatory.SCAN_PHASE_NONE
					&& this.telescope.flashState == 1) {
				String target = this.hoveredTarget != null ? this.hoveredTarget.id : "";

				NBTTagCompound data = new NBTTagCompound();
				data.setString("scanStart", target);
				this.send(data);

				// the ping itself is played by the terminal once the server starts the scan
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
			data.setBoolean("close", true);
			this.send(data);
		}
	}

	protected void send(NBTTagCompound data) {
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, this.telescope.xCoord, this.telescope.yCoord, this.telescope.zCoord));
	}

	@Override public boolean doesGuiPauseGame() { return false; }
}
