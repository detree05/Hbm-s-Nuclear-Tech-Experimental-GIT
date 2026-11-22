/**
 * Adapted from Astrocraft by lwhrvw (https://modrinth.com/mod/astrocraft)
 *
 * MIT License
 *
 * Copyright (c) 2021 lwhrvw
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.hbm.render.world.sky;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.SkyFrameState;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.util.AstronomyUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public class MeteorRenderer {

	private static final int TOTAL_METEORS = 100;
	private static final int SPORADIC_METEORS = 6;
	private static final int TICKS_PER_DAY = 24000;
	private static final int METEOR_SEED = "METEOR".hashCode();
	private static final double MIN_VISIBILITY = 0.0001D;
	private static final double SKY_DISTANCE = 100.0D;

	private static final List<Meteor> QUEUE = new ArrayList<Meteor>();
	private static final List<Meteor> ACTIVE = new ArrayList<Meteor>();

	private static Random rand = new Random(METEOR_SEED);
	private static int queueIndex;
	private static long lastDay = 0L;
	private static World lastWorld;

	public static void render(float starVisibility, World world, float partialTicks) {
		if(world == null || starVisibility <= MIN_VISIBILITY) return;

		SkyFrameState frame = SkyFrameState.get(world, partialTicks);
		CBT_Atmosphere atmosphere = frame.getAtmosphere();
		if(atmosphere == null || atmosphere.isEmpty()) return;

		CelestialBody body = frame.getBody();
		long worldTime = world.getTotalWorldTime();
		double yearTicks = body != null ? body.getOrbitalPeriod() * (double)AstronomyUtil.TICKS_IN_DAY : 0.0D;

		MeteorShower.update(getSunEclipticLongitude(world, partialTicks, body), worldTime, yearTicks);

		long today = (worldTime + 18000L) / TICKS_PER_DAY;
		if(world != lastWorld) {
			lastWorld = world;
			lastDay = today - 1L;
		}

		if(today != lastDay) genForNight(today);

		double time = (double)worldTime + partialTicks;
		renderMeteors(getActive(time), time, starVisibility);
	}

	private static double getSunEclipticLongitude(World world, float partialTicks, CelestialBody body) {
		if(body == null) return 0.0D;

		double siderealAngle = OrbitalMechanics.calculateSiderealAngle(world, partialTicks, body);
		double angle = Math.toRadians(-siderealAngle * 360.0D);
		double y = Math.cos(angle);
		double z = Math.sin(angle);
		double lambda = Math.toDegrees(Math.atan2(z, y));

		lambda %= 360.0D;
		if(lambda < 0.0D) lambda += 360.0D;

		return lambda;
	}

	private static void genForNight(long today) {
		lastDay = today;
		rand = new Random((long)METEOR_SEED + lastDay);
		QUEUE.clear();
		ACTIVE.clear();
		queueIndex = 0;

		for(MeteorShower shower : MeteorShower.SHOWERS) {
			if(!shower.isActive()) continue;

			double intensity = shower.getIntensity();
			long count = Math.round(intensity * 0.1D * 20.0D * ((double)TOTAL_METEORS / 100.0D));
			double[] radiant = shower.getRadiant();

			for(long i = 0L; i < count; i++) {
				QUEUE.add(genRandom(randomStartTime(), radiant));
			}
		}

		long count = Math.round((double)SPORADIC_METEORS * 0.1D * 20.0D * ((double)TOTAL_METEORS / 100.0D));
		for(long i = 0L; i < count; i++) {
			QUEUE.add(genSporadic(randomStartTime()));
		}

		sortMeteors(QUEUE);
	}

	private static List<Meteor> getActive(double time) {
		while(queueIndex < QUEUE.size()) {
			Meteor meteor = QUEUE.get(queueIndex);
			if(!meteor.isBegun(time)) break;

			ACTIVE.add(meteor);
			queueIndex++;
		}

		Iterator<Meteor> iterator = ACTIVE.iterator();
		while(iterator.hasNext()) {
			if(iterator.next().isFinished(time)) iterator.remove();
		}

		return ACTIVE;
	}

	private static void renderMeteors(List<Meteor> meteors, double time, float starVisibility) {
		if(meteors.isEmpty()) return;

		Tessellator tessellator = Tessellator.instance;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		boolean triangles = false;
		for(Meteor meteor : meteors) {
			if(meteor.hasTriangle(time)) {
				triangles = true;
				break;
			}
		}

		if(triangles) {
			tessellator.startDrawing(GL11.GL_TRIANGLES);
			for(Meteor meteor : meteors) {
				meteor.renderTriangle(tessellator, time, starVisibility);
			}
			tessellator.draw();
		}

		boolean lines = false;
		for(Meteor meteor : meteors) {
			if(meteor.hasLine(time)) {
				lines = true;
				break;
			}
		}

		if(lines) {
			tessellator.startDrawing(GL11.GL_LINES);
			for(Meteor meteor : meteors) {
				meteor.renderLine(tessellator, time, starVisibility);
			}
			tessellator.draw();
		}

		GL11.glShadeModel(GL11.GL_FLAT);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	private static Meteor genSporadic(double time) {
		return genRandom(time, randomVector3d());
	}

	private static Meteor genRandom(double time, double[] radiant) {
		double alpha = rand.nextDouble();
		double[] direction = randomVector3d();
		double[] color = randomVector3d();

		color[0] = 0.8D + 0.2D * Math.cbrt(Math.abs(color[0]));
		color[1] = 0.75D + 0.25D * Math.cbrt(Math.abs(color[1]));
		color[2] = 0.7D + 0.3D * Math.cbrt(Math.abs(color[2]));

		normalize(color);

		return new Meteor(time, alpha, radiant, direction, color);
	}

	private static double randomStartTime() {
		return TICKS_PER_DAY * (double)lastDay - 18000.0D + TICKS_PER_DAY * rand.nextDouble();
	}

	private static double[] randomVector3d() {
		return new double[] { randomSignedDouble(), randomSignedDouble(), randomSignedDouble() };
	}

	private static double randomSignedDouble() {
		return rand.nextDouble() * 2.0D - 1.0D;
	}

	private static void sortMeteors(List<Meteor> meteors) {
		Collections.sort(meteors, new Comparator<Meteor>() {
			@Override
			public int compare(Meteor first, Meteor second) {
				return first.getStart() > second.getStart() ? 1 : first.getStart() < second.getStart() ? -1 : 0;
			}
		});
	}

	private static void normalize(double[] vector) {
		double length = Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
		if(length <= 0.0D) return;

		vector[0] /= length;
		vector[1] /= length;
		vector[2] /= length;
	}

	private static class Meteor {

		private static final double START = 0.065D;
		private static final double LENGTH = 0.51D;
		private static final double WIDTH = 5.0E-6D;
		private static final double THRESHOLD = 0.99D;

		private final double start;
		private final double alpha;
		private final double radiantX;
		private final double radiantY;
		private final double radiantZ;
		private final double directionX;
		private final double directionY;
		private final double directionZ;
		private final double colorR;
		private final double colorG;
		private final double colorB;

		public Meteor(double start, double alpha, double[] radiant, double[] direction, double[] color) {
			this.start = start;
			this.alpha = alpha;
			this.radiantX = radiant[0];
			this.radiantY = radiant[1];
			this.radiantZ = radiant[2];
			this.directionX = direction[0];
			this.directionY = direction[1];
			this.directionZ = direction[2];
			this.colorR = color[0];
			this.colorG = color[1];
			this.colorB = color[2];
		}

		public double getStart() {
			return start;
		}

		public double getDuration() {
			return clamp(Math.cbrt(alpha) * 6.0D / Math.cbrt(1.0D - alpha), 0.35D, 100.0D);
		}

		public double getElapsed(double time) {
			return (time - start) / getDuration();
		}

		public boolean isBegun(double time) {
			return time >= start;
		}

		public boolean isFinished(double time) {
			return getElapsed(time) >= 1.0D;
		}

		public boolean hasLine(double time) {
			return isBegun(time) && alpha < THRESHOLD;
		}

		public boolean hasTriangle(double time) {
			return isBegun(time) && alpha >= THRESHOLD;
		}

		public double[] getPosition(double time) {
			double elapsed = getElapsed(time);
			double[] position = new double[] {
				radiantX + directionX * (elapsed * LENGTH + START),
				radiantY + directionY * (elapsed * LENGTH + START),
				radiantZ + directionZ * (elapsed * LENGTH + START)
			};

			normalize(position);
			return position;
		}

		public void renderLine(Tessellator tessellator, double time, float visibility) {
			if(!hasLine(time)) return;

			double[] end = getPosition(time);
			double alpha = this.alpha * this.alpha * (double)visibility * (double)visibility;

			tessellator.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.0F);
			tessellator.addVertex(radiantX * SKY_DISTANCE, radiantY * SKY_DISTANCE, radiantZ * SKY_DISTANCE);
			tessellator.setColorRGBA_F((float)colorR, (float)colorG, (float)colorB, (float)alpha);
			tessellator.addVertex(end[0] * SKY_DISTANCE, end[1] * SKY_DISTANCE, end[2] * SKY_DISTANCE);
		}

		public void renderTriangle(Tessellator tessellator, double time, float visibility) {
			if(!hasTriangle(time)) return;

			double[] end = getPosition(time);
			double crossX = radiantX * SKY_DISTANCE * end[2] - radiantZ * SKY_DISTANCE * end[1];
			double crossY = radiantZ * SKY_DISTANCE * end[0] - radiantX * SKY_DISTANCE * end[2];
			double crossZ = radiantX * SKY_DISTANCE * end[1] - radiantY * SKY_DISTANCE * end[0];
			double scale = WIDTH / Math.cbrt(1.0D - alpha);

			double[] end1 = new double[] { end[0] + crossX * scale, end[1] + crossY * scale, end[2] + crossZ * scale };
			double[] end2 = new double[] { end[0] - crossX * scale, end[1] - crossY * scale, end[2] - crossZ * scale };

			normalize(end1);
			normalize(end2);

			double alpha = this.alpha * this.alpha * (double)visibility * (double)visibility;

			tessellator.setColorRGBA_F(0.0F, 0.0F, 0.0F, 0.0F);
			tessellator.addVertex(radiantX * SKY_DISTANCE, radiantY * SKY_DISTANCE, radiantZ * SKY_DISTANCE);
			tessellator.setColorRGBA_F((float)colorR, (float)colorG, (float)colorB, (float)alpha);
			tessellator.addVertex(end1[0] * SKY_DISTANCE, end1[1] * SKY_DISTANCE, end1[2] * SKY_DISTANCE);
			tessellator.addVertex(end2[0] * SKY_DISTANCE, end2[1] * SKY_DISTANCE, end2[2] * SKY_DISTANCE);
		}
	}

	private static double clamp(double value, double min, double max) {
		return value < min ? min : value > max ? max : value;
	}
}
