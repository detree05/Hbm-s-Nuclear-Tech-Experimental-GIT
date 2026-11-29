package com.hbm.inventory.gui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.OrbitalMechanics;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.dim.route.RoutePlanner;
import com.hbm.dim.route.RouteResult;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toserver.NBTControlPacket;
import com.hbm.render.tileentity.RenderSpaceTerminal;
import com.hbm.render.util.CelestialBodyIconRenderer;
import com.hbm.tileentity.machine.TileEntityLaunchpadLambda;
import com.hbm.tileentity.machine.TileEntityLaunchpadRocket;
import com.hbm.tileentity.machine.TileEntitySpaceTerminal;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.MathHelper;

@SideOnly(Side.CLIENT)
public class GUIScreenSpaceTerminal extends GuiScreen {

	private static final int PAD = 8;
	private static final int ROW_H = 12;
	private static final int SCAN_SAMPLES = 128;
	private static final int SCAN_SAMPLES_FLYBYS = 80;

	private static final double ZOOM_MIN = 1D;
	private static final double ZOOM_MAX = 64D;
	private static final double ZOOM_STEP = 1.25D;

	private static final int PANEL_BG = 0xC0081018;
	private static final int PANEL_BORDER = 0xFF2E6B8A;
	private static final int STRIP_BG = 0xFF02060A;
	private static final int TEXT = 0x9FD8FF;
	private static final int TEXT_DIM = 0x5C8095;
	private static final int TEXT_TARGET = 0x8CFF9E;
	private static final int TEXT_FLYBY = 0xFFD86A;
	private static final int TEXT_FLIGHT = 0xA6F0FF;
	private static final int TEXT_ERROR = 0xFF6A6A;
	private static final int TEXT_BAD = 0x7A4040;
	private static final int BUTTON_BG = 0xFF123040;
	private static final int BUTTON_HOVER = 0xFF1E4C64;
	private static final int BUTTON_OFF = 0xFF0A141C;

	private final TileEntitySpaceTerminal terminal;

	private CelestialBody start;
	private CelestialBody star;
	private CelestialBody target;
	private final List<CelestialBody> flybys = new ArrayList<CelestialBody>();
	private final List<CelestialBody> bodies = new ArrayList<CelestialBody>();
	private final List<Integer> bodyDepth = new ArrayList<Integer>();

	private RoutePlanner.ScanResult scan;
	private int selected = -1;
	private long nowTick;

	private final List<RenderSpaceTerminal.ActiveFlight> activeFlights = new ArrayList<RenderSpaceTerminal.ActiveFlight>();
	private NBTTagList lastFlights;

	private int listScroll;

	private int leftX;
	private int leftW;
	private int top;
	private int leftH;
	private int rightX;
	private int rightW;
	private int bottomH;
	private int listTop;
	private int listBottom;
	private int bottomX;
	private int bottomY;
	private int bottomW;
	private int stripX;
	private int stripY;
	private int stripW;
	private int stripH;
	private int centerX0;
	private int centerX1;
	private int centerY0;
	private int centerY1;
	private int writeX;
	private int writeY;
	private int eraseX;
	private int buttonW;
	private static final int BUTTON_H = 18;

	private double zoom = ZOOM_MIN;
	private double panX;
	private double panY;
	private boolean draggingMap;
	private boolean draggingStrip;
	private int dragStartX;
	private int dragStartY;
	private double dragStartPanX;
	private double dragStartPanY;

	public GUIScreenSpaceTerminal(TileEntitySpaceTerminal terminal) {
		this.terminal = terminal;
	}

	@Override
	public void initGui() {
		super.initGui();
		computeLayout();

		if(start == null) {
			start = CBT_Temperature.getBodyAt(terminal.getWorldObj(), terminal.xCoord, terminal.zCoord);
			star = start != null ? start.getStar() : null;
			if(star == null) star = CelestialRegistry.kerbol();

			buildBodyList();
			target = start;
			recomputeScan();
		}
	}

	private void refreshActiveFlights() {
		NBTTagList list = terminal.flights;
		if(list == lastFlights) return;
		lastFlights = list;

		activeFlights.clear();

		for(int i = 0; i < list.tagCount(); i++) {
			NBTTagCompound tag = list.getCompoundTagAt(i);
			ItemStack plate = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("plate"));
			if(plate == null || !ItemRoutePlate.isWritten(plate)) continue;

			CelestialBody from = ItemRoutePlate.getFrom(plate);
			CelestialBody target = ItemRoutePlate.getTarget(plate);
			if(from == null || target == null) continue;
			if(star != null && from.getStar() != star) continue;

			List<CelestialBody> flybys = ItemRoutePlate.getFlybys(plate);
			List<CelestialBody> route = buildRoute(from, flybys, target);

			long depart = ItemRoutePlate.getDepartTick(plate);
			RouteResult result = RoutePlanner.plan(from, target, flybys, depart);
			if(result == null || !result.valid || result.encounterTicks == null) continue;
			if(result.encounterTicks.length != route.size()) continue;

			long launch = tag.getLong("launch");
			long arrival = launch + ItemRoutePlate.getFlightTicks(plate);
			ItemStack rocket = ItemStack.loadItemStackFromNBT(tag.getCompoundTag("rocket"));

			activeFlights.add(new RenderSpaceTerminal.ActiveFlight(from, target, route, result.encounterTicks, launch, arrival, rocket));
		}
	}

	private void computeLayout() {
		leftW = MathHelper.clamp_int((int)Math.round(width * 0.20D), 90, 154);
		rightW = MathHelper.clamp_int((int)Math.round(width * 0.24D), 110, 190);
		bottomH = MathHelper.clamp_int((int)Math.round(height * 0.22D), 50, 92);

		leftX = PAD;
		top = PAD;
		rightX = width - PAD - rightW;

		bottomX = PAD;
		bottomW = width - PAD * 2;
		bottomY = height - PAD - bottomH;

		int panelBottom = bottomY - PAD;
		leftH = Math.max(ROW_H, panelBottom - top);

		stripX = bottomX + 8;
		stripY = bottomY + 20;
		stripW = bottomW - 16;
		stripH = bottomH - 34;

		centerX0 = leftX + leftW + PAD;
		centerX1 = Math.max(centerX0 + 1, rightX - PAD);
		centerY0 = top;
		centerY1 = Math.max(centerY0 + 1, panelBottom);

		listTop = top + 32;
		listBottom = top + leftH - 6;

		int innerW = rightW - 20;
		int twoW = (innerW - 10) / 2;
		writeX = rightX + 10;
		buttonW = twoW;
		writeY = top + leftH - 30;
		eraseX = writeX + buttonW + 10;
	}

	private void buildBodyList() {
		bodies.clear();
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

		if(start != null && !included.contains(start)) {
			bodies.add(start);
			bodyDepth.add(0);
		}

		// Moons whose parent is not on the disk are shown at the top level, never under the hidden parent.
		for(CelestialBody body : CelestialRegistry.all()) {
			if(!included.contains(body)) continue;
			if(included.contains(body.parent)) continue;

			addTree(body, 0, included);
		}
	}

	private void addTree(CelestialBody body, int depth, Set<CelestialBody> included) {
		bodies.add(body);
		bodyDepth.add(depth);

		for(CelestialBody child : body.satellites) {
			if(included.contains(child)) addTree(child, depth + 1, included);
		}
	}

	private void recomputeScan() {
		nowTick = RouteLaunch.nowTick(terminal.getWorldObj());

		if(start == null || target == null) {
			scan = null;
			selected = -1;
			return;
		}

		int samples = flybys.isEmpty() ? SCAN_SAMPLES : SCAN_SAMPLES_FLYBYS;
		scan = RoutePlanner.scan(start, target, flybys, nowTick, samples);
		selected = scan.cheapestIndex();
		if(selected < 0 && scan.size() > 0) selected = 0;
	}

	private RouteResult selectedRoute() {
		if(scan == null || selected < 0) return null;
		return scan.getRoute(selected);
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
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		drawDefaultBackground();
		drawRect(0, 0, width, height, 0xD005080C);

		refreshActiveFlights();

		drawMap(partialTicks);

		drawPanel(leftX, top, leftW, leftH);
		drawPanel(rightX, top, rightW, leftH);
		drawPanel(bottomX, bottomY, bottomW, bottomH);

		drawLeftPanel(mouseX, mouseY);
		drawRightPanel(mouseX, mouseY);
		drawBottomPanel();

		drawMapHover(mouseX, mouseY);
	}

	private Set<String> visibleBodies() {
		Set<String> visible = new HashSet<String>();
		for(int i = 0; i < bodies.size(); i++) visible.add(bodies.get(i).id);
		if(star != null) visible.add(star.id);
		return visible;
	}

	private CelestialBody bodyAtMap(int mouseX, int mouseY) {
		if(star == null || !insideMap(mouseX, mouseY)) return null;

		return RenderSpaceTerminal.pickBody(star, visibleBodies(), nowTick, mapScale(),
			mouseX - (mapCenterX() + panX), mouseY - (mapCenterY() + panY));
	}

	private void drawMapHover(int mouseX, int mouseY) {
		CelestialBody body = bodyAtMap(mouseX, mouseY);
		if(body == null) return;

		String name = bodyName(body);
		int textX = mouseX + 10;
		int textY = mouseY - 10;
		if(textX + fontRendererObj.getStringWidth(name) > width) textX = mouseX - 10 - fontRendererObj.getStringWidth(name);
		if(textY < 0) textY = mouseY + 12;

		fontRendererObj.drawString(name, textX, textY, TEXT);
	}

	private void drawMap(float partialTicks) {
		if(star == null) return;

		Set<String> visible = visibleBodies();

		ScaledResolution resolution = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
		int sf = resolution.getScaleFactor();
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(centerX0 * sf, mc.displayHeight - centerY1 * sf, (centerX1 - centerX0) * sf, (centerY1 - centerY0) * sf);

		RouteResult selectedRoute = selectedRoute();
		List<CelestialBody> route = null;
		long[] encounterTicks = null;
		if(selectedRoute != null && selectedRoute.valid) {
			route = routeLine();
			encounterTicks = selectedRoute.encounterTicks;
		}

		double celestialTicks = OrbitalMechanics.getCelestialTicks(terminal.getWorldObj(), partialTicks);
		for(int i = 0; i < activeFlights.size(); i++) {
			RenderSpaceTerminal.ActiveFlight flight = activeFlights.get(i);
			long span = flight.arrival - flight.launch;
			flight.progress = span > 0L ? MathHelper.clamp_double((celestialTicks - flight.launch) / (double)span, 0D, 1D) : 1D;
		}

		GL11.glPushMatrix();
		GL11.glTranslatef((float)(mapCenterX() + panX), (float)(mapCenterY() + panY), 100F);
		RenderSpaceTerminal.renderSystemMap(star, visible, nowTick, route, encounterTicks, activeFlights, mapScale());
		drawFlightIcons();
		GL11.glPopMatrix();

		GL11.glDisable(GL11.GL_SCISSOR_TEST);
	}

	private void drawFlightIcons() {
		// 6 px at the initial zoom, growing with the map like the bodies do, up to the full 16 px icon
		float iconScale = (float)Math.min(16D, 6D * zoom) / 10F;

		for(int i = 0; i < activeFlights.size(); i++) {
			RenderSpaceTerminal.ActiveFlight flight = activeFlights.get(i);
			if(!flight.markerVisible || flight.rocket == null) continue;

			// the rocket art points its nose to the top-left of the 16x16 icon, so add 135 degrees
			double angle = Math.toDegrees(Math.atan2(flight.markerDirY, flight.markerDirX)) + 135D;

			GL11.glPushMatrix();
			GL11.glTranslated(flight.markerX, flight.markerY, 0.0D);
			GL11.glRotatef((float)angle, 0.0F, 0.0F, 1.0F);
			GL11.glScalef(iconScale, iconScale, 1.0F);
			// drawItemIcon draws the 16 px icon at 0.625 scale (10 px), so -5 centres it on the marker
			drawItemIcon(flight.rocket, -5, -5);
			GL11.glPopMatrix();
		}
	}

	private void drawPanel(int x, int y, int w, int h) {
		if(w <= 0 || h <= 0) return;

		drawRect(x, y, x + w, y + h, PANEL_BG);
		drawBorder(x, y, w, h);
	}

	private void drawBorder(int x, int y, int w, int h) {
		drawRect(x, y, x + w, y + 1, PANEL_BORDER);
		drawRect(x, y + h - 1, x + w, y + h, PANEL_BORDER);
		drawRect(x, y, x + 1, y + h, PANEL_BORDER);
		drawRect(x + w - 1, y, x + w, y + h, PANEL_BORDER);
	}

	private int rowCount() {
		return Math.max(1, (listBottom - listTop) / ROW_H);
	}

	private void drawLeftPanel(int mouseX, int mouseY) {
		int rows = rowCount();
		int maxScroll = Math.max(0, bodies.size() - rows);
		if(listScroll > maxScroll) listScroll = maxScroll;
		if(listScroll < 0) listScroll = 0;

		for(int i = 0; i < rows; i++) {
			int index = listScroll + i;
			if(index >= bodies.size()) break;

			CelestialBody body = bodies.get(index);
			int y = listTop + i * ROW_H;
			if(body == target) {
				drawRect(leftX + 4, y, leftX + leftW - 4, y + ROW_H, 0x30000000 | TEXT_TARGET);
			} else if(flybys.contains(body)) {
				drawRect(leftX + 4, y, leftX + leftW - 4, y + ROW_H, 0x30000000 | TEXT_FLYBY);
			}
		}

		drawTreeLines();

		// Icons go down first, with the depth test off: the textures would otherwise clip the text drawn after them.
		GL11.glDisable(GL11.GL_DEPTH_TEST);
		for(int i = 0; i < rows; i++) {
			int index = listScroll + i;
			if(index >= bodies.size()) break;

			CelestialBody body = bodies.get(index);
			int depth = bodyDepth.get(index);
			int y = listTop + i * ROW_H;
			int iconX = leftX + 8 + depth * 8;

			CelestialBodyIconRenderer.drawBodyIcon(body, iconX, y + 2, 8);
		}
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

		fontRendererObj.drawString(I18nUtil.resolveKey("gui.space_terminal.bodies"), leftX + 8, top + 6, TEXT);

		String startName = start != null ? bodyName(start) : "?";
		fontRendererObj.drawString(I18nUtil.resolveKey("gui.space_terminal.start", startName), leftX + 8, top + 19, TEXT_DIM);

		for(int i = 0; i < rows; i++) {
			int index = listScroll + i;
			if(index >= bodies.size()) break;

			CelestialBody body = bodies.get(index);
			int depth = bodyDepth.get(index);
			int y = listTop + i * ROW_H;
			int rowX = leftX + 8 + depth * 8;
			boolean isTarget = body == target;
			int flyby = flybys.indexOf(body);

			int textX = rowX + 8 + 2;
			String name = fontRendererObj.trimStringToWidth(bodyName(body), Math.max(0, leftX + leftW - 4 - textX));

			boolean hovered = mouseX >= leftX + 4 && mouseX < leftX + leftW - 4 && mouseY >= y && mouseY < y + ROW_H;
			int color = isTarget ? TEXT_TARGET : flyby >= 0 ? TEXT_FLYBY : hovered ? TEXT : TEXT_DIM;
			fontRendererObj.drawString(name, textX, y + 2, color);
		}

		if(bodies.isEmpty()) {
			fontRendererObj.drawString(I18nUtil.resolveKey("gui.space_terminal.no_disk"), leftX + 8, listTop + 2, TEXT_DIM);
		}
	}

	private void drawTreeLines() {
		int lineColor = TEXT_DIM | 0xFF000000;

		for(int index = 0; index < bodies.size(); index++) {
			int depth = bodyDepth.get(index);
			int childIndex = index + 1;
			if(childIndex >= bodies.size() || bodyDepth.get(childIndex) != depth + 1) continue;

			int lastChild = childIndex;
			for(int j = childIndex; j < bodies.size(); j++) {
				int childDepth = bodyDepth.get(j);
				if(childDepth <= depth) break;
				if(childDepth == depth + 1) lastChild = j;
			}

			int lineX = leftX + 8 + (depth + 1) * 8 - 6;
			int parentY = listTop + (index - listScroll) * ROW_H;
			int startY = Math.max(parentY + ROW_H, listTop);
			int lastChildY = listTop + (lastChild - listScroll) * ROW_H;
			int endY = Math.min(lastChildY + ROW_H / 2 + 1, listBottom);
			if(endY <= startY) continue;

			drawRect(lineX, startY, lineX + 1, endY, lineColor);
		}

		for(int i = 0; i < rowCount(); i++) {
			int index = listScroll + i;
			if(index >= bodies.size()) break;

			int depth = bodyDepth.get(index);
			if(depth <= 0) continue;

			int y = listTop + i * ROW_H;
			int lineX = leftX + 8 + depth * 8 - 6;
			drawRect(lineX, y + ROW_H / 2, leftX + 8 + depth * 8 - 1, y + ROW_H / 2 + 1, lineColor);
		}
	}

	private void drawRightPanel(int mouseX, int mouseY) {
		int x = rightX + 10;
		int y = top + 6;
		int innerW = rightW - 20;
		int limitY = writeY - 4;

		y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.title"), x, y, innerW, TEXT, limitY) + 3;

		y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.target", target != null ? bodyName(target) : "?"), x, y, innerW, TEXT_TARGET, limitY);

		String flybyText = I18nUtil.resolveKey("gui.space_terminal.none");
		if(!flybys.isEmpty()) {
			List<String> flybyIds = new ArrayList<String>();
			for(int i = 0; i < flybys.size(); i++) flybyIds.add(flybys.get(i).id);
			flybyText = ItemRoutePlate.formatRoute(flybyIds);
		}
		y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.flybys", flybyText), x, y, innerW, TEXT_FLYBY, limitY) + 4;

		RouteResult result = selectedRoute();
		if(result == null) {
			y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.no_route"), x, y, innerW, TEXT_DIM, limitY);
		} else if(!result.valid) {
			y += drawWrapped(I18nUtil.resolveKey(result.errorKey), x, y, innerW, TEXT_ERROR, limitY);
		} else {
			y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.delta_v", Integer.toString((int)Math.round(result.deltaV))), x, y, innerW, TEXT, limitY);
			y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.flight", ItemRoutePlate.formatFlight(result.compressedFlightTicks)), x, y, innerW, TEXT, limitY);
			y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.departure", departureText()), x, y, innerW, TEXT, limitY) + 4;

			if(y + 10 <= limitY) y += drawCapability(new ItemStack(ModItems.missile_lambda), "gui.space_terminal.lambda", TileEntityLaunchpadLambda.MAX_ROUTE_DELTA_V, result.deltaV, x, y, innerW, limitY);
			if(y + 10 <= limitY) y += drawCapability(new ItemStack(ModItems.missile_soyuz), "gui.space_terminal.soyuz", TileEntityLaunchpadRocket.MAX_ROUTE_DELTA_V, result.deltaV, x, y, innerW, limitY);
		}

		for(int i = 0; i < activeFlights.size(); i++) {
			RenderSpaceTerminal.ActiveFlight flight = activeFlights.get(i);
			if(y + 10 > limitY) break;

			String fromName = bodyName(flight.from);
			String targetName = bodyName(flight.target);
			String arrives = ItemRoutePlate.formatFlight(flight.arrival - nowTick);
			y += drawWrapped(I18nUtil.resolveKey("gui.space_terminal.in_flight", fromName, targetName, arrives), x, y, innerW, TEXT_FLIGHT, limitY) + 2;
		}

		String hint = statusHint();
		if(hint != null) drawWrapped(I18nUtil.resolveKey(hint), x, y, innerW, TEXT_DIM, limitY);

		drawButton(writeX, writeY, buttonW, BUTTON_H, I18nUtil.resolveKey("gui.space_terminal.write"), canWrite(), mouseX, mouseY);
		drawButton(eraseX, writeY, buttonW, BUTTON_H, I18nUtil.resolveKey("gui.space_terminal.erase"), canErase(), mouseX, mouseY);
	}

	private void drawBottomPanel() {
		if(scan == null) return;

		int x = bottomX + 8;
		int y = bottomY + 6;
		String header = scan.flat ? I18nUtil.resolveKey("gui.space_terminal.windowless") : I18nUtil.resolveKey("gui.space_terminal.window");
		fontRendererObj.drawString(trim(header, bottomW - 16), x, y, TEXT_DIM);

		int sx = stripX;
		int sy = stripY;
		int sw = stripW;
		int sh = stripH;
		if(sw <= 0 || sh <= 0) return;

		drawRect(sx, sy, sx + sw, sy + sh, STRIP_BG);

		int samples = scan.size();
		if(samples <= 0) return;

		double min = Double.MAX_VALUE;
		double max = -Double.MAX_VALUE;
		for(int i = 0; i < samples; i++) {
			double dv = scan.getDeltaV(i);
			if(Double.isNaN(dv)) continue;
			min = Math.min(min, dv);
			max = Math.max(max, dv);
		}

		for(int i = 0; i < samples; i++) {
			int x0 = sx + (int)Math.round(i * (double)sw / samples);
			int x1 = sx + (int)Math.round((i + 1) * (double)sw / samples);
			if(x1 <= x0) x1 = x0 + 1;

			double dv = scan.getDeltaV(i);
			int color;
			if(Double.isNaN(dv)) {
				color = 0xFF3A0A0A;
			} else if(max - min < 1.0D) {
				color = colorFor(0.35D);
			} else {
				color = colorFor((dv - min) / (max - min));
			}

			drawRect(x0, sy + 1, x1, sy + sh - 1, color);
		}

		int cheapest = scan.cheapestIndex();
		if(cheapest >= 0) {
			int x0 = sx + (int)Math.round(cheapest * (double)sw / samples);
			int x1 = sx + (int)Math.round((cheapest + 1) * (double)sw / samples);
			drawRect(x0, sy, Math.max(x0 + 1, x1), sy + 1, 0xFFFFFF00);
			drawRect(x0, sy + sh - 1, Math.max(x0 + 1, x1), sy + sh, 0xFFFFFF00);
			drawRect(x0, sy, x0 + 1, sy + sh, 0xFFFFFF00);
			drawRect(Math.max(x0, x1 - 1), sy, x1, sy + sh, 0xFFFFFF00);
		}

		if(selected >= 0 && selected < samples) {
			int x0 = sx + (int)Math.round(selected * (double)sw / samples);
			int x1 = sx + (int)Math.round((selected + 1) * (double)sw / samples);
			int mid = (x0 + Math.max(x0 + 1, x1)) / 2;
			drawRect(mid - 1, sy, mid + 1, sy + sh, 0xFFFFFFFF);
		}

		RouteResult cheapestRoute = cheapest >= 0 ? scan.getRoute(cheapest) : null;
		if(cheapestRoute != null && cheapestRoute.valid && !scan.flat) {
			String label = I18nUtil.resolveKey("gui.space_terminal.cheapest",
				Integer.toString((int)Math.round(cheapestRoute.deltaV)), ItemRoutePlate.formatFromNow(scan.departures[cheapest] - nowTick));
			fontRendererObj.drawString(trim(label, bottomW - 16), x, bottomY + bottomH - 12, TEXT);
		}
	}

	private void drawButton(int x, int y, int w, int h, String label, boolean enabled, int mouseX, int mouseY) {
		boolean hovered = enabled && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
		drawRect(x, y, x + w, y + h, !enabled ? BUTTON_OFF : hovered ? BUTTON_HOVER : BUTTON_BG);
		drawBorder(x, y, w, h);

		int color = enabled ? (hovered ? 0xFFFFFF : TEXT) : TEXT_BAD;
		fontRendererObj.drawString(label, x + (w - fontRendererObj.getStringWidth(label)) / 2, y + (h - 8) / 2, color);
	}

	private int drawWrapped(String text, int x, int y, int width, int color, int limitY) {
		@SuppressWarnings("unchecked")
		List<String> lines = fontRendererObj.listFormattedStringToWidth(text, width);
		int count = 0;
		for(int i = 0; i < lines.size() && i < 4; i++) {
			if(y + i * 10 + 10 > limitY) break;
			fontRendererObj.drawString(lines.get(i), x, y + i * 10, color);
			count++;
		}
		return count * 10;
	}

	private int drawCapability(ItemStack icon, String key, int maxDeltaV, double deltaV, int x, int y, int width, int limitY) {
		boolean can = deltaV <= maxDeltaV;
		int textW = width - 12;
		String text = capabilityText(key, maxDeltaV, can, false);
		if(fontRendererObj.getStringWidth(text) > textW) text = capabilityText(key, maxDeltaV, can, true);

		drawItemIcon(icon, x, y - 1);
		return drawWrapped(text, x + 12, y, textW, can ? TEXT_TARGET : TEXT_BAD, limitY);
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

	private String departureText() {
		if(start == target) return I18nUtil.resolveKey("gui.space_terminal.instant");

		return ItemRoutePlate.formatFromNow(scan.departures[selected] - nowTick);
	}

	private boolean needsDisk() {
		return terminal.disk == null && start != target;
	}

	private String statusHint() {
		if(terminal.plate == null) return "gui.space_terminal.no_plate";
		if(needsDisk()) return "gui.space_terminal.no_disk";
		return null;
	}

	private boolean canWrite() {
		if(terminal.plate == null) return false;
		if(target == null || scan == null || selected < 0) return false;
		if(!scan.isValid(selected)) return false;
		if(needsDisk()) return false;
		return true;
	}

	private boolean canErase() {
		return terminal.plate != null && ItemRoutePlate.isWritten(terminal.plate);
	}

	private static int colorFor(double t) {
		t = MathHelper.clamp_double(t, 0D, 1D);

		int r = (int)(40 + 215 * t);
		int g = (int)(230 - 190 * t);
		int b = (int)(70 - 30 * t);
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	private static String bodyName(CelestialBody body) {
		return ItemRoutePlate.bodyName(body != null ? body.id : null);
	}

	private String trim(String text, int width) {
		return fontRendererObj.trimStringToWidth(text, width);
	}

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int button) {
		if(button == 0 || button == 1) {
			if(button == 0 && canWrite() && over(mouseX, mouseY, writeX, writeY, buttonW, BUTTON_H)) {
				sendWrite();
				return;
			}
			if(button == 0 && canErase() && over(mouseX, mouseY, eraseX, writeY, buttonW, BUTTON_H)) {
				sendErase();
				return;
			}
			if(button == 0 && clickStrip(mouseX, mouseY)) return;
			if(clickBody(mouseX, mouseY, button)) return;
			CelestialBody mapBody = bodyAtMap(mouseX, mouseY);
			if(mapBody != null && applyBodyClick(mapBody, button)) return;
			if(button == 0 && insideMap(mouseX, mouseY)) {
				draggingMap = true;
				dragStartX = mouseX;
				dragStartY = mouseY;
				dragStartPanX = panX;
				dragStartPanY = panY;
				return;
			}
		}

		super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
		super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);

		if(draggingStrip && clickedMouseButton == 0) {
			scrubStrip(mouseX);
			return;
		}

		if(draggingMap && clickedMouseButton == 0) {
			panX = dragStartPanX + (mouseX - dragStartX);
			panY = dragStartPanY + (mouseY - dragStartY);
			clampPan();
		}
	}

	@Override
	protected void mouseMovedOrUp(int mouseX, int mouseY, int button) {
		super.mouseMovedOrUp(mouseX, mouseY, button);

		if(button == 0) {
			draggingMap = false;
			draggingStrip = false;
		}
	}

	private boolean clickBody(int mouseX, int mouseY, int button) {
		if(mouseX < leftX + 4 || mouseX >= leftX + leftW - 4 || mouseY < listTop || mouseY >= listBottom) return false;

		int index = listScroll + (mouseY - listTop) / ROW_H;
		if(index < 0 || index >= bodies.size()) return false;

		return applyBodyClick(bodies.get(index), button);
	}

	private boolean applyBodyClick(CelestialBody body, int button) {
		if(body == null) return false;

		if(button == 1) {
			if(flybys.remove(body)) {
				recomputeScan();
				return true;
			}
			return false;
		}

		if(button != 0) return false;

		if(Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) {
			if(!canAddFlyby(body)) return true;
			flybys.add(body);
			recomputeScan();
			return true;
		}

		target = body;
		flybys.remove(body);
		if(target == start) flybys.clear();
		recomputeScan();
		return true;
	}

	private boolean canAddFlyby(CelestialBody body) {
		if(body == target) return false;
		if(flybys.size() >= RoutePlanner.MAX_FLYBYS) return false;
		if(flybys.contains(body)) return false;
		return true;
	}

	private boolean clickStrip(int mouseX, int mouseY) {
		if(scan == null) return false;
		if(stripW <= 0 || stripH <= 0) return false;
		if(mouseX < stripX || mouseX >= stripX + stripW || mouseY < stripY || mouseY >= stripY + stripH) return false;

		scrubStrip(mouseX);
		draggingStrip = true;
		return true;
	}

	private void scrubStrip(int mouseX) {
		int samples = scan.size();
		if(samples <= 0) return;

		int index = (int)((mouseX - stripX) * (double)samples / stripW);
		selected = MathHelper.clamp_int(index, 0, samples - 1);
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

		if(mouseX >= leftX && mouseX < leftX + leftW && mouseY >= listTop && mouseY < listBottom) {
			listScroll += scroll > 0 ? -1 : 1;
			if(listScroll < 0) listScroll = 0;
		}
	}

	private boolean insideMap(int mouseX, int mouseY) {
		return mouseX >= centerX0 && mouseX < centerX1
			&& mouseY >= centerY0 && mouseY < centerY1;
	}

	private void zoomAt(int mouseX, int mouseY, int scroll) {
		int cx = mapCenterX();
		int cy = mapCenterY();

		double oldZoom = zoom;
		double newZoom = scroll > 0 ? oldZoom * ZOOM_STEP : oldZoom / ZOOM_STEP;
		newZoom = MathHelper.clamp_double(newZoom, ZOOM_MIN, ZOOM_MAX);
		if(newZoom == oldZoom) return;

		double ratio = newZoom / oldZoom;
		panX = (mouseX - cx) - ((mouseX - cx) - panX) * ratio;
		panY = (mouseY - cy) - ((mouseY - cy) - panY) * ratio;
		zoom = newZoom;

		clampPan();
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
		return Math.max(0.0001D, (half - 10.0D) / RenderSpaceTerminal.MAX_R);
	}

	private void clampPan() {
		if(zoom <= ZOOM_MIN) {
			panX = 0D;
			panY = 0D;
			return;
		}

		double halfW = (centerX1 - centerX0) / 2.0D;
		double halfH = (centerY1 - centerY0) / 2.0D;
		double radius = RenderSpaceTerminal.MAX_R * fitScale() * zoom;

		double limitX = halfW + radius;
		double limitY = halfH + radius;
		panX = MathHelper.clamp_double(panX, -limitX, limitX);
		panY = MathHelper.clamp_double(panY, -limitY, limitY);
	}

	private long departForWrite() {
		if(start == target) return nowTick;
		// the scan's first samples slip into the past while the GUI is open; the server refuses a departure before now
		return Math.max(scan.departures[selected], nowTick + 20L);
	}

	private void sendWrite() {
		NBTTagCompound data = new NBTTagCompound();
		data.setString("target", target.id);

		NBTTagList list = new NBTTagList();
		for(int i = 0; i < flybys.size(); i++) {
			list.appendTag(new NBTTagString(flybys.get(i).id));
		}
		data.setTag("flybys", list);
		data.setLong("depart", departForWrite());

		send(data);
	}

	private void sendErase() {
		NBTTagCompound data = new NBTTagCompound();
		data.setBoolean("erase", true);
		send(data);
	}

	private void send(NBTTagCompound data) {
		PacketDispatcher.wrapper.sendToServer(new NBTControlPacket(data, terminal.xCoord, terminal.yCoord, terminal.zCoord));
	}

	private static boolean over(int mouseX, int mouseY, int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) {
		if(keyCode == mc.gameSettings.keyBindInventory.getKeyCode() || keyCode == Keyboard.KEY_ESCAPE) {
			mc.displayGuiScreen(null);
			return;
		}

		super.keyTyped(typedChar, keyCode);
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}
}
