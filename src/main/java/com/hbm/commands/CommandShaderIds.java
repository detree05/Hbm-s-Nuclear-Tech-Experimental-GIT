package com.hbm.commands;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.blocks.BlockArchaicVine;
import com.hbm.blocks.BlockCurlyFern;
import com.hbm.blocks.BlockKelp;
import com.hbm.blocks.generic.BlockHangingVine;
import com.hbm.blocks.generic.BlockLayering;
import com.hbm.blocks.generic.BlockMush;
import com.hbm.blocks.generic.BlockNTMGlass;
import com.hbm.blocks.generic.BlockNTMGlassPane;
import com.hbm.blocks.generic.BlockTallPlant;
import com.hbm.blocks.generic.BlockTallPlantWater;
import com.hbm.config.GeneralConfig;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.relauncher.FMLLaunchHandler;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.BlockIce;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockMushroom;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockReed;
import net.minecraft.block.BlockStainedGlass;
import net.minecraft.block.material.Material;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.fluids.BlockFluidBase;

/**
 * Writes the shaderpack's block id map (shaderpack/shaders/block.properties), the glowing items
 * (item.properties) and the glowing entities (entity.properties) from the game's data.
 * Developer tool, registered only in debug mode. The ids are the pack's lib/block_ids.glsl constants.
 */
public class CommandShaderIds extends CommandBase {

	private static final int PLANT = 10001;
	private static final int PLANT_UPPER = 10002;
	private static final int PLANT_RIGID = 10003;
	private static final int HANGING = 10004;
	private static final int FOLIAGE = 10005;
	private static final int WALL_VINE = 10006;
	private static final int WATER = 10007;
	private static final int LIQUID = 10008;
	private static final int GLASS = 10009;
	// Glow: 10100 marks a light source, 10101-10109 are category ids plus GLOW_SHIFT when the block also glows.
	private static final int GLOW = 10100;
	private static final int GLOW_SHIFT = 100;

	private static final Map<Integer, String> DESCRIPTIONS = new LinkedHashMap<Integer, String>();
	static {
		DESCRIPTIONS.put(PLANT, "one-block plants and the lower half of two-block plants: flat diffuse, sway at the top");
		DESCRIPTIONS.put(PLANT_UPPER, "upper half of two-block plants: flat diffuse, sway from the bottom on");
		DESCRIPTIONS.put(PLANT_RIGID, "crossed blocks that keep still (cobweb, mushrooms, sugar cane, kelp): flat diffuse");
		DESCRIPTIONS.put(HANGING, "hanging vines (columns from the ceiling): flat diffuse, the whole column sways very little");
		DESCRIPTIONS.put(FOLIAGE, "leaves: normal light, the whole block sways a little");
		DESCRIPTIONS.put(WALL_VINE, "wall vines: normal light, sway along their wall only");
		DESCRIPTIONS.put(WATER, "water: own colour, reflections and a slight bob; the only translucent block in the shadow map");
		DESCRIPTIONS.put(LIQUID, "other liquids: slow waves and a sheen, their own colour kept");
		DESCRIPTIONS.put(GLASS, "glass and ice: a sheen of the sky and the star");
		List<Integer> categories = new ArrayList<Integer>(DESCRIPTIONS.keySet());
		DESCRIPTIONS.put(GLOW, "light sources: bright texels glow, as strong as the block light at the face");
		for(int id : categories) {
			DESCRIPTIONS.put(id + GLOW_SHIFT, DESCRIPTIONS.get(id) + "; glows");
		}
	}

	// Items that place a block take the block's id from block.properties in Angelica, so only items without a block
	// are listed; they have no light value to read, hence a list.
	private static final String[] GLOWING_ITEMS = {
			"minecraft:lava_bucket",
			"minecraft:blaze_rod",
			"minecraft:blaze_powder",
			"minecraft:glowstone_dust",
			"minecraft:magma_cream",
			"minecraft:nether_star",
			"minecraft:fire_charge"
	};

	private static final Comparator<String> ENTRY_ORDER = new Comparator<String>() {
		@Override
		public int compare(String a, String b) {
			boolean aMinecraft = a.startsWith("minecraft:");
			boolean bMinecraft = b.startsWith("minecraft:");
			if(aMinecraft != bMinecraft) return aMinecraft ? -1 : 1;
			return a.compareTo(b);
		}
	};

	public static void register() {
		if(FMLLaunchHandler.side() != Side.CLIENT || !GeneralConfig.enableDebugMode) return;
		ClientCommandHandler.instance.registerCommand(new CommandShaderIds());
	}

	@Override
	public String getCommandName() {
		return "ntmshaderids";
	}

	@Override
	public String getCommandUsage(ICommandSender sender) {
		return "/ntmshaderids";
	}

	@Override
	public boolean canCommandSenderUseCommand(ICommandSender sender) {
		return true;
	}

	@Override
	public void processCommand(ICommandSender sender, String[] args) {
		Map<Integer, List<String>> entries = new LinkedHashMap<Integer, List<String>>();
		for(int id : DESCRIPTIONS.keySet()) {
			entries.put(id, new ArrayList<String>());
		}

		for(Object obj : Block.blockRegistry) {
			Block block = (Block) obj;
			String name = Block.blockRegistry.getNameForObject(block);
			if(!name.startsWith("minecraft:") && !name.startsWith("hbm:")) continue;

			int renderType = block.getRenderType();
			Material material = block.getMaterial();

			int category = 0;
			boolean twoBlock = false;

			// Two-block plants: the lower and upper halves get their own ids so each half can sway from the right end.
			if(block instanceof BlockDoublePlant || block instanceof BlockTallPlant || block instanceof BlockTallPlantWater || block instanceof BlockCurlyFern) {
				twoBlock = true;
				category = PLANT;
			// Hanging vines: columns hanging from the ceiling; the pack sways them as a whole column by vertex position.
			} else if(block instanceof BlockHangingVine || block instanceof BlockArchaicVine) {
				category = HANGING;
			// Crossed plants: the material test keeps fire (Balefire, DigammaFlame) and stalagmites out.
			} else if((renderType == 1 || renderType == 6 || renderType == 19)
					&& (material == Material.plants || material == Material.vine
					|| material == Material.web || material == Material.water)) {
				// Rigid: cobweb and mushrooms don't sway; sugar cane and kelp are stacks of blocks, a per-block sway would tear them apart.
				if(material == Material.web || block instanceof BlockMushroom || block instanceof BlockMush
						|| block instanceof BlockReed || block instanceof BlockKelp) {
					category = PLANT_RIGID;
				} else {
					category = PLANT;
				}
			// Wall vines: a vine quad sits 0.05 blocks off its wall, so it may only sway along it.
			} else if(renderType == 20) {
				category = WALL_VINE;
			// Foliage: leaves sway as a whole block, so the cutout faces do not stitch apart.
			} else if(material == Material.leaves && !(block instanceof BlockLayering)) {
				category = FOLIAGE;
			// Water: vanilla still and flowing water; lava is a BlockLiquid too but glows and has no id.
			} else if(block instanceof BlockLiquid && material == Material.water) {
				category = WATER;
			// Other liquids: NTM's Forge fluids (acids, mud, toxic, schrabidic, corium, liquid concrete); volcanic and radioactive lava are Material.lava and glow.
			} else if(block instanceof BlockFluidBase && material != Material.lava) {
				category = LIQUID;
			// Glass: glass panes and stained glass panes; iron bars are a BlockPane of Material.iron.
			} else if(block instanceof BlockGlass || block instanceof BlockStainedGlass || block instanceof BlockIce
					|| block instanceof BlockNTMGlass || block instanceof BlockNTMGlassPane
					|| (block instanceof BlockPane && material == Material.glass)) {
				category = GLASS;
			}

			// Hanging vines draw their glow as their own pass at light 240 (RenderHangingVine), so their leaves must not glow.
			boolean glows = block.getLightValue() > 0 && !(block instanceof BlockHangingVine);
			int id = category == 0 ? (glows ? GLOW : 0) : (glows ? category + GLOW_SHIFT : category);

			if(twoBlock) {
				int lower = glows ? PLANT + GLOW_SHIFT : PLANT;
				int upper = glows ? PLANT_UPPER + GLOW_SHIFT : PLANT_UPPER;
				entries.get(lower).add(name + ":0,1,2,3,4,5,6,7");
				entries.get(upper).add(name + ":8,9,10,11,12,13,14,15");
			} else if(id != 0) {
				entries.get(id).add(name);
			}
		}

		File folder = new File(MainRegistry.configHbmDir, "shaderpack");
		String path = folder.getAbsolutePath();
		List<String> entityNames = glowingEntities();
		try {
			folder.mkdirs();
			writeProperties(folder, "block.properties", buildText(entries));
			writeProperties(folder, "item.properties", buildItemText());
			writeProperties(folder, "entity.properties", buildEntityText(entityNames));
		} catch(IOException e) {
			MainRegistry.logger.error("Could not write " + path, e);
			sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Could not write " + path + ": " + e.getMessage()));
			return;
		}

		StringBuilder message = new StringBuilder("Wrote " + path + ": block.properties");
		boolean first = true;
		for(int id : DESCRIPTIONS.keySet()) {
			List<String> list = entries.get(id);
			if(list.isEmpty()) continue;
			message.append(first ? ' ' : ',').append(' ').append(id).append(' ').append(list.size());
			first = false;
		}
		message.append("; item.properties ").append(GLOWING_ITEMS.length);
		message.append("; entity.properties ").append(entityNames.size());
		sender.addChatMessage(new ChatComponentText(message.toString()));
	}

	private static String buildText(Map<Integer, List<String>> entries) {
		StringBuilder sb = new StringBuilder();
		appendLine(sb, "# Block ids of Beauty of Skies (mc_Entity.x in terrain).");
		appendGeneratedBy(sb, "block.properties", "the block registry");
		appendLine(sb, "# The MC_VERSION 10710 section makes Angelica read the 1.7.10 names as written. Without it Angelica maps vanilla");
		appendLine(sb, "# names through its 1.13+ flattening table, where minecraft:grass is the grass plant.");
		appendLine(sb, "#if MC_VERSION == 10710");
		for(Map.Entry<Integer, String> entry : DESCRIPTIONS.entrySet()) {
			if(!entries.get(entry.getKey()).isEmpty()) {
				appendBlock(sb, entry.getKey(), entry.getValue(), entries.get(entry.getKey()));
			}
		}
		appendLine(sb, "#endif");
		return sb.toString();
	}

	private static String buildItemText() {
		StringBuilder sb = new StringBuilder();
		appendLine(sb, "# Item ids of Beauty of Skies (currentRenderedItemId).");
		appendGeneratedBy(sb, "item.properties", "the glowing item list");
		appendLine(sb, "# Items that place a block are not listed: Angelica gives them the block's id from block.properties.");
		appendLine(sb, "#if MC_VERSION == 10710");
		appendLine(sb, "# 10100: glowing items without a block: bright texels glow");
		appendLine(sb, "item." + GLOW + "=" + join(new ArrayList<String>(Arrays.asList(GLOWING_ITEMS))));
		appendLine(sb, "#endif");
		return sb.toString();
	}

	private static String buildEntityText(List<String> names) {
		StringBuilder sb = new StringBuilder();
		appendLine(sb, "# Entity ids of Beauty of Skies (entityId).");
		appendGeneratedBy(sb, "entity.properties", "the entity registry");
		appendLine(sb, "#if MC_VERSION == 10710");
		appendLine(sb, "# 10100: entities the game draws at their own brightness (they override getBrightnessForRender): bright texels glow");
		appendLine(sb, "entity." + GLOW + "=" + joinPresorted(names));
		appendLine(sb, "#endif");
		return sb.toString();
	}

	// The game draws these brighter than the world around them (XP orbs, blazes, magma cubes, fireballs, the wither,
	// NTM effects): their class or a superclass below Entity overrides getBrightnessForRender.
	private static List<String> glowingEntities() {
		List<String> vanilla = new ArrayList<String>();
		List<String> other = new ArrayList<String>();
		for(Object key : EntityList.classToStringMapping.keySet()) {
			Class<?> cls = (Class<?>) key;
			String className = cls.getName();
			boolean isVanilla = className.startsWith("net.minecraft.");
			if(!isVanilla && !className.startsWith("com.hbm.")) continue;
			if(!hasOwnBrightness(cls)) continue;
			(isVanilla ? vanilla : other).add((String) EntityList.classToStringMapping.get(key));
		}
		Collections.sort(vanilla);
		Collections.sort(other);
		List<String> names = new ArrayList<String>(vanilla);
		names.addAll(other);
		return names;
	}

	private static boolean hasOwnBrightness(Class<?> cls) {
		while(cls != null && cls != Entity.class) {
			try {
				for(Method method : cls.getDeclaredMethods()) {
					Class<?>[] params = method.getParameterTypes();
					if(params.length == 1 && params[0] == float.class
							&& (method.getName().equals("getBrightnessForRender") || method.getName().equals("func_70070_b"))) {
						return true;
					}
				}
			} catch(Throwable e) {
				return false;
			}
			cls = cls.getSuperclass();
		}
		return false;
	}

	private static void writeProperties(File folder, String name, String text) throws IOException {
		try(Writer writer = new OutputStreamWriter(new FileOutputStream(new File(folder, name)), "ISO-8859-1")) {
			writer.write(text);
		}
	}

	private static void appendBlock(StringBuilder sb, int id, String description, List<String> entries) {
		appendLine(sb, "# " + id + ": " + description);
		appendLine(sb, "block." + id + "=" + join(entries));
	}

	private static String join(List<String> entries) {
		Collections.sort(entries, ENTRY_ORDER);
		return joinPresorted(entries);
	}

	private static String joinPresorted(List<String> entries) {
		StringBuilder sb = new StringBuilder();
		for(int i = 0; i < entries.size(); i++) {
			if(i > 0) sb.append(' ');
			sb.append(entries.get(i));
		}
		return sb.toString();
	}

	private static void appendGeneratedBy(StringBuilder sb, String file, String source) {
		appendLine(sb, "# Generated by /ntmshaderids (com.hbm.commands.CommandShaderIds) from " + source + ". Do not edit by hand:");
		appendLine(sb, "# change the rules there, run the command in a dev client with debug mode on and copy");
		appendLine(sb, "# config/hbmConfig/shaderpack/" + file + " over this file.");
	}

	private static void appendLine(StringBuilder sb, String line) {
		sb.append(line).append("\r\n");
	}
}
