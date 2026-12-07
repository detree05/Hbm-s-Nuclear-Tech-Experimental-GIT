package com.hbm.items.special;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemOreDensityScanner;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.gen.NoiseGeneratorPerlin;

public class ItemBedrockOreBase extends Item {
	
	@Override
	@SideOnly(Side.CLIENT)
	public void getSubItems(Item item, CreativeTabs tab, List list) {
		EntityPlayer player = MainRegistry.proxy.me();
		int x = player != null ? (int) Math.floor(player.posX) : 0;
		int z = player != null ? (int) Math.floor(player.posZ) : 0;

		for(String bodyId : CelestialBedrockOre.getBodyIds()) {
			ItemStack ore = new ItemStack(ModItems.bedrock_ore_base);
			setOreAmount(bodyId, ore, x, z, 1D);
			list.add(ore);
		}
	}

	public static ItemStack make(String bodyId) {
		ItemStack stack = new ItemStack(ModItems.bedrock_ore_base);
		stack.stackTagCompound = new NBTTagCompound();
		stack.getTagCompound().setString("body", bodyId);
		return stack;
	}

	public static String getBodyId(ItemStack stack) {
		return stack.hasTagCompound() ? stack.getTagCompound().getString("body") : "";
	}

	public static double getOreAmount(ItemStack stack, CelestialBedrockOreType type) {
		NBTTagCompound data = stack.getTagCompound();
		return data.getDouble(type.suffix);
	}
	
	public static void setOreAmount(World world, ItemStack stack, int x, int z, double mult) {
		setOreAmount(CelestialRegistry.getBodyId(world), stack, x, z, mult);
	}

	private static void setOreAmount(String bodyId, ItemStack stack, int x, int z, double mult) {
		if(bodyId.isEmpty()) return;
		if(!stack.hasTagCompound()) stack.stackTagCompound = new NBTTagCompound();
		NBTTagCompound data = stack.getTagCompound();
		data.setString("body", bodyId);

		for(CelestialBedrockOreType type : CelestialBedrockOre.get(bodyId)) {
			data.setDouble(type.suffix, getOreLevel(x, z, type) * mult);
		}
	}
	
	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		String bodyId = getBodyId(stack);

		List<CelestialBedrockOreType> types = CelestialBedrockOre.get(bodyId);
		if(types.isEmpty()) return;

		list.add(EnumChatFormatting.GOLD + StatCollector.translateToLocalFormatted("item.bedrock_ore_base.mined_on", StatCollector.translateToLocal("body." + bodyId)));

		for(CelestialBedrockOreType type : types) {
			double amount = getOreAmount(stack, type);
			String typeName = StatCollector.translateToLocalFormatted("item.bedrock_ore.type." + type.suffix + ".name");
			list.add(typeName + ": " + ((int) (amount * 100)) / 100D + " (" + ItemOreDensityScanner.getColor(amount) + StatCollector.translateToLocalFormatted(ItemOreDensityScanner.translateDensity(amount)) + EnumChatFormatting.GRAY + ")");
		}
	}

	private static NoiseGeneratorPerlin[] ores = new NoiseGeneratorPerlin[CelestialBedrockOre.getAllTypes().size()];
	// Filled once at class init so the array is safely published to every server thread.
	static {
		for(int i = 0; i < ores.length; i++) ores[i] = new NoiseGeneratorPerlin(new Random(2082127 + i), 4);
	}
	// ConcurrentHashMap + computeIfAbsent: levels is lazily filled from multiple server threads.
	private static Map<String, NoiseGeneratorPerlin> levels = new ConcurrentHashMap<String, NoiseGeneratorPerlin>();
	
	public static double getOreLevel(int x, int z, CelestialBedrockOreType type) {
		NoiseGeneratorPerlin level = levels.computeIfAbsent(type.bodyId, bodyId -> new NoiseGeneratorPerlin(new Random(2114043 + bodyId.hashCode()), 4));
		
		double scale = 0.01D;

		x = ((x >> 4) << 4) + 8;
		z = ((z >> 4) << 4) + 8;
		
		return MathHelper.clamp_double(Math.abs(level.func_151601_a(x * scale, z * scale) * ores[type.index].func_151601_a(x * scale, z * scale)) * 0.05, 0, 2);
	}
}
