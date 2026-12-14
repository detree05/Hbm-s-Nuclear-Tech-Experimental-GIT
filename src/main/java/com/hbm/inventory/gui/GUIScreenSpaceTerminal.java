package com.hbm.inventory.gui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.config.ClientConfig;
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
import com.hbm.main.ModEventHandlerClient;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.render.tileentity.RenderSpaceTerminal;
import com.hbm.saveddata.StarRingsSavedData;
import com.hbm.tileentity.machine.TileEntityLaunchpadLambda;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket;
import com.hbm.tileentity.machine.TileEntitySpaceTerminal;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.InventoryPlayer;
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
	private static final ResourceLocation SHEET = new ResourceLocation(RefStrings.MODID, "textures/gui/machine/gui_space_terminal.png");
	private static final ResourceLocation STARMAP = new ResourceLocation(RefStrings.MODID, "textures/gui/starmap3.png");

	private static final double ZOOM_MIN = 1D;
	private static final double ZOOM_MAX = 64D;
	private static final double ZOOM_STEP = 1.25D;
	private static final double ZOOM_SMOOTH_MS = 120D;
	private static final double GALAXY_SWITCH = 0.25D;

	private static final double TICKER_SPEED = 30D;

	private final TileEntitySpaceTerminal terminal;

	private CelestialBody start;
	private CelestialBody star;
	private CelestialBody target;
	private final List<CelestialBody> flybys = new ArrayList<CelestialBody>();
	private final Set<String> visibleBodyIds = new HashSet<String>();

	private RouteResult route;
	private RouteResult hoverRoute;
	private CelestialBody hoverRouteBody;
	private List<CelestialBody> hoverRouteFlybys;
	private RouteResult kerbolRoute;
	private RouteResult artificialRoute;
	private long nowTick;

	private final List<RenderSpaceTerminal.ActiveFlight> activeFlights = new ArrayList<RenderSpaceTerminal.ActiveFlight>();
	private final List<RenderSpaceTerminal.GalaxyFlight> galaxyFlights = new ArrayList<RenderSpaceTerminal.GalaxyFlight>();
	private final List<RenderSpaceTerminal.GalaxyStar> galaxyStars = new ArrayList<RenderSpaceTerminal.GalaxyStar>();
	private RenderSpaceTerminal.GalaxyStar kerbolGalaxyStar;
	private String selectedGalaxyKey;
	private NBTTagList lastFlights;

	private final List<TerminalTarget> targets = new ArrayList<TerminalTarget>();
	private final List<StationMarker> mapStations = new ArrayList<StationMarker>();
	private NBTTagList lastTargets;
	private TerminalTarget selectedStation;
	private ItemStack lastDisk;
	private int lastGalaxySync;

	private int centerX0;
	private int centerX1;
	private int centerY0;
	private int centerY1;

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
	private boolean zoomCenter;
	private long zoomSmoothLast;
	private double zoomAnchorMapX;
	private double zoomAnchorMapY;
	private double zoomAnchorOffsetX;
	private double zoomAnchorOffsetY;

	private List<String> splashes;
	private List<String> modSplashes;
	private String tickerText;
	private final Random tickerRandom = new Random();
	private double tickerX;
	private long tickerLast;

	public GUIScreenSpaceTerminal(InventoryPlayer invPlayer, TileEntitySpaceTerminal terminal) {
		super(new ContainerSpaceTerminal(invPlayer, terminal));
		this.terminal = terminal;
		this.xSize = 256;
		this.ySize = 256;
	}

	@Override
	public void initGui() {
		super.initGui();
		centerX0 = guiLeft + 9;
		centerX1 = guiLeft + 247;
		centerY0 = guiTop + 9;
		centerY1 = guiTop + 134;

		if(start == null) {
			start = CBT_Temperature.getBodyAt(terminal.getWorldObj(), terminal.xCoord, terminal.zCoord);
			star = start != null && start.getStar() != null ? start.getStar() : CelestialRegistry.kerbol();

			buildVisibleBodies();
			target = start;
			recomputeRoute();
			if(start != null) {
				kerbolRoute = RoutePlanner.plan(start, CelestialRegistry.kerbol(), new ArrayList<CelestialBody>());
				artificialRoute = RoutePlanner.planArtificial(start);
			}
		}
		buildGalaxyStars();
		lastDisk = terminal.disk;
		lastGalaxySync = StarRingsClient.getSyncCounter();
	}

	private boolean galaxyAvailable() {
		return start != null && start.parent != null && start.getStar() == CelestialRegistry.kerbol();
	}

	private boolean galaxyMode() {
		return galaxyAvailable() && zoom < GALAXY_SWITCH;
	}

	private double zoomMin() {
		return galaxyAvailable() ? 1D / 16D : ZOOM_MIN;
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
			if(from.getStar() != star) continue;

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
	}

	private void buildVisibleBodies() {
		visibleBodyIds.clear();
		visibleBodyIds.add(star.id);
		if(start != null) visibleBodyIds.add(start.id);

		Set<String> disk = new HashSet<String>(PlanetaryData.getDiskBodies(terminal.disk));
		for(CelestialBody body : CelestialRegistry.all()) {
			if(body.parent == null || body.isStandalone()) continue;
			if(body.getStar() != star) continue;
			if(!disk.contains(body.id)) continue;
			visibleBodyIds.add(body.id);
		}
	}

	private void buildGalaxyStars() {
		galaxyStars.clear();
		kerbolGalaxyStar = null;
		if(!galaxyAvailable()) return;

		kerbolGalaxyStar = new RenderSpaceTerminal.GalaxyStar(StarRingsSavedData.KERBOL, bodyName(CelestialRegistry.kerbol()), 0D, 0D);

		List<Integer> ids = new ArrayList<Integer>(PlanetaryData.getDiskSatIds(terminal.disk));
		Collections.sort(ids);

		for(int i = 0; i < ids.size(); i++) {
			int frequency = ids.get(i);
			String key = StarRingsSavedData.artificialKey(frequency);
			StarRingsSavedData.Star savedStar = StarRingsClient.getStar(key);
			if(savedStar == null) continue;

			Random random = new Random(frequency * 31L + 7L);
			float t = (float) random.nextDouble();
			float[] hue = { 1.0F, 0.25F + 0.65F * t, 0.1F + 0.35F * t };
			double size = 0.5D + 0.5D * random.nextDouble();

			float[] fuelTint = StarRingsClient.getFuelTint(key);
			float[] tint = savedStar.lit && fuelTint != null ? fuelTint : hue;

			galaxyStars.add(new RenderSpaceTerminal.GalaxyStar(key, I18nUtil.resolveKey("star.artificial", frequency), SolarSystem.getArtificialStar(frequency),
				savedStar.sections, StarRingsClient.getAppeared(key), savedStar.lit, tint, size));
		}

		Random unknownRandom = new Random(((long) terminal.xCoord * 73856093L) ^ ((long) terminal.zCoord * 19349663L) ^ ((long) terminal.yCoord * 83492791L));
		double unknownX = 0D;
		double unknownY = 0D;
		double bestClearance = -1D;
		for(int i = 0; i < 16; i++) {
			double angle = unknownRandom.nextDouble() * 2D * Math.PI;
			double distance = 0.5D + 0.5D * unknownRandom.nextDouble();
			double x = Math.cos(angle) * distance;
			double y = Math.sin(angle) * distance;

			double clearance = Double.MAX_VALUE;
			for(int j = 0; j < galaxyStars.size(); j++) {
				RenderSpaceTerminal.GalaxyStar sun = galaxyStars.get(j);
				double dx = x - sun.x;
				double dy = y - sun.y;
				clearance = Math.min(clearance, dx * dx + dy * dy);
			}
			if(clearance > bestClearance) {
				bestClearance = clearance;
				unknownX = x;
				unknownY = y;
			}
		}
		galaxyStars.add(new RenderSpaceTerminal.GalaxyStar(StarRingsSavedData.NEW_ARTIFICIAL, I18nUtil.resolveKey("star.artificial_new"), unknownX, unknownY));

		if(selectedGalaxyKey != null && findGalaxyStar(selectedGalaxyKey) == null) {
			selectedGalaxyKey = null;
		}
	}

	private RenderSpaceTerminal.GalaxyStar findGalaxyStar(String key) {
		if(StarRingsSavedData.KERBOL.equals(key)) return kerbolGalaxyStar;
		for(int i = 0; i < galaxyStars.size(); i++) {
			if(key.equals(galaxyStars.get(i).key)) return galaxyStars.get(i);
		}
		return null;
	}

	private boolean isGalaxySelected(RenderSpaceTerminal.GalaxyStar row) {
		return row.key.equals(selectedGalaxyKey);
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
			buildVisibleBodies();
			recomputeRoute();
			galaxyDirty = true;
		}

		int sync = StarRingsClient.getSyncCounter();
		if(sync != lastGalaxySync) {
			lastGalaxySync = sync;
			galaxyDirty = true;
		}

		if(galaxyDirty) buildGalaxyStars();
	}

	@Override
	protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
		refreshActiveFlights();
		refreshTargets();

		GL11.glColor4f(1F, 1F, 1F, 1F);
		mc.getTextureManager().bindTexture(SHEET);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, 256, 256);

		drawStarfield();

		drawMap(partialTicks);

		if(terminal.disk == null) drawSlotIcon(guiLeft + 8, guiTop + 140, 0);
		if(terminal.plate == null) drawSlotIcon(guiLeft + 26, guiTop + 140, 16);

		drawTicker();
	}

	private void loadSplashes() {
		splashes = new ArrayList<String>();
		try {
			InputStream stream = mc.getResourceManager().getResource(new ResourceLocation("texts/splashes.txt")).getInputStream();
			BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
			try {
				String line;
				while((line = reader.readLine()) != null) {
					line = line.trim();
					if(!line.isEmpty()) splashes.add(line);
				}
			} finally {
				reader.close();
			}
		} catch(IOException e) {
			splashes.clear();
		}
		modSplashes = ClientConfig.MAIN_MENU_WACKY_SPLASHES.get() ? Arrays.asList(ModEventHandlerClient.WACKY_SPLASHES) : Collections.<String>emptyList();
	}

	private String nextSplash() {
		List<String> pool;
		if(modSplashes.isEmpty()) pool = splashes;
		else if(splashes.isEmpty()) pool = modSplashes;
		else pool = tickerRandom.nextInt(4) == 0 ? modSplashes : splashes;
		int size = pool.size();
		int index = tickerRandom.nextInt(size);
		if(size > 1 && pool.get(index).equals(tickerText)) index = (index + 1) % size;
		return pool.get(index);
	}

	private void updateTicker() {
		if(splashes == null) {
			loadSplashes();
			tickerLast = Minecraft.getSystemTime();
		}
		if(splashes.isEmpty() && modSplashes.isEmpty()) return;

		long now = Minecraft.getSystemTime();
		double dt = (now - tickerLast) / 1000D;
		tickerLast = now;
		tickerX -= dt * TICKER_SPEED;

		if(tickerText == null || tickerX + fontRendererObj.getStringWidth(tickerText) <= 0D) {
			tickerText = nextSplash();
			tickerX = 199;
		}
	}

	private void drawTicker() {
		updateTicker();
		if(tickerText == null) return;

		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		int sf = resolution.getScaleFactor();
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor((guiLeft + 48) * sf, mc.displayHeight - (guiTop + 141 + 14) * sf, 199 * sf, 14 * sf);

		fontRendererObj.drawString(tickerText, guiLeft + 48 + (int)Math.round(tickerX), guiTop + 144, 0x00FF00);

		GL11.glDisable(GL11.GL_SCISSOR_TEST);
		GL11.glColor4f(1F, 1F, 1F, 1F);
	}

	private void drawStarfield() {
		int mapW = centerX1 - centerX0;
		int mapH = centerY1 - centerY0;
		double u = MathHelper.clamp_double((1024D - mapW) / 2D - panX * 0.05D, 0D, 1024D - mapW);
		double v = MathHelper.clamp_double((1024D - mapH) / 2D - panY * 0.05D, 0D, 1024D - mapH);

		mc.getTextureManager().bindTexture(STARMAP);
		func_146110_a(centerX0, centerY0, (float) u, (float) v, mapW, mapH, 1024F, 1024F);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		updateMouseNavigation();
		super.drawScreen(mouseX, mouseY, partialTicks);
		if(galaxyMode()) drawGalaxyMapHover(mouseX, mouseY);
		else drawMapHover(mouseX, mouseY);
	}

	private void drawSlotIcon(int x, int y, int u) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		mc.getTextureManager().bindTexture(SLOT_ICONS);
		func_146110_a(x, y, u, 0, 16, 16, 32, 16);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private CelestialBody bodyAtMap(int mouseX, int mouseY) {
		if(!insideMap(mouseX, mouseY)) return null;

		return RenderSpaceTerminal.pickBody(star, visibleBodyIds, nowTick, mapScale(),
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

		int maxTextW = Math.max(24, Math.min(width / 3, 190) - 28);
		List<TooltipLine> wrapped = new ArrayList<TooltipLine>();

		boolean starOnly = hovered == star && station == null && !RoutePlanner.isStarTarget(start, star);
		if(starOnly) {
			wrapTooltipText(wrapped, label, 0x9FD8FF, maxTextW);
		} else {
			wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.target", label), 0x8CFF9E, maxTextW);
		}

		if(station == null) {
			addTargetTooltipLines(wrapped, hovered, maxTextW);
		}

		if(!starOnly) {
			String flybyText = I18nUtil.resolveKey("gui.space_terminal.none");
			if(!flybys.isEmpty()) {
				List<String> flybyIds = new ArrayList<String>();
				for(int i = 0; i < flybys.size(); i++) flybyIds.add(flybys.get(i).id);
				flybyText = ItemRoutePlate.formatRoute(flybyIds);
			}
			wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.flybys", flybyText), 0xFFD86A, maxTextW);

			RouteResult result = hoveredRoute(hovered);
			if(result == null) {
				wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.no_route"), 0x5C8095, maxTextW);
			} else if(!result.valid) {
				wrapTooltipText(wrapped, I18nUtil.resolveKey(result.errorKey), 0xFF6A6A, maxTextW);
			} else {
				wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.delta_v", Integer.toString((int)Math.round(result.deltaV))), 0x9FD8FF, maxTextW);
				wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.flight", ItemRoutePlate.formatFlight(result.compressedFlightTicks)), 0x9FD8FF, maxTextW);
				boolean starRoute = RoutePlanner.isStarTarget(start, hovered);
				addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_lambda), "gui.space_terminal.lambda", TileEntityLaunchpadLambda.MAX_ROUTE_DELTA_V, result.deltaV, starRoute, maxTextW);
				addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_soyuz), "gui.space_terminal.soyuz", TileEntityLaunchpadRocket.MAX_ROUTE_DELTA_V, result.deltaV, starRoute, maxTextW);
				addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_lambda_ftl), "gui.space_terminal.lambda_ftl", TileEntityLaunchpadLambda.MAX_ROUTE_DELTA_V_FTL, result.deltaV, false, maxTextW);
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
			wrapped.add(new TooltipLine(null, null, "", 0, 0));
			wrapTooltipText(wrapped, I18nUtil.resolveKey(hintKey), 0x5C8095, maxTextW);
		}

		drawTooltipAt(wrapped, mouseX, mouseY);
	}

	private void addTargetTooltipLines(List<TooltipLine> out, CelestialBody body, int maxTextW) {
		for(int i = 0; i < targets.size(); i++) {
			TerminalTarget target = targets.get(i);
			if(target.bodyId == null || !target.bodyId.equals(body.id)) continue;

			String label;
			int color;
			if(target.station) {
				label = target.occupied
					? I18nUtil.resolveKey("gui.space_terminal.target_row_occupied", stationName(target))
					: stationName(target);
				color = target == selectedStation ? 0x8CFF9E : 0x9FD8FF;
			} else {
				label = satelliteName(target);
				color = 0x5C8095;
			}
			wrapTooltipText(out, null, target, label, color, 12, maxTextW);
		}
	}

	private void wrapTooltipText(List<TooltipLine> out, String text, int color, int maxTextW) {
		wrapTooltipText(out, null, null, text, color, 0, maxTextW);
	}

	private void wrapTooltipText(List<TooltipLine> out, ItemStack icon, TerminalTarget targetIcon, String text, int color, int indent, int maxTextW) {
		int textW = Math.max(1, maxTextW - indent);
		@SuppressWarnings("unchecked")
		List<String> parts = fontRendererObj.listFormattedStringToWidth(text, textW);
		if(parts.isEmpty()) parts.add("");

		for(int i = 0; i < parts.size(); i++) {
			out.add(new TooltipLine(i == 0 ? icon : null, i == 0 ? targetIcon : null, parts.get(i), color, indent));
		}
	}

	private void addCapabilityTooltip(List<TooltipLine> out, ItemStack icon, String key, int maxDeltaV, double deltaV, boolean never, int maxTextW) {
		boolean can = !never && deltaV <= maxDeltaV;
		int textW = Math.max(1, maxTextW - 12);
		String text = capabilityText(key, maxDeltaV, can, false);
		if(fontRendererObj.getStringWidth(text) > textW) text = capabilityText(key, maxDeltaV, can, true);
		wrapTooltipText(out, icon, null, text, can ? 0x8CFF9E : 0x7A4040, 12, maxTextW);
	}

	private void drawTooltipAt(List<TooltipLine> lines, int mouseX, int mouseY) {
		int contentW = 0;
		for(int i = 0; i < lines.size(); i++) {
			TooltipLine line = lines.get(i);
			contentW = Math.max(contentW, line.indent + fontRendererObj.getStringWidth(line.text));
		}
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

		drawGradientRect(x, y, x + w, y + h, 0xF0100010, 0xF0100010);
		drawGradientRect(x - 1, y - 1, x + w + 1, y, 0x505000FF, 0x5028007F);
		drawGradientRect(x - 1, y + h, x + w + 1, y + h + 1, 0x5028007F, 0x505000FF);
		drawGradientRect(x - 1, y - 1, x, y + h + 1, 0x505000FF, 0x5028007F);
		drawGradientRect(x + w, y - 1, x + w + 1, y + h + 1, 0x5028007F, 0x505000FF);

		for(int i = 0; i < lines.size(); i++) {
			TooltipLine line = lines.get(i);
			int lineY = y + 4 + i * 10;
			if(line.icon != null) drawItemIcon(line.icon, x + 4, lineY - 1);
			else if(line.targetIcon != null) drawTargetIcon(line.targetIcon, x + 4, lineY - 1);
			GL11.glDisable(GL11.GL_DEPTH_TEST);
			fontRendererObj.drawString(line.text, x + 4 + line.indent, lineY, line.color);
		}

		if(depth) GL11.glEnable(GL11.GL_DEPTH_TEST);
		itemRender.zLevel = prevItemZ;
		zLevel = prevZ;
	}

	private void drawMap(float partialTicks) {
		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		int sf = resolution.getScaleFactor();
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(centerX0 * sf, mc.displayHeight - centerY1 * sf, (centerX1 - centerX0) * sf, (centerY1 - centerY0) * sf);

		double celestialTicks = OrbitalMechanics.getCelestialTicks(terminal.getWorldObj(), partialTicks);

		GL11.glPushMatrix();
		GL11.glTranslatef((float)(mapCenterX() + panX), (float)(mapCenterY() + panY), 100F);

		if(galaxyMode()) {
			RenderSpaceTerminal.renderGalaxyMap(star, galaxyStars, selectedGalaxyKey, galaxyFlights, galaxyScale(), celestialTicks);
			drawGalaxyFlightIcons();
		} else {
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

			RenderSpaceTerminal.renderSystemMap(star, visibleBodyIds, nowTick, routeLine, encounters, activeFlights, mapScale());
			updateMapStations();
			drawStationOrbits();
			drawStationIcons();
			drawFlightIcons();
		}

		GL11.glPopMatrix();

		GL11.glDisable(GL11.GL_SCISSOR_TEST);
	}

	private double galaxyScale() {
		double half = Math.min((centerX1 - centerX0) / 2.0D, (centerY1 - centerY0) / 2.0D);
		return half * 13.6D * zoom;
	}

	private RenderSpaceTerminal.GalaxyStar galaxyStarAtMap(int mouseX, int mouseY) {
		if(!insideMap(mouseX, mouseY)) return null;

		double mapX = mouseX - (mapCenterX() + panX);
		double mapY = mouseY - (mapCenterY() + panY);
		double scale = galaxyScale();
		double radius = RenderSpaceTerminal.GALAXY_SUN_SIZE / 2D;
		double bestDistSq = radius * radius;

		RenderSpaceTerminal.GalaxyStar best = null;

		double kerbolDistSq = mapX * mapX + mapY * mapY;
		if(kerbolDistSq <= bestDistSq) {
			best = kerbolGalaxyStar;
			bestDistSq = kerbolDistSq;
		}

		for(int i = 0; i < galaxyStars.size(); i++) {
			RenderSpaceTerminal.GalaxyStar row = galaxyStars.get(i);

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

		wrapTooltipText(wrapped, row.name, 0x9FD8FF, maxTextW);
		if(row.distant != null) {
			String lightYears = String.format(Locale.US, "%.1f", row.distant.lightYears);
			wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.distance", lightYears), 0x9FD8FF, maxTextW);
		}

		RouteResult result = galaxyRoute(row);
		if(!result.valid) {
			wrapTooltipText(wrapped, I18nUtil.resolveKey(result.errorKey), 0xFF6A6A, maxTextW);
		} else {
			wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.delta_v", Integer.toString((int)Math.round(result.deltaV))), 0x9FD8FF, maxTextW);
			wrapTooltipText(wrapped, I18nUtil.resolveKey("gui.space_terminal.flight", ItemRoutePlate.formatFlight(result.compressedFlightTicks)), 0x9FD8FF, maxTextW);
			addCapabilityTooltip(wrapped, new ItemStack(ModItems.missile_lambda_ftl), "gui.space_terminal.lambda_ftl", TileEntityLaunchpadLambda.MAX_ROUTE_DELTA_V_FTL, result.deltaV, false, maxTextW);
		}

		String hintKey;
		if(terminal.plate == null) {
			hintKey = "gui.space_terminal.no_plate";
		} else if(result.valid && isGalaxySelected(row)) {
			hintKey = "gui.space_terminal.click_write";
		} else {
			hintKey = "gui.space_terminal.click_select";
		}
		wrapped.add(new TooltipLine(null, null, "", 0, 0));
		wrapTooltipText(wrapped, I18nUtil.resolveKey(hintKey), 0x5C8095, maxTextW);

		drawTooltipAt(wrapped, mouseX, mouseY);
	}

	private void updateMapStations() {
		mapStations.clear();

		for(int i = 0; i < targets.size(); i++) {
			TerminalTarget target = targets.get(i);
			if(!target.station && !target.lagrange) continue;
			if(target.bodyId == null || target.bodyId.isEmpty()) continue;
			if(!visibleBodyIds.contains(target.bodyId)) continue;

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
		return MathHelper.clamp_double(0.01D * mapScale(), Math.max(3D, 6D * Math.min(1D, zoom)), 16D);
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
		if(!insideMap(mouseX, mouseY)) return null;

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
		// 6 px floor shrinking below zoom 1, then sized like a body of map radius 0.0125 (the smallest rock), capped at the full 16 px icon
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
		if((button == 0 || button == 1) && insideMap(mouseX, mouseY)) {
			if(galaxyMode()) {
				RenderSpaceTerminal.GalaxyStar mapStar = galaxyStarAtMap(mouseX, mouseY);
				if(mapStar != null) {
					if(button == 0) applyGalaxyClick(mapStar);
					return;
				}
				if(button == 0) {
					startPan();
					return;
				}
			} else {
				TerminalTarget mapStation = stationAtMap(mouseX, mouseY);
				if(mapStation != null) {
					if(button == 0) applyStationClick(mapStation);
					return;
				}
				CelestialBody mapBody = bodyAtMap(mouseX, mouseY);
				if(mapBody != null && applyBodyClick(mapBody, button)) return;
				if(button == 0) {
					startPan();
					return;
				}
			}
		}

		super.mouseClicked(mouseX, mouseY, button);
	}

	private void startPan() {
		cancelZoomSmoothing();
		draggingMap = true;
		dragStartX = preciseMouseX();
		dragStartY = preciseMouseY();
		dragStartPanX = panX;
		dragStartPanY = panY;
	}

	@Override
	protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
		super.mouseMovedOrUp(mouseX, mouseY, button);

		if(button == 0) {
			draggingMap = false;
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
		}
	}

	private boolean insideMap(int mouseX, int mouseY) {
		return mouseX >= centerX0 && mouseX < centerX1
			&& mouseY >= centerY0 && mouseY < centerY1;
	}

	private void zoomAt(int mouseX, int mouseY, int scroll) {
		if(!zoomSmoothing) zoomTarget = zoom;

		double newZoom = scroll > 0 ? zoomTarget * ZOOM_STEP : zoomTarget / ZOOM_STEP;
		newZoom = MathHelper.clamp_double(newZoom, zoomMin(), ZOOM_MAX);
		if(newZoom == zoomTarget) return;

		if(zoomCenter && newZoom >= GALAXY_SWITCH) {
			zoomTarget = newZoom;
			return;
		}

		zoomCenter = zoom < GALAXY_SWITCH && newZoom >= GALAXY_SWITCH;
		if(!zoomCenter) {
			int cx = mapCenterX();
			int cy = mapCenterY();
			zoomAnchorOffsetX = mouseX - cx;
			zoomAnchorOffsetY = mouseY - cy;
			zoomAnchorMapX = (zoomAnchorOffsetX - panX) / zoom;
			zoomAnchorMapY = (zoomAnchorOffsetY - panY) / zoom;
		}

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

		if(zoomCenter) {
			panX -= panX * factor;
			panY -= panY * factor;
			if(!zoomSmoothing) {
				panX = 0D;
				panY = 0D;
				zoomCenter = false;
			}
		} else {
			panX = zoomAnchorOffsetX - zoomAnchorMapX * zoom;
			panY = zoomAnchorOffsetY - zoomAnchorMapY * zoom;
			clampPan();
		}
	}

	private void cancelZoomSmoothing() {
		zoomSmoothing = false;
		zoomTarget = zoom;
		zoomCenter = false;
	}

	private double preciseMouseX() {
		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		return Mouse.getX() / (double)resolution.getScaleFactor();
	}

	private double preciseMouseY() {
		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		return height - Mouse.getY() / (double)resolution.getScaleFactor() - 1D;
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
		return (half - 10.0D) / 2.4D;
	}

	private void clampPan() {
		double halfW = (centerX1 - centerX0) / 2.0D;
		double halfH = (centerY1 - centerY0) / 2.0D;
		double radius = galaxyMode() ? galaxyScale() * 1.05D : 2.4D * fitScale() * zoom;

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

	private static class TooltipLine {
		final ItemStack icon;
		final TerminalTarget targetIcon;
		final String text;
		final int color;
		final int indent;

		TooltipLine(ItemStack icon, TerminalTarget targetIcon, String text, int color, int indent) {
			this.icon = icon;
			this.targetIcon = targetIcon;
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
}
