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
import com.hbm.dim.SolarSystem;
import com.hbm.dim.state.StarRingsClient;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.lib.RefStrings;
import com.hbm.main.ResourceManager;
import com.hbm.render.item.ItemRenderBase;
import com.hbm.render.util.CelestialBodyIconRenderer;
import com.hbm.render.util.HubHoopRenderer;
import com.hbm.render.world.RenderCelestialSky;
import com.hbm.saveddata.StarRingsSavedData;
import com.hbm.tileentity.machine.TileEntitySpaceTerminal;
import com.hbm.util.Clock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

public class RenderSpaceTerminal extends TileEntitySpecialRenderer implements IItemRendererProvider {

	private static final Set<String> ROCKS = new HashSet<String>(Arrays.asList("gilly", "bop", "pol", "hale", "ovok", "priax", "tal"));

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

		TileEntitySpaceTerminal te = (TileEntitySpaceTerminal) tile;
		renderHologram(te, interp);

		GL11.glShadeModel(GL11.GL_FLAT);

		GL11.glPopMatrix();
	}

	private void renderHologram(TileEntitySpaceTerminal te, float interp) {
		CelestialBody body = CBT_Temperature.getBodyAt(te.getWorldObj(), te.xCoord, te.zCoord);
		CelestialBody star = body != null ? body.getStar() : CelestialRegistry.kerbol();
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
		diskBodies.add(root.body.id);
		// the body the terminal is at is always known, like in the GUI
		if(body != null && body.getStar() == star) diskBodies.add(body.id);

		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDepthMask(false);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);

		drawLightColumn(holo.holoY, flicker);
		drawOrbits(root, holo.holoY, holo.v, ticks, scratch, diskBodies);
		drawBodies(root, root, flicker, holo.holoY, diskBodies, ticks, holo.starRingHalf);

		int sections = StarRingsClient.getSections(root.body);
		if(sections > 0) {
			GL11.glPushMatrix();
			GL11.glTranslated(root.x, holo.holoY + root.y, root.z);
			HubHoopRenderer.render(holoTexture("thehub_hoop"), holo.starRingHalf, ticks, sections, StarRingsClient.getAppeared(root.body), 1F, HubHoopRenderer.INNER_SHADE, HubHoopRenderer.RIM_SHADE, 1F, 1F, 1F, flicker, 0);
			GL11.glPopMatrix();
		}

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

	/**
	 * Draws a fixed top-down map of the system for a GUI. The caller positions the origin
	 * (typically the centre of the screen) and supplies the scale in GUI pixels per layout unit;
	 * this method handles the map GL state itself.
	 */
	public static void renderSystemMap(CelestialBody star, Set<String> visibleBodies, double ticks, List<CelestialBody> route, long[] encounterTicks, List<ActiveFlight> flights, double scale) {
		if(star == null || star.satellites.isEmpty()) return;

		Holo holo = getHoloRoot(star);
		Node root = holo.root;

		boolean hasRoute = route != null && encounterTicks != null && !route.isEmpty();
		Route routeData = hasRoute ? computeRoute(root, route, encounterTicks, ticks, holo.v) : null;
		// computeRoute moves the nodes to encounter-tick positions, so every route is built before the current-tick pass below
		Route[] flightRoutes = new Route[flights.size()];
		for(int i = 0; i < flights.size(); i++) {
			ActiveFlight flight = flights.get(i);
			flightRoutes[i] = computeRoute(root, flight.route, flight.encounterTicks, ticks, holo.v);
		}
		int direction = orbitDirectionSign(root, ticks);

		AstroPosition scratch = new AstroPosition();
		computePositions(root, null, ticks, holo.v, scratch);

		float flicker = (float) (0.8D + 0.08D * Math.sin(ticks * 0.02D) + 0.04D * Math.sin(ticks * 0.07D));

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_POINT_BIT | GL11.GL_CURRENT_BIT);

		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

		drawOrbitsMap(root, scale, ticks, scratch, visibleBodies, holo.innerPeriapsis);
		if(routeData != null) drawRouteMap(routeData, direction, scale, flicker, visibleBodies, holo.innerPeriapsis);
		for(int i = 0; i < flights.size(); i++) {
			ActiveFlight flight = flights.get(i);

			flight.markerVisible = false;
			drawActiveFlightMap(flightRoutes[i], flight, direction, scale, flicker, visibleBodies, holo.innerPeriapsis);
		}
		drawBodyIcons(root, scale, visibleBodies, holo.innerPeriapsis);

		GL11.glPopAttrib();
	}

	/** Fixed sun icon size on the galaxy map; the system map's star never gets smaller than this, so Kerbol keeps its size across the zoom switch. */
	public static final double GALAXY_SUN_SIZE = 8D;

	/**
	 * Draws the galaxy map for a GUI: Kerbol in the centre, the artificial suns on their polar
	 * positions, the selected route and the artificial flights. The caller positions the origin
	 * (typically the centre of the screen) and supplies pixels per light year.
	 */
	public static void renderGalaxyMap(CelestialBody star, List<GalaxyStar> stars, String selectedKey, List<GalaxyFlight> flights, double scale, double ticks) {
		float flicker = (float) (0.8D + 0.08D * Math.sin(ticks * 0.02D) + 0.04D * Math.sin(ticks * 0.07D));

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_POINT_BIT | GL11.GL_CURRENT_BIT);

		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

		GL11.glDisable(GL11.GL_TEXTURE_2D);

		for(int i = 0; i < flights.size(); i++) {
			GalaxyFlight flight = flights.get(i);
			flight.markerVisible = false;

			GalaxyStar target = findGalaxyStar(stars, flight.starKey);
			if(target == null) continue;

			double x = target.x * scale;
			double y = target.y * scale;
			long span = flight.arrival - flight.launch;
			double progress = span > 0L ? MathHelper.clamp_double((ticks - flight.launch) / (double) span, 0D, 1D) : 1D;

			GL11.glLineWidth(1.5F);
			GL11.glColor4f(0.2F, 0.7F, 0.95F, 0.5F * flicker);
			GL11.glBegin(GL11.GL_LINES);
			GL11.glVertex2d(0D, 0D);
			GL11.glVertex2d(x, y);
			GL11.glEnd();

			double markerX = x * progress;
			double markerY = y * progress;
			GL11.glColor4f(0.55F, 1F, 1F, 0.95F * flicker);
			GL11.glBegin(GL11.GL_LINES);
			GL11.glVertex2d(0D, 0D);
			GL11.glVertex2d(markerX, markerY);
			GL11.glEnd();

			double length = Math.hypot(x, y);
			if(length > 1.0e-9D && progress > 0D) {
				flight.markerVisible = true;
				flight.markerX = markerX;
				flight.markerY = markerY;
				flight.markerDirX = x / length;
				flight.markerDirY = y / length;
			}
		}

		if(selectedKey != null && !StarRingsSavedData.KERBOL.equals(selectedKey)) {
			GalaxyStar selected = findGalaxyStar(stars, selectedKey);
			if(selected != null) {
				double x = selected.x * scale;
				double y = selected.y * scale;
				GL11.glLineWidth(1.5F);
				GL11.glColor4f(1F, 0.85F, 0.35F, 0.95F * flicker);
				GL11.glBegin(GL11.GL_LINES);
				GL11.glVertex2d(0D, 0D);
				GL11.glVertex2d(x, y);
				GL11.glEnd();
			}
		}

		for(int i = 0; i < stars.size(); i++) {
			GalaxyStar galaxyStar = stars.get(i);
			if(galaxyStar.lit || galaxyStar.sections <= 0) continue;

			double x = galaxyStar.x * scale;
			double y = galaxyStar.y * scale;

			GL11.glPushMatrix();
			GL11.glTranslated(x, y, 0D);
			GL11.glRotatef(90F, 1F, 0F, 0F);
			HubHoopRenderer.render(holoTexture("thehub_hoop"), GALAXY_SUN_SIZE * galaxyStar.size * 0.2D, ticks, galaxyStar.sections, galaxyStar.appeared,
				1F, HubHoopRenderer.INNER_SHADE, HubHoopRenderer.RIM_SHADE, 1F, 1F, 1F, 1F, 0);
			GL11.glPopMatrix();
		}

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		CelestialBodyIconRenderer.drawTerminalBodyIcon(star, -GALAXY_SUN_SIZE / 2D, -GALAXY_SUN_SIZE / 2D, GALAXY_SUN_SIZE, 1F, 1F, 1F, 1F);
		for(int i = 0; i < stars.size(); i++) {
			GalaxyStar galaxyStar = stars.get(i);
			double size = GALAXY_SUN_SIZE * galaxyStar.size;
			double x = galaxyStar.x * scale - size / 2D;
			double y = galaxyStar.y * scale - size / 2D;
			if(StarRingsSavedData.NEW_ARTIFICIAL.equals(galaxyStar.key)) {
				CelestialBodyIconRenderer.drawBodyIcon(SolarSystem.kerr, x, y, size);
			} else {
				CelestialBodyIconRenderer.drawTintedStarIcon(x, y, size, galaxyStar.tint[0], galaxyStar.tint[1], galaxyStar.tint[2]);
			}
		}

		GL11.glPopAttrib();
	}

	private static GalaxyStar findGalaxyStar(List<GalaxyStar> stars, String key) {
		for(int i = 0; i < stars.size(); i++) {
			if(stars.get(i).key.equals(key)) return stars.get(i);
		}
		return null;
	}

	/**
	 * Returns the visible body whose map icon is under the given point, or null. The point uses
	 * the same map coordinates as {@link #renderSystemMap}: origin at the map centre, before the
	 * caller's pan translation. Hidden moons are not pickable.
	 */
	public static CelestialBody pickBody(CelestialBody star, Set<String> visibleBodies, double ticks, double scale, double mapX, double mapY) {
		if(star == null || star.satellites.isEmpty() || visibleBodies == null) return null;

		Holo holo = getHoloRoot(star);
		AstroPosition scratch = new AstroPosition();
		computePositions(holo.root, null, ticks, holo.v, scratch);

		PickResult result = new PickResult();
		pickBodyAtNode(holo.root, scale, visibleBodies, mapX, mapY, result, holo.innerPeriapsis);
		return result.body;
	}

	/**
	 * Position and near-field radius of a body on the system map, in the same pixel space as
	 * {@link #renderSystemMap}: origin at the map centre, before the caller's pan translation.
	 * The radius covers the body and the orbits of its moons, for framing a zoomed view.
	 */
	public static double[] bodyMapPosition(CelestialBody star, CelestialBody body, double ticks, double scale) {
		if(star.satellites.isEmpty()) return null;

		Holo holo = getHoloRoot(star);
		Node node = findNode(holo.root, body);

		AstroPosition scratch = new AstroPosition();
		computePositions(holo.root, null, ticks, holo.v, scratch);

		return new double[] { node.x * scale, node.z * scale, Math.max(node.extent, node.radius * 3D) * scale };
	}

	/**
	 * Position of a station on the system map, as a point on the same parking orbit
	 * the route line uses. Coordinates match
	 * {@link #renderSystemMap}: map pixels, origin at the map centre, before the
	 * caller's pan translation.
	 */
	public static StationMapPos stationMapPosition(CelestialBody star, CelestialBody body, double ticks, double scale, int stationX, int stationZ) {
		if(star == null || star.satellites.isEmpty() || body == null) return null;

		Holo holo = getHoloRoot(star);
		Node node = findNode(holo.root, body);
		if(node == null) return null;

		AstroPosition scratch = new AstroPosition();
		computePositions(holo.root, null, ticks, holo.v, scratch);

		double radius = parkingRadius(node, scale, holo.innerPeriapsis);

		double angle = ticks * 0.0015D + stationX * 1.7D + stationZ * 2.3D;
		double centerX = node.x * scale;
		double centerZ = node.z * scale;

		return new StationMapPos(
				centerX + Math.cos(angle) * radius,
				centerZ + Math.sin(angle) * radius,
				centerX, centerZ, radius);
	}

	private static void pickBodyAtNode(Node node, double scale, Set<String> visibleBodies, double mapX, double mapY, PickResult result, double innerPeriapsis) {
		if(visibleBodies.contains(node.body.id)) {
			double size = mapIconSize(node, scale, innerPeriapsis);
			double radius = Math.max(size / 2D, 5D);
			double dx = node.x * scale - mapX;
			double dy = node.z * scale - mapY;
			double distSq = dx * dx + dy * dy;
			if(distSq <= radius * radius && (node.y > result.y || (node.y == result.y && distSq < result.distSq))) {
				result.distSq = distSq;
				result.y = node.y;
				result.body = node.body;
			}
		}

		for(Node child : node.children) {
			if(!isChildVisible(node, child, scale, innerPeriapsis)) continue;
			pickBodyAtNode(child, scale, visibleBodies, mapX, mapY, result, innerPeriapsis);
		}
	}

	private static void drawOrbitsMap(Node node, double scale, double ticks, AstroPosition scratch, Set<String> visibleBodies, double innerPeriapsis) {
		GL11.glDisable(GL11.GL_TEXTURE_2D);

		for(Node child : node.children) {
			if(!isChildVisible(node, child, scale, innerPeriapsis)) continue;

			if(visibleBodies.contains(child.body.id)) {
				GL11.glLineWidth(child.moon ? 1.0F : 1.5F);

				drawOrbitTrail2D(child, node.x, node.z, scale, ticks, scratch);
			}

			drawOrbitsMap(child, scale, ticks, scratch, visibleBodies, innerPeriapsis);
		}
	}

	private static Route computeRoute(Node root, List<CelestialBody> route, long[] encounterTicks, double ticks, double v) {
		AstroPosition scratch = new AstroPosition();
		int count = route.size();
		Node[] nodes = new Node[count];
		double[] absX = new double[count];
		double[] absZ = new double[count];

		for(int i = 0; i < count; i++) {
			computePositions(root, null, encounterTicks[i], v, scratch);

			Node node = findNode(root, route.get(i));
			nodes[i] = node;
			absX[i] = node.x;
			absZ[i] = node.z;
		}

		RouteLeg[] legs = new RouteLeg[Math.max(0, count - 1)];
		Node[] centers = new Node[legs.length];

		for(int i = 0; i < legs.length; i++) {
			CelestialBody from = route.get(i);
			CelestialBody to = route.get(i + 1);
			CelestialBody central = root.body;

			if(from.getPlanet() == to.getPlanet()) {
				central = from.getPlanet();
			}

			centers[i] = findNode(root, central);
		}

		// current-tick centre positions, read before the encounter-tick passes overwrite the node positions
		double[] currentX = new double[legs.length];
		double[] currentZ = new double[legs.length];
		computePositions(root, null, ticks, v, scratch);
		for(int i = 0; i < legs.length; i++) {
			currentX[i] = centers[i].x;
			currentZ[i] = centers[i].z;
		}

		for(int i = 0; i < legs.length; i++) {
			Node center = centers[i];

			double currentCenterX = currentX[i];
			double currentCenterZ = currentZ[i];

			computePositions(root, null, encounterTicks[i], v, scratch);
			double fromCenterX = center.x;
			double fromCenterZ = center.z;

			computePositions(root, null, encounterTicks[i + 1], v, scratch);
			double toCenterX = center.x;
			double toCenterZ = center.z;

			legs[i] = new RouteLeg(
					nodes[i], nodes[i + 1], center,
					currentCenterX, currentCenterZ,
					currentCenterX + absX[i] - fromCenterX,
					currentCenterZ + absZ[i] - fromCenterZ,
					currentCenterX + absX[i + 1] - toCenterX,
					currentCenterZ + absZ[i + 1] - toCenterZ);
		}

		RoutePoint[] points = new RoutePoint[count];

		for(int i = 0; i < count; i++) {
			double x = absX[i];
			double z = absZ[i];

			if(legs.length > 0) {
				RouteLeg leg = i == 0 ? legs[0] : legs[i - 1];
				x = i == 0 ? leg.fromX : leg.toX;
				z = i == 0 ? leg.fromZ : leg.toZ;
			}

			points[i] = new RoutePoint(nodes[i], x, z);
		}

		List<MoonGhost> ghosts = new ArrayList<MoonGhost>();

		if(legs.length > 0) {
			for(int i = 0; i < count; i++) {
				RoutePoint point = points[i];
				if(!point.node.moon) continue;

				RouteLeg leg = i == 0 ? legs[0] : legs[i - 1];
				if(leg.center.body != root.body) continue;

				Node parent = findNode(root, point.node.body.parent);
				if(parent == null) continue;

				computePositions(root, null, encounterTicks[i], v, scratch);
				ghosts.add(new MoonGhost(parent, point.node, parent.x, parent.z));
			}
		}

		return new Route(points, legs, ghosts.toArray(new MoonGhost[ghosts.size()]));
	}

	private static int orbitDirectionSign(Node root, double ticks) {
		Node reference = null;
		for(Node child : root.children) {
			if(!child.moon) {
				reference = child;
				break;
			}
		}
		if(reference == null) return 1;

		AstroPosition a = new AstroPosition();
		AstroPosition b = new AstroPosition();
		double eccentricity = dispE(reference.body, reference.moon);
		OrbitalMechanics.calculateOrbitPosition(reference.body, OrbitalMechanics.getMeanAnomaly(reference.body, ticks), reference.lane, eccentricity, a);
		OrbitalMechanics.calculateOrbitPosition(reference.body, OrbitalMechanics.getMeanAnomaly(reference.body, ticks + 20D), reference.lane, eccentricity, b);

		double angleA = Math.atan2(-a.y, a.x);
		double angleB = Math.atan2(-b.y, b.x);
		double delta = Math.atan2(Math.sin(angleB - angleA), Math.cos(angleB - angleA));
		return delta >= 0D ? 1 : -1;
	}

	private static void drawRouteMap(Route route, int direction, double scale, float flicker, Set<String> visibleBodies, double innerPeriapsis) {
		GL11.glDisable(GL11.GL_TEXTURE_2D);

		drawMoonGhostOrbits(route, scale, visibleBodies);

		GL11.glLineWidth(1.5F);
		GL11.glColor4f(1F, 0.85F, 0.35F, 0.95F * flicker);

		List<double[]> line = new ArrayList<double[]>();
		buildRouteLine(route, direction, scale, line, innerPeriapsis);

		drawPolyline(line);

		drawRouteGhosts(route, scale, visibleBodies, innerPeriapsis);

		GL11.glColor4f(1F, 0.85F, 0.35F, 0.95F * flicker);
		GL11.glPointSize(4F);
		GL11.glBegin(GL11.GL_POINTS);
		for(int i = 0; i < route.points.length; i++) {
			RoutePoint point = route.points[i];
			GL11.glVertex2d(point.x * scale, point.z * scale);
		}
		GL11.glEnd();
	}

	private static void drawActiveFlightMap(Route route, ActiveFlight flight, int direction, double scale, float flicker, Set<String> visibleBodies, double innerPeriapsis) {
		GL11.glDisable(GL11.GL_TEXTURE_2D);

		drawMoonGhostOrbits(route, scale, visibleBodies);

		List<double[]> line = new ArrayList<double[]>();
		buildRouteLine(route, direction, scale, line, innerPeriapsis);
		if(line.isEmpty()) return;

		drawRouteGhosts(route, scale, visibleBodies, innerPeriapsis);

		double total = polylineLength(line);
		double flownDistance = total * flight.progress;

		GL11.glLineWidth(1.5F);
		GL11.glColor4f(0.2F, 0.7F, 0.95F, 0.5F * flicker);
		drawPolyline(line);

		List<double[]> flownLine = new ArrayList<double[]>();
		double[] motion = new double[2];
		boolean hasMotion = appendFlown(line, flownDistance, flownLine, motion);
		GL11.glColor4f(0.55F, 1F, 1F, 0.95F * flicker);
		drawPolyline(flownLine);

		double[] marker = flownLine.get(flownLine.size() - 1);
		if(!hasMotion) return;

		flight.markerVisible = true;
		flight.markerX = marker[0];
		flight.markerY = marker[1];
		flight.markerDirX = motion[0];
		flight.markerDirY = motion[1];
	}

	private static void drawRouteGhosts(Route route, double scale, Set<String> visibleBodies, double innerPeriapsis) {
		for(int i = 0; i < route.moonGhosts.length; i++) {
			MoonGhost ghost = route.moonGhosts[i];
			if(!visibleBodies.contains(ghost.parent.body.id)) continue;
			drawGhost(ghost.parent, ghost.x * scale, ghost.z * scale, scale, innerPeriapsis);
		}

		for(int i = 0; i < route.points.length; i++) {
			RoutePoint point = route.points[i];
			// the star icon is drawn by the map itself
			if(point.node.body.parent == null) continue;
			drawGhost(point.node, point.x * scale, point.z * scale, scale, innerPeriapsis);
		}
	}

	private static double polylineLength(List<double[]> line) {
		double total = 0D;
		for(int i = 1; i < line.size(); i++) {
			double[] a = line.get(i - 1);
			double[] b = line.get(i);
			total += Math.hypot(b[0] - a[0], b[1] - a[1]);
		}
		return total;
	}

	private static void drawPolyline(List<double[]> line) {
		if(line.size() < 2) return;

		GL11.glBegin(GL11.GL_LINE_STRIP);
		for(int i = 0; i < line.size(); i++) {
			double[] point = line.get(i);
			GL11.glVertex2d(point[0], point[1]);
		}
		GL11.glEnd();
	}

	private static boolean appendFlown(List<double[]> line, double distance, List<double[]> out, double[] direction) {
		out.add(line.get(0));

		boolean hasDirection = false;
		double remaining = distance;
		for(int i = 1; i < line.size(); i++) {
			double[] a = line.get(i - 1);
			double[] b = line.get(i);
			double dx = b[0] - a[0];
			double dy = b[1] - a[1];
			double segment = Math.hypot(dx, dy);
			if(segment <= 1.0e-9D) continue;

			if(remaining >= segment) {
				out.add(b);
				remaining -= segment;
				direction[0] = dx / segment;
				direction[1] = dy / segment;
				hasDirection = true;
			} else {
				double t = remaining / segment;
				out.add(new double[] { a[0] + dx * t, a[1] + dy * t });
				if(t > 0D || !hasDirection) {
					direction[0] = dx / segment;
					direction[1] = dy / segment;
					hasDirection = true;
				}
				break;
			}
		}
		return hasDirection;
	}

	private static void drawGhost(Node node, double x, double y, double scale, double innerPeriapsis) {
		double size = mapIconSize(node, scale, innerPeriapsis);

		drawIconWithRing(node, size, x, y, 0.45F, true);
	}

	private static void drawIconWithRing(Node node, double size, double x, double y, float alpha, boolean silhouette) {
		boolean hasRing = node.ringRadius > 0D && !node.body.blackHole;

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		if(hasRing) drawBodyRing(node, size, x, y, true, alpha);
		// a translucent ghost gets an opaque dark silhouette under it so the route line and the back ring half do not show through
		if(silhouette) CelestialBodyIconRenderer.drawTerminalBodyIcon(node.body, x - size / 2D, y - size / 2D, size, 0.02F, 0.03F, 0.04F, 1F);
		CelestialBodyIconRenderer.drawTerminalBodyIcon(node.body, x - size / 2D, y - size / 2D, size, 1F, 1F, 1F, alpha);
		if(hasRing) drawBodyRing(node, size, x, y, false, alpha);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
	}

	private static void drawMoonGhostOrbits(Route route, double scale, Set<String> visibleBodies) {
		AstroPosition scratch = new AstroPosition();

		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glLineWidth(1.0F);

		for(int i = 0; i < route.moonGhosts.length; i++) {
			MoonGhost ghost = route.moonGhosts[i];
			if(!visibleBodies.contains(ghost.parent.body.id)) continue;
			float[] color = ghost.moon.body.color;
			GL11.glColor4f(color[0], color[1], color[2], 0.1F);
			drawOrbitLoop2D(ghost.moon, ghost.x, ghost.z, scale, scratch);
		}
	}

	private static void drawOrbitTrail2D(Node node, double originX, double originZ, double scale, double ticks, AstroPosition scratch) {
		double eccentricity = dispE(node.body, node.moon);
		double meanAnomaly = OrbitalMechanics.getMeanAnomaly(node.body, ticks);
		double arc = 2D * Math.PI * 0.25D;
		float alpha = 0.4F;
		float[] color = node.body.color;

		GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_EVAL_BIT);
		GL11.glShadeModel(GL11.GL_SMOOTH);

		GL11.glBegin(GL11.GL_LINE_STRIP);
		for(int i = 0; i <= 32; i++) {
			double t = i / (double) 32;
			GL11.glColor4f(color[0], color[1], color[2], alpha * (1F - (float) t));
			OrbitalMechanics.calculateOrbitPosition(node.body, meanAnomaly - arc * t, node.lane, eccentricity, scratch);
			GL11.glVertex2d((originX + scratch.x) * scale, (originZ - scratch.y) * scale);
		}
		GL11.glEnd();

		GL11.glPopAttrib();
	}

	private static void drawOrbitLoop2D(Node node, double originX, double originZ, double scale, AstroPosition scratch) {
		double eccentricity = dispE(node.body, node.moon);

		GL11.glBegin(GL11.GL_LINE_LOOP);
		for(int i = 0; i < 64; i++) {
			OrbitalMechanics.calculateOrbitPosition(node.body, 2D * Math.PI * i / 64D, node.lane, eccentricity, scratch);
			GL11.glVertex2d((originX + scratch.x) * scale, (originZ - scratch.y) * scale);
		}
		GL11.glEnd();
	}

	private static void buildRouteLine(Route route, int direction, double scale, List<double[]> out, double innerPeriapsis) {
		if(route.legs.length == 0) {
			appendSameBodyRoute(route, direction, scale, out, innerPeriapsis);
			return;
		}

		int lastIndex = route.legs.length - 1;
		Arc lastArc = null;

		for(int i = 0; i < route.legs.length; i++) {
			RouteLeg leg = route.legs[i];

			boolean departure = i == 0;
			boolean arrival = i == lastIndex;
			Arc arc = computeArc(leg, direction, scale, innerPeriapsis, departure, arrival);

			if(departure) appendAscent(leg, arc, direction, scale, out, innerPeriapsis);

			appendArc(out, arc, departure, arrival, direction);
			if(arrival) lastArc = arc;
		}

		appendArrival(route.legs[lastIndex], lastArc, direction, scale, out);
	}

	private static void appendSameBodyRoute(Route route, int direction, double scale, List<double[]> out, double innerPeriapsis) {
		if(route.points.length == 0) return;

		RoutePoint point = route.points[0];

		double centerX = point.x * scale;
		double centerZ = point.z * scale;
		double radius = parkingRadius(point.node, scale, innerPeriapsis);
		double iconSize = mapIconSize(point.node, scale, innerPeriapsis);

		// point away from the star so the fixed departure angle does not jump as the body orbits
		double thetaDep = (Math.abs(centerX) + Math.abs(centerZ) > 1.0e-9D) ? Math.atan2(centerZ, centerX) : 0D;

		appendAscentPoints(out, centerX, centerZ, radius, iconSize, thetaDep, direction);
		appendArrivalLoop(out, centerX, centerZ, radius, thetaDep, direction);
	}

	private static void appendAscent(RouteLeg leg, Arc arc, int direction, double scale, List<double[]> out, double innerPeriapsis) {
		double centerX;
		double centerZ;
		double thetaDep;

		if(arc.startsAtCenter) {
			centerX = arc.centerX;
			centerZ = arc.centerY;
			thetaDep = arc.startAngle;
		} else {
			centerX = leg.fromX * scale;
			centerZ = leg.fromZ * scale;
			thetaDep = arc.exitAngle;
		}

		appendAscentPoints(out, centerX, centerZ, arc.startParking, mapIconSize(leg.from, scale, innerPeriapsis), thetaDep, direction);
	}

	private static void appendAscentPoints(List<double[]> out, double centerX, double centerZ, double radius, double iconSize, double thetaDep, int direction) {
		double r0 = iconSize / 2D;
		double theta0 = Math.PI;

		// prograde sweep from theta0 to thetaDep, always at least half a turn
		double sweep = (direction * (thetaDep - theta0)) % (2D * Math.PI);
		if(sweep < 0D) sweep += 2D * Math.PI;
		if(sweep < Math.PI) sweep += 2D * Math.PI;

		int steps = 72;

		for(int i = 0; i < steps; i++) {
			double t = i / (double) (steps - 1);
			double theta = theta0 + direction * sweep * t * t;
			double r = r0 + (radius - r0) * Math.sin(t * Math.PI / 2D);
			addPoint(out, centerX + Math.cos(theta) * r, centerZ + Math.sin(theta) * r);
		}
	}

	private static void appendArrival(RouteLeg leg, Arc arc, int direction, double scale, List<double[]> out) {
		double centerX;
		double centerZ;
		double thetaArr;

		if(arc.endsAtCenter) {
			centerX = arc.centerX;
			centerZ = arc.centerY;
			thetaArr = arc.endAngle;
		} else {
			centerX = leg.toX * scale;
			centerZ = leg.toZ * scale;
			thetaArr = arc.entryAngle;
		}

		appendArrivalLoop(out, centerX, centerZ, arc.endParking, thetaArr, direction);
	}

	private static void appendArrivalLoop(List<double[]> out, double centerX, double centerZ, double radius, double thetaArr, int direction) {
		int steps = 64;

		// start one step past Q: Q itself is already the last point of the transfer arc
		for(int i = 0; i < steps; i++) {
			double theta = thetaArr + direction * 2D * Math.PI * (i + 1) / steps;
			addPoint(out, centerX + Math.cos(theta) * radius, centerZ + Math.sin(theta) * radius);
		}
	}

	private static Arc computeArc(RouteLeg leg, int direction, double scale, double innerPeriapsis, boolean departure, boolean arrival) {
		Arc arc = new Arc();

		arc.centerX = leg.centerX * scale;
		arc.centerY = leg.centerZ * scale;

		double startX = leg.fromX * scale;
		double startY = leg.fromZ * scale;
		double endX = leg.toX * scale;
		double endY = leg.toZ * scale;

		arc.startAngle = Math.atan2(startY - arc.centerY, startX - arc.centerX);
		arc.endAngle = Math.atan2(endY - arc.centerY, endX - arc.centerX);
		arc.radiusA = Math.hypot(startX - arc.centerX, startY - arc.centerY);
		arc.radiusB = Math.hypot(endX - arc.centerX, endY - arc.centerY);

		// a leg to or from the centre body starts/ends at the centre, where atan2(0, 0) is undefined;
		// start/end on that body's parking circle, half an orbit away from the other end (Hohmann)
		arc.startsAtCenter = leg.from.body == leg.center.body;
		arc.endsAtCenter = leg.to.body == leg.center.body;

		if(arc.startsAtCenter) {
			arc.radiusA = parkingRadius(leg.from, scale, innerPeriapsis);
			arc.startAngle = arc.endAngle - direction * Math.PI;
		}
		if(arc.endsAtCenter) {
			arc.radiusB = parkingRadius(leg.to, scale, innerPeriapsis);
			arc.endAngle = arc.startAngle + direction * Math.PI;
		}

		arc.sweep = direction * (arc.endAngle - arc.startAngle) % (2D * Math.PI);
		if(arc.sweep < 0D) arc.sweep += 2D * Math.PI;
		if(arc.sweep < Math.toRadians(1D)) arc.sweep = Math.toRadians(1D);
		if(arc.sweep > 2D * Math.PI) arc.sweep = 2D * Math.PI;

		arc.startParking = parkingRadius(leg.from, scale, innerPeriapsis);
		arc.endParking = parkingRadius(leg.to, scale, innerPeriapsis);
		arc.sIn = 1D;

		double[] point = new double[2];

		if(departure && !arc.startsAtCenter) {
			arc.sOut = 1D;
			for(int i = 0; i <= 96; i++) {
				double s = i / 96.0D;
				arcBasePoint(arc, s, point, direction);
				if(Math.hypot(point[0] - startX, point[1] - startY) >= 2D * arc.startParking) {
					arc.sOut = s;
					break;
				}
			}
		}

		if(arrival && !arc.endsAtCenter) {
			arc.sIn = 0D;
			for(int i = 96; i >= 0; i--) {
				double s = i / 96.0D;
				arcBasePoint(arc, s, point, direction);
				if(Math.hypot(point[0] - endX, point[1] - endY) >= 2D * arc.endParking) {
					arc.sIn = s;
					break;
				}
			}
		}

		if(arc.sIn < arc.sOut) {
			double mid = (arc.sOut + arc.sIn) / 2D;
			arc.sOut = mid;
			arc.sIn = mid;
		}

		if(departure && !arc.startsAtCenter) {
			// leave the parking circle at the tangent point so the line never cuts across the body
			arcBasePoint(arc, arc.sOut, point, direction);
			double dx = point[0] - startX;
			double dy = point[1] - startY;
			arc.exitAngle = Math.atan2(dy, dx) - direction * Math.acos(Math.min(1D, arc.startParking / Math.hypot(dx, dy)));
			arc.exitX = startX + Math.cos(arc.exitAngle) * arc.startParking;
			arc.exitY = startY + Math.sin(arc.exitAngle) * arc.startParking;
		}

		if(arrival && !arc.endsAtCenter) {
			arcBasePoint(arc, arc.sIn, point, direction);
			double dx = point[0] - endX;
			double dy = point[1] - endY;
			arc.entryAngle = Math.atan2(dy, dx) + direction * Math.acos(Math.min(1D, arc.endParking / Math.hypot(dx, dy)));
			arc.entryX = endX + Math.cos(arc.entryAngle) * arc.endParking;
			arc.entryY = endY + Math.sin(arc.entryAngle) * arc.endParking;
		}

		return arc;
	}

	private static void appendArc(List<double[]> out, Arc arc, boolean departure, boolean arrival, int direction) {
		double[] point = new double[2];

		if(departure && !arc.startsAtCenter) {
			double[] start = new double[] { arc.exitX, arc.exitY };
			double[] end = new double[2];
			arcBasePoint(arc, arc.sOut, end, direction);
			double[] startTangent = new double[] { -direction * Math.sin(arc.exitAngle), direction * Math.cos(arc.exitAngle) };
			appendBezier(out, start, startTangent, end, arcTangent(arc, arc.sOut, direction));
		}

		for(int i = 0; i <= 96; i++) {
			double s = arc.sOut + (arc.sIn - arc.sOut) * i / 96.0D;
			arcBasePoint(arc, s, point, direction);
			addPoint(out, point[0], point[1]);
		}

		if(arrival && !arc.endsAtCenter) {
			double[] start = new double[2];
			arcBasePoint(arc, arc.sIn, start, direction);
			double[] end = new double[] { arc.entryX, arc.entryY };
			double[] endTangent = new double[] { -direction * Math.sin(arc.entryAngle), direction * Math.cos(arc.entryAngle) };
			appendBezier(out, start, arcTangent(arc, arc.sIn, direction), end, endTangent);
		}
	}

	private static void appendBezier(List<double[]> out, double[] start, double[] t0, double[] end, double[] t1) {
		double h = Math.hypot(end[0] - start[0], end[1] - start[1]) / 3D;
		double p1x = start[0] + t0[0] * h;
		double p1y = start[1] + t0[1] * h;
		double p2x = end[0] - t1[0] * h;
		double p2y = end[1] - t1[1] * h;

		for(int i = 1; i <= 24; i++) {
			double t = i / 24.0D;
			double u = 1D - t;
			double x = u * u * u * start[0] + 3D * u * u * t * p1x + 3D * u * t * t * p2x + t * t * t * end[0];
			double y = u * u * u * start[1] + 3D * u * u * t * p1y + 3D * u * t * t * p2y + t * t * t * end[1];
			addPoint(out, x, y);
		}
	}

	private static double[] arcTangent(Arc arc, double s, int direction) {
		double[] a = new double[2];
		double[] b = new double[2];
		arcBasePoint(arc, s - 1.0e-3D, a, direction);
		arcBasePoint(arc, s + 1.0e-3D, b, direction);
		double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
		return new double[] { (b[0] - a[0]) / len, (b[1] - a[1]) / len };
	}

	private static void arcBasePoint(Arc arc, double s, double[] out, int direction) {
		double angle = arc.startAngle + direction * arc.sweep * s;
		double blend = (1D - Math.cos(Math.PI * s)) * 0.5D;
		double radius = arc.radiusA + (arc.radiusB - arc.radiusA) * blend;
		out[0] = arc.centerX + Math.cos(angle) * radius;
		out[1] = arc.centerY + Math.sin(angle) * radius;
	}

	private static void addPoint(List<double[]> out, double x, double y) {
		if(!out.isEmpty()) {
			double[] last = out.get(out.size() - 1);
			if(Math.abs(last[0] - x) < 1.0e-9D && Math.abs(last[1] - y) < 1.0e-9D) return;
		}
		out.add(new double[] {x, y});
	}

	private static double parkingRadius(Node node, double scale, double innerPeriapsis) {
		return Math.max(Math.min(4D, 0.64D * innerPeriapsis * scale), mapIconSize(node, scale, innerPeriapsis) * 1.1D);
	}

	private static void drawBodyIcons(Node node, double scale, Set<String> visibleBodies, double innerPeriapsis) {
		List<Node> icons = new ArrayList<Node>();
		collectBodyIcons(node, scale, visibleBodies, innerPeriapsis, icons);

		Collections.sort(icons, new Comparator<Node>() {
			@Override
			public int compare(Node a, Node b) {
				return Double.compare(a.y, b.y);
			}
		});

		for(Node icon : icons) {
			double size = mapIconSize(icon, scale, innerPeriapsis);
			drawIconWithRing(icon, size, icon.x * scale, icon.z * scale, 1F, false);
		}
	}

	private static void collectBodyIcons(Node node, double scale, Set<String> visibleBodies, double innerPeriapsis, List<Node> icons) {
		if(visibleBodies.contains(node.body.id)) icons.add(node);

		for(Node child : node.children) {
			if(!isChildVisible(node, child, scale, innerPeriapsis)) continue;
			collectBodyIcons(child, scale, visibleBodies, innerPeriapsis, icons);
		}
	}

	private static void drawBodyRing(Node node, double size, double x, double y, boolean backHalf, float alpha) {
		// same square half-extent as the sky ring, relative to the map icon
		double radius = size / 2D * node.body.ringSize * 0.8D;

		float red = node.body.ringColor[0];
		float green = node.body.ringColor[1];
		float blue = node.body.ringColor[2];

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, 0D);
		GL11.glRotated(node.body.ringTilt, 0D, 0D, 1D);
		GL11.glScaled(1D, 0.32D, 1D);

		GL11.glColor4f(red, green, blue, alpha);
		Minecraft.getMinecraft().getTextureManager().bindTexture(RenderCelestialSky.RING_TEXTURE);

		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		if(backHalf) {
			// screen-top half before rotation: the far side of the ring, behind the icon
			tess.addVertexWithUV(-radius, -radius, 0D, 0D, 0D);
			tess.addVertexWithUV(radius, -radius, 0D, 1D, 0D);
			tess.addVertexWithUV(radius, 0D, 0D, 1D, 0.5D);
			tess.addVertexWithUV(-radius, 0D, 0D, 0D, 0.5D);
		} else {
			// near half, drawn after the icon so it visibly crosses the planet
			tess.addVertexWithUV(-radius, 0D, 0D, 0D, 0.5D);
			tess.addVertexWithUV(radius, 0D, 0D, 1D, 0.5D);
			tess.addVertexWithUV(radius, radius, 0D, 1D, 1D);
			tess.addVertexWithUV(-radius, radius, 0D, 0D, 1D);
		}
		tess.draw();

		GL11.glColor4f(1F, 1F, 1F, 1F);
		GL11.glPopMatrix();
	}

	private static double mapIconSize(Node node, double scale, double innerPeriapsis) {
		// icons scale with the map; the floors shrink with the star's natural size below the fit zoom
		// the star square is 0.8x the innermost periapsis, so even its corners (x sqrt 2) stay inside the first orbit
		if(node.body.parent == null) return Math.max(0.8D * innerPeriapsis * scale, GALAXY_SUN_SIZE);
		return Math.max(Math.min(node.moon ? 2D : 3D, 0.48D * innerPeriapsis * scale), node.radius * 0.8D * scale);
	}

	// a child and its whole subtree only fit on the map when its lane clears the parent icon
	private static boolean isChildVisible(Node parent, Node child, double scale, double innerPeriapsis) {
		return child.lane * scale >= mapIconSize(parent, scale, innerPeriapsis) / 2D + mapIconSize(child, scale, innerPeriapsis);
	}

	private static Node findNode(Node node, CelestialBody body) {
		if(node.body == body) return node;
		for(int i = 0; i < node.children.size(); i++) {
			Node found = findNode(node.children.get(i), body);
			if(found != null) return found;
		}
		return null;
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
			tess.addVertex(cx * 0.5D, 0.9375D, cz * 0.5D);
			tess.setColorRGBA_F(0.35F, 0.75F, 1F, 0F);
			tess.addVertex(cx * 0.62D, holoY + 0.3D, cz * 0.62D);
		}
		tess.draw();
	}

	private void drawOrbits(Node node, double holoY, double v, double ticks, AstroPosition scratch, Set<String> diskBodies) {
		GL11.glDisable(GL11.GL_TEXTURE_2D);

		for(Node child : node.children) {
			if(diskBodies.contains(child.body.id)) {
				GL11.glLineWidth(child.moon ? 1.0F : 1.5F);

				double eccentricity = dispE(child.body, child.moon);
				double meanAnomaly = OrbitalMechanics.getMeanAnomaly(child.body, ticks);
				double arc = 2D * Math.PI * 0.25D;
				float alpha = child.moon ? 0.2F : 0.35F;

				GL11.glBegin(GL11.GL_LINE_STRIP);
				for(int i = 0; i <= 32; i++) {
					double t = i / (double) 32;
					GL11.glColor4f(0.35F, 0.75F, 1F, alpha * (1F - (float) t));
					OrbitalMechanics.calculateOrbitPosition(child.body, meanAnomaly - arc * t, child.lane, eccentricity, scratch);
					GL11.glVertex3d(node.x + scratch.x, holoY + node.y + scratch.z * v, node.z - scratch.y);
				}
				GL11.glEnd();

				GL11.glColor4f(0.35F, 0.75F, 1F, alpha);
			}

			drawOrbits(child, holoY, v, ticks, scratch, diskBodies);
		}
	}

	private void drawBodies(Node node, Node root, float flicker, double holoY, Set<String> diskBodies, double ticks, double starRingHalf) {
		if(diskBodies.contains(node.body.id)) {
			GL11.glPushMatrix();
			GL11.glTranslated(node.x, holoY + node.y, node.z);

			double spin = node.spin;

			if(node == root && node.body.blackHole) {
				drawBlackHole(spin, flicker);
			} else if(node.body.universe) {
				GL11.glRotatef((float) (spin % 360D), 0F, 1F, 0F);
				GL11.glRotatef(20F, 1F, 0F, 0F);
				drawTesseractWireframe(node.radius * 0.8D, 0.6F, 0.9F, 1F, flicker);
			} else {
				GL11.glEnable(GL11.GL_TEXTURE_2D);
				GL11.glEnable(GL11.GL_CULL_FACE);

				float[] tint = StarRingsClient.getFuelTint(node.body);
				if(tint != null) GL11.glColor4f(tint[0], tint[1], tint[2], flicker);
				else GL11.glColor4f(1F, 1F, 1F, flicker);

				rotateBody(node.body, spin);
				double size = node.radius * 0.8D;
				if(StarRingsClient.getSections(node.body) > 0) {
					size = Math.min(size, 0.95D * HubHoopRenderer.innerExtent(starRingHalf) / Math.sqrt(3D));
				}
				GL11.glScalef((float) size, (float) size, (float) size);

				bindTexture(holoTexture(node.body.id));
				renderBodyModel(node.body);
			}

			GL11.glPopMatrix();

			if("thehub".equals(node.body.id)) {
				// Own matrix so the hoops keep their own motion and are not squashed by the cube scale
				GL11.glPushMatrix();
				GL11.glTranslated(node.x, holoY + node.y, node.z);
				HubHoopRenderer.render(holoTexture("thehub_hoop"), node.radius * 0.8D, ticks, 1F, 1F, 1F, flicker);
				GL11.glPopMatrix();
			}
		}

		for(Node child : node.children) drawBodies(child, root, flicker, holoY, diskBodies, ticks, starRingHalf);
	}

	private void drawBlackHole(double spin, float flicker) {
		double half = 0.16D * 0.8D;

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

	public static void drawTesseractWireframe(double half, float red, float green, float blue, float alpha) {
		double angle = (Clock.get_ms() % 8000L) / 8000D * Math.PI * 2D;
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glLineWidth(2F);

		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		double sqrt2 = Math.sqrt(2D);
		// 0.63 is the largest projected coordinate of the unit tesseract with the viewer at w = 3, so the result fits within ±half
		double scale = half / 0.63D;

		double[][] points = new double[16][3];
		float[] alphas = new float[16];

		for(int i = 0; i < 16; i++) {
			double x = (i & 1) == 0 ? -1D : 1D;
			double y = (i & 2) == 0 ? -1D : 1D;
			double z = (i & 4) == 0 ? -1D : 1D;
			double w = (i & 8) == 0 ? -1D : 1D;

			double rx = x * cos - w * sin;
			double rw = x * sin + w * cos;
			double f = scale / (3D - rw);

			points[i][0] = rx * f;
			points[i][1] = y * f;
			points[i][2] = z * f;
			alphas[i] = (float) (alpha * (0.4D + 0.6D * (rw + sqrt2) / (2D * sqrt2)));
		}

		GL11.glBegin(GL11.GL_LINES);
		for(int a = 0; a < 16; a++) {
			for(int bit = 1; bit < 16; bit <<= 1) {
				int b = a ^ bit;
				if(b < a) continue;

				GL11.glColor4f(red, green, blue, alphas[a]);
				GL11.glVertex3d(points[a][0], points[a][1], points[a][2]);
				GL11.glColor4f(red, green, blue, alphas[b]);
				GL11.glVertex3d(points[b][0], points[b][1], points[b][2]);
			}
		}
		GL11.glEnd();
	}

	public static double ringToBodyRatio(CelestialBody body) {
		double radius = bodyR(body, false);
		return ringR(body, radius) / (radius * 0.8D);
	}

	private void drawRings(Node node, Node root, float flicker, double holoY, Set<String> diskBodies) {
		if(node.ringRadius > 0D && diskBodies.contains(node.body.id) && !(node == root && node.body.blackHole)) {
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
		Node root = new Node(star, 0.16D, ringR(star, 0.16D), false);

		List<CelestialBody> planets = new ArrayList<CelestialBody>(star.satellites);
		Collections.sort(planets, BY_SEMI_MAJOR_AXIS);

		for(CelestialBody planet : planets) root.children.add(layoutSystem(planet, false));

		pack(root);
		double innerPeriapsis = innermostPeriapsis(root);
		double starRingHalf = starRingHalf(root);
		double v = verticalScale(root);
		return new Holo(root, v, holoY(root, v, new AstroPosition()), innerPeriapsis, starRingHalf);
	}

	private static double innermostPeriapsis(Node root) {
		double periapsis = Double.MAX_VALUE;
		for(Node child : root.children) {
			periapsis = Math.min(periapsis, child.lane * (1D - dispE(child.body, false)));
		}
		return periapsis;
	}

	// Each hoop stays clear of every planet's cube at periapsis; the cube's bounding sphere is sqrt(3) times its half
	private static double starRingHalf(Node root) {
		double clearance = Double.MAX_VALUE;
		for(Node child : root.children) {
			clearance = Math.min(clearance, child.lane * (1D - dispE(child.body, false)) - Math.sqrt(3D) * 0.8D * child.radius);
		}
		return 0.95D * clearance / HubHoopRenderer.extent(1D);
	}

	private static Node layoutSystem(CelestialBody body, boolean moon) {
		double radius = bodyR(body, moon);
		double ringRadius = ringR(body, radius);
		Node node = new Node(body, radius, ringRadius, moon);

		double edge = Math.max(Math.max(radius, ringRadius * 0.92D), hoopExtent(body, radius));
		double gap = 0.006D;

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
		if(reach <= 2.4D) {
			lo = 1D;
		} else {
			// 30-step binary search for the compression factor q, mirroring st_holo_layout.py
			for(int step = 0; step < 30; step++) {
				double mid = (lo + hi) * 0.5D;
				if(planetReach(root, mid) <= 2.4D) lo = mid; else hi = mid;
			}
			// planetReach also writes node.lane, so sample the final q once more after the search
			reach = planetReach(root, lo);
		}

		double start = 0.16D + 0.08D;

		// spread out small systems, but only up to a fixed limit
		if(lo >= 1D && !root.children.isEmpty() && reach < 2.4D) {
			Node last = root.children.get(root.children.size() - 1);
			double s = Math.min(3.0D, ((2.4D - last.extent) / (1D + dispE(last.body, false)) - start) / (last.lane - start));
			for(Node node : root.children) node.lane = start + (node.lane - start) * s;
		}
	}

	// mirrors pack() in tools/space_terminal/st_holo_layout.py - moons keep their full-extent lanes from layoutSystem
	private static double planetReach(Node root, double q) {
		double edge = 0.16D + 0.08D - 0.030D;
		double reach = 0D;

		for(Node node : root.children) {
			double r = bodyR(node.body, false);
			// compression never shrinks a body below its own size, hoops included
			r = Math.max(r, hoopExtent(node.body, r));
			double ext = r + (node.extent - r) * q;
			double lane = edge + 0.030D + ext;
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

		return h > 0D ? Math.min(1D, 0.45D / h) : 1D;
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
		double own = Math.max(Math.max(node.radius * 0.8D, node.ringRadius * Math.abs(Math.sin(Math.toRadians(node.body.ringTilt)))), hoopExtent(node.body, node.radius));
		for(Node child : node.children) own = Math.max(own, depthBelow(child, v, scratch));
		return -orbitMinZ(node, scratch) * v + own;
	}

	// height of the hologram plane: 1.25D, raised when the system reaches below the model top plus clearance
	private static double holoY(Node root, double v, AstroPosition scratch) {
		double depth = 0.16D * 0.8D;
		for(Node child : root.children) depth = Math.max(depth, depthBelow(child, v, scratch));
		return Math.max(1.25D, 1.0D + 0.05D + depth);
	}

	private static double bodyR(CelestialBody body, boolean moon) {
		double r = Math.min(0.09D, Math.max(0.025D, 0.03D * Math.pow(body.radiusKm / 100D, 0.3D)));
		if(moon) r = Math.max(0.010D, r * 0.4D);
		return ROCKS.contains(body.id) ? Math.max(0.0125D, r) : r;
	}

	private static double ringR(CelestialBody body, double radius) {
		return body.hasRings ? Math.min(radius * body.ringSize, radius * 1.6D) : 0D;
	}

	// The Hub's hoops are drawn at 0.8*radius; their outermost ring reaches RADII[last] + THICKNESS times that
	private static double hoopExtent(CelestialBody body, double radius) {
		return "thehub".equals(body.id) ? HubHoopRenderer.extent(radius * 0.8D) : 0D;
	}

	private static double dispE(CelestialBody body, boolean moon) {
		return Math.min(body.eccentricity, moon ? 0.12D : 0.15D);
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

	public static class ActiveFlight {
		public final CelestialBody from;
		public final CelestialBody target;
		public final List<CelestialBody> route;
		public final long[] encounterTicks;
		public final long launch;
		public final long arrival;
		public final ItemStack rocket;
		public double progress;

		public boolean markerVisible;
		public double markerX;
		public double markerY;
		public double markerDirX;
		public double markerDirY;

		public ActiveFlight(CelestialBody from, CelestialBody target, List<CelestialBody> route, long[] encounterTicks, long launch, long arrival, ItemStack rocket) {
			this.from = from;
			this.target = target;
			this.route = route;
			this.encounterTicks = encounterTicks;
			this.launch = launch;
			this.arrival = arrival;
			this.rocket = rocket;
		}
	}

	public static class GalaxyStar {
		public final String key;
		public final String name;
		public final SolarSystem.DistantStar distant;
		public final int sections;
		public final long[] appeared;
		public final boolean lit;
		public final float[] tint;
		public final double size;
		public final double x;
		public final double y;

		public GalaxyStar(String key, String name, SolarSystem.DistantStar distant, int sections, long[] appeared, boolean lit, float[] tint, double size) {
			this.key = key;
			this.name = name;
			this.distant = distant;
			this.sections = sections;
			this.appeared = appeared;
			this.lit = lit;
			this.tint = tint;
			this.size = size;

			double[] point = { 0.0D, 1.0D, 0.0D };
			SolarSystem.rotateZ(point, distant.roll);
			SolarSystem.rotateX(point, distant.pitch);
			double angle = Math.atan2(point[2], point[0]);
			this.x = Math.cos(angle) * distant.lightYears;
			this.y = Math.sin(angle) * distant.lightYears;
		}

		public GalaxyStar(String key, String name, double x, double y) {
			this.key = key;
			this.name = name;
			this.distant = null;
			this.sections = 0;
			this.appeared = null;
			this.lit = false;
			this.tint = null;
			this.size = 1.0D;
			this.x = x;
			this.y = y;
		}
	}

	public static class GalaxyFlight {
		public final String starKey;
		public final long launch;
		public final long arrival;
		public final ItemStack rocket;

		public boolean markerVisible;
		public double markerX;
		public double markerY;
		public double markerDirX;
		public double markerDirY;

		public GalaxyFlight(String starKey, long launch, long arrival, ItemStack rocket) {
			this.starKey = starKey;
			this.launch = launch;
			this.arrival = arrival;
			this.rocket = rocket;
		}
	}

	private static class Holo {
		final Node root;
		final double v;
		final double holoY;
		final double innerPeriapsis;
		final double starRingHalf;

		Holo(Node root, double v, double holoY, double innerPeriapsis, double starRingHalf) {
			this.root = root;
			this.v = v;
			this.holoY = holoY;
			this.innerPeriapsis = innerPeriapsis;
			this.starRingHalf = starRingHalf;
		}
	}

	public static class StationMapPos {
		public final double x;
		public final double y;
		public final double centerX;
		public final double centerZ;
		public final double orbitRadius;

		public StationMapPos(double x, double y, double centerX, double centerZ, double orbitRadius) {
			this.x = x;
			this.y = y;
			this.centerX = centerX;
			this.centerZ = centerZ;
			this.orbitRadius = orbitRadius;
		}
	}

	private static class PickResult {
		CelestialBody body;
		double distSq = Double.MAX_VALUE;
		double y = Double.NEGATIVE_INFINITY;
	}

	private static class Route {
		final RoutePoint[] points;
		final RouteLeg[] legs;
		final MoonGhost[] moonGhosts;

		Route(RoutePoint[] points, RouteLeg[] legs, MoonGhost[] moonGhosts) {
			this.points = points;
			this.legs = legs;
			this.moonGhosts = moonGhosts;
		}
	}

	private static class MoonGhost {
		final Node parent;
		final Node moon;
		final double x;
		final double z;

		MoonGhost(Node parent, Node moon, double x, double z) {
			this.parent = parent;
			this.moon = moon;
			this.x = x;
			this.z = z;
		}
	}

	private static class Arc {
		double centerX;
		double centerY;
		double startAngle;
		double endAngle;
		double radiusA;
		double radiusB;
		double sweep;
		double startParking;
		double endParking;
		double sOut;
		double sIn;
		double exitAngle;
		double entryAngle;
		double exitX;
		double exitY;
		double entryX;
		double entryY;
		boolean startsAtCenter;
		boolean endsAtCenter;
	}

	private static class RouteLeg {
		final Node from;
		final Node to;
		final Node center;
		final double centerX;
		final double centerZ;
		final double fromX;
		final double fromZ;
		final double toX;
		final double toZ;

		RouteLeg(Node from, Node to, Node center, double centerX, double centerZ, double fromX, double fromZ, double toX, double toZ) {
			this.from = from;
			this.to = to;
			this.center = center;
			this.centerX = centerX;
			this.centerZ = centerZ;
			this.fromX = fromX;
			this.fromZ = fromZ;
			this.toX = toX;
			this.toZ = toZ;
		}
	}

	private static class RoutePoint {
		final Node node;
		final double x;
		final double z;

		RoutePoint(Node node, double x, double z) {
			this.node = node;
			this.x = x;
			this.z = z;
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
