package com.hbm.render.util;

import org.lwjgl.opengl.GL11;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;

/**
 * Draws the three chunky rectangular-section hoops in fixed orientations around The Hub. They only
 * spin about their own axes, so the texture slides along each band. The geometry is generated on
 * the CPU and is deliberately low poly to match the rest of the mod; the star rings use two quads
 * per section for a rounder look.
 *
 * Draws around the origin of the current GL matrix with +Z toward the viewer and the planet
 * axis along Y. The caller scales the body with {@code half}.
 */
@SideOnly(Side.CLIENT)
public final class HubHoopRenderer {

	public static final ResourceLocation TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/thehub_hoop.png");

	private static final int SEGMENTS = 12;
	private static final int FINE_SEGMENTS = SEGMENTS * 2;
	private static final double[] RADII = new double[] { 2.4D, 2.75D, 3.1D };
	private static final double[] ORBIT_RADII = new double[] { 2.4D, 3.4D, 4.6D };
	// Fixed tilt of each hoop in degrees: innermost 45, middle horizontal (0), outermost vertical (90)
	private static final double[] TILTS = new double[] { 45.0D, 0.0D, 90.0D };
	// Rotation axis in the planet's XZ plane, in degrees
	private static final double[] TILT_AXES = new double[] { 45.0D, 0.0D, 0.0D };
	private static final double[] SPIN_PERIODS = new double[] { 6000.0D, -9000.0D, 13000.0D };
	// Whole-hoop turning about Z, X and Y, periods this times the spin periods
	private static final double PRECESSION_PERIOD_SCALE = 0.75D;
	private static final double[][] TILT = new double[TILTS.length][];
	private static final double[] VERTEX_COS = new double[FINE_SEGMENTS + 1];
	private static final double[] VERTEX_SIN = new double[FINE_SEGMENTS + 1];

	static {
		for(int vertex = 0; vertex <= FINE_SEGMENTS; vertex++) {
			double angle = 2.0D * Math.PI * vertex / FINE_SEGMENTS;
			VERTEX_COS[vertex] = Math.cos(angle);
			VERTEX_SIN[vertex] = Math.sin(angle);
		}
		for(int hoop = 0; hoop < TILTS.length; hoop++) {
			TILT[hoop] = axisRotation(Math.toRadians(TILT_AXES[hoop]), Math.toRadians(TILTS[hoop]));
		}
	}

	// Half the band width and radial thickness, relative to the body half-extent
	private static final double WIDTH = 0.33D;
	private static final double THICKNESS = 0.03D;

	public static final float RIM_SHADE = 0.85F;
	public static final float INNER_SHADE = 0.7F;
	// Centre of the first (light bevel) row of the 8-row band
	private static final double RIM_V = 0.0625D;

	// Steps along a section in which the body's shadow falls on a lit hoop, two texels each
	private static final int SHADOW_STEPS = 16;
	// Brightness of the unlit side
	private static final double AMBIENT = 0.15D;

	// A newly built section sweeps along its arc, then its additive glow fades out
	private static final long SWEEP_MS = 1000L;
	private static final long FLASH_MS = 3000L;

	// Shared corner scratch for the hoop being built; slot FINE_SEGMENTS + 1 holds the end of a partly built section.
	private static final double[] RING = new double[(FINE_SEGMENTS + 2) * 4 * 3];

	private HubHoopRenderer() { }

	public static double extent(double half) {
		return (RADII[RADII.length - 1] + THICKNESS) * half;
	}

	public static double innerExtent(double half) {
		return (RADII[0] - THICKNESS) * half;
	}

	/**
	 * The Hub's hoops, all sections, fixed orientation (no precession).
	 *
	 * @param texture texture to bind for the bands
	 * @param half    half-extent of the body the hoops encircle
	 * @param ticks   celestial time; reduced per period before converting to angles
	 * @param alpha   vertex colour alpha, so the caller can fade the hoops with the hologram
	 */
	public static void render(ResourceLocation texture, double half, double ticks, float red, float green, float blue, float alpha) {
		render(texture, half, ticks, RADII.length * SEGMENTS, null, 1F, INNER_SHADE, RIM_SHADE, red, green, blue, alpha, 0, false);
	}

	/**
	 * @param side 0 draws every section, 1 only those on the viewer side (+Z), -1 only the far ones
	 */
	public static void render(ResourceLocation texture, double half, double ticks, int sections, long[] appeared, float outerShade, float innerShade, float rimShade, float red, float green, float blue, float alpha, int side) {
		render(texture, half, ticks, sections, appeared, outerShade, innerShade, rimShade, red, green, blue, alpha, side, true);
	}

	/**
	 * The Hub's hoops in the sky, opaque: the star lights their faces and the body casts its shadow on them.
	 *
	 * @param orbit use the wider, more separated radii seen when orbiting The Hub
	 * @param light unit vector toward the star
	 * @param color colour of a fully lit face
	 * @param haze  sky colour laid over the hoops
	 * @param veil  opacity of the haze
	 */
	public static void renderLit(double half, double ticks, boolean orbit, Vec3 light, Vec3 color, Vec3 haze, float veil) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(TEXTURE);
		boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_CULL_FACE);

		drawLit(half, ticks, orbit, light, color, 1F, false);
		if(veil > 0F) {
			GL11.glDisable(GL11.GL_TEXTURE_2D);
			drawLit(half, ticks, orbit, light, haze, veil, true);
			GL11.glEnable(GL11.GL_TEXTURE_2D);
		}

		if(cull) GL11.glEnable(GL11.GL_CULL_FACE);
	}

	// The veil repeats the same quads in a flat colour, so its depth matches the hoops exactly
	private static void drawLit(double half, double ticks, boolean orbit, Vec3 light, Vec3 color, float alpha, boolean flat) {
		double[] radii = orbit ? ORBIT_RADII : RADII;
		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();

		for(int hoop = 0; hoop < radii.length; hoop++) {
			double radius = radii[hoop] * half;
			double[] matrix = rotationMatrix(hoop, ticks, false);
			// The light in the hoop's own space, where Y is the hoop's axis
			double lightX = matrix[0] * light.xCoord + matrix[3] * light.yCoord + matrix[6] * light.zCoord;
			double lightY = matrix[1] * light.xCoord + matrix[4] * light.yCoord + matrix[7] * light.zCoord;
			double lightZ = matrix[2] * light.xCoord + matrix[5] * light.yCoord + matrix[8] * light.zCoord;

			for(int segment = 0; segment < SEGMENTS; segment++) {
				int start = segment * 2;
				double facing = VERTEX_COS[start + 1] * lightX + VERTEX_SIN[start + 1] * lightZ;

				for(int step = 0; step < SHADOW_STEPS; step++) {
					double from = (double) step / SHADOW_STEPS;
					double to = (double) (step + 1) / SHADOW_STEPS;
					double cos0 = chord(VERTEX_COS, start, from);
					double sin0 = chord(VERTEX_SIN, start, from);
					double cos1 = chord(VERTEX_COS, start, to);
					double sin1 = chord(VERTEX_SIN, start, to);
					pointSet(0, matrix, radius, THICKNESS * half, WIDTH * half, cos0, sin0);
					pointSet(4, matrix, radius, THICKNESS * half, WIDTH * half, cos1, sin1);

					double x = radius * (cos0 + cos1) * 0.5D;
					double z = radius * (sin0 + sin1) * 0.5D;
					double along = x * lightX + z * lightZ;
					boolean shadowed = along < 0.0D && x * x + z * z - along * along < half * half;

					emitLitQuad(tessellator, 0, 1, 5, 4, flat ? 1.0D : brightness(shadowed ? 0.0D : facing), color, alpha, from, to, 0.0D, 1.0D);
					emitLitQuad(tessellator, 2, 3, 7, 6, flat ? 1.0D : INNER_SHADE * brightness(shadowed ? 0.0D : -facing), color, alpha, from, to, 0.0D, 1.0D);
					emitLitQuad(tessellator, 0, 2, 6, 4, flat ? 1.0D : RIM_SHADE * brightness(shadowed ? 0.0D : lightY), color, alpha, from, to, RIM_V, RIM_V);
					emitLitQuad(tessellator, 1, 3, 7, 5, flat ? 1.0D : RIM_SHADE * brightness(shadowed ? 0.0D : -lightY), color, alpha, from, to, RIM_V, RIM_V);
				}
			}
		}

		tessellator.draw();
	}

	// Point on the straight section between two hoop vertices
	private static double chord(double[] vertices, int start, double fraction) {
		return vertices[start] * (1.0D - fraction) + vertices[start + 2] * fraction;
	}

	// Doubled so that only faces turned well away from the star darken, like the body's own terminator
	private static double brightness(double facing) {
		return MathHelper.clamp_double(facing * 2.0D, AMBIENT, 1.0D);
	}

	private static void emitLitQuad(Tessellator tessellator, int i0, int i1, int i2, int i3, double brightness, Vec3 color, float alpha, double u0, double u1, double v0, double v1) {
		emitQuad(tessellator, i0, i1, i2, i3, (float) (color.xCoord * brightness), (float) (color.yCoord * brightness), (float) (color.zCoord * brightness), alpha, u0, u1, v0, v1);
	}

	private static void render(ResourceLocation texture, double half, double ticks, int sections, long[] appeared, float outerShade, float innerShade, float rimShade, float red, float green, float blue, float alpha, int side, boolean star) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_CULL_FACE);

		long now = Minecraft.getSystemTime();
		Tessellator tessellator = Tessellator.instance;

		tessellator.startDrawingQuads();
		drawSections(tessellator, half, ticks, sections, appeared, outerShade, innerShade, rimShade, red, green, blue, alpha, now, false, side, star);
		tessellator.draw();

		if(hasFlashing(sections, appeared, now)) {
			// The glow is as bright on the shaded faces, so the near side of a hoop flashes too
			drawOverlay(half, ticks, sections, appeared, red, green, blue, alpha, now, true, side, star);
		}

		if(cull) GL11.glEnable(GL11.GL_CULL_FACE);
	}

	public static void renderVeil(double half, double ticks, int sections, long[] appeared, float red, float green, float blue, float alpha, int side) {
		drawOverlay(half, ticks, sections, appeared, red, green, blue, alpha, Minecraft.getSystemTime(), false, side, true);
	}

	private static void drawOverlay(double half, double ticks, int sections, long[] appeared, float red, float green, float blue, float alpha, long now, boolean flashingOnly, int side, boolean star) {
		GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_ENABLE_BIT);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, flashingOnly ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();
		drawSections(tessellator, half, ticks, sections, appeared, 1F, 1F, 1F, red, green, blue, alpha, now, flashingOnly, side, star);
		tessellator.draw();

		GL11.glPopAttrib();
	}

	private static void drawSections(Tessellator tessellator, double half, double ticks, int sections, long[] appeared, float outerShade, float innerShade, float rimShade, float red, float green, float blue, float alpha, long now, boolean flashingOnly, int side, boolean star) {
		double width = WIDTH * half;
		double thickness = THICKNESS * half;
		// Star rings precess and draw two quads per section; The Hub's hoops do neither
		int split = star ? 2 : 1;
		int fineStep = FINE_SEGMENTS / (SEGMENTS * split);

		for(int hoop = 0; hoop < RADII.length; hoop++) {
			int first = hoop * SEGMENTS;
			if(first >= sections) break;

			double radius = RADII[hoop] * half;
			double[] matrix = rotationMatrix(hoop, ticks, star);
			int last = Math.min(SEGMENTS, sections - first);

			// Corner sets at every sub-quad boundary, shared by the neighbouring sub-quads
			for(int vertex = 0; vertex <= last * split; vertex++) {
				int fine = vertex * fineStep;
				pointSet(fine * 4, matrix, radius, thickness, width, VERTEX_COS[fine], VERTEX_SIN[fine]);
			}

			for(int segment = 0; segment < last; segment++) {
				int index = first + segment;
				long sectionAge = age(appeared, index, now);
				if(flashingOnly && sectionAge >= FLASH_MS) continue;

				if(side != 0) {
					int start = segment * (FINE_SEGMENTS / SEGMENTS);
					int end = start + FINE_SEGMENTS / SEGMENTS;
					double viewZ = matrix[6] * radius * (VERTEX_COS[start] + VERTEX_COS[end]) + matrix[8] * radius * (VERTEX_SIN[start] + VERTEX_SIN[end]);
					if(side > 0 ? viewZ < 0.0D : viewZ >= 0.0D) continue;
				}

				double fraction = sectionAge < SWEEP_MS ? (double) sectionAge / SWEEP_MS : 1.0D;
				if(fraction < 1.0D) {
					double a = 2.0D * Math.PI * (segment + fraction) / SEGMENTS;
					pointSet((FINE_SEGMENTS + 1) * 4, matrix, radius, thickness, width, Math.cos(a), Math.sin(a));
				}

				float quadAlpha = flashingOnly ? alpha * (1F - (float) sectionAge / FLASH_MS) : alpha;

				for(int sub = 0; sub < split; sub++) {
					double from = (double) sub / split;
					if(from >= fraction) break;
					double fullEnd = (double) (sub + 1) / split;
					double to = Math.min(fullEnd, fraction);
					int startSlot = (segment * split + sub) * fineStep * 4;
					int endSlot = to >= fullEnd ? (segment * split + sub + 1) * fineStep * 4 : (FINE_SEGMENTS + 1) * 4;

					int outerTop0 = startSlot;
					int outerBottom0 = outerTop0 + 1;
					int innerTop0 = outerTop0 + 2;
					int innerBottom0 = outerTop0 + 3;
					int outerTop1 = endSlot;
					int outerBottom1 = outerTop1 + 1;
					int innerTop1 = outerTop1 + 2;
					int innerBottom1 = outerTop1 + 3;

					emitQuad(tessellator, outerTop0, outerBottom0, outerBottom1, outerTop1, red * outerShade, green * outerShade, blue * outerShade, quadAlpha, from, to, 0.0D, 1.0D);
					emitQuad(tessellator, innerTop0, innerBottom0, innerBottom1, innerTop1, red * innerShade, green * innerShade, blue * innerShade, quadAlpha, from, to, 0.0D, 1.0D);
					emitQuad(tessellator, outerTop0, innerTop0, innerTop1, outerTop1, red * rimShade, green * rimShade, blue * rimShade, quadAlpha, from, to, RIM_V, RIM_V);
					emitQuad(tessellator, outerBottom0, innerBottom0, innerBottom1, outerBottom1, red * rimShade, green * rimShade, blue * rimShade, quadAlpha, from, to, RIM_V, RIM_V);
				}
			}
		}
	}

	private static boolean hasFlashing(int sections, long[] appeared, long now) {
		if(appeared == null) return false;
		for(int i = 0; i < sections; i++) {
			if(age(appeared, i, now) < FLASH_MS) return true;
		}
		return false;
	}

	private static long age(long[] appeared, int index, long now) {
		if(appeared == null) return Long.MAX_VALUE;
		long at = appeared[index];
		return at > 0L ? now - at : Long.MAX_VALUE;
	}

	private static void pointSet(int index, double[] matrix, double radius, double thickness, double width, double cos, double sin) {
		point(index, matrix, (radius + thickness) * cos, width, (radius + thickness) * sin);
		point(index + 1, matrix, (radius + thickness) * cos, -width, (radius + thickness) * sin);
		point(index + 2, matrix, (radius - thickness) * cos, width, (radius - thickness) * sin);
		point(index + 3, matrix, (radius - thickness) * cos, -width, (radius - thickness) * sin);
	}

	private static double[] rotationMatrix(int hoop, double ticks, boolean precess) {
		double[] spin = yRotation(angle(ticks, SPIN_PERIODS[hoop]));
		if(!precess) return multiply(TILT[hoop], spin);
		return multiply(multiply(precession(hoop, ticks), TILT[hoop]), spin);
	}

	private static double[] precession(int hoop, double ticks) {
		double a = angle(ticks, SPIN_PERIODS[hoop] * PRECESSION_PERIOD_SCALE);
		if(hoop == 0) return axisRotation(Math.PI / 2, a);
		if(hoop == 1) return axisRotation(0, a);
		return yRotation(a);
	}

	// Full turns as radians, reduced before the conversion so huge tick counts keep their precision
	private static double angle(double ticks, double period) {
		return 2.0D * Math.PI * (ticks % period) / period;
	}

	private static void point(int index, double[] matrix, double x, double y, double z) {
		int base = index * 3;
		RING[base] = matrix[0] * x + matrix[1] * y + matrix[2] * z;
		RING[base + 1] = matrix[3] * x + matrix[4] * y + matrix[5] * z;
		RING[base + 2] = matrix[6] * x + matrix[7] * y + matrix[8] * z;
	}

	private static double[] yRotation(double angle) {
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		return new double[] {
			cos, 0.0D, sin,
			0.0D, 1.0D, 0.0D,
			-sin, 0.0D, cos
		};
	}

	// Rotation about the horizontal unit axis (cos(axisAngle), 0, sin(axisAngle))
	private static double[] axisRotation(double axisAngle, double angle) {
		double kx = Math.cos(axisAngle);
		double kz = Math.sin(axisAngle);
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		double oneMinusCos = 1.0D - cos;
		return new double[] {
			cos + kx * kx * oneMinusCos, -kz * sin, kx * kz * oneMinusCos,
			kz * sin, cos, -kx * sin,
			kx * kz * oneMinusCos, kx * sin, cos + kz * kz * oneMinusCos
		};
	}

	private static double[] multiply(double[] a, double[] b) {
		double[] result = new double[9];
		for(int row = 0; row < 3; row++) {
			for(int column = 0; column < 3; column++) {
				result[row * 3 + column] = a[row * 3] * b[column] + a[row * 3 + 1] * b[3 + column] + a[row * 3 + 2] * b[6 + column];
			}
		}
		return result;
	}

	private static void emitQuad(Tessellator tessellator, int i0, int i1, int i2, int i3, float red, float green, float blue, float alpha, double u0, double u1, double v0, double v1) {
		tessellator.setColorRGBA_F(red, green, blue, alpha);
		addVertex(tessellator, i0, u0, v0);
		addVertex(tessellator, i1, u0, v1);
		addVertex(tessellator, i2, u1, v1);
		addVertex(tessellator, i3, u1, v0);
	}

	private static void addVertex(Tessellator tessellator, int index, double u, double v) {
		int base = index * 3;
		tessellator.addVertexWithUV(RING[base], RING[base + 1], RING[base + 2], u, v);
	}
}
