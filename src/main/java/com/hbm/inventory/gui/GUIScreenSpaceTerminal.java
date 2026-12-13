package com.hbm.inventory.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import codechicken.nei.VisiblityData;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.dim.route.RoutePlanner;
import com.hbm.dim.route.RouteResult;
import com.hbm.dim.state.StarRingsClient;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.inventory.container.ContainerSpaceTerminal;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.lib.RefStrings;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.render.tileentity.RenderSpaceTerminal;
import com.hbm.render.util.CelestialBodyIconRenderer;
import com.hbm.render.world.RenderCelestialSky;
import com.hbm.saveddata.StarRingsSavedData;
import com.hbm.tileentity.machine.TileEntityLaunchpadLambda;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket;
import com.hbm.tileentity.machine.TileEntitySpaceTerminal;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class GUIScreenSpaceTerminal extends GuiInfoContainer {

	private static final ResourceLocation LAGRANGE_LASER_ICON = new ResourceLocation(RefStrings.MODID, "textures/items/satellite.lagrange_laser.png");
	private static final ResourceLocation SLOT_ICONS = new ResourceLocation(RefStrings.MODID, "textures/gui/machine/gui_space_terminal_slots.png");

	private static final boolean NEI_LOADED = Loader.isModLoaded("NotEnoughItems");

	private static final double ZOOM_MIN = 1D;
	private static final double ZOOM_MAX = 64D;
	private static final double ZOOM_STEP = 1.25D;
	private static final double ZOOM_SMOOTH_MS = 120D;
	private static final long FOCUS_ANIM_MS = 400L;

	private static final int TAB_SYSTEM = 0;
	private static final int TAB_GALAXY = 1;
	private static final int TAB_HEIGHT = 12;
	private static final int TAB_GAP = 2;

	private static final float[] GALAXY_WHITE_TINT = { 1.0F, 1.0F, 1.0F };
	private static final float[] GALAXY_GREY_TINT = { 0.5F, 0.5F, 0.5F };

	private final TileEntitySpaceTerminal terminal;

	private CelestialBody start;
	private CelestialBody star;
	private CelestialBody target;
	private final List<CelestialBody> flybys = new ArrayList<CelestialBody>();
	private final List<Row> rows = new ArrayList<Row>();
	private final List<Integer> bodyDepth = new ArrayList<Integer>();

	private RouteResult route;
	private RouteResult hoverRoute;
	private CelestialBody hoverRouteBody;
	private List<CelestialBody> hoverRouteFlybys;
	private RouteResult kerbolRoute;
	private RouteResult artificialRoute;
	private long nowTick;

	private final List<RenderSpaceTerminal.ActiveFlight> activeFlights = new ArrayList<RenderSpaceTerminal.ActiveFlight>();
	private final List<RenderSpaceTerminal.GalaxyFlight> galaxyFlights = new ArrayList<RenderSpaceTerminal.GalaxyFlight>();
	private final List<RenderSpaceTerminal.GalaxyStar> galaxyRows = new ArrayList<RenderSpaceTerminal.GalaxyStar>();
	private final List<RenderSpaceTerminal.GalaxyStar> galaxyMapRows = new ArrayList<RenderSpaceTerminal.GalaxyStar>();
	private RenderSpaceTerminal.GalaxyStar kerbolGalaxyRow;
	private int tab = TAB_SYSTEM;
	private String selectedGalaxyKey;
	private NBTTagList lastFlights;

	private final List<TerminalTarget> targets = new ArrayList<TerminalTarget>();
	private final List<StationMarker> mapStations = new ArrayList<StationMarker>();
	private NBTTagList lastTargets;
	private TerminalTarget selectedStation;
	private ItemStack lastDisk;
	private int lastGalaxySync;

	private int listScroll;
	private int rowCount;
	private int bodyListBottom;

	private int leftX;
	private int leftW;
	private int top;
	private int leftH;
	private int listTop;
	private int listBottom;
	private int centerX0;
	private int centerX1;
	private int centerY0;
	private int centerY1;
	private int diskX;
	private int plateX;
	private int plateY;
	private int invX;
	private int invY;

	private double zoom = ZOOM_MIN;
	private double panX;
	private double panY;
	private boolean draggingMap;
	private double dragStartX;
	private double dragStartY;
	private double dragStartPanX;
	private double dragStartPanY;

	private double zoomTarget = ZOOM_MIN;
	private boolean zoomSmoothing;
	private long zoomSmoothLast;
	private double zoomAnchorMapX;
	private double zoomAnchorMapY;
	private double zoomAnchorOffsetX;
	private double zoomAnchorOffsetY;

	private boolean focusAnimating;
	private long focusAnimStart;
	private double focusStartZoom;
	private double focusStartPanX;
	private double focusStartPanY;
	private double focusTargetZoom;
	private double focusTargetPanX;
	private double focusTargetPanY;
	private double focusMapX;
	private double focusMapY;

	public GUIScreenSpaceTerminal(InventoryPlayer invPlayer, TileEntitySpaceTerminal terminal) {
		super(new ContainerSpaceTerminal(invPlayer, terminal));
		this.terminal = terminal;
	}

	@Override
	public void initGui() {
		computeLayout();

		this.xSize = centerX1 - centerX0;
		this.ySize = height;
		super.initGui();
		repositionSlots();

		if(start == null) {
			start = CBT_Temperature.getBodyAt(terminal.getWorldObj(), terminal.xCoord, terminal.zCoord);
			star = start != null ? start.getStar() : null;
			if(star == null) star = CelestialRegistry.kerbol();

			buildBodyList();
			target = start;
			recomputeRoute();
			if(start != null) {
				kerbolRoute = RoutePlanner.plan(start, CelestialRegistry.kerbol(), new ArrayList<CelestialBody>());
				artificialRoute = RoutePlanner.planArtificial(start);
			}
		}
		updateListLayout();
		buildGalaxyList();
		lastDisk = terminal.disk;
		lastGalaxySync = StarRingsClient.getSyncCounter();
	}

	private boolean tabsVisible() {
		return start != null && start.parent != null && start.getStar() == CelestialRegistry.kerbol();
	}

	private boolean galaxyMode() {
		return tab == TAB_GALAXY && tabsVisible();
	}

	private void updateListLayout() {
		listTop = top + 4 + (tabsVisible() ? TAB_HEIGHT + TAB_GAP : 0);
		listBottom = plateY - 4;
		rowCount = Math.max(1, (listBottom - listTop) / 12);
		bodyListBottom = listTop + rowCount * 12;
	}

	private void refreshActiveFlights() {
		NBTTagList list = terminal.flights;
		if(list == lastFlights) return;
		lastFlights = list;

		activeFlights.clear();
		galaxyFlights.clear();

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			ItemStack plate = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("plate"));
			if(plate == null || !ItemRoutePlate.isWritten(plate)) continue;

			CelestialBody from = ItemRoutePlate.getFrom(plate);
			if(from == null) continue;
			if(star != null && from.getStar() != star) continue;

			if(ItemRoutePlate.isArtificial(plate)) {
				String key = ItemRoutePlate.getStarKey(plate);
				if(StarRingsSavedData.NEW_ARTIFICIAL.equals(key) || !StarRingsSavedData.isArtificial(key)) continue;

				long launch = tag.getLong("launch");
				long arrival = launch + ItemRoutePlate.getFlightTicks(plate);
				ItemStack rocket = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("rocket"));
				galaxyFlights.add(new RenderSpaceTerminal.GalaxyFlight(key, launch, arrival, rocket));
				continue;
			}

			CelestialBody target = ItemRoutePlate.getTarget(plate);
			if(target == null) continue;

			List<CelestialBody> flybys = ItemRoutePlate.getFlybys(plate);
			List<CelestialBody> bodies = buildRoute(from, flybys, target);

			RouteResult result = RoutePlanner.plan(from, target, flybys);
			if(result == null || !result.valid || result.encounterOffsets == null) continue;
			if(result.encounterOffsets.length != bodies.size()) continue;

			long launch = tag.getLong("launch");
			long arrival = launch + ItemRoutePlate.getFlightTicks(plate);
			ItemStack rocket = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("rocket"));

			long[] encounters = new long[result.encounterOffsets.length];
			for(int j = 0; j < encounters.length; j++) encounters[j] = launch + result.encounterOffsets[j];

			activeFlights.add(new RenderSpaceTerminal.ActiveFlight(from, target, bodies, encounters, launch, arrival, rocket));
		}
	}

	private void refreshTargets() {
		NBTTagList list = terminal.targets;
		if(list == lastTargets) return;
		lastTargets = list;

		TerminalTarget previous = selectedStation;

		targets.clear();

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);

			TerminalTarget target = new TerminalTarget();
			target.station = tag.getBoolean("station");
			target.lagrange = tag.getBoolean("lagrange");
			target.percent = tag.getInteger("percent");
			target.x = tag.getInteger("x");
			target.z = tag.getInteger("z");
			target.name = tag.getString("name");
			target.bodyId = tag.getString("body");
			target.occupied = tag.getBoolean("occupied");
			target.type = tag.getString("type");
			target.item = tag.hasKey("item") ? ItemStack.loadItemStackFromNBT(tag.getCompoundTag("item")) : null;
			targets.add(target);
		}

		selectedStation = null;
		if(previous != null) {
			for(int i = 0; i < targets.size(); i++) {
				TerminalTarget target = targets.get(i);
				if(target.station && target.x == previous.x && target.z == previous.z) {
					selectedStation = target;
					break;
				}
			}
		}

		buildBodyList();
	}

	private void computeLayout() {
		leftW = MathHelper.clamp_int((int)Math.round(width * 0.20D), 90, 154);

		leftX = 8;
		// COMPAT(NEI): NEI's options/bookmarks buttons sit in the bottom-left corner; the left panel keeps clear of them and mirrors the gap on top
		int neiGap = NEI_LOADED ? 24 : 0;
		top = 8 + neiGap;

		int panelBottom = height - 8;
		int leftBottom = panelBottom - neiGap;
		leftH = Math.max(12, leftBottom - top);

		centerX0 = leftX + leftW + 8;
		centerX1 = Math.max(centerX0 + 1, width - centerX0);
		centerY0 = 8;

		plateX = leftX + leftW - 4 - 18;
		diskX = plateX - 2 - 18;
		plateY = top + leftH - 4 - 18;

		int invWidth = 162;
		int invHeight = 76;
		int invCenter = (centerX0 + centerX1) / 2;
		invX = MathHelper.clamp_int(invCenter - invWidth / 2, 8, Math.max(8, width - 8 - invWidth));
		// COMPAT(NEI): leave the same bottom gap as the left panel so the inventory clears NEI's search bar
		invY = Math.max(centerY0, leftBottom - invHeight);

		centerY1 = Math.max(centerY0 + 1, invY - 16);
	}

	private void repositionSlots() {
		setSlotPosition(0, diskX + 1, plateY + 1);
		setSlotPosition(1, plateX + 1, plateY + 1);

		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				setSlotPosition(2 + j + i * 9, invX + j * 18, invY + i * 18);
			}
		}

		for(int j = 0; j < 9; j++) {
			setSlotPosition(29 + j, invX + j * 18, invY + 58);
		}
	}

	private void setSlotPosition(int index, int x, int y) {
		Slot slot = (Slot) inventorySlots.inventorySlots.get(index);
		slot.xDisplayPosition = x - guiLeft;
		slot.yDisplayPosition = y - guiTop;
	}

	private void buildBodyList() {
		rows.clear();
		bodyDepth.clear();
		if(star == null) return;

		Set<String> disk = new HashSet<String>(PlanetaryData.getDiskBodies(terminal.disk));
		Set<CelestialBody> included = new HashSet<CelestialBody>();

		for(CelestialBody body : CelestialRegistry.all()) {
			if(body.parent == null || body.isStandalone()) continue;
			if(body.getStar() != star) continue;
			if(body != start && !disk.contains(body.id)) continue;

			included.add(body);
		}

		Map<String, List<TerminalTarget>> targetsByBody = new HashMap<String, List<TerminalTarget>>();
		for(int i = 0; i < targets.size(); i++) {
			TerminalTarget target = targets.get(i);
			if(target.bodyId == null || target.bodyId.isEmpty()) continue;

			List<TerminalTarget> list = targetsByBody.get(target.bodyId);
			if(list == null) {
				list = new ArrayList<TerminalTarget>();
				targetsByBody.put(target.bodyId, list);
			}
			list.add(target);
		}

		// the system's own sun is a target without a disk, always the first row
		if(RoutePlanner.isStarTarget(start, star)) {
			rows.add(new Row(star, null));
			bodyDepth.add(0);
		}

		if(start != null && !included.contains(start)) {
			rows.add(new Row(start, null));
			bodyDepth.add(0);
			addTargets(start, 0, targetsByBody);
		}

		// Moons whose parent is not on the disk are shown at the top level, never under the hidden parent.
		for(CelestialBody body : CelestialRegistry.all()) {
			if(!included.contains(body)) continue;
			if(included.contains(body.parent)) continue;

			addTree(body, 0, included, targetsByBody);
		}
	}

	private void addTree(CelestialBody body, int depth, Set<CelestialBody> included, Map<String, List<TerminalTarget>> targetsByBody) {
		rows.add(new Row(body, null));
		bodyDepth.add(depth);

		for(CelestialBody child : body.satellites) {
			if(included.contains(child)) addTree(child, depth + 1, included, targetsByBody);
		}

		// Stations and satellites go after the body's own moons subtree, one level deeper than the body.
		addTargets(body, depth, targetsByBody);
	}

	private void addTargets(CelestialBody body, int depth, Map<String, List<TerminalTarget>> targetsByBody) {
		List<TerminalTarget> list = targetsByBody.get(body.id);
		if(list == null) return;

		for(int i = 0; i < list.size(); i++) {
			rows.add(new Row(null, list.get(i)));
			bodyDepth.add(depth + 1);
		}
	}

	private void buildGalaxyList() {
		galaxyRows.clear();
		galaxyMapRows.clear();
		kerbolGalaxyRow = null;
		if(!tabsVisible()) return;

		CelestialBody kerbol = CelestialRegistry.kerbol();
		kerbolGalaxyRow = new RenderSpaceTerminal.GalaxyStar(StarRingsSavedData.KERBOL, galaxyRowName(StarRingsSavedData.KERBOL), null, StarRingsClient.getSections(kerbol), null, true, GALAXY_WHITE_TINT);
		galaxyRows.add(kerbolGalaxyRow);
		galaxyRows.add(new RenderSpaceTerminal.GalaxyStar(StarRingsSavedData.NEW_ARTIFICIAL, galaxyRowName(StarRingsSavedData.NEW_ARTIFICIAL), null, 0, null, false, GALAXY_GREY_TINT));

		List<Integer> ids = new ArrayList<Integer>(PlanetaryData.getDiskSatIds(terminal.disk));
		Collections.sort(ids);

		for(int i = 0; i < ids.size(); i++) {
			int frequency = ids.get(i);
			String key = StarRingsSavedData.artificialKey(frequency);
			StarRingsSavedData.Star star = StarRingsClient.getStar(key);
			if(star == null) continue;

			float[] fuelTint = StarRingsClient.getFuelTint(key);
			float[] tint = star.lit ? (fuelTint != null ? fuelTint : RenderCelestialSky.DEFAULT_SUN_TINT) : GALAXY_GREY_TINT;
			RenderSpaceTerminal.GalaxyStar row = new RenderSpaceTerminal.GalaxyStar(key, galaxyRowName(key), SolarSystem.getArtificialStar(frequency),
				star.sections, StarRingsClient.getAppeared(key), star.lit, tint);
			galaxyRows.add(row);
			if(row.distant != null) galaxyMapRows.add(row);
		}

		if(selectedGalaxyKey != null && findGalaxyRow(selectedGalaxyKey) == null) {
			selectedGalaxyKey = null;
		}
	}

	private RenderSpaceTerminal.GalaxyStar findGalaxyRow(String key) {
		for(int i = 0; i < galaxyRows.size(); i++) {
			if(key.equals(galaxyRows.get(i).key)) return galaxyRows.get(i);
		}
		return null;
	}

	private boolean isGalaxySelected(RenderSpaceTerminal.GalaxyStar row) {
		return row.key.equals(selectedGalaxyKey);
	}

	private static String galaxyRowName(String key) {
		if(StarRingsSavedData.KERBOL.equals(key)) return bodyName(CelestialRegistry.kerbol());
		if(StarRingsSavedData.NEW_ARTIFICIAL.equals(key)) return I18nUtil.resolveKey("star.artificial_new");
		return I18nUtil.resolveKey("star.artificial", Integer.parseInt(key.substring(1)));
	}

	private RouteResult galaxyRoute(RenderSpaceTerminal.GalaxyStar row) {
		return StarRingsSavedData.KERBOL.equals(row.key) ? kerbolRoute : artificialRoute;
	}

	private boolean canWriteGalaxy(RenderSpaceTerminal.GalaxyStar row) {
		return terminal.plate != null && galaxyRoute(row).valid;
	}

	private void recomputeRoute() {
		hoverRoute = null;
		hoverRouteBody = null;
		hoverRouteFlybys = null;

		if(start == null || target == null) {
			route = null;
			return;
		}

		route = RoutePlanner.plan(start, target, flybys);
	}

	private RouteResult hoveredRoute(CelestialBody body) {
		if(body == null || start == null) return null;
		if(body == target) return route;
		if(hoverRouteBody == body && hoverRouteFlybys != null && hoverRouteFlybys.equals(flybys)) return hoverRoute;

		hoverRouteBody = body;
		hoverRouteFlybys = new ArrayList<CelestialBody>(flybys);
		hoverRoute = RoutePlanner.plan(start, body, flybys);
		return hoverRoute;
	}

	private List<CelestialBody> routeLine() {
		return buildRoute(start, flybys, target);
	}

	private static List<CelestialBody> buildRoute(CelestialBody from, List<CelestialBody> flybys, CelestialBody target) {
		List<CelestialBody> line = new ArrayList<CelestialBody>();
		if(from != null) line.add(from);
		for(int i = 0; i < flybys.size(); i++) line.add(flybys.get(i));
		if(target != null && target != from) line.add(target);
		return line;
	}

	@Override
	public void updateScreen() {
		super.updateScreen();

		if(terminal.isInvalid() || terminal.getWorldObj() == null || mc.theWorld != terminal.getWorldObj()
				|| mc.thePlayer == null
				|| mc.thePlayer.getDistanceSq(terminal.xCoord + 0.5D, terminal.yCoord + 0.5D, terminal.zCoord + 0.5D) > TileEntitySpaceTerminal.REACH * TileEntitySpaceTerminal.REACH) {
			mc.displayGuiScreen(null);
			return;
		}

		nowTick = RouteLaunch.nowTick(terminal.getWorldObj());

		ItemStack disk = terminal.disk;
		boolean galaxyDirty = false;
		if(!ItemStack.areItemStacksEqual(disk, lastDisk)) {
			lastDisk = disk;
			buildBodyList();
			recomputeRoute();
			galaxyDirty = true;
		}

		int sync = StarRingsClient.getSyncCounter();
		if(sync != lastGalaxySync) {
			lastGalaxySync = sync;
			galaxyDirty = true;
		}

		if(galaxyDirty) buildGalaxyList();
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		drawRect(0, 0, width, height, 0xD005080C);

		refreshActiveFlights();
		refreshTargets();

		drawMap(partialTicks);

		drawPanel(leftX, top, leftW, leftH);

		drawLeftPanel(mouseX, mouseY);

		drawSlotFrames();
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		updateMouseNavigation();
		super.drawScreen(mouseX, mouseY, partialTicks);
		if(galaxyMode()) drawGalaxyMapHover(mouseX, mouseY);
		else drawMapHover(mouseX, mouseY);
	}

	private void drawSlotFrames() {
		drawSlotFrame(diskX + 1, plateY + 1);
		drawSlotFrame(plateX + 1, plateY + 1);

		if(terminal.disk == null) drawSlotIcon(diskX + 1, plateY + 1, 0);
		if(terminal.plate == null) drawSlotIcon(plateX + 1, plateY + 1, 16);

		for(int i = 0; i < 3; i++) {
			for(int j = 0; j < 9; j++) {
				drawSlotFrame(invX + j * 18, invY + i * 18);
			}
		}

		for(int j = 0; j < 9; j++) {
			drawSlotFrame(invX + j * 18, invY + 58);
		}

		fontRendererObj.drawString(I18nUtil.resolveKey("container.inventory"), invX, invY - 11, 0x2E6B8A);
	}

	private void drawSlotFrame(int x, int y) {
		drawRect(x - 1, y - 1, x + 17, y + 17, 0xFF123040);
		drawRect(x - 1, y - 1, x + 17, y, 0xFF091E29);
		drawRect(x - 1, y - 1, x, y + 17, 0xFF091E29);
		drawRect(x - 1, y + 16, x + 17, y + 17, 0xFF2E6B8A);
		drawRect(x + 16, y - 1, x + 17, y + 17, 0xFF2E6B8A);
		drawRect(x + 16, y - 1, x + 17, y, 0xFF123040);
		drawRect(x - 1, y + 16, x, y + 17, 0xFF123040);
	}

	private void drawSlotIcon(int x, int y, int u) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		mc.getTextureManager().bindTexture(SLOT_ICONS);
		func_146110_a(x, y, u, 0, 16, 16, 32, 16);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private Set<String> visibleBodies() {
		Set<String> visible = new HashSet<String>();
		for(int i = 0; i < rows.size(); i++) {
			CelestialBody body = rows.get(i).body;
			if(body != null) visible.add(body.id);
		}
		if(star != null) visible.add(star.id);
		return visible;
	}

	private CelestialBody bodyAtMap(int mouseX, int mouseY) {
		if(star == null || !insideMap(mouseX, mouseY)) return null;

		return RenderSpaceTerminal.pickBody(star, visibleBodies(), nowTick, mapScale(),
			mouseX - (mapCenterX() + panX), mouseY - (mapCenterY() + panY));
	}

	private void drawMapHover(int mouseX, int mouseY) {
		TerminalTarget station = stationAtMap(mouseX, mouseY);
		CelestialBody hovered;
		String label;

		if(station != null) {
			hovered = CelestialRegistry.byId(station.bodyId);
			label = stationName(station);
		} else {
			hovered = bodyAtMap(mouseX, mouseY);
			if(hovered == null) return;
			label = bodyName(hovered);
		}

		if(hovered == null) return;

		int maxTextW = Math.max(24, Math.min(width / 3, 190) - 28);
		List<TooltipLine> wrapped = new ArrayList<TooltipLine>();
		int contentW = 0;

		if(hovered == star && station == null && !RoutePlanner.isStarTarget(start, star)) {
			contentW = Math.max(contentW, wrapTooltipText(wrapped, label, 0x9FD8FF, maxTextW));
		} else {
			contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.target", label), 0x8CFF9E, maxTextW));

			String flybyText = I18nUtil.resolveKey("gui.space_terminal.none");
			if(!flybys.isEmpty()) {
				List<String> flybyIds = new ArrayList<String>();
				for(int i = 0; i < flybys.size(); i++) flybyIds.add(flybys.get(i).id);
				flybyText = ItemRoutePlate.formatRoute(flybyIds);
			}
			contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.flybys", flybyText), 0xFFD86A, maxTextW));

			RouteResult result = hoveredRoute(hovered);
			if(result == null) {
				contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.no_route"), 0x5C8095, maxTextW));
			} else if(!result.valid) {
				contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey(result.errorKey), 0xFF6A6A, maxTextW));
			} else {
				contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.delta_v", Integer.toString((int)Math.round(result.deltaV))), 0x9FD8FF, maxTextW));
				contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.flight", ItemRoutePlate.formatFlight(result.compressedFlightTicks)), 0x9FD8FF, maxTextW));
				boolean starRoute = RoutePlanner.isStarTarget(start, hovered);
				contentW = Math.max(contentW, addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_lambda), "gui.space_terminal.lambda", TileEntityLaunchpadLambda.MAX_ROUTE_DELTA_V, result.deltaV, starRoute, maxTextW));
				contentW = Math.max(contentW, addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_soyuz), "gui.space_terminal.soyuz", TileEntityLaunchpadRocket.MAX_ROUTE_DELTA_V, result.deltaV, starRoute, maxTextW));
				contentW = Math.max(contentW, addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_lambda_ftl), "gui.space_terminal.lambda_ftl", TileEntityLaunchpadLambda.MAX_ROUTE_DELTA_V_FTL, result.deltaV, false, maxTextW));
			}

			String hintKey;
			if(terminal.plate == null) {
				hintKey = "gui.space_terminal.no_plate";
			} else if(needsDisk(hovered, station != null)) {
				hintKey = "gui.space_terminal.no_disk";
			} else if(result != null && result.valid && isCurrentSelection(hovered, station)) {
				hintKey = "gui.space_terminal.click_write";
			} else {
				hintKey = "gui.space_terminal.click_select";
			}
			wrapped.add(new TooltipLine(null, "", 0, 0));
			contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey(hintKey), 0x5C8095, maxTextW));
		}

		drawTooltipAt(wrapped, contentW, mouseX, mouseY);
	}

	private int wrapTooltipText(List<TooltipLine> out, String text, int color, int maxTextW) {
		return wrapTooltipText(out, null, text, color, 0, maxTextW);
	}

	private int wrapTooltipText(List<TooltipLine> out, ItemStack icon, String text, int color, int indent, int maxTextW) {
		int textW = Math.max(1, maxTextW - indent);
		@SuppressWarnings("unchecked")
		List<String> parts = fontRendererObj.listFormattedStringToWidth(text, textW);
		if(parts.isEmpty()) parts.add("");

		int width = 0;
		for(int i = 0; i < parts.size(); i++) {
			String part = parts.get(i);
			width = Math.max(width, indent + fontRendererObj.getStringWidth(part));
			out.add(new TooltipLine(i == 0 ? icon : null, part, color, indent));
		}
		return width;
	}

	private int addCapabilityTooltip(List<TooltipLine> out, ItemStack icon, String key, int maxDeltaV, double deltaV, boolean never, int maxTextW) {
		boolean can = !never && deltaV <= maxDeltaV;
		int textW = Math.max(1, maxTextW - 12);
		String text = capabilityText(key, maxDeltaV, can, false);
		if(fontRendererObj.getStringWidth(text) > textW) text = capabilityText(key, maxDeltaV, can, true);
		return wrapTooltipText(out, icon, text, can ? 0x8CFF9E : 0x7A4040, 12, maxTextW);
	}

	private void drawTooltipAt(List<TooltipLine> lines, int contentW, int mouseX, int mouseY) {
		int boxW = contentW + 8;
		int boxH = lines.size() * 10 + 8;

		int boxX = mouseX + 10;
		if(boxX + boxW > width - 2) boxX = mouseX - 10 - boxW;
		if(boxX < 2) boxX = 2;

		int boxY = mouseY + 10;
		if(boxY + boxH > height - 2) boxY = mouseY - 10 - boxH;
		if(boxY < 2) boxY = 2;

		drawTooltip(lines, boxX, boxY, boxW, boxH);
	}

	private void drawTooltip(List<TooltipLine> lines, int x, int y, int w, int h) {
		float prevZ = zLevel;
		float prevItemZ = itemRender.zLevel;
		boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		zLevel = 300F;
		itemRender.zLevel = 300F;
		GL11.glDisable(GL11.GL_DEPTH_TEST);

		drawRect(x, y, x + w, y + h, 0xC0081018);
		drawBorder(x, y, w, h);

		for(int i = 0; i < lines.size(); i++) {
			TooltipLine line = lines.get(i);
			int lineY = y + 4 + i * 10;
			if(line.icon != null) drawItemIcon(line.icon, x + 4, lineY - 1);
			GL11.glDisable(GL11.GL_DEPTH_TEST);
			fontRendererObj.drawString(line.text, x + 4 + line.indent, lineY, line.color);
		}

		if(depth) GL11.glEnable(GL11.GL_DEPTH_TEST);
		itemRender.zLevel = prevItemZ;
		zLevel = prevZ;
	}

	private void drawMap(float partialTicks) {
		if(star == null) return;

		updateFocusAnimation();

		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		int sf = resolution.getScaleFactor();
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(centerX0 * sf, mc.displayHeight - centerY1 * sf, (centerX1 - centerX0) * sf, (centerY1 - centerY0) * sf);

		double celestialTicks = OrbitalMechanics.getCelestialTicks(terminal.getWorldObj(), partialTicks);

		GL11.glPushMatrix();
		GL11.glTranslatef((float)(mapCenterX() + panX), (float)(mapCenterY() + panY), 100F);

		if(galaxyMode()) {
			drawGalaxyMap(celestialTicks);
		} else {
			Set<String> visible = visibleBodies();

			List<CelestialBody> routeLine = null;
			long[] encounters = null;
			if(route != null && route.valid) {
				routeLine = routeLine();
				encounters = new long[route.encounterOffsets.length];
				for(int i = 0; i < encounters.length; i++) encounters[i] = nowTick + route.encounterOffsets[i];
			}

			for(int i = 0; i < activeFlights.size(); i++) {
				RenderSpaceTerminal.ActiveFlight flight = activeFlights.get(i);
				long span = flight.arrival - flight.launch;
				flight.progress = span > 0L ? MathHelper.clamp_double((celestialTicks - flight.launch) / (double)span, 0D, 1D) : 1D;
			}

			RenderSpaceTerminal.renderSystemMap(star, visible, nowTick, routeLine, encounters, activeFlights, mapScale());
			updateMapStations(visible);
			drawStationOrbits();
			drawStationIcons();
			drawFlightIcons();
		}

		GL11.glPopMatrix();

		GL11.glDisable(GL11.GL_SCISSOR_TEST);
	}

	private void drawGalaxyMap(double celestialTicks) {
		RenderSpaceTerminal.renderGalaxyMap(star, galaxyMapRows, selectedGalaxyKey, galaxyFlights, galaxyScale(), celestialTicks);
		drawGalaxyCaptions();
		drawGalaxyFlightIcons();
	}

	private void drawGalaxyCaptions() {
		double scale = galaxyScale();
		double sunSize = RenderSpaceTerminal.galaxySunSize(scale);

		GL11.glDisable(GL11.GL_DEPTH_TEST);

		for(int i = 0; i < galaxyMapRows.size(); i++) {
			RenderSpaceTerminal.GalaxyStar star = galaxyMapRows.get(i);
			if(star.lit) continue;

			double x = star.x * scale;
			double y = star.y * scale;
			String caption = star.sections + " / " + StarRingsSavedData.SECTIONS;
			int width = fontRendererObj.getStringWidth(caption);
			fontRendererObj.drawString(caption, (int)Math.round(x - width / 2D), (int)Math.round(y + sunSize / 2D + 2D), 0x5C8095);
		}

		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private double galaxyScale() {
		double half = Math.min((centerX1 - centerX0) / 2.0D, (centerY1 - centerY0) / 2.0D);
		return half * 0.42D * zoom;
	}

	private RenderSpaceTerminal.GalaxyStar galaxyStarAtMap(int mouseX, int mouseY) {
		if(!insideMap(mouseX, mouseY) || !galaxyMode()) return null;

		double mapX = mouseX - (mapCenterX() + panX);
		double mapY = mouseY - (mapCenterY() + panY);
		double scale = galaxyScale();
		double radius = Math.max(RenderSpaceTerminal.galaxySunSize(scale) / 2D, 4D);
		double bestDistSq = radius * radius;

		RenderSpaceTerminal.GalaxyStar best = null;

		double kerbolDistSq = mapX * mapX + mapY * mapY;
		if(kerbolDistSq <= bestDistSq) {
			best = kerbolGalaxyRow;
			bestDistSq = kerbolDistSq;
		}

		for(int i = 0; i < galaxyMapRows.size(); i++) {
			RenderSpaceTerminal.GalaxyStar row = galaxyMapRows.get(i);

			double dx = row.x * scale - mapX;
			double dy = row.y * scale - mapY;
			double distSq = dx * dx + dy * dy;

			if(distSq <= bestDistSq) {
				best = row;
				bestDistSq = distSq;
			}
		}

		return best;
	}

	private void drawGalaxyMapHover(int mouseX, int mouseY) {
		RenderSpaceTerminal.GalaxyStar row = galaxyStarAtMap(mouseX, mouseY);
		if(row == null) return;

		int maxTextW = Math.max(24, Math.min(width / 3, 190) - 28);
		List<TooltipLine> wrapped = new ArrayList<TooltipLine>();
		int contentW = 0;

		contentW = Math.max(contentW, wrapTooltipText(wrapped, row.name, 0x9FD8FF, maxTextW));
		contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.rings", row.sections, StarRingsSavedData.SECTIONS), 0x5C8095, maxTextW));
		if(row.distant != null) {
			String lightYears = String.format(Locale.US, "%.1f", row.distant.lightYears);
			contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.distance", lightYears), 0x9FD8FF, maxTextW));
		}

		RouteResult result = galaxyRoute(row);
		if(!result.valid) {
			contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey(result.errorKey), 0xFF6A6A, maxTextW));
		} else {
			contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.delta_v", Integer.toString((int)Math.round(result.deltaV))), 0x9FD8FF, maxTextW));
			contentW = Math.max(contentW, addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_lambda_ftl), "gui.space_terminal.lambda_ftl", TileEntityLaunchpadLambda.MAX_ROUTE_DELTA_V_FTL, result.deltaV, false, maxTextW));
		}

		String hintKey;
		if(terminal.plate == null) {
			hintKey = "gui.space_terminal.no_plate";
		} else if(result.valid && isGalaxySelected(row)) {
			hintKey = "gui.space_terminal.click_write";
		} else {
			hintKey = "gui.space_terminal.click_select";
		}
		wrapped.add(new TooltipLine(null, "", 0, 0));
		contentW = Math.max(contentW, wrapTooltipText(wrapped, I18nUtil.resolveKey(hintKey), 0x5C8095, maxTextW));

		drawTooltipAt(wrapped, contentW, mouseX, mouseY);
	}

	private void updateMapStations(Set<String> visible) {
		mapStations.clear();

		for(int i = 0; i < targets.size(); i++) {
			TerminalTarget target = targets.get(i);
			if(!target.station && !target.lagrange) continue;
			if(target.bodyId == null || target.bodyId.isEmpty()) continue;
			if(!visible.contains(target.bodyId)) continue;

			CelestialBody body = CelestialRegistry.byId(target.bodyId);
			if(body == null) continue;

			RenderSpaceTerminal.StationMapPos position = RenderSpaceTerminal.stationMapPosition(star, body, nowTick, mapScale(), target.x, target.z);
			if(position == null) continue;

			mapStations.add(new StationMarker(target, position));
		}
	}

	private void drawStationOrbits() {
		if(mapStations.isEmpty()) return;

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_CURRENT_BIT);
		GL11.glDisable(GL11.GL_TEXTURE_2D);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glLineWidth(1F);

		Set<String> drawnBodies = new HashSet<String>();

		for(int i = 0; i < mapStations.size(); i++) {
			StationMarker marker = mapStations.get(i);
			if(!drawnBodies.add(marker.target.bodyId)) continue;

			GL11.glColor4f(0.55F, 0.85F, 1F, 0.35F);
			GL11.glBegin(GL11.GL_LINE_LOOP);
			for(int step = 0; step < 48; step++) {
				double angle = 2D * Math.PI * step / 48D;
				GL11.glVertex2d(
						marker.position.centerX + Math.cos(angle) * marker.position.orbitRadius,
						marker.position.centerZ + Math.sin(angle) * marker.position.orbitRadius);
			}
			GL11.glEnd();
		}

		GL11.glPopAttrib();
	}

	private double flightIconSize() {
		return MathHelper.clamp_double(0.01D * mapScale(), 6D, 16D);
	}

	/** Stations are drawn at half the flying rocket icon size. */
	private double stationIconSize() {
		return flightIconSize() / 2D;
	}

	private void drawStationIcons() {
		if(mapStations.isEmpty()) return;

		float iconScale = (float)stationIconSize() / 10F;
		ItemStack stationIcon = new ItemStack(ModItems.orbital_station_module);

		for(int i = 0; i < mapStations.size(); i++) {
			StationMarker marker = mapStations.get(i);
			RenderSpaceTerminal.StationMapPos position = marker.position;

			GL11.glPushMatrix();
			GL11.glTranslated(position.x, position.y, 0D);
			GL11.glScalef(iconScale, iconScale, 1F);
			if(marker.target.lagrange) {
				drawTargetIcon(marker.target, -5, -5);
			} else {
				drawItemIcon(stationIcon, -5, -5);
			}
			GL11.glPopMatrix();
		}
	}

	private TerminalTarget stationAtMap(int mouseX, int mouseY) {
		if(star == null || !insideMap(mouseX, mouseY)) return null;

		double mapX = mouseX - (mapCenterX() + panX);
		double mapY = mouseY - (mapCenterY() + panY);
		double radius = Math.max(stationIconSize() / 2D, 4D);

		TerminalTarget best = null;
		double bestDistSq = radius * radius;

		for(int i = 0; i < mapStations.size(); i++) {
			StationMarker marker = mapStations.get(i);
			if(!marker.target.station) continue;
			double dx = marker.position.x - mapX;
			double dy = marker.position.y - mapY;
			double distSq = dx * dx + dy * dy;
			if(distSq <= bestDistSq) {
				bestDistSq = distSq;
				best = marker.target;
			}
		}

		return best;
	}

	private void drawFlightIcons() {
		for(int i = 0; i < activeFlights.size(); i++) {
			RenderSpaceTerminal.ActiveFlight flight = activeFlights.get(i);
			if(!flight.markerVisible || flight.rocket == null) continue;
			drawFlightIcon(flight.rocket, flight.markerX, flight.markerY, flight.markerDirX, flight.markerDirY);
		}
	}

	private void drawGalaxyFlightIcons() {
		for(int i = 0; i < galaxyFlights.size(); i++) {
			RenderSpaceTerminal.GalaxyFlight flight = galaxyFlights.get(i);
			if(!flight.markerVisible || flight.rocket == null) continue;
			drawFlightIcon(flight.rocket, flight.markerX, flight.markerY, flight.markerDirX, flight.markerDirY);
		}
	}

	private void drawFlightIcon(ItemStack rocket, double x, double y, double dirX, double dirY) {
		// 6 px floor, then sized like a body of map radius 0.0125 (the smallest rock), capped at the full 16 px icon
		float iconScale = (float)flightIconSize() / 10F;

		// the rocket art points its nose to the top-left of the 16x16 icon, so add 135 degrees
		double angle = Math.toDegrees(Math.atan2(dirY, dirX)) + 135D;

		GL11.glPushMatrix();
		GL11.glTranslated(x, y, 0.0D);
		GL11.glRotatef((float)angle, 0.0F, 0.0F, 1.0F);
		GL11.glScalef(iconScale, iconScale, 1.0F);
		// drawItemIcon draws the 16 px icon at 0.625 scale (10 px), so -5 centres it on the marker
		drawItemIcon(rocket, -5, -5);
		GL11.glPopMatrix();
	}

	private void drawPanel(int x, int y, int w, int h) {
		if(w <= 0 || h <= 0) return;

		drawRect(x, y, x + w, y + h, 0xC0081018);
		drawBorder(x, y, w, h);
	}

	private void drawBorder(int x, int y, int w, int h) {
		drawRect(x, y, x + w, y + 1, 0xFF2E6B8A);
		drawRect(x, y + h - 1, x + w, y + h, 0xFF2E6B8A);
		drawRect(x, y, x + 1, y + h, 0xFF2E6B8A);
		drawRect(x + w - 1, y, x + w, y + h, 0xFF2E6B8A);
	}

	private void drawLeftPanel(int mouseX, int mouseY) {
		int listSize = galaxyMode() ? galaxyRows.size() : rows.size();

		int maxScroll = Math.max(0, listSize - rowCount);
		if(listScroll > maxScroll) listScroll = maxScroll;
		if(listScroll < 0) listScroll = 0;

		drawTabs(mouseX, mouseY);

		if(galaxyMode()) drawGalaxyList(mouseX, mouseY);
		else drawSystemList(mouseX, mouseY);
	}

	private void drawTabs(int mouseX, int mouseY) {
		if(!tabsVisible()) return;

		int x = leftX + 4;
		int y = top + 4;
		int width = leftW - 8;
		int half = width / 2;

		drawTab(x, y, half, mouseX, mouseY, TAB_SYSTEM, "gui.space_terminal.tab_system");
		drawTab(x + half, y, width - half, mouseX, mouseY, TAB_GALAXY, "gui.space_terminal.tab_galaxy");
	}

	private void drawTab(int x, int y, int width, int mouseX, int mouseY, int id, String key) {
		drawPanel(x, y, width, TAB_HEIGHT);

		boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + TAB_HEIGHT;
		int color = tab == id ? 0x8CFF9E : hovered ? 0x9FD8FF : 0x5C8095;
		String label = I18nUtil.resolveKey(key);
		fontRendererObj.drawString(label, x + (width - fontRendererObj.getStringWidth(label)) / 2, y + 2, color);

		if(tab == id) drawRect(x, y + TAB_HEIGHT - 1, x + width, y + TAB_HEIGHT, 0xFF8CFF9E);
	}

	private void drawSystemList(int mouseX, int mouseY) {
		for(int i = 0; i < rowCount; i++) {
			int index = listScroll + i;
			if(index >= rows.size()) break;

			CelestialBody body = rows.get(index).body;
			if(body == null) continue;

			int y = listTop + i * 12;
			if(body == target) {
				drawRect(leftX + 4, y, leftX + leftW - 4, y + 12, 0x30000000 | 0x8CFF9E);
			} else if(flybys.contains(body)) {
				drawRect(leftX + 4, y, leftX + leftW - 4, y + 12, 0x30000000 | 0xFFD86A);
			}
		}

		drawTreeLines();

		// Icons go down first, with the depth test off: the textures would otherwise clip the text drawn after them.
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		for(int i = 0; i < rowCount; i++) {
			int index = listScroll + i;
			if(index >= rows.size()) break;

			Row row = rows.get(index);
			int depth = bodyDepth.get(index);
			int y = listTop + i * 12;
			int iconX = leftX + 8 + depth * 8;

			if(row.body != null) {
				CelestialBodyIconRenderer.drawTerminalBodyIcon(row.body, iconX, y + 2, 8, 1F, 1F, 1F, 1F);
			} else {
				drawTargetIcon(row.target, iconX, y + 1);
			}
		}
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		for(int i = 0; i < rowCount; i++) {
			int index = listScroll + i;
			if(index >= rows.size()) break;

			Row row = rows.get(index);
			int depth = bodyDepth.get(index);
			int y = listTop + i * 12;
			int rowX = leftX + 8 + depth * 8;
			int textX = rowX + 8 + 2 + (row.body == null ? 3 : 0);
			boolean hovered = mouseX >= leftX + 4 && mouseX < leftX + leftW - 4 && mouseY >= y && mouseY < y + 12;

			String label;
			int color;
			if(row.body != null) {
				boolean isTarget = row.body == target;
				int flyby = flybys.indexOf(row.body);
				label = bodyName(row.body);
				color = isTarget ? 0x8CFF9E : flyby >= 0 ? 0xFFD86A : hovered ? 0x9FD8FF : 0x5C8095;
			} else {
				TerminalTarget entry = row.target;
				if(entry.station) {
					label = entry.occupied
						? I18nUtil.resolveKey("gui.space_terminal.target_row_occupied", stationName(entry))
						: stationName(entry);
					color = entry == selectedStation ? 0x8CFF9E : hovered ? 0x9FD8FF : 0x5C8095;
				} else {
					label = satelliteName(entry);
					color = 0x40525C;
				}
			}

			label = fontRendererObj.trimStringToWidth(label, Math.max(0, leftX + leftW - 4 - textX));
			fontRendererObj.drawString(label, textX, y + 2, color);
		}

		if(rows.isEmpty()) {
			fontRendererObj.drawString(I18nUtil.resolveKey("gui.space_terminal.no_disk"), leftX + 8, listTop + 2, 0x5C8095);
		}
	}

	private void drawGalaxyList(int mouseX, int mouseY) {
		for(int i = 0; i < rowCount; i++) {
			int index = listScroll + i;
			if(index >= galaxyRows.size()) break;

			RenderSpaceTerminal.GalaxyStar row = galaxyRows.get(index);
			if(!isGalaxySelected(row)) continue;

			int y = listTop + i * 12;
			drawRect(leftX + 4, y, leftX + leftW - 4, y + 12, 0x30000000 | 0x8CFF9E);
		}

		GL11.glDisable(GL11.GL_DEPTH_TEST);
		for(int i = 0; i < rowCount; i++) {
			int index = listScroll + i;
			if(index >= galaxyRows.size()) break;

			RenderSpaceTerminal.GalaxyStar row = galaxyRows.get(index);
			int y = listTop + i * 12;
			int iconX = leftX + 8;

			if(StarRingsSavedData.NEW_ARTIFICIAL.equals(row.key)) {
				drawItemIcon(new ItemStack(ModItems.dfc_core), iconX - 1, y + 1);
			} else {
				float[] tint = row.tint;
				CelestialBodyIconRenderer.drawTerminalBodyIcon(CelestialRegistry.kerbol(), iconX, y + 2, 8, tint[0], tint[1], tint[2], 1F);
			}
		}
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		for(int i = 0; i < rowCount; i++) {
			int index = listScroll + i;
			if(index >= galaxyRows.size()) break;

			RenderSpaceTerminal.GalaxyStar row = galaxyRows.get(index);
			int y = listTop + i * 12;
			int textX = leftX + 8 + 8 + 2;
			boolean hovered = mouseX >= leftX + 4 && mouseX < leftX + leftW - 4 && mouseY >= y && mouseY < y + 12;
			String label = row.name;
			int color = isGalaxySelected(row) ? 0x8CFF9E : hovered ? 0x9FD8FF : 0x5C8095;

			label = fontRendererObj.trimStringToWidth(label, Math.max(0, leftX + leftW - 4 - textX));
			fontRendererObj.drawString(label, textX, y + 2, color);
		}
	}

	private String stationName(TerminalTarget target) {
		if(target.name != null && !target.name.isEmpty()) return target.name;
		return I18nUtil.resolveKey("gui.space_terminal.station_name", target.x, target.z);
	}

	private static String satelliteName(TerminalTarget target) {
		if(target.lagrange) {
			return target.percent >= 100
				? I18nUtil.resolveKey("gui.space_terminal.lagrange_laser")
				: I18nUtil.resolveKey("gui.space_terminal.gerald_building", target.percent);
		}
		if(target.item != null) return target.item.getDisplayName();
		return target.type;
	}

	private void drawTreeLines() {
		int lineColor = 0x5C8095 | 0xFF000000;

		for(int index = 0; index < rows.size(); index++) {
			int depth = bodyDepth.get(index);
			int childIndex = index + 1;
			if(childIndex >= rows.size() || bodyDepth.get(childIndex) != depth + 1) continue;

			int lastChild = childIndex;
			for(int j = childIndex; j < rows.size(); j++) {
				int childDepth = bodyDepth.get(j);
				if(childDepth <= depth) break;
				if(childDepth == depth + 1) lastChild = j;
			}

			int lineX = leftX + 8 + (depth + 1) * 8 - 6;
			int parentY = listTop + (index - listScroll) * 12;
			int startY = Math.max(parentY + 12, listTop);
			int lastChildY = listTop + (lastChild - listScroll) * 12;
			int endY = Math.min(lastChildY + 12 / 2 + 1, bodyListBottom);
			if(endY <= startY) continue;

			drawRect(lineX, startY, lineX + 1, endY, lineColor);
		}

		for(int i = 0; i < rowCount; i++) {
			int index = listScroll + i;
			if(index >= rows.size()) break;

			int depth = bodyDepth.get(index);
			if(depth <= 0) continue;

			int y = listTop + i * 12;
			int lineX = leftX + 8 + depth * 8 - 6;
			drawRect(lineX, y + 12 / 2, leftX + 8 + depth * 8 - 1, y + 12 / 2 + 1, lineColor);
		}
	}

	private void drawTargetIcon(TerminalTarget target, int x, int y) {
		if(target.lagrange && target.percent >= 100) {
			GL11.glPushMatrix();
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			GL11.glEnable(GL11.GL_BLEND);
			GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
			mc.getTextureManager().bindTexture(LAGRANGE_LASER_ICON);
			GL11.glTranslatef(x, y, 0.0F);
			GL11.glScalef(0.625F, 0.625F, 1.0F);
			func_146110_a(0, 0, 0, 0, 16, 16, 16, 16);
			GL11.glPopMatrix();
			GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
			return;
		}

		ItemStack icon;
		if(target.lagrange) icon = new ItemStack(ModItems.sat_gerald);
		else if(!target.station && target.item != null) icon = target.item;
		else icon = new ItemStack(ModItems.orbital_station_module);
		drawItemIcon(icon, x, y);
	}

	private void drawItemIcon(ItemStack stack, int x, int y) {
		GL11.glPushMatrix();
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		RenderHelper.enableGUIStandardItemLighting();
		GL11.glEnable(GL12.GL_RESCALE_NORMAL);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glTranslatef(x, y, 0.0F);
		GL11.glScalef(0.625F, 0.625F, 1.0F);
		itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, 0, 0);
		GL11.glPopMatrix();
		RenderHelper.disableStandardItemLighting();
		GL11.glDisable(GL12.GL_RESCALE_NORMAL);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private String capabilityText(String key, int maxDeltaV, boolean can, boolean shortForm) {
		String name = I18nUtil.resolveKey(key, maxDeltaV);
		if(shortForm) {
			int cut = name.indexOf(" (");
			if(cut > 0) name = name.substring(0, cut);
		}
		String state = I18nUtil.resolveKey(can ? "gui.space_terminal.yes" : "gui.space_terminal.no");
		return I18nUtil.resolveKey("gui.space_terminal.capability", name, state);
	}

	private boolean needsDisk(CelestialBody body, boolean station) {
		return terminal.disk == null && (station || start != body) && !RoutePlanner.isStarTarget(start, body);
	}

	private boolean canWrite() {
		if(terminal.plate == null) return false;
		if(needsDisk(target, selectedStation != null)) return false;
		return route != null && route.valid;
	}

	private boolean isCurrentSelection(CelestialBody body, TerminalTarget station) {
		if(station != null) {
			return selectedStation != null && selectedStation.x == station.x && selectedStation.z == station.z;
		}
		return selectedStation == null && body == target;
	}

	private static String bodyName(CelestialBody body) {
		return ItemRoutePlate.bodyName(body != null ? body.id : null);
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		if(mouseX >= 0 && mouseX < centerX0 && !isLeftSlot(mouseX, mouseY)) {
			if(button == 0 && clickTabs(mouseX, mouseY)) return;
			if(button == 0 || button == 1) {
				if(galaxyMode()) clickGalaxyRow(mouseX, mouseY, button);
				else clickRow(mouseX, mouseY, button);
			}
			return;
		}

		if(button == 0 || button == 1) {
			if(insideMap(mouseX, mouseY)) cancelFocusAnimation();

			if(galaxyMode()) {
				RenderSpaceTerminal.GalaxyStar mapStar = galaxyStarAtMap(mouseX, mouseY);
				if(mapStar != null) {
					if(button == 0) applyGalaxyClick(mapStar);
					return;
				}
				if(button == 0 && insideMap(mouseX, mouseY)) {
					startPan();
					return;
				}
			} else {
				if(clickRow(mouseX, mouseY, button)) return;
				TerminalTarget mapStation = stationAtMap(mouseX, mouseY);
				if(mapStation != null) {
					if(button == 0) applyStationClick(mapStation);
					return;
				}
				CelestialBody mapBody = bodyAtMap(mouseX, mouseY);
				if(mapBody != null && applyBodyClick(mapBody, button)) return;
				if(button == 0 && insideMap(mouseX, mouseY)) {
					startPan();
					return;
				}
			}
		}

		superMouseInput(mouseX, mouseY, button, 0L, MOUSE_CLICKED);
	}

	private void startPan() {
		cancelZoomSmoothing();
		draggingMap = true;
		dragStartX = preciseMouseX();
		dragStartY = preciseMouseY();
		dragStartPanX = panX;
		dragStartPanY = panY;
	}

	private boolean clickTabs(int mouseX, int mouseY) {
		if(!tabsVisible()) return false;

		int x = leftX + 4;
		int y = top + 4;
		if(mouseY < y || mouseY >= y + TAB_HEIGHT) return false;

		int width = leftW - 8;
		if(mouseX < x || mouseX >= x + width) return false;

		setTab(mouseX < x + width / 2 ? TAB_SYSTEM : TAB_GALAXY);
		return true;
	}

	private void setTab(int id) {
		if(tab == id) return;

		tab = id;
		listScroll = 0;
		cancelZoomSmoothing();
		cancelFocusAnimation();
	}

	private static final int MOUSE_CLICKED = 0;
	private static final int MOUSE_MOVED_OR_UP = 1;
	private static final int MOUSE_CLICK_MOVE = 2;

	private void superMouseInput(int mouseX, int mouseY, int button, long timeSinceLastClick, int action) {
		int oldGuiLeft = guiLeft;
		int oldXSize = xSize;
		guiLeft = 0;
		xSize = centerX1;
		shiftSlotsX(oldGuiLeft);
		try {
			if(action == MOUSE_CLICKED) {
				super.mouseClicked(mouseX, mouseY, button);
			} else if(action == MOUSE_MOVED_OR_UP) {
				super.mouseMovedOrUp(mouseX, mouseY, button);
			} else {
				super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
			}
		} finally {
			shiftSlotsX(-oldGuiLeft);
			guiLeft = oldGuiLeft;
			xSize = oldXSize;
		}
	}

	private void shiftSlotsX(int delta) {
		for(int i = 0; i < inventorySlots.inventorySlots.size(); i++) {
			Slot slot = (Slot) inventorySlots.inventorySlots.get(i);
			slot.xDisplayPosition += delta;
		}
	}

	private boolean isLeftSlot(int mouseX, int mouseY) {
		if(mouseY < plateY + 1 || mouseY >= plateY + 17) return false;
		return mouseX >= diskX + 1 && mouseX < diskX + 17
			|| mouseX >= plateX + 1 && mouseX < plateX + 17;
	}

	@Override
	protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
		superMouseInput(mouseX, mouseY, clickedMouseButton, timeSinceLastClick, MOUSE_CLICK_MOVE);
	}

	@Override
	protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
		superMouseInput(mouseX, mouseY, button, 0L, MOUSE_MOVED_OR_UP);

		if(button == 0) {
			draggingMap = false;
		}
	}

	private boolean clickRow(int mouseX, int mouseY, int button) {
		if(mouseX < leftX + 4 || mouseX >= leftX + leftW - 4 || mouseY < listTop || mouseY >= bodyListBottom) return false;

		int index = listScroll + (mouseY - listTop) / 12;
		if(index < 0 || index >= rows.size()) return false;

		cancelZoomSmoothing();

		Row row = rows.get(index);
		if(row.body != null) {
			if(star != null) {
				double[] point = RenderSpaceTerminal.bodyMapPosition(star, row.body, nowTick, mapScale());
				if(point != null) focusMap(point[0], point[1], point[2]);
			}
			return applyBodyClick(row.body, button);
		}

		TerminalTarget entry = row.target;
		if(star != null) {
			CelestialBody body = CelestialRegistry.byId(entry.bodyId);
			if(body != null) {
				RenderSpaceTerminal.StationMapPos position = RenderSpaceTerminal.stationMapPosition(star, body, nowTick, mapScale(), entry.x, entry.z);
				if(position != null) focusMap(position.x, position.y, position.orbitRadius * 2D);
			}
		}
		if(button != 0 || !entry.station) return true;

		applyStationClick(entry);
		return true;
	}

	private void clickGalaxyRow(int mouseX, int mouseY, int button) {
		if(mouseX < leftX + 4 || mouseX >= leftX + leftW - 4 || mouseY < listTop || mouseY >= bodyListBottom) return;

		int index = listScroll + (mouseY - listTop) / 12;
		if(index < 0 || index >= galaxyRows.size()) return;

		cancelZoomSmoothing();

		RenderSpaceTerminal.GalaxyStar row = galaxyRows.get(index);
		focusGalaxyRow(row);
		if(button == 0) applyGalaxyClick(row);
	}

	private void focusGalaxyRow(RenderSpaceTerminal.GalaxyStar row) {
		double scale = galaxyScale();
		double radius = RenderSpaceTerminal.galaxySunSize(scale);

		if(StarRingsSavedData.KERBOL.equals(row.key)) {
			focusMap(0D, 0D, radius);
		} else if(row.distant != null) {
			focusMap(row.x * scale, row.y * scale, radius);
		}
	}

	private void applyGalaxyClick(RenderSpaceTerminal.GalaxyStar row) {
		if(isGalaxySelected(row) && canWriteGalaxy(row)) {
			click();
			sendGalaxyWrite(row);
			return;
		}

		selectedGalaxyKey = row.key;
		selectedStation = null;
	}

	private void sendGalaxyWrite(RenderSpaceTerminal.GalaxyStar row) {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("target", CelestialRegistry.kerbol().id);
		data.setTag("flybys", new NBTTagList());
		if(!StarRingsSavedData.KERBOL.equals(row.key)) data.setString("star", row.key);
		send(data);
	}

	private void applyStationClick(TerminalTarget station) {
		if(isCurrentSelection(CelestialRegistry.byId(station.bodyId), station) && canWrite()) {
			click();
			sendWrite();
			return;
		}

		selectStation(station);
	}

	private void selectStation(TerminalTarget station) {
		CelestialBody body = CelestialRegistry.byId(station.bodyId);
		if(body == null) return;

		selectedStation = station;
		setTarget(body);
	}

	private void setTarget(CelestialBody body) {
		target = body;
		flybys.remove(body);
		if(target == start) flybys.clear();
		recomputeRoute();
	}

	private boolean applyBodyClick(CelestialBody body, int button) {
		if(body == null) return false;
		if(body == star && !RoutePlanner.isStarTarget(start, star)) return true;

		if(button == 1) {
			if(flybys.remove(body)) {
				recomputeRoute();
				return true;
			}
			return false;
		}

		if(button != 0) return false;

		if(Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) {
			if(!canAddFlyby(body)) return true;
			flybys.add(body);
			recomputeRoute();
			return true;
		}

		if(body == target && selectedStation == null && canWrite()) {
			click();
			sendWrite();
			return true;
		}

		selectedStation = null;
		setTarget(body);
		return true;
	}

	private boolean canAddFlyby(CelestialBody body) {
		if(body == target || body.parent == null) return false;
		if(flybys.size() >= RoutePlanner.MAX_FLYBYS) return false;
		if(flybys.contains(body)) return false;
		return true;
	}

	@Override
	public void handleMouseInput() {
		super.handleMouseInput();

		if(mc == null || Mouse.getEventButton() != -1) return;

		int scroll = Mouse.getEventDWheel();
		if(scroll == 0) return;

		int mouseX = Mouse.getEventX() * width / mc.displayWidth;
		int mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1;

		if(insideMap(mouseX, mouseY)) {
			zoomAt(mouseX, mouseY, scroll);
			return;
		}

		if(mouseX >= leftX && mouseX < leftX + leftW && mouseY >= listTop && mouseY < bodyListBottom) {
			listScroll += scroll > 0 ? -1 : 1;
			if(listScroll < 0) listScroll = 0;
		}
	}

	private boolean insideMap(int mouseX, int mouseY) {
		return mouseX >= centerX0 && mouseX < centerX1
			&& mouseY >= centerY0 && mouseY < centerY1;
	}

	private void zoomAt(int mouseX, int mouseY, int scroll) {
		cancelFocusAnimation();

		if(!zoomSmoothing) zoomTarget = zoom;

		double newZoom = scroll > 0 ? zoomTarget * ZOOM_STEP : zoomTarget / ZOOM_STEP;
		newZoom = MathHelper.clamp_double(newZoom, ZOOM_MIN, ZOOM_MAX);
		if(newZoom == zoomTarget) return;

		int cx = mapCenterX();
		int cy = mapCenterY();
		zoomAnchorOffsetX = mouseX - cx;
		zoomAnchorOffsetY = mouseY - cy;
		zoomAnchorMapX = (zoomAnchorOffsetX - panX) / zoom;
		zoomAnchorMapY = (zoomAnchorOffsetY - panY) / zoom;

		zoomTarget = newZoom;
		zoomSmoothing = true;
		zoomSmoothLast = System.currentTimeMillis();
	}

	private void updateMouseNavigation() {
		if(draggingMap) {
			panX = dragStartPanX + (preciseMouseX() - dragStartX);
			panY = dragStartPanY + (preciseMouseY() - dragStartY);
			clampPan();
		} else if(zoomSmoothing) {
			updateZoomSmoothing();
		}
	}

	private void updateZoomSmoothing() {
		long now = System.currentTimeMillis();
		double dt = Math.max(0D, (now - zoomSmoothLast) / 1000D);
		zoomSmoothLast = now;

		double factor = 1D - Math.exp(-dt * 1000D / ZOOM_SMOOTH_MS);
		zoom += (zoomTarget - zoom) * factor;

		if(Math.abs(zoomTarget - zoom) < 0.0001D) {
			zoom = zoomTarget;
			zoomSmoothing = false;
		}

		panX = zoomAnchorOffsetX - zoomAnchorMapX * zoom;
		panY = zoomAnchorOffsetY - zoomAnchorMapY * zoom;
		clampPan();
	}

	private void cancelZoomSmoothing() {
		zoomSmoothing = false;
		zoomTarget = zoom;
	}

	private double preciseMouseX() {
		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		return Mouse.getX() / (double)resolution.getScaleFactor();
	}

	private double preciseMouseY() {
		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		return height - Mouse.getY() / (double)resolution.getScaleFactor() - 1D;
	}

	private void focusMap(double x, double y, double radius) {
		double oldZoom = zoom;
		double newZoom = oldZoom;

		if(radius > 0D) {
			double half = Math.min((centerX1 - centerX0) / 2.0D, (centerY1 - centerY0) / 2.0D);
			double target = Math.max(24D, half * 0.55D);
			newZoom = MathHelper.clamp_double(oldZoom * target / radius, ZOOM_MIN, ZOOM_MAX);
		}

		focusAnimating = true;
		focusAnimStart = System.currentTimeMillis();
		focusStartZoom = oldZoom;
		focusStartPanX = panX;
		focusStartPanY = panY;
		focusTargetZoom = newZoom;
		focusMapX = x / oldZoom;
		focusMapY = y / oldZoom;
		focusTargetPanX = -focusMapX * newZoom;
		focusTargetPanY = -focusMapY * newZoom;
	}

	private void updateFocusAnimation() {
		if(!focusAnimating) return;

		long elapsed = System.currentTimeMillis() - focusAnimStart;
		double t = MathHelper.clamp_double(elapsed / (double)FOCUS_ANIM_MS, 0D, 1D);
		double eased = 1D - (1D - t) * (1D - t) * (1D - t);

		zoom = focusStartZoom + (focusTargetZoom - focusStartZoom) * eased;
		double offsetX = focusStartPanX + focusMapX * focusStartZoom;
		double offsetY = focusStartPanY + focusMapY * focusStartZoom;
		panX = offsetX * (1D - eased) - focusMapX * zoom;
		panY = offsetY * (1D - eased) - focusMapY * zoom;
		clampPan();

		if(t >= 1D) {
			zoom = focusTargetZoom;
			panX = focusTargetPanX;
			panY = focusTargetPanY;
			clampPan();
			focusAnimating = false;
		}
	}

	private void cancelFocusAnimation() {
		focusAnimating = false;
	}

	private int mapCenterX() {
		return (centerX0 + centerX1) / 2;
	}

	private int mapCenterY() {
		return (centerY0 + centerY1) / 2;
	}

	private double mapScale() {
		return fitScale() * zoom;
	}

	private double fitScale() {
		double halfW = (centerX1 - centerX0) / 2.0D;
		double halfH = (centerY1 - centerY0) / 2.0D;
		double half = Math.min(halfW, halfH);
		return Math.max(0.0001D, (half - 10.0D) / 2.4D);
	}

	private void clampPan() {
		double halfW = (centerX1 - centerX0) / 2.0D;
		double halfH = (centerY1 - centerY0) / 2.0D;
		double radius = 2.4D * fitScale() * zoom;

		double limitX = halfW + radius;
		double limitY = halfH + radius;
		panX = MathHelper.clamp_double(panX, -limitX, limitX);
		panY = MathHelper.clamp_double(panY, -limitY, limitY);
	}

	private void sendWrite() {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("target", target.id);

		NBTTagList list = new NBTTagList();
		for(int i = 0; i < flybys.size(); i++) {
			list.appendTag(new NBTTagString(flybys.get(i).id));
		}
		data.setTag("flybys", list);

		if(selectedStation != null) {
			data.setInteger("stationX", selectedStation.x);
			data.setInteger("stationZ", selectedStation.z);
		}

		send(data);
	}

	private void send(NBTTagCompound data) {
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, terminal.xCoord, terminal.yCoord, terminal.zCoord));
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}

	@Override
	@Optional.Method(modid = "NotEnoughItems")
	public boolean hideItemPanelSlot(GuiContainer gc, int x, int y, int w, int h) {
		// COMPAT(NEI): NEI keeps laying out the hidden bookmark grid left of guiLeft, and a held item over that grid is deleted or dropped; the left panel with the disk/plate slots owns this column
		return x < centerX0;
	}

	@Override
	@Optional.Method(modid = "NotEnoughItems")
	public VisiblityData modifyVisiblity(GuiContainer gc, VisiblityData vd) {
		vd.showBookmarkPanel = false;
		vd.showUtilityButtons = false;
		// COMPAT(NEI): NEI drops the centred search field when height - ySize <= 40, and this GUI spans the full screen height
		vd.showSearchSection = true;
		return vd;
	}

	private static class TooltipLine {
		final ItemStack icon;
		final String text;
		final int color;
		final int indent;

		TooltipLine(ItemStack icon, String text, int color, int indent) {
			this.icon = icon;
			this.text = text;
			this.color = color;
			this.indent = indent;
		}
	}

	private static class StationMarker {
		final TerminalTarget target;
		final RenderSpaceTerminal.StationMapPos position;

		StationMarker(TerminalTarget target, RenderSpaceTerminal.StationMapPos position) {
			this.target = target;
			this.position = position;
		}
	}

	private static class TerminalTarget {
		boolean station;
		boolean lagrange;
		int percent;
		int x;
		int z;
		String name = "";
		String bodyId = "";
		boolean occupied;
		String type = "";
		ItemStack item;
	}

	private static class Row {
		final CelestialBody body;
		final TerminalTarget target;

		Row(CelestialBody body, TerminalTarget target) {
			this.body = body;
			this.target = target;
		}
	}
}
