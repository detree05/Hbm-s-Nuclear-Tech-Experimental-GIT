package com.hbm.render.world;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.SkyFrameState;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.lib.Library;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.render.world.sky.SkyView;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.util.Vec3;

/**
 * Sky of the orbit dimension: stars, the sun with its corona and the celestial bodies as seen from a
 * station, drawn with the shared celestial sky passes. There is no sky dome, sunset, ground or void.
 *
 * <p>All data comes from {@link SkyFrameState}, which fills the frame from the client's station.</p>
 */
@SideOnly(Side.CLIENT)
public class RenderOrbitSky extends RenderCelestialSky {

	private static final float ORBITAL_TILT = 80.0F;

	@Override
	protected double getMaxApparentSize() {
		return SolarSystem.MAX_APPARENT_SIZE_ORBIT;
	}

	@Override
	protected CelestialBody getOrbitedBody(SkyFrameState frame) {
		return frame.getBody();
	}

	@Override
	protected double getSunInclination(SkyFrameState frame) {
		return frame.getSunInclination();
	}

	@Override
	public void render(float partialTicks, WorldClient world, Minecraft mc) {
		if(!(world.provider instanceof WorldProviderOrbit)) return;
		SkyTargets.beginFrame();

		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CelestialBody body = frame.getBody();
		OrbitalStation station = OrbitalStation.clientStation;
		if(body == null || station == null || station.orbiting == null) return;

		SkyView.update(partialTicks);

		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_TEXTURE_2D);

		GL11.glEnable(GL11.GL_BLEND);
		RenderHelper.disableStandardItemLighting();

		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);

		// Includes the swing towards the direction of travel while leaving / in transfer / arriving
		float solarAngle = frame.getTravelSolarAngle();
		float celestialPhase = (1 - (solarAngle + 0.5F) % 1) * 2 - 1;

		float starBrightness = world.getStarBrightness(partialTicks);

		renderStars(partialTicks, world, mc, starBrightness, 1.0F, frame.getStarFieldAngle(), ORBITAL_TILT, body.getStar());

		GL11.glPushMatrix();
		{
			GL11.glRotatef(ORBITAL_TILT, 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
			GL11.glRotatef(solarAngle * 360.0F, 1.0F, 0.0F, 0.0F);

			OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

			// Sun size is already lerped between both orbits by the frame
			double sunSize = frame.getSunSize() * SolarSystem.SUN_RENDER_SCALE;
			double coronaSize = sunSize * (3 - Library.smoothstep(Math.abs(celestialPhase), 0.7, 0.8));

			GL11.glPushMatrix();
			{
				GL11.glRotated(getSunInclination(frame), 0.0, 0.0, 1.0);
				renderSun(partialTicks, world, mc, body.getStar(), null, sunSize, coronaSize, 1.0F, 1.0F, 1.0F, 0.0F, getSunInclination(frame), frame.getStarAzimuth());
			}
			GL11.glPopMatrix();

			// No atmosphere and therefore no daylight: stars and disks are always fully visible
			renderCelestials(world, mc, frame, partialTicks, Vec3.createVectorHelper(0, 0, 0), 1.0F, 1.0F);
		}
		GL11.glPopMatrix();

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_FOG);

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glDepthMask(true);
	}
}
