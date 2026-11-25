package com.hbm.render.tileentity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.OrbitalMechanics.AstroPosition;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.lib.RefStrings;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.tileentity.machine.TileEntitySpaceTerminal;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

public class RenderSpaceTerminal extends TileEntitySpecialRenderer implements IItemRendererProvider {

	// Layout ported 1:1 from tools/space_terminal/st_holo_layout.py - keep constants and formulas identical.
	private static final double STAR_R = 0.16D;
	private static final double FIRST_GAP = 0.08D;
	private static final double LANE_GAP = 0.030D;
	private static final double MOON_GAP = 0.006D;
	private static final double SUB_GAP = 0.006D;
	private static final double MAX_R = 2.4D;
	private static final double V_MAX = 0.45D;
	private static final double MOON_SCALE = 0.4D;
	// cube half-edge relative to the layout radius, mirrors CUBE_SCALE in tools/space_terminal/st_holo_layout.py
	private static final double CUBE_SCALE = 0.8D;
	// mirrors ROCKS / ROCK_R in tools/space_terminal/st_holo_layout.py
	private static final Set<String> ROCKS = new HashSet<String>(Arrays.asList("gilly", "bop", "pol", "hale", "ovok", "priax", "tal"));
	private static final double ROCK_R = 0.0125D;
	private static final double SPREAD_MAX = 3.0D;
	private static final double E_MAX_PLANET = 0.15D;
	private static final double E_MAX_MOON = 0.12D;

	private static final double HOLO_Y = 1.25D;
	private static final double MODEL_TOP = 1.0D;
	private static final double CLEARANCE = 0.05D;

	private static final double COLUMN_BOTTOM_Y = 0.9375D;
	private static final double COLUMN_TOP_OFFSET = 0.3D;
	private static final double COLUMN_BOTTOM_R = 0.5D;
	private static final double COLUMN_TOP_R = 0.62D;

	private static final Map<String, ResourceLocation> HOLO_TEXTURES = new HashMap<String, ResourceLocation>();
	public static final ResourceLocation RING_TEXTURE = new ResourceLocation(RefStrings.MODID, "textures/models/machines/space_terminal_holo/rings.png");

	private static final Comparator<CelestialBody> BY_SEMI_MAJOR_AXIS = new Comparator<CelestialBody>() {
		@Override
		public int compare(CelestialBody a, CelestialBody b) {
			return Double.compare(a.semiMajorAxisKm, b.semiMajorAxisKm);
		}
	};

	private static final Map<CelestialBody, Holo> HOLO_ROOTS = new IdentityHashMap<CelestialBody, Holo>();

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float interp) {
		if(!(tile instanceof TileEntitySpaceTerminal)) return;

		GL11.glPushMatrix();
		GL11.glTranslated(x + 0.5D, y, z + 0.5D);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_CULL_FACE);

		// the model's console faces +Z; the core meta points from the block towards the player who placed it
		// (same mapping as TileEntityObservatory.getFacingAngle)
		switch(tile.getBlockMetadata() - BlockDummyable.offset) {
		case 2: GL11.glRotatef(180F, 0F, 1F, 0F); break;
		case 5: GL11.glRotatef(90F, 0F, 1F, 0F); break;
		case 4: GL11.glRotatef(270F, 0F, 1F, 0F); break;
		default: break;
		}

		bindTexture(ResourceManager.space_terminal_tex);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		ResourceManager.space_terminal.renderPart("Base");

		float lastBrightnessX = OpenGlHelper.lastBrightnessX;
		float lastBrightnessY = OpenGlHelper.lastBrightnessY;
		GL11.glDisable(GL11.GL_LIGHTING);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
		ResourceManager.space_terminal.renderPart("Glow");
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
		GL11.glEnable(GL11.GL_LIGHTING);

		renderHologram((TileEntitySpaceTerminal) tile, interp);

		GL11.glShadeModel(GL11.GL_FLAT);

		GL11.glPopMatrix();
	}

	private void renderHologram(TileEntitySpaceTerminal te, float interp) {
		CelestialBody body = CBT_Temperature.getBodyAt(te.getWorldObj(), te.xCoord, te.zCoord);
		CelestialBody star = body != null && !body.isStandalone() ? body.getStar() : CelestialRegistry.kerbol();
		if(star == null || star.satellites.isEmpty()) star = CelestialRegistry.kerbol();
		if(star == null) return;

		Holo holo = getHoloRoot(star);
		Node root = holo.root;

		double ticks = OrbitalMechanics.getCelestialTicks(te.getWorldObj(), interp);
		long time = te.getWorldObj().getTotalWorldTime();
		// a large modulo keeps the double math precise without a visible jump during normal play
		double t = ((time % 2_400_000L) + interp) / 20.0D;
		float flicker = (float) (0.8D + 0.08D * Math.sin(t * 7D) + 0.04D * Math.sin(t * 23D));

		float lastBrightnessX = OpenGlHelper.lastBrightnessX;
		float lastBrightnessY = OpenGlHelper.lastBrightnessY;

		AstroPosition scratch = new AstroPosition();
		computePositions(root, null, ticks, holo.v, scratch);

		Set<String> diskBodies = new HashSet<String>(PlanetaryData.getDiskBodies(te.disk));

		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		drawLightColumn(holo.holoY, flicker);
		drawOrbits(root, holo.holoY, holo.v, scratch, diskBodies);
		drawBodies(root, root, flicker, holo.holoY, diskBodies);
		drawRings(root, root, flicker, holo.holoY, diskBodies);

		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastBrightnessX, lastBrightnessY);
		GL11.glLineWidth(1F);
		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glEnable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glDepthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_TEXTURE_2D);
	}

	private void drawLightColumn(double holoY, float flicker) {
		Tessellator tess = Tessellator.instance;

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);

		tess.startDrawing(GL11.GL_TRIANGLE_STRIP);
		for(int i = 0; i <= 32; i++) {
			double a = 2D * Math.PI * i / 32D;
			double cx = Math.cos(a);
			double cz = Math.sin(a);

			tess.setColorRGBA_F(0.35F, 0.75F, 1F, 0.22F * flicker);
			tess.addVertex(cx * COLUMN_BOTTOM_R, COLUMN_BOTTOM_Y, cz * COLUMN_BOTTOM_R);
			tess.setColorRGBA_F(0.35F, 0.75F, 1F, 0F);
			tess.addVertex(cx * COLUMN_TOP_R, holoY + COLUMN_TOP_OFFSET, cz * COLUMN_TOP_R);
		}
		tess.draw();
	}

	private void drawOrbits(Node node, double holoY, double v, AstroPosition scratch, Set<String> diskBodies) {
		GL11.glDisable(GL11.GL_TEXTURE_2D);

		for(Node child : node.children) {
			if(diskBodies.contains(child.body.id)) {
				GL11.glLineWidth(child.moon ? 1.0F : 1.5F);
				GL11.glColor4f(0.35F, 0.75F, 1F, child.moon ? 0.2F : 0.35F);

				double eccentricity = dispE(child.body, child.moon);

				GL11.glBegin(GL11.GL_LINE_LOOP);
				for(int i = 0; i < 64; i++) {
					OrbitalMechanics.calculateOrbitPosition(child.body, 2D * Math.PI * i / 64D, child.lane, eccentricity, scratch);
					GL11.glVertex3d(node.x + scratch.x, holoY + node.y + scratch.z * v, node.z - scratch.y);
				}
				GL11.glEnd();
			}

			drawOrbits(child, holoY, v, scratch, diskBodies);
		}
	}

	private void drawBodies(Node node, Node root, float flicker, double holoY, Set<String> diskBodies) {
		if(node == root || diskBodies.contains(node.body.id)) {
			GL11.glPushMatrix();
			GL11.glTranslated(node.x, holoY + node.y, node.z);

			double spin = node.spin;

			if(node == root && node.body.blackHole) {
				drawBlackHole(spin, flicker);
			} else {
				GL11.glEnable(GL11.GL_TEXTURE_2D);
				GL11.glEnable(GL11.GL_CULL_FACE);
				GL11.glColor4f(1F, 1F, 1F, flicker);

				rotateBody(node.body, spin);
				double size = node.radius * CUBE_SCALE;
				GL11.glScalef((float) size, (float) size, (float) size);

				bindTexture(holoTexture(node.body.id));
				renderBodyModel(node.body);
			}

			GL11.glPopMatrix();
		}

		for(Node child : node.children) drawBodies(child, root, flicker, holoY, diskBodies);
	}

	private void drawBlackHole(double spin, float flicker) {
		double half = STAR_R * CUBE_SCALE;

		GL11.glRotatef((float) (spin % 360D), 0F, 1F, 0F);
		drawBlackHoleWireframe(half, 0.6F, 0.9F, 1F, flicker);
	}

	public static void rotateBody(CelestialBody body, double spin) {
		GL11.glRotatef((float) (spin % 360D), 0F, 1F, 0F);
		if(ROCKS.contains(body.id)) GL11.glRotatef((float) ((spin * 0.37D + 25D) % 360D), 1F, 0F, 0F);
	}

	public static void renderBodyModel(CelestialBody body) {
		if(ROCKS.contains(body.id)) ResourceManager.space_terminal_rocks.renderPart("Rock_" + body.id);
		else ResourceManager.space_terminal_holo.renderPart("Cube");
	}

	public static void drawBlackHoleWireframe(double half, float red, float green, float blue, float alpha) {
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glLineWidth(2F);
		GL11.glColor4f(red, green, blue, alpha);

		GL11.glBegin(GL11.GL_LINES);
		for(int a = -1; a <= 1; a += 2) {
			for(int b = -1; b <= 1; b += 2) {
				GL11.glVertex3d(-half, a * half, b * half);
				GL11.glVertex3d(half, a * half, b * half);

				GL11.glVertex3d(a * half, -half, b * half);
				GL11.glVertex3d(a * half, half, b * half);

				GL11.glVertex3d(a * half, b * half, -half);
				GL11.glVertex3d(a * half, b * half, half);
			}
		}
		GL11.glEnd();
	}

	public static double ringToBodyRatio(CelestialBody body) {
		double radius = bodyR(body, false);
		return ringR(body, radius) / (radius * CUBE_SCALE);
	}

	private void drawRings(Node node, Node root, float flicker, double holoY, Set<String> diskBodies) {
		if(node.ringRadius > 0D && (node == root || diskBodies.contains(node.body.id)) && !(node == root && node.body.blackHole)) {
			GL11.glPushMatrix();
			GL11.glTranslated(node.x, holoY + node.y, node.z);
			GL11.glRotatef((float) node.body.ringTilt, 1F, 0F, 0F);
			GL11.glScalef((float) node.ringRadius, (float) node.ringRadius, (float) node.ringRadius);
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glEnable(GL11.GL_CULL_FACE);
			GL11.glColor4f(1F, 1F, 1F, flicker);

			bindTexture(RING_TEXTURE);
			ResourceManager.space_terminal_holo.renderPart("Ring");

			GL11.glPopMatrix();
		}

		for(Node child : node.children) drawRings(child, root, flicker, holoY, diskBodies);
	}

	private static void computePositions(Node node, Node parent, double ticks, double v, AstroPosition scratch) {
		if(parent == null) {
			node.x = 0D;
			node.y = 0D;
			node.z = 0D;
		} else {
			OrbitalMechanics.calculateOrbitPosition(node.body, OrbitalMechanics.getMeanAnomaly(node.body, ticks), node.lane, dispE(node.body, node.moon), scratch);
			node.x = parent.x + scratch.x;
			node.y = parent.y + scratch.z * v;
			node.z = parent.z - scratch.y;
		}

		node.spin = spinAngle(node.body, ticks);

		for(Node child : node.children) computePositions(child, node, ticks, v, scratch);
	}

	private static double spinAngle(CelestialBody body, double ticks) {
		double period = body.getRotationalPeriod();
		if(period <= 0D) return 0D;
		return 360D * ticks / period;
	}

	public static ResourceLocation holoTexture(String id) {
		ResourceLocation texture = HOLO_TEXTURES.get(id);
		if(texture == null) {
			texture = new ResourceLocation(RefStrings.MODID, "textures/models/machines/space_terminal_holo/" + id + ".png");
			HOLO_TEXTURES.put(id, texture);
		}
		return texture;
	}

	private static Holo getHoloRoot(CelestialBody star) {
		Holo holo = HOLO_ROOTS.get(star);
		if(holo == null) {
			holo = buildHoloRoot(star);
			HOLO_ROOTS.put(star, holo);
		}
		return holo;
	}

	private static Holo buildHoloRoot(CelestialBody star) {
		Node root = new Node(star, STAR_R, ringR(star, STAR_R), false);

		List<CelestialBody> planets = new ArrayList<CelestialBody>(star.satellites);
		Collections.sort(planets, BY_SEMI_MAJOR_AXIS);

		for(CelestialBody planet : planets) root.children.add(layoutSystem(planet, false));

		pack(root);
		double v = verticalScale(root);
		return new Holo(root, v, holoY(root, v, new AstroPosition()));
	}

	private static Node layoutSystem(CelestialBody body, boolean moon) {
		double radius = bodyR(body, moon);
		double ringRadius = ringR(body, radius);
		Node node = new Node(body, radius, ringRadius, moon);

		double edge = Math.max(radius, ringRadius * 0.92D);
		double gap = moon ? SUB_GAP : MOON_GAP;

		List<CelestialBody> satellites = new ArrayList<CelestialBody>(body.satellites);
		Collections.sort(satellites, BY_SEMI_MAJOR_AXIS);

		for(CelestialBody satellite : satellites) {
			Node child = layoutSystem(satellite, true);
			child.lane = edge + gap + child.extent;
			node.children.add(child);
			edge = child.lane + child.extent;
		}

		node.extent = edge;
		return node;
	}

	private static void pack(Node root) {
		double lo = 0D;
		double hi = 1D;

		double reach = planetReach(root, 1D);
		if(reach <= MAX_R) {
			lo = 1D;
		} else {
			// 30-step binary search for the compression factor q, mirroring st_holo_layout.py
			for(int step = 0; step < 30; step++) {
				double mid = (lo + hi) * 0.5D;
				if(planetReach(root, mid) <= MAX_R) lo = mid; else hi = mid;
			}
			// planetReach also writes node.lane, so sample the final q once more after the search
			reach = planetReach(root, lo);
		}

		double start = STAR_R + FIRST_GAP;

		// spread out small systems, but only up to SPREAD_MAX
		if(lo >= 1D && !root.children.isEmpty() && reach < MAX_R) {
			Node last = root.children.get(root.children.size() - 1);
			double s = Math.min(SPREAD_MAX, ((MAX_R - last.extent) / (1D + dispE(last.body, false)) - start) / (last.lane - start));
			for(Node node : root.children) node.lane = start + (node.lane - start) * s;
		}
	}

	// mirrors pack() in tools/space_terminal/st_holo_layout.py - moons keep their full-extent lanes from layoutSystem
	private static double planetReach(Node root, double q) {
		double edge = STAR_R + FIRST_GAP - LANE_GAP;
		double reach = 0D;

		for(Node node : root.children) {
			double r = bodyR(node.body, false);
			double ext = r + (node.extent - r) * q;
			double lane = edge + LANE_GAP + ext;
			edge = lane + ext;
			node.lane = lane;
			reach = Math.max(reach, lane * (1D + dispE(node.body, false)) + ext);
		}

		return reach;
	}

	private static double verticalScale(Node root) {
		double h = 0D;

		for(Node child : root.children) {
			h = Math.max(h, child.lane * (1D + dispE(child.body, false)) * Math.abs(Math.sin(child.body.inclination)) + child.extent);
		}

		return h > 0D ? Math.min(1D, V_MAX / h) : 1D;
	}

	// lowest point (ecliptic z) of the displayed orbit; the ascending node does not change z
	private static double orbitMinZ(Node node, AstroPosition scratch) {
		double e = dispE(node.body, node.moon);
		double lo = 0D;

		for(int k = 0; k < 128; k++) {
			double E = 2D * Math.PI * k / 128D;
			OrbitalMechanics.calculateOrbitPosition(node.body, E - e * Math.sin(E), node.lane, e, scratch);
			lo = Math.min(lo, scratch.z);
		}

		return lo;
	}

	// how far this body (with its moons) can get below its parent's position
	private static double depthBelow(Node node, double v, AstroPosition scratch) {
		double own = Math.max(node.radius * CUBE_SCALE, node.ringRadius * Math.abs(Math.sin(Math.toRadians(node.body.ringTilt))));
		for(Node child : node.children) own = Math.max(own, depthBelow(child, v, scratch));
		return -orbitMinZ(node, scratch) * v + own;
	}

	// height of the hologram plane: HOLO_Y, raised when the system reaches below MODEL_TOP + CLEARANCE
	private static double holoY(Node root, double v, AstroPosition scratch) {
		double depth = STAR_R * CUBE_SCALE;
		for(Node child : root.children) depth = Math.max(depth, depthBelow(child, v, scratch));
		return Math.max(HOLO_Y, MODEL_TOP + CLEARANCE + depth);
	}

	private static double bodyR(CelestialBody body, boolean moon) {
		double r = Math.min(0.09D, Math.max(0.025D, 0.03D * Math.pow(body.radiusKm / 100D, 0.3D)));
		if(moon) r = Math.max(0.010D, r * MOON_SCALE);
		return ROCKS.contains(body.id) ? Math.max(ROCK_R, r) : r;
	}

	private static double ringR(CelestialBody body, double radius) {
		return body.hasRings ? Math.min(radius * body.ringSize, radius * 1.6D) : 0D;
	}

	private static double dispE(CelestialBody body, boolean moon) {
		return Math.min(body.eccentricity, moon ? E_MAX_MOON : E_MAX_PLANET);
	}

	@Override
	public Item getItemForRenderer() {
		return Item.getItemFromBlock(ModBlocks.space_terminal);
	}

	@Override
	public IItemRenderer getRenderer() {
		return new ItemRenderBase() {
			public void renderInventory() {
				GL11.glTranslated(0, 2, 0);
				GL11.glScaled(2, 2, 2);
			}
			public void renderCommon() {
				GL11.glShadeModel(GL11.GL_SMOOTH);
				bindTexture(ResourceManager.space_terminal_tex);
				ResourceManager.space_terminal.renderAll();
				GL11.glShadeModel(GL11.GL_FLAT);
			}};
	}

	private static class Holo {
		final Node root;
		final double v;
		final double holoY;

		Holo(Node root, double v, double holoY) {
			this.root = root;
			this.v = v;
			this.holoY = holoY;
		}
	}

	private static class Node {
		final CelestialBody body;
		final double radius;
		final double ringRadius;
		final boolean moon;
		final List<Node> children = new ArrayList<Node>();
		double lane;
		double extent;
		double x;
		double y;
		double z;
		double spin;

		Node(CelestialBody body, double radius, double ringRadius, boolean moon) {
			this.body = body;
			this.radius = radius;
			this.ringRadius = ringRadius;
			this.moon = moon;
		}
	}
}
