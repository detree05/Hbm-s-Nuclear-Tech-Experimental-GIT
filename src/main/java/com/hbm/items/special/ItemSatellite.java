package com.hbm.items.special;

import java.util.List;
import java.util.Locale;

import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.gui.GUIScreenSatSettings;
import com.hbm.items.IItemControlReceiver;
import com.hbm.items.ISatChip;
import com.hbm.items.ItemEnumMulti;
import com.hbm.items.ModItems;
import com.hbm.main.MainRegistry;
import com.hbm.saveddata.satellites.SatelliteOrbit;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.util.EnumUtil;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class ItemSatellite extends ItemEnumMulti implements ISatChip, IGUIProvider, IItemControlReceiver {

	public ItemSatellite() {
		super(EnumSatType.class, true, true);
	}

	public static enum EnumSatType {
		SPY,
		SCANNER,
		RADAR,
		MINER_ASTRO,
		MINER_LUNAR,
		PRECISION_LASER,
		DEATH_RAY,
		XENIUM_RESONATOR,
		RELAY,
		DETECTOR,
		RAY_SCAN,
		SCIENCE,
		SCIENCE_ASSEMBLER,
		SCIENCE_SENSOR,
		ASAT,
		ASAT_AMMO,
		DATA_RELAY,
		KERBONET_RELAY,
		HUBBLE,
		STAR_RELAY,
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
		if(player.isSneaking() && isConfigurable(stack) && world.isRemote) {
			player.openGui(MainRegistry.instance, 0, world, 0, 0, 0);
		}
		return stack;
	}

	@Override
	public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) {
		return null;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) {
		if(!isConfigurable(player.getHeldItem())) return null;
		return new GUIScreenSatSettings(player);
	}

	@Override
	public void receiveControl(EntityPlayer player, ItemStack stack, NBTTagCompound data) {
		if(!isConfigurable(stack)) return;

		SatelliteOrbit orbit = new SatelliteOrbit();
		orbit.readFromNBT(data, XSatelliteRegistry.getDefaultColor(stack));
		orbit.writeToStack(stack);
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	@Override
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		list.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("satchip.frequency") + ": " + getFreq(stack));

		// relay constellations fly on fixed shared paths, their orbit settings mean nothing
		if(!isConfigurable(stack)) return;

		SatelliteOrbit orbit = SatelliteOrbit.fromStack(stack);
		list.add(formatTooltipEntry(I18nUtil.resolveKey("item.sat.desc.speed"), formatValue(orbit.orbitSpeed) + I18nUtil.resolveKey("gui.sat.settings.unit.km_per_second")));
		list.add(formatTooltipEntry(I18nUtil.resolveKey("item.sat.desc.inclination"), formatValue(orbit.inclination) + "\u00B0"));
		list.add(formatTooltipEntry(I18nUtil.resolveKey("item.sat.desc.phase"), formatValue(orbit.phaseOffset) + "\u00B0"));
		list.add(formatTooltipEntry(I18nUtil.resolveKey("item.sat.desc.color"), String.format(Locale.ROOT, "#%06X", orbit.color)));
		list.add(formatTooltipEntry(I18nUtil.resolveKey("item.sat.desc.blink"), orbit.isBlinking ? formatValue(orbit.blinkPeriod) + I18nUtil.resolveKey("gui.sat.settings.unit.seconds") : "-"));
		list.add(EnumChatFormatting.DARK_GRAY + "" + EnumChatFormatting.ITALIC + I18nUtil.resolveKey("item.sat.desc.configure"));
	}

	public static boolean isRegisteredSatellite(ItemStack stack) {
		if(stack == null || stack.getItem() != ModItems.satellite) return false;
		return XSatelliteRegistry.itemToClass.containsKey(new ComparableStack(stack).makeSingular());
	}

	public static boolean isConfigurable(ItemStack stack) {
		if(!isRegisteredSatellite(stack)) return false;
		EnumSatType type = EnumUtil.grabEnumSafely(EnumSatType.class, stack.getItemDamage());
		return type != EnumSatType.DATA_RELAY && type != EnumSatType.KERBONET_RELAY && type != EnumSatType.HUBBLE && type != EnumSatType.STAR_RELAY;
	}

	public static String formatValue(float value) {
		float rounded = Math.round(value * 10.0F) / 10.0F;
		if(rounded == (int) rounded) return Integer.toString((int) rounded);
		return String.format(Locale.ROOT, "%.1f", rounded);
	}

	private static String formatTooltipEntry(String key, String value) {
		return EnumChatFormatting.YELLOW + key + ": " + EnumChatFormatting.GOLD + value;
	}
}
