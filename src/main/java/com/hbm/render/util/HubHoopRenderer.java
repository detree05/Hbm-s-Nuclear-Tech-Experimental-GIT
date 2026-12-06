package com.hbm.render.util;

import org.lwjgl.opengl.GL11;

import com.hbm.lib.RefStrings;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

/**
 * Draws the three chunky rectangular-section hoops in fixed orientations around The Hub. They only
 * spin about their own axes, so the texture slides along each band. The geometry is generated on
 * the CPU and is deliberately low poly to match the rest of the mod.
 *
 * <p>Draws around the origin of the current GL matrix with +Z toward the viewer and the planet
 * axis along Y. The caller scales the body with {@code half}.</p>
 */
@SideOnly(Side.CLIENT)
public final class HubHoopRenderer {

	public static final ResourceLocation TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/misc/space/thehub_hoop.png");

	private static final int SEGMENTS = 12;
	private static final double[] RADII = new double[] { 2.4D, 2.75D, 3.1D };
	private static final double[] ORBIT_RADII = new double[] { 2.4D, 3.4D, 4.6D };
	// Fixed tilt of each hoop in degrees: innermost 45, middle horizontal (0), outermost vertical (90)
	private static final double[] TILTS = new double[] { 45.0D, 0.0D, 90.0D };
	// Rotation axis in the planet's XZ plane, in degrees
	private static final double[] TILT_AXES = new double[] { 45.0D, 0.0D, 0.0D };
	private static final double[] SPIN_PERIODS = new double[] { 6000.0D, -9000.0D, 13000.0D };
	private static final double[][] TILT = new double[TILTS.length][];

	static {
		for(int hoop = 0; hoop < TILTS.length; hoop++) {
			TILT[hoop] = axisRotation(Math.toRadians(TILT_AXES[hoop]), Math.toRadians(TILTS[hoop]));
		}
	}

	// Half the band width and radial thickness, relative to the body half-extent
	private static final double WIDTH = 0.33D;
	private static final double THICKNESS = 0.03D;

	private static final float RIM_SHADE = 0.85F;
	private static final float INNER_SHADE = 0.7F;
	// Centre of the first (light bevel) row of the 8-row band
	private static final double RIM_V = 0.0625D;

	// Scratch corner coordinates for the hoop being built, shared by neighbouring segments
	private static final double[] RING = new double[(SEGMENTS + 1) * 4 * 3];

	private HubHoopRenderer() { }

	public static double extent(double half) {
		return (RADII[RADII.length - 1] + THICKNESS) * half;
	}

	/**
	 * @param texture texture to bind for the bands
	 * @param half    half-extent of the body the hoops encircle
	 * @param ticks   celestial time; reduced per period before converting to angles
	 * @param orbit   use the wider, more separated radii seen when orbiting The Hub
	 * @param alpha   vertex colour alpha, so the caller can fade the hoops with the hologram
	 */
	public static void render(ResourceLocation texture, double half, double ticks, boolean orbit, float red, float green, float blue, float alpha) {
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
		boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_CULL_FACE);

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();

		double width = WIDTH * half;
		double thickness = THICKNESS * half;
		double[] radii = orbit ? ORBIT_RADII : RADII;

		for(int hoop = 0; hoop < radii.length; hoop++) {
			double radius = radii[hoop] * half;
			double[] matrix = rotationMatrix(hoop, ticks);

			// Corner sets at every vertex angle, shared by the neighbouring segments
			for(int vertex = 0; vertex <= SEGMENTS; vertex++) {
				double angle = 2.0D * Math.PI * vertex / SEGMENTS;
				double cos = Math.cos(angle);
				double sin = Math.sin(angle);
				point(vertex * 4, matrix, (radius + thickness) * cos, width, (radius + thickness) * sin);
				point(vertex * 4 + 1, matrix, (radius + thickness) * cos, -width, (radius + thickness) * sin);
				point(vertex * 4 + 2, matrix, (radius - thickness) * cos, width, (radius - thickness) * sin);
				point(vertex * 4 + 3, matrix, (radius - thickness) * cos, -width, (radius - thickness) * sin);
			}

			for(int segment = 0; segment < SEGMENTS; segment++) {
				int outerTop0 = segment * 4;
				int outerBottom0 = outerTop0 + 1;
				int innerTop0 = outerTop0 + 2;
				int innerBottom0 = outerTop0 + 3;
				int outerTop1 = (segment + 1) * 4;
				int outerBottom1 = outerTop1 + 1;
				int innerTop1 = outerTop1 + 2;
				int innerBottom1 = outerTop1 + 3;

				emitQuad(tessellator, outerTop0, outerBottom0, outerBottom1, outerTop1, red, green, blue, alpha, 0.0D, 1.0D);
				emitQuad(tessellator, innerTop0, innerBottom0, innerBottom1, innerTop1, red * INNER_SHADE, green * INNER_SHADE, blue * INNER_SHADE, alpha, 0.0D, 1.0D);
				emitQuad(tessellator, outerTop0, innerTop0, innerTop1, outerTop1, red * RIM_SHADE, green * RIM_SHADE, blue * RIM_SHADE, alpha, RIM_V, RIM_V);
				emitQuad(tessellator, outerBottom0, innerBottom0, innerBottom1, outerBottom1, red * RIM_SHADE, green * RIM_SHADE, blue * RIM_SHADE, alpha, RIM_V, RIM_V);
			}
		}

		tessellator.draw();
		if(cull) GL11.glEnable(GL11.GL_CULL_FACE);
	}

	private static double[] rotationMatrix(int hoop, double ticks) {
		return multiply(TILT[hoop], yRotation(angle(ticks, SPIN_PERIODS[hoop])));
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

	private static void emitQuad(Tessellator tessellator, int i0, int i1, int i2, int i3, float red, float green, float blue, float alpha, double v0, double v1) {
		tessellator.setColorRGBA_F(red, green, blue, alpha);
		addVertex(tessellator, i0, 0.0D, v0);
		addVertex(tessellator, i1, 0.0D, v1);
		addVertex(tessellator, i2, 1.0D, v1);
		addVertex(tessellator, i3, 1.0D, v0);
	}

	private static void addVertex(Tessellator tessellator, int index, double u, double v) {
		int base = index * 3;
		tessellator.addVertexWithUV(RING[base], RING[base + 1], RING[base + 2], u, v);
	}
}
