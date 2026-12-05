package com.hbm.qmaw;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ModItems;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.lib.RefStrings;
import com.hbm.qmaw.components.*;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.LanguageManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

public class GuiQMAW extends GuiScreen {

	protected static final ResourceLocation texture = new ResourceLocation(RefStrings.MODID + ":textures/gui/gui_wiki.png");
	protected static final ResourceLocation the_man = new ResourceLocation(RefStrings.MODID + ":textures/gui/gui_wiki_flix.png");

	public String title;
	public String qmawID;
	public ItemStack icon;
	public List<List<ManualElement>> lines = new ArrayList();
	/** History for returning via button */
	public List<String> back = new ArrayList();
	public List<String> forward = new ArrayList();

	protected int xSize = 340;
	protected int ySize = 224;
	protected int guiLeft;
	protected int guiTop;

	protected boolean isDragging = false;
	protected int scrollProgress = 0;
	protected int lastClickX = 0;
	protected int lastClickY = 0;

	public static final String EN_US = "en_US";

	public GuiQMAW(QuickManualAndWiki qmaw) {
		this(qmaw, null);
	}

	/** Pages opened for a hard drive stack additionally list the bodies recorded on it, FTL drives list their stars */
	public GuiQMAW(QuickManualAndWiki qmaw, ItemStack stack) {
		qmawID = qmaw.name;
		parseQMAW(qmaw);

		if(PlanetaryData.isDisk(stack)) {
			appendRecordedBodies(PlanetaryData.getDiskBodies(stack), "qmaw.hard_drive.bodies");
			appendDiskSatIds(PlanetaryData.getDiskSatIds(stack));
		}
		if(PlanetaryData.isFtlDrive(stack)) appendRecordedBodies(PlanetaryData.getFtlStars(stack), "qmaw.ftl_drive.stars");
	}

	private void appendDiskSatIds(List<Integer> satIds) {
		if(satIds.isEmpty()) return;

		this.lines.add(new ArrayList<ManualElement>());

		List<ManualElement> header = new ArrayList<ManualElement>();
		header.add(new QComponentText(I18nUtil.resolveKey("qmaw.hard_drive.sat_ids")));
		this.lines.add(header);

		for(int id : satIds) {
			List<ManualElement> line = new ArrayList<ManualElement>();
			line.add(new QComponentItemIcon(new ItemStack(ModItems.sat_chip)));
			line.add(new QComponentText("SatID: " + id).setColor(0x55FFFF));
			this.lines.add(line);
		}
	}

	private void appendRecordedBodies(List<String> ids, String headerKey) {
		Map<String, CelestialBody> onDrive = new LinkedHashMap<String, CelestialBody>();

		for(String id : ids) {
			CelestialBody body = CelestialRegistry.byId(id);
			if(body != null) onDrive.put(body.id, body);
		}

		if(onDrive.isEmpty()) return;

		this.lines.add(new ArrayList<ManualElement>());

		List<ManualElement> header = new ArrayList<ManualElement>();
		header.add(new QComponentText(I18nUtil.resolveKey(headerKey)));
		this.lines.add(header);

		for(CelestialBody body : onDrive.values()) {
			if(body.parent == null || !onDrive.containsKey(body.parent.id)) appendDiskBodyTree(body, 0, false, new int[0], onDrive);
		}
	}

	/** @param guideX x offsets of the ancestors' vertical tree lines that continue past this body's row */
	private void appendDiskBodyTree(CelestialBody body, int depth, boolean lastSibling, int[] guideX, Map<String, CelestialBody> onDrive) {
		List<ManualElement> line = new ArrayList<ManualElement>();
		line.add(new QComponentBody(body, depth, lastSibling, guideX));
		line.add(new QComponentText(I18nUtil.resolveKey("body." + body.getUnlocalizedName())));
		this.lines.add(line);

		List<CelestialBody> children = new ArrayList<CelestialBody>();

		for(CelestialBody satellite : body.satellites) {
			if(onDrive.containsKey(satellite.id)) children.add(satellite);
		}

		// this body's own parent line keeps running past its children's rows unless it is the last sibling
		int[] childGuideX = guideX;
		if(depth > 0 && !lastSibling) {
			childGuideX = Arrays.copyOf(guideX, guideX.length + 1);
			childGuideX[guideX.length] = QComponentBody.centerX(body.parent, depth - 1);
		}

		for(int i = 0; i < children.size(); i++) {
			appendDiskBodyTree(children.get(i), depth + 1, i == children.size() - 1, childGuideX, onDrive);
		}
	}

	/** Preprocessor before actual parsing begins, imports contents from other QMAWs using curly bracket notation */
	protected String compose(String contents) {
		LanguageManager lang = Minecraft.getMinecraft().getLanguageManager();
		String langCode = lang.getCurrentLanguage().getLanguageCode();
		int recursionBrake = 100;
		
		while(contents.contains("{{") && recursionBrake > 0) {
			
			int begin = contents.indexOf("{{");
			int end = contents.indexOf("}}");
			if(end < begin) break;
			
			String composeTag = contents.substring(begin + 2, end);
			QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(composeTag);
			String substitute = composeTag;
			
			if(qmaw != null) {
				if(qmaw.contents.containsKey(langCode)) substitute = qmaw.contents.get(langCode);
				else if(qmaw.contents.containsKey(EN_US)) substitute = qmaw.contents.get(EN_US);
			}
			
			contents = contents.replace("{{" + composeTag + "}}", substitute);
			recursionBrake--;
		}
		
		return contents;
	}

	protected void parseQMAW(QuickManualAndWiki qmaw) {
		LanguageManager lang = Minecraft.getMinecraft().getLanguageManager();

		this.title = qmaw.getTitle(lang);
		this.icon = qmaw.icon;

		String toParse = qmaw.contents.get(lang.getCurrentLanguage().getLanguageCode());
		if(toParse == null) toParse = qmaw.contents.get(EN_US);
		if(toParse == null) toParse = "Missing Localization!";
		
		toParse = compose(toParse);

		int maxLineLength = xSize - 29;
		String prevToParse = "" + toParse;
		int maxIterations = 1000;
		int currentLineWidth = 0;

		while(!toParse.isEmpty() && maxIterations > 0) {
			if(this.lines.isEmpty()) this.lines.add(new ArrayList());
			List<ManualElement> currentLine = this.lines.get(this.lines.size() - 1);

			toParse = toParse.trim();

			maxIterations--;

			if(toParse.startsWith("<br>")) {
				toParse = toParse.substring(4);
				currentLine = new ArrayList();
				this.lines.add(currentLine);
				currentLineWidth = 0;
				continue;
			}

			// handle links
			if(toParse.startsWith("[[")) {
				int end = toParse.indexOf("]]");
				if(end != -1) {
					String link = toParse.substring(2, end);
					toParse = toParse.substring(end + 2);

					int pipe = link.indexOf("|");
					QComponentLink linkComponent;

					String suffix = toParse.startsWith(" ") ? " " : "";

					if(pipe == -1) {
						linkComponent = new QComponentLink(link, link + suffix);
					} else {
						linkComponent = new QComponentLink(link.substring(pipe + 1, link.length()), link.substring(0, pipe) + suffix);
					}

					// append to current line
					int width = linkComponent.getWidth();
					if(width + currentLineWidth <= maxLineLength) {
						currentLine.add(linkComponent);
						currentLineWidth += width;
					// new line
					} else {
						currentLine = new ArrayList();
						this.lines.add(currentLine);
						currentLine.add(linkComponent);
						currentLineWidth = width;
					}

					prevToParse = "" + toParse;
					continue;
				}
			}

			// handle standard text
			int delimit = toParse.length();

			int spaceIndex = toParse.indexOf(" ");
			if(spaceIndex != -1) delimit = Math.min(delimit, spaceIndex);
			int linkIndex = toParse.indexOf("[[");
			if(linkIndex != -1) delimit = Math.min(delimit, linkIndex);
			int brIndex = toParse.indexOf("<br>");
			if(brIndex != -1) delimit = Math.min(delimit, brIndex);

			if(delimit > 0) {
				QComponentText textComponent = new QComponentText(toParse.substring(0, delimit) + (spaceIndex == delimit ? " " : ""));
				toParse = toParse.substring(delimit);

				// append to current line
				int width = textComponent.getWidth();
				if(width + currentLineWidth <= maxLineLength) {
					currentLine.add(textComponent);
					currentLineWidth += width;
				// new line
				} else {
					currentLine = new ArrayList();
					this.lines.add(currentLine);
					currentLine.add(textComponent);
					currentLineWidth = width;
				}

				prevToParse = "" + toParse;
				continue;
			}

			if(toParse.equals(prevToParse)) break;
			prevToParse = "" + toParse;
		}
	}

	@Override
	public void initGui() {
		super.initGui();
		this.guiLeft = (this.width - this.xSize) / 2;
		this.guiTop = (this.height - this.ySize) / 2;
	}

	@Override
	protected void mouseClicked(int x, int y, int key) {
		super.mouseClicked(x, y, key);

		if(key == 0) {
			this.lastClickX = x;
			this.lastClickY = y;
		}

		if(guiLeft + 3 <= x && guiLeft + 3 + 18 > x && guiTop + 3 < y && guiTop + 3 + 18 >= y) back();
		if(guiLeft + 21 <= x && guiLeft + 21 + 18 > x && guiTop + 3 < y && guiTop + 3 + 18 >= y) forward();

		if(lines.size() > 1 && scrollProgress == lines.size() - 1) {
			if(guiLeft + 60 <= x && guiLeft + 60 + 80 > x && guiTop + this.ySize - 84 < y && guiTop + this.ySize - 4 >= y) {
				Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("hbm:alarm.singer"), 1.0F));
			}
		}
	}

	public void back() {
		if(this.back.isEmpty()) return;

		String prev = back.get(back.size() - 1);

		QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(prev);
		if(qmaw != null) {
			Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			GuiQMAW screen = new GuiQMAW(qmaw);
			screen.back.addAll(back);
			screen.back.remove(screen.back.size() - 1);
			screen.forward.addAll(forward);
			screen.forward.add(qmawID);
			FMLCommonHandler.instance().showGuiScreen(screen);
		}
	}

	public void forward() {
		if(this.forward.isEmpty()) return;

		String next = forward.get(forward.size() - 1);

		QuickManualAndWiki qmaw = QMAWLoader.qmaw.get(next);
		if(qmaw != null) {
			Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.func_147674_a(new ResourceLocation("gui.button.press"), 1.0F));
			GuiQMAW screen = new GuiQMAW(qmaw);
			screen.back.addAll(back);
			screen.back.add(qmawID);
			screen.forward.addAll(forward);
			screen.forward.remove(screen.forward.size() - 1);
			FMLCommonHandler.instance().showGuiScreen(screen);
		}
	}

	public int getSliderPosition() {
		double progress = (double) scrollProgress / (double) (lines.size() - 1);
		return 25 + (int) (progress * 180);
	}

	@Override
	public void drawScreen(int mouseX, int mouseY, float f) {

		if(Mouse.isButtonDown(0) && guiLeft + xSize - 15 <= mouseX && guiLeft + xSize - 15 + 12 > mouseX && guiTop + 25 < mouseY && guiTop + 25 + 191 >= mouseY) {
			isDragging = true;
		}

		if(!Mouse.isButtonDown(0)) isDragging = false;

		if(isDragging) {
			int min = guiTop + 25 + 8;
			int max = guiTop + 25 + 191 - 8;
			int span = max - min;

			double progress = MathHelper.clamp_double((double) (mouseY - min) / span, 0D, 1D);
			this.scrollProgress = MathHelper.clamp_int((int) Math.round((lines.size() - 1) * progress), 0, lines.size() - 1);
		}

		handleScroll();

		//this.drawRect(0, 0, this.width, this.height, 0x80919191);
		this.drawRect(0, 0, this.width, this.height, 0xe0000000);

		this.drawGuiContainerBackgroundLayer(f, mouseX, mouseY);
		GL11.glDisable(GL11.GL_LIGHTING);
		this.drawGuiContainerForegroundLayer(mouseX, mouseY);
		GL11.glEnable(GL11.GL_LIGHTING);

		this.lastClickX = 0;
		this.lastClickY = 0;
	}

	protected void handleScroll() {

		if(!Mouse.isButtonDown(0) && !Mouse.isButtonDown(1) && Mouse.next()) {
			int scroll = Mouse.getEventDWheel();
			if(scroll > 0 && this.scrollProgress > 0) this.scrollProgress--;
			if(scroll < 0 && this.scrollProgress < this.lines.size() - 1) this.scrollProgress++;
		}
	}

	private void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {

		int x = 43;
		int y = 4;

		if(this.icon != null) {
			GL11.glPushMatrix();
			GL11.glEnable(GL11.GL_DEPTH_TEST);
			GL11.glEnable(GL12.GL_RESCALE_NORMAL);
			Minecraft mc = Minecraft.getMinecraft();
			GL11.glRotated(180, 1, 0, 0);
			RenderHelper.enableStandardItemLighting();
			GL11.glRotated(-180, 1, 0, 0);
			itemRender.renderItemAndEffectIntoGUI(this.fontRendererObj, mc.renderEngine, this.icon, guiLeft + x, guiTop + y);
			itemRender.renderItemOverlayIntoGUI(this.fontRendererObj, mc.renderEngine, this.icon, guiLeft + x, guiTop + y, null);
			RenderHelper.disableStandardItemLighting();
			GL11.glDisable(GL12.GL_RESCALE_NORMAL);
			GL11.glDisable(GL11.GL_DEPTH_TEST);
			GL11.glPopMatrix();

			x += 18;
			y += (16 - this.fontRendererObj.FONT_HEIGHT) / 2;
		}

		y += 1;

		this.fontRendererObj.drawString(title, guiLeft + x, guiTop + y, 0xFFFFFF);
	}

	private void drawGuiContainerBackgroundLayer(float f, int mouseX, int mouseY) {
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		drawTexturedModalRect(guiLeft, guiTop, 0, 0, 170, ySize);
		drawTexturedModalRect(guiLeft + 170, guiTop, 52, 0, 30, ySize);
		drawTexturedModalRect(guiLeft + 200, guiTop, 52, 0, 140, ySize);

		if(!back.isEmpty()) drawTexturedModalRect(guiLeft + 3, guiTop + 3, 204, 0, 18, 18);
		if(!forward.isEmpty()) drawTexturedModalRect(guiLeft + 21, guiTop + 3, 222, 0, 18, 18);

		// scroll bar
		drawTexturedModalRect(guiLeft +  xSize - 15, guiTop + getSliderPosition(), 192, 0, 12, 16);

		int x = guiLeft + 7;
		int y = guiTop + 30;
		int lineNum = 0;

		
		if(lines.size() > 1 && scrollProgress == lines.size() - 1) {
			Minecraft.getMinecraft().getTextureManager().bindTexture(the_man);
			drawTexturedModalRect(guiLeft + 60, guiTop + this.ySize - 84, 0, 0, 80, 80);
			drawTexturedModalRect(guiLeft + 140, guiTop + this.ySize - 60, 0, 80, 77, 39);
			
		} else for(List<ManualElement> line : lines) {
			lineNum++;

			if(lineNum <= this.scrollProgress) continue;

			int maxHeight = 0;
			int inset = 0;

			for(ManualElement element : line) {
				maxHeight = Math.max(maxHeight, element.getHeight());
			}

			if(y + maxHeight > guiTop + 219) break;

			if(line.isEmpty()) y += this.fontRendererObj.FONT_HEIGHT;

			for(ManualElement element : line) {
				int elementX = x + inset;
				int elementY = y + (maxHeight - element.getHeight()) / 2;
				boolean mouseOver = (elementX <= mouseX && elementX + element.getWidth() > mouseX && elementY < mouseY && elementY + element.getHeight() >= mouseY);
				element.render(mouseOver, elementX, elementY, mouseX, mouseY, this);
				if(elementX <= lastClickX && elementX + element.getWidth() > lastClickX && elementY < lastClickY && elementY + element.getHeight() >= lastClickY)
					element.onClick(this);
				inset += element.getWidth();
			}

			y += maxHeight + 2;
		}
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) {

		if(keyCode == Keyboard.KEY_LEFT) back();
		if(keyCode == Keyboard.KEY_RIGHT) forward();

		if(keyCode == 1 || keyCode == this.mc.gameSettings.keyBindInventory.getKeyCode()) {
			this.mc.displayGuiScreen((GuiScreen) null);
			this.mc.setIngameFocus();
		}
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}
}
