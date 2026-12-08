package com.hbm.render.world.sky;

import java.util.Random;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.SkyFrameState;
import com.hbm.lib.RefStrings;
import com.hbm.render.shader.Shader;
import com.hbm.render.shader.ShaderManager;
import com.hbm.util.AstronomyUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public class AuroraRenderer {

	private static final int TICKS_PER_DAY = 24000;
	private static final int NIGHT_OFFSET = 18000;
	private static final int FADE_TICKS = 800;

	private static final Shader AURORA_SHADER = new Shader(new ResourceLocation(RefStrings.MODID, "shaders/aurora.frag"));

	private static World cachedWorld;
	private static long cachedNight = Long.MIN_VALUE;
	private static boolean hasAurora;
	private static int startOffset;
	private static int endOffset;
	private static float strength;
	private static float shapeSeed;

	public static void render(World world, Minecraft mc, CelestialBody body, float starBrightness, float partialTicks) {
		if(body != CelestialRegistry.kerbin() || !ShaderManager.enableShaders || !AURORA_SHADER.isLoaded()) return;

		long dayTicks = AstronomyUtil.TIME_MULTIPLIER > 1 && OrbitalMechanics.clientDayTicks >= 0 ? OrbitalMechanics.clientDayTicks : world.getWorldTime();
		long night = Math.floorDiv(dayTicks + NIGHT_OFFSET, TICKS_PER_DAY);
		if(world != cachedWorld || night != cachedNight) genForNight(world, night);
		if(!hasAurora) return;

		double blockOffset = dayTicks + NIGHT_OFFSET - night * (long) TICKS_PER_DAY;
		double elapsed = blockOffset - startOffset;
		double duration = endOffset - startOffset;
		if(elapsed <= 0.0D || elapsed >= duration) return;

		double fade = Math.min(1.0D, Math.min(elapsed / FADE_TICKS, (duration - elapsed) / FADE_TICKS));
		double envelope = fade * fade * (3.0D - 2.0D * fade);

		float biomeFactor = getBiomeFactor(world, mc);
		float total = (float) (envelope * strength * biomeFactor * starBrightness * (1.0D - world.getRainStrength(partialTicks)));
		if(total < 0.002F) return;

		draw(world, partialTicks, total);
	}

	private static void genForNight(World world, long night) {
		cachedWorld = world;
		cachedNight = night;
		hasAurora = false;

		// ~1 in 5 nights
		Random rand = new Random("AURORA".hashCode() + night);
		if(rand.nextInt(5) != 0) return;

		// starts 6500..12000 ticks in, lasts 3000..10000 ticks, capped at night's end
		int start = 6500 + rand.nextInt(12000 - 6500 + 1);
		int duration = 3000 + rand.nextInt(10000 - 3000 + 1);
		int end = Math.min(start + duration, 17500);

		hasAurora = true;
		startOffset = start;
		endOffset = end;
		strength = 0.5F + rand.nextFloat() * 0.5F;
		shapeSeed = rand.nextFloat() * 100.0F;
	}

	// Sample the surrounding biomes: snowy (temperature < 0.15) 100%, hot (temperature >= 1.0) 20%, everything else 80%
	private static float getBiomeFactor(World world, Minecraft mc) {
		Entity view = mc.renderViewEntity;

		int x = MathHelper.floor_double(view.posX);
		int y = MathHelper.floor_double(view.posY);
		int z = MathHelper.floor_double(view.posZ);
		float sum = 0.0F;

		for(int dx = -1; dx <= 1; dx++) {
			for(int dz = -1; dz <= 1; dz++) {
				int bx = x + dx * 16;
				int bz = z + dz * 16;
				float temperature = world.getBiomeGenForCoords(bx, bz).getFloatTemperature(bx, y, bz);

				if(temperature < 0.15F) {
					sum += 1.0F;
				} else if(temperature >= 1.0F) {
					sum += 0.2F;
				} else {
					sum += 0.8F;
				}
			}
		}

		return sum / 9.0F;
	}

	private static void draw(World world, float partialTicks, float intensity) {
		float time = (float) (SkyFrameState.getTotalWorldTicks(world, partialTicks) % 72000D / 20D);

		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);

		AURORA_SHADER.use();
		AURORA_SHADER.setUniform1f("iTime", time);
		AURORA_SHADER.setUniform1f("intensity", intensity);
		AURORA_SHADER.setUniform1f("seed", shapeSeed);

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();

		// Four walls of a camera-centred box, wound to face inwards
		tessellator.addVertex(-100.0D, 0.0D, -100.0D);
		tessellator.addVertex(100.0D, 0.0D, -100.0D);
		tessellator.addVertex(100.0D, 100.0D, -100.0D);
		tessellator.addVertex(-100.0D, 100.0D, -100.0D);

		tessellator.addVertex(100.0D, 0.0D, 100.0D);
		tessellator.addVertex(-100.0D, 0.0D, 100.0D);
		tessellator.addVertex(-100.0D, 100.0D, 100.0D);
		tessellator.addVertex(100.0D, 100.0D, 100.0D);

		tessellator.addVertex(-100.0D, 0.0D, 100.0D);
		tessellator.addVertex(-100.0D, 0.0D, -100.0D);
		tessellator.addVertex(-100.0D, 100.0D, -100.0D);
		tessellator.addVertex(-100.0D, 100.0D, 100.0D);

		tessellator.addVertex(100.0D, 0.0D, -100.0D);
		tessellator.addVertex(100.0D, 0.0D, 100.0D);
		tessellator.addVertex(100.0D, 100.0D, 100.0D);
		tessellator.addVertex(100.0D, 100.0D, -100.0D);

		// Top
		tessellator.addVertex(-100.0D, 100.0D, -100.0D);
		tessellator.addVertex(100.0D, 100.0D, -100.0D);
		tessellator.addVertex(100.0D, 100.0D, 100.0D);
		tessellator.addVertex(-100.0D, 100.0D, 100.0D);

		tessellator.draw();

		AURORA_SHADER.stop();
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
	}
}
