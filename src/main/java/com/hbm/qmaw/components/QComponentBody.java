package com.hbm.qmaw.components;

import com.hbm.dim.CelestialBody;
import com.hbm.qmaw.GuiQMAW;
import com.hbm.qmaw.ManualElement;
import com.hbm.render.util.CelestialBodyIconRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;

public class QComponentBody extends ManualElement {

	private static final int INDENT = 12;
	private static final int ICON_GAP = 4;
	private static final int TREE_LINE_COLOR = 0xFF8F8F8F;

	protected CelestialBody body;
	protected int depth;
	protected int iconSize;
	protected boolean lastSibling;
	/** X offsets of the ancestors' vertical lines that run past this row */
	protected int[] guideX;

	public QComponentBody(CelestialBody body, int depth, boolean lastSibling, int[] guideX) {
		this.body = body;
		this.depth = depth;
		this.iconSize = iconSize(body);
		this.lastSibling = lastSibling;
		this.guideX = guideX;
	}

	/** Planets are 16px, moons 8px */
	private static int iconSize(CelestialBody body) {
		return body.parent != null && body.parent.parent != null ? 8 : 16;
	}

	/** At least one text line tall, so every row has the same height as the element and the lines join up */
	private static int rowHeight(int iconSize) {
		return Math.max(iconSize, Minecraft.getMinecraft().fontRenderer.FONT_HEIGHT);
	}

	/** X offset of the icon center of a body shown at the given tree depth */
	public static int centerX(CelestialBody body, int depth) {
		return depth * INDENT + iconSize(body) / 2;
	}

	@Override
	public int getWidth() {
		return depth * INDENT + iconSize + ICON_GAP;
	}

	@Override
	public int getHeight() {
		return rowHeight(iconSize);
	}

	@Override
	public void render(boolean isMouseOver, int x, int y, int mouseX, int mouseY, GuiQMAW parent) {
		int iconX = x + depth * INDENT;
		int iconY = y + (getHeight() - iconSize) / 2;
		int centerY = iconY + iconSize / 2;

		if(depth > 0) {
			int parentSize = iconSize(body.parent);
			int connectorX = x + centerX(body.parent, depth - 1);
			// starts 2px below the parent icon, which sits at the top of its row if smaller than a text line
			int lineTop = y - (rowHeight(parentSize) - parentSize + 1) / 2;
			int lineBottom = lastSibling ? centerY + 1 : y + getHeight() + 2;
			Gui.drawRect(connectorX, lineTop, connectorX + 1, lineBottom, TREE_LINE_COLOR);
			Gui.drawRect(Math.min(connectorX, iconX - 2), centerY, Math.max(connectorX, iconX - 2), centerY + 1, TREE_LINE_COLOR);
		}

		for(int guide : guideX) {
			Gui.drawRect(x + guide, y - 2, x + guide + 1, y + getHeight() + 2, TREE_LINE_COLOR);
		}

		CelestialBodyIconRenderer.drawBodyIcon(body, iconX, iconY, iconSize);
	}

	@Override public void onClick(GuiQMAW gui) { }
}
