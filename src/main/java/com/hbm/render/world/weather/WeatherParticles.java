package com.hbm.render.world.weather;

import org.lwjgl.opengl.GL11;

import com.hbm.config.ClientConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.WorldProviderCelestial;
import com.hbm.dim.trait.CBT_Atmosphere;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EntitySmokeFX;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;

@SideOnly(Side.CLIENT)
public class WeatherParticles {

	public static final WeatherParticles INSTANCE = new WeatherParticles();

	static final int CAPACITY = 10000;

	/**
	 * Installed as the provider's weather renderer so vanilla does not draw rain/snow columns.
	 * The particles themselves are drawn in onRenderWorldLast.
	 */
	public static final IRenderHandler RENDER_HANDLER = new IRenderHandler() {

		@Override
		public void render(float partialTicks, WorldClient world, Minecraft mc) {
		}
	};

	static final WeatherFX[] FX = WeatherFX.values();

	private final double[] x = new double[CAPACITY];
	private final double[] y = new double[CAPACITY];
	private final double[] z = new double[CAPACITY];
	private final double[] prevX = new double[CAPACITY];
	private final double[] prevY = new double[CAPACITY];
	private final double[] prevZ = new double[CAPACITY];

	private final float[] vx = new float[CAPACITY];
	private final float[] vy = new float[CAPACITY];
	private final float[] vz = new float[CAPACITY];
	private final float[] size = new float[CAPACITY];
	private final float[] prevSize = new float[CAPACITY];
	private final float[] r = new float[CAPACITY];
	private final float[] g = new float[CAPACITY];
	private final float[] b = new float[CAPACITY];
	private final float[] roll = new float[CAPACITY];
	private final float[] prevRoll = new float[CAPACITY];
	private final float[] spin = new float[CAPACITY];

	private final int[] age = new int[CAPACITY];
	private final int[] brightness = new int[CAPACITY];
	private final int[] sprite = new int[CAPACITY];
	private final byte[] kind = new byte[CAPACITY];
	private final boolean[] squashing = new boolean[CAPACITY];
	private final byte[] walls = new byte[CAPACITY];

	private int count;

	private final WeatherSpawner spawner = new WeatherSpawner();

	// distance fog of snowfall and dust storms, read by the fog and sky colour hooks
	public final WeatherFog fog = new WeatherFog();

	private double windTime; // per-tick time used by the gust function
	private double windCos; // cosine of the current wind direction
	private double windSin; // sine of the current wind direction
	private double windBase; // height where the wind starts
	private double windStrength; // pressure-based wind strength

	double windX; // X wind from the last wind call
	double windZ; // Z wind from the last wind call

	private WeatherParticles() { }

	int count() {
		return count;
	}

	public static boolean isActive(World world) {
		return ClientConfig.WEATHER_PARTICLES.get() && world.provider.getWeatherRenderer() == RENDER_HANDLER;
	}

	public static Vec3 getForeignRainColor(World world) {
		if(!(world.provider instanceof WorldProviderCelestial)) return null;
		WorldProviderCelestial provider = (WorldProviderCelestial) world.provider;
		return provider.hasForeignRainLiquid() ? provider.getWeatherColor() : null;
	}

	static int radius() {
		return MathHelper.clamp_int(ClientConfig.WEATHER_PARTICLE_DISTANCE.get(), 4, 64);
	}

	static int surfaceRange() {
		return MathHelper.clamp_int(ClientConfig.WEATHER_SURFACE_RANGE.get(), 16, 128);
	}

	void add(WeatherFX fx, double x, double y, double z, float vx, float vy, float vz, int sprite, float r, float g, float b, float spin, float roll) {
		if(count >= CAPACITY) return;

		int i = count++;
		this.x[i] = this.prevX[i] = x;
		this.y[i] = this.prevY[i] = y;
		this.z[i] = this.prevZ[i] = z;
		this.vx[i] = vx;
		this.vy[i] = vy;
		this.vz[i] = vz;
		this.size[i] = this.prevSize[i] = fx.size;
		this.r[i] = r;
		this.g[i] = g;
		this.b[i] = b;
		this.roll[i] = this.prevRoll[i] = roll;
		this.spin[i] = spin;
		this.sprite[i] = sprite;
		this.kind[i] = (byte) fx.ordinal();
		this.age[i] = 0;
		this.squashing[i] = false;
		this.walls[i] = 0;
	}

	private void remove(int i) {
		int last = --count;

		if(i != last) {
			x[i] = x[last];
			y[i] = y[last];
			z[i] = z[last];
			prevX[i] = prevX[last];
			prevY[i] = prevY[last];
			prevZ[i] = prevZ[last];
			vx[i] = vx[last];
			vy[i] = vy[last];
			vz[i] = vz[last];
			size[i] = size[last];
			prevSize[i] = prevSize[last];
			r[i] = r[last];
			g[i] = g[last];
			b[i] = b[last];
			roll[i] = roll[last];
			prevRoll[i] = prevRoll[last];
			spin[i] = spin[last];
			age[i] = age[last];
			brightness[i] = brightness[last];
			sprite[i] = sprite[last];
			kind[i] = kind[last];
			squashing[i] = squashing[last];
			walls[i] = walls[last];
		}
	}

	private void clear() {
		count = 0;
		fog.reset();
	}

	private void updateWind(World world) {
		long time = world.getTotalWorldTime();
		windTime = time * 0.1D;
		double angle = time * (Math.PI * 2D / 24000D);
		windCos = Math.cos(angle);
		windSin = Math.sin(angle);
		windBase = world.provider.getHorizon() - 13D;
		windStrength = 1D;
		CelestialBody body = CelestialRegistry.getBody(world);
		if(body != null) {
			CBT_Atmosphere atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
			windStrength = MathHelper.clamp_double(atmosphere != null ? atmosphere.getPressure() : 0D, 0.5D, 2D);
		}
	}

	private double gust(double p) {
		return -(Math.sin(p * 0.15D + windTime) * Math.sin(p * 0.075D + windTime * 0.5D) * 0.03D + 0.03D);
	}

	void wind(double x, double y, double z) {
		double gustX = gust(x);
		double gustZ = gust(z);
		double scale = MathHelper.clamp_double((y - windBase) / 40D, 0D, 1D) * windStrength;
		windX = (gustX * windCos - gustZ * windSin) * scale;
		windZ = (gustX * windSin + gustZ * windCos) * scale;
	}

	@SubscribeEvent
	public void clientTick(TickEvent.ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;

		Minecraft mc = Minecraft.getMinecraft();
		World world = mc.theWorld;

		if(world == null) return;

		IRenderHandler current = world.provider.getWeatherRenderer();

		if(ClientConfig.WEATHER_PARTICLES.get()) {
			if(current == null) {
				world.provider.setWeatherRenderer(RENDER_HANDLER);
			}
		} else if(current == RENDER_HANDLER) {
			world.provider.setWeatherRenderer(null);
		}

		if(mc.isGamePaused()) return;

		if(!isActive(world)) {
			clear();
			return;
		}

		EntityLivingBase camera = mc.renderViewEntity;
		if(camera == null) return;

		updateWind(world);

		spawner.tick(world, camera, this);
		fog.tick(world, camera, spawner);

		double radius = radius();
		double maxDistanceSq = (radius + 0.5D) * (radius + 0.5D);
		double surfaceDistanceSq = (surfaceRange() + 0.5D) * (surfaceRange() + 0.5D);
		float thunder = world.getWeightedThunderStrength(1F);

		for(int i = count - 1; i >= 0; i--) {
			prevX[i] = x[i];
			prevY[i] = y[i];
			prevZ[i] = z[i];
			prevSize[i] = size[i];
			prevRoll[i] = roll[i];
			age[i]++;

			WeatherFX fx = FX[kind[i]];

			if(fx.lifetime > 0 && age[i] >= fx.lifetime) {
				remove(i);
				continue;
			}

			if(squashing[i]) {
				size[i] -= fx.fallSpeed;
				if(size[i] <= 0F) remove(i);
				continue;
			}

			float multiplier = fx.windMultiplier(thunder);
			wind(x[i], y[i], z[i]);
			vx[i] = (float) ((vx[i] + windX * multiplier) * 0.98D);
			vz[i] = (float) ((vz[i] + windZ * multiplier) * 0.98D);

			if(fx.bounce > 0F) {
				vy[i] = (vy[i] - 0.04F * fx.fallSpeed) * 0.98F;
			}

			float speed = (float) Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]);

			x[i] += vx[i];
			y[i] += vy[i];
			z[i] += vz[i];

			roll[i] += spin[i] * speed;

			int bx = MathHelper.floor_double(x[i]);
			int bz = MathHelper.floor_double(z[i]);
			int height = world.getPrecipitationHeight(bx, bz);

			if(y[i] <= height) {
				if(prevY[i] >= height) {
					Block hit = world.getBlock(bx, height - 1, bz);

					if(fx.column == WeatherFX.Column.RAIN && hit.getMaterial() == Material.lava) {
						mc.effectRenderer.addEffect(new EntitySmokeFX(world, x[i], height + 0.1D, z[i], 0D, 0D, 0D));

						if(world.rand.nextInt(16) == 0) {
							world.playSound(x[i], height, z[i], "random.fizz", 0.3F, 2.6F + (world.rand.nextFloat() - world.rand.nextFloat()) * 0.8F, false);
						}

						remove(i);
						continue;
					}

					if(fx.bounce > 0F && !hit.getMaterial().isLiquid()) {
						y[i] = height;
						vy[i] += fx.bounce * speed * 6F;
					} else {
						y[i] = height;
						vx[i] = 0F;
						vy[i] = 0F;
						vz[i] = 0F;
						squashing[i] = true;
					}
				} else {
					if(fx.bounce > 0F) {
						int prevBX = MathHelper.floor_double(prevX[i]);
						int prevBZ = MathHelper.floor_double(prevZ[i]);
						boolean wallX = bx != prevBX && world.getPrecipitationHeight(bx, prevBZ) > prevY[i];
						boolean wallZ = bz != prevBZ && world.getPrecipitationHeight(prevBX, bz) > prevY[i];

						if(!wallX && !wallZ) {
							wallX = bx != prevBX;
							wallZ = bz != prevBZ;
						}

						float impulse = fx.bounce * speed * 6F;

						if(wallX) {
							x[i] = prevX[i];
							vx[i] += vx[i] > 0F ? -impulse : impulse;
						}

						if(wallZ) {
							z[i] = prevZ[i];
							vz[i] += vz[i] > 0F ? -impulse : impulse;
						}

						vy[i] += 0.5F * impulse;

						int columnX = MathHelper.floor_double(x[i]);
						int columnZ = MathHelper.floor_double(z[i]);
						int surface = world.getPrecipitationHeight(columnX, columnZ);

						if(y[i] < surface) {
							y[i] = surface;
						}

						if(++walls[i] > 3) {
							vx[i] = 0F;
							vy[i] = 0F;
							vz[i] = 0F;
							squashing[i] = true;
						}
					} else {
						remove(i);
						continue;
					}
				}
			}

			double dx = x[i] - camera.posX;
			double dy = y[i] - camera.posY;
			double dz = z[i] - camera.posZ;

			double limitSq = fx.spawn == WeatherFX.Spawn.SURFACE ? surfaceDistanceSq : maxDistanceSq;

			if(dx * dx + dy * dy + dz * dz > limitSq) {
				remove(i);
				continue;
			}

			brightness[i] = world.getLightBrightnessForSkyBlocks(MathHelper.floor_double(x[i]), MathHelper.floor_double(y[i]), MathHelper.floor_double(z[i]), 0);
		}
	}

	@SubscribeEvent
	public void onWorldLoad(WorldEvent.Load event) {
		if(!event.world.isRemote) return;
		clear();
		spawner.reset();
	}

	@SubscribeEvent
	public void onRenderWorldLast(RenderWorldLastEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		World world = mc.theWorld;
		ResourceLocation texture = WeatherAtlas.INSTANCE.getTexture();

		if(count == 0 || world == null || texture == null) return;

		EntityLivingBase camera = mc.renderViewEntity;
		if(camera == null) return;

		float partialTicks = event.partialTicks;
		double cameraX = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partialTicks;
		double cameraY = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partialTicks;
		double cameraZ = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partialTicks;
		double velocityX = camera.posX - camera.lastTickPosX;
		double velocityY = camera.posY - camera.lastTickPosY;
		double velocityZ = camera.posZ - camera.lastTickPosZ;

		double radius = radius();
		double surfaceRange = surfaceRange();
		float rainStrength = world.getRainStrength(partialTicks);

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);

		mc.entityRenderer.enableLightmap(partialTicks);

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glAlphaFunc(GL11.GL_GREATER, 0.003F);
		GL11.glEnable(GL11.GL_FOG);
		mc.getTextureManager().bindTexture(texture);

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();

		for(int i = 0; i < count; i++) {
			double px = prevX[i] + (x[i] - prevX[i]) * partialTicks;
			double py = prevY[i] + (y[i] - prevY[i]) * partialTicks;
			double pz = prevZ[i] + (z[i] - prevZ[i]) * partialTicks;
			float s = prevSize[i] + (size[i] - prevSize[i]) * partialTicks;

			if(s <= 0F) continue;

			WeatherFX fx = FX[kind[i]];

			double distX = px - cameraX;
			double distY = py - cameraY;
			double distZ = pz - cameraZ;
			double distance = Math.sqrt(distX * distX + distY * distY + distZ * distZ);
			double horizontal = Math.sqrt(distX * distX + distZ * distZ);

			s *= 1F + fx.distanceScaling * (float) distance;

			double topLeftX;
			double topLeftY;
			double topLeftZ;
			double topRightX;
			double topRightY;
			double topRightZ;
			double bottomRightX;
			double bottomRightY;
			double bottomRightZ;
			double bottomLeftX;
			double bottomLeftY;
			double bottomLeftZ;

			if(fx.shape == WeatherFX.Shape.FACING) {
				float angle = prevRoll[i] + (roll[i] - prevRoll[i]) * partialTicks;
				double cos = MathHelper.cos(angle);
				double sin = MathHelper.sin(angle);

				double sideX = ActiveRenderInfo.rotationX;
				double sideZ = ActiveRenderInfo.rotationZ;
				double upX = ActiveRenderInfo.rotationYZ;
				double upY = ActiveRenderInfo.rotationXZ;
				double upZ = ActiveRenderInfo.rotationXY;

				double rightX = sideX * cos + upX * sin;
				double rightY = upY * sin;
				double rightZ = sideZ * cos + upZ * sin;
				double topX = upX * cos - sideX * sin;
				double topY = upY * cos;
				double topZ = upZ * cos - sideZ * sin;

				double half = s / 2D;

				double rightHalfX = rightX * half;
				double rightHalfY = rightY * half;
				double rightHalfZ = rightZ * half;
				double upHalfX = topX * half;
				double upHalfY = topY * half;
				double upHalfZ = topZ * half;

				topLeftX = px + rightHalfX + upHalfX;
				topLeftY = py + rightHalfY + upHalfY;
				topLeftZ = pz + rightHalfZ + upHalfZ;
				topRightX = px - rightHalfX + upHalfX;
				topRightY = py - rightHalfY + upHalfY;
				topRightZ = pz - rightHalfZ + upHalfZ;
				bottomRightX = px - rightHalfX - upHalfX;
				bottomRightY = py - rightHalfY - upHalfY;
				bottomRightZ = pz - rightHalfZ - upHalfZ;
				bottomLeftX = px + rightHalfX - upHalfX;
				bottomLeftY = py + rightHalfY - upHalfY;
				bottomLeftZ = pz + rightHalfZ - upHalfZ;
			} else if(fx.shape == WeatherFX.Shape.HORIZONTAL) {
				double half = s / 2D;
				double cos = MathHelper.cos(roll[i]) * half;
				double sin = MathHelper.sin(roll[i]) * half;

				topLeftX = px + cos - sin;
				topLeftY = py;
				topLeftZ = pz + sin + cos;
				topRightX = px - cos - sin;
				topRightY = py;
				topRightZ = pz - sin + cos;
				bottomRightX = px - cos + sin;
				bottomRightY = py;
				bottomRightZ = pz - sin - cos;
				bottomLeftX = px + cos + sin;
				bottomLeftY = py;
				bottomLeftZ = pz + sin - cos;
			} else if(fx.shape == WeatherFX.Shape.VERTICAL) {
				double half = s / 2D;

				if(horizontal < 1.0E-4D) continue;

				double rightX = distZ / horizontal * half;
				double rightZ = -distX / horizontal * half;

				topLeftX = px + rightX;
				topLeftY = py + half;
				topLeftZ = pz + rightZ;
				topRightX = px - rightX;
				topRightY = py + half;
				topRightZ = pz - rightZ;
				bottomRightX = px - rightX;
				bottomRightY = py - half;
				bottomRightZ = pz - rightZ;
				bottomLeftX = px + rightX;
				bottomLeftY = py - half;
				bottomLeftZ = pz + rightZ;
			} else {
				double axisX = vx[i] - velocityX;
				double axisY = vy[i] - velocityY;
				double axisZ = vz[i] - velocityZ;
				double axisLengthSq = axisX * axisX + axisY * axisY + axisZ * axisZ;
				double axisLength = Math.sqrt(axisLengthSq);

				if(axisLength < 1.0E-4D) {
					axisX = 0D;
					axisY = -1D;
					axisZ = 0D;
					axisLength = 1D;
				}

				axisX /= axisLength;
				axisY /= axisLength;
				axisZ /= axisLength;

				double stretch = MathHelper.clamp_double(axisLengthSq, 0.25D, 1D);

				double toCameraX = cameraX - px;
				double toCameraY = cameraY - py;
				double toCameraZ = cameraZ - pz;

				double rightX = axisY * toCameraZ - axisZ * toCameraY;
				double rightY = axisZ * toCameraX - axisX * toCameraZ;
				double rightZ = axisX * toCameraY - axisY * toCameraX;
				double rightLength = Math.sqrt(rightX * rightX + rightY * rightY + rightZ * rightZ);

				if(rightLength < 1.0E-6D) continue;

				rightX /= rightLength;
				rightY /= rightLength;
				rightZ /= rightLength;

				double halfWidth = s * 0.5D;
				double halfHeight = s * stretch * 0.5D;

				double rightHalfX = rightX * halfWidth;
				double rightHalfY = rightY * halfWidth;
				double rightHalfZ = rightZ * halfWidth;
				double upHalfX = axisX * halfHeight;
				double upHalfY = axisY * halfHeight;
				double upHalfZ = axisZ * halfHeight;

				topLeftX = px - rightHalfX + upHalfX;
				topLeftY = py - rightHalfY + upHalfY;
				topLeftZ = pz - rightHalfZ + upHalfZ;
				topRightX = px + rightHalfX + upHalfX;
				topRightY = py + rightHalfY + upHalfY;
				topRightZ = pz + rightHalfZ + upHalfZ;
				bottomRightX = px + rightHalfX - upHalfX;
				bottomRightY = py + rightHalfY - upHalfY;
				bottomRightZ = pz + rightHalfZ - upHalfZ;
				bottomLeftX = px - rightHalfX - upHalfX;
				bottomLeftY = py - rightHalfY - upHalfY;
				bottomLeftZ = pz - rightHalfZ - upHalfZ;
			}

			// isFog does not follow the rain strength and fades in and out over its lifetime; ash ignores the rain strength
			boolean isFog = fx.weather == WeatherFX.Weather.ALWAYS || fx.weather == WeatherFX.Weather.AFTER_RAIN;
			float alpha = fx.weather == WeatherFX.Weather.RAIN ? rainStrength : 1F;
			// New particles get age 1 in the tick they spawn (spawner.tick runs before the update loop that does age[i]++), so this starts at 0 on their first frame.
			float time = age[i] - 1 + partialTicks;

			if(isFog) {
				alpha *= Math.max(0F, Math.min(time, fx.lifetime - 1 - time)) / (fx.lifetime / 2F);
			} else {
				alpha *= Math.min(1F, time / 5F);
			}

			double range = fx.spawn == WeatherFX.Spawn.SURFACE ? surfaceRange : radius;

			if(distance > range * 2D / 3D) {
				alpha *= (float) Math.max(0D, (range - distance) / (range / 3D));
			}

			alpha *= fx.opacity;

			if(!isFog && fx.lifetime > 0) {
				alpha *= Math.min(1F, (fx.lifetime - age[i] - partialTicks) / 10F);
			}

			// flat fog vanishes when seen edge-on, upright fog when seen from above
			if(fx.shape == WeatherFX.Shape.HORIZONTAL || fx.shape == WeatherFX.Shape.VERTICAL) {
				double pitch = Math.atan2(Math.abs(distY), horizontal);

				if(fx.shape == WeatherFX.Shape.HORIZONTAL) {
					alpha *= (float) (Math.min(pitch, 0.4D) / 0.4D);
				} else {
					alpha *= (float) (1D - Math.min(pitch, Math.PI / 4D) / (Math.PI / 4D));
				}
			}

			if(alpha <= 0F) continue;

			float minU = WeatherAtlas.INSTANCE.getMinU(sprite[i]);
			float maxU = WeatherAtlas.INSTANCE.getMaxU(sprite[i]);
			float minV = WeatherAtlas.INSTANCE.getMinV(sprite[i]);
			float maxV = WeatherAtlas.INSTANCE.getMaxV(sprite[i]);

			// fog darkens while it rains
			float shade = isFog ? 0.7F + 0.2F * (1F - rainStrength) : 1F;

			tessellator.setBrightness(brightness[i]);
			tessellator.setColorRGBA_F(r[i] * shade, g[i] * shade, b[i] * shade, alpha);

			tessellator.addVertexWithUV(topLeftX - cameraX, topLeftY - cameraY, topLeftZ - cameraZ, minU, minV);
			tessellator.addVertexWithUV(topRightX - cameraX, topRightY - cameraY, topRightZ - cameraZ, maxU, minV);
			tessellator.addVertexWithUV(bottomRightX - cameraX, bottomRightY - cameraY, bottomRightZ - cameraZ, maxU, maxV);
			tessellator.addVertexWithUV(bottomLeftX - cameraX, bottomLeftY - cameraY, bottomLeftZ - cameraZ, minU, maxV);
		}

		tessellator.draw();

		GL11.glPopAttrib();
		mc.entityRenderer.disableLightmap(partialTicks);
	}
}
