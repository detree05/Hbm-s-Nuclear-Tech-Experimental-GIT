package com.hbm.render.util;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.Project;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.SkyFrameState;
import com.hbm.render.world.RenderOrbitSky;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.render.world.sky.SkyTargets.SkyTarget;
import com.hbm.render.world.sky.SkyView;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;

/**
 * Sets up the perspective view of the Hubble terminal from a virtual orbit and draws the orbit sky
 * with it. The player camera is not touched; the projection and modelview are pushed and restored
 * around the sky pass only.
 */
@SideOnly(Side.CLIENT)
public final class HubbleCamera {

	private static RenderOrbitSky sky;

	private HubbleCamera() { }

	/**
	 * Draws the sky as seen from an orbit of the given body and returns the targets that were drawn,
	 * so the caller can aim at them with the same frame data. When a frozen time is supplied, the
	 * whole virtual orbit is computed for that sky time so a photo holds still.
	 */
	public static List<SkyTarget> render(float partialTicks, Minecraft mc, CelestialBody body, float azimuth, float elevation, float zoom, float exposure, SkyFrameState.FrozenTime frozenTime) {
		if(mc == null || mc.theWorld == null || body == null) return new ArrayList<SkyTarget>();

		if(sky == null) sky = new RenderOrbitSky();

		WorldClient world = (WorldClient) mc.theWorld;
		float fov = (float) (mc.gameSettings.fovSetting / Math.max(1F, zoom));
		float aspect = (float) mc.displayWidth / (float) Math.max(1, mc.displayHeight);

		// The sky pass must not leak state into the GUI: the GUI has no fog setup of its own
		GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glDepthMask(true);
		GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

		GL11.glMatrixMode(GL11.GL_PROJECTION);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();
		Project.gluPerspective(fov, aspect, 0.05F, 1000.0F);

		GL11.glMatrixMode(GL11.GL_MODELVIEW);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();

		// The sky targets use look = (-sin(azimuth)cos(elevation), sin(elevation), cos(azimuth)cos(elevation)):
		// vanilla camera convention with yaw = azimuth and pitch = -elevation, applied pitch first then yaw
		GL11.glRotatef(-elevation, 1.0F, 0.0F, 0.0F);
		GL11.glRotatef(azimuth + 180.0F, 0.0F, 1.0F, 0.0F);

		SkyFrameState.setVirtualOrbit(body, frozenTime);
		SkyView.setVirtualFov(fov);
		SkyView.setVirtualExposure(exposure);

		List<SkyTarget> targets;

		try {
			sky.renderVirtual(partialTicks, world, mc);
			targets = SkyTargets.get(world, partialTicks);
		} finally {
			SkyView.setVirtualExposure(0);
			SkyView.setVirtualFov(0);
			SkyFrameState.clearVirtualOrbit();

			GL11.glMatrixMode(GL11.GL_PROJECTION);
			GL11.glPopMatrix();
			GL11.glMatrixMode(GL11.GL_MODELVIEW);
			GL11.glPopMatrix();

			GL11.glPopAttrib();
		}

		return targets;
	}
}
