package com.hbm.items.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.route.RouteLaunch;
import com.hbm.dim.route.RouteResult;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.EnumChatFormatting;

public class ItemRoutePlate extends Item {

	private static final String KEY_FROM = "from";
	private static final String KEY_TARGET = "target";
	private static final String KEY_FLYBYS = "flybys";
	private static final String KEY_DEPART = "depart";
	private static final String KEY_DELTA_V = "deltaV";
	private static final String KEY_FLIGHT = "flight";
	private static final String KEY_TERMINAL = "terminal";
	private static final String KEY_STATION_X = "stationX";
	private static final String KEY_STATION_Z = "stationZ";

	private static final long EXPIRY_TOLERANCE_TICKS = 12_000L;

	public ItemRoutePlate() {
		this.setMaxStackSize(1);
	}

	public static boolean isWritten(ItemStack stack) {
		if(stack == null || !stack.hasTagCompound()) return false;
		NBTTagCompound tag = stack.getTagCompound();
		return tag.hasKey(KEY_FROM) && tag.hasKey(KEY_TARGET);
	}

	public static void write(ItemStack stack, CelestialBody from, CelestialBody target, List<CelestialBody> flybys, long departTick, RouteResult result, int dim, int x, int y, int z) {
		NBTTagCompound tag = new NBTTagCompound();
		tag.setString(KEY_FROM, from.id);
		tag.setString(KEY_TARGET, target.id);

		NBTTagList list = new NBTTagList();
		for(int i = 0; i < flybys.size(); i++) {
			list.appendTag(new NBTTagString(flybys.get(i).id));
		}
		tag.setTag(KEY_FLYBYS, list);

		tag.setLong(KEY_DEPART, departTick);
		tag.setInteger(KEY_DELTA_V, (int)Math.round(result.deltaV));
		tag.setLong(KEY_FLIGHT, result.compressedFlightTicks);

		NBTTagCompound terminal = new NBTTagCompound();
		terminal.setInteger("dim", dim);
		terminal.setInteger("x", x);
		terminal.setInteger("y", y);
		terminal.setInteger("z", z);
		tag.setTag(KEY_TERMINAL, terminal);

		stack.setTagCompound(tag);
	}

	public static boolean isFromTerminal(ItemStack stack, int dim, int x, int y, int z) {
		if(stack == null || !stack.hasTagCompound()) return false;
		NBTTagCompound tag = stack.getTagCompound();
		if(!tag.hasKey(KEY_TERMINAL)) return false;

		NBTTagCompound terminal = tag.getCompoundTag(KEY_TERMINAL);
		return terminal.getInteger("dim") == dim
				&& terminal.getInteger("x") == x
				&& terminal.getInteger("y") == y
				&& terminal.getInteger("z") == z;
	}

	public static List<CelestialBody> getFlybys(ItemStack stack) {
		List<CelestialBody> bodies = new ArrayList<CelestialBody>();
		List<String> ids = getFlybyIds(stack);
		for(int i = 0; i < ids.size(); i++) {
			CelestialBody body = CelestialRegistry.byId(ids.get(i));
			if(body != null) bodies.add(body);
		}
		return bodies;
	}

	public static void erase(ItemStack stack) {
		if(stack != null) stack.setTagCompound(null);
	}

	public static void setStation(ItemStack stack, int x, int z) {
		if(stack == null || !stack.hasTagCompound()) return;
		NBTTagCompound tag = stack.getTagCompound();
		tag.setInteger(KEY_STATION_X, x);
		tag.setInteger(KEY_STATION_Z, z);
	}

	public static boolean hasStation(ItemStack stack) {
		if(!isWritten(stack)) return false;
		NBTTagCompound tag = stack.getTagCompound();
		return tag.hasKey(KEY_STATION_X) && tag.hasKey(KEY_STATION_Z);
	}

	public static int getStationX(ItemStack stack) {
		return stack.getTagCompound().getInteger(KEY_STATION_X);
	}

	public static int getStationZ(ItemStack stack) {
		return stack.getTagCompound().getInteger(KEY_STATION_Z);
	}

	private static String getFromId(ItemStack stack) {
		if(!isWritten(stack)) return "";
		return stack.getTagCompound().getString(KEY_FROM);
	}

	private static String getTargetId(ItemStack stack) {
		if(!isWritten(stack)) return "";
		return stack.getTagCompound().getString(KEY_TARGET);
	}

	public static CelestialBody getFrom(ItemStack stack) {
		return CelestialRegistry.byId(getFromId(stack));
	}

	public static CelestialBody getTarget(ItemStack stack) {
		return CelestialRegistry.byId(getTargetId(stack));
	}

	private static List<String> getFlybyIds(ItemStack stack) {
		List<String> ids = new ArrayList<String>();
		if(!isWritten(stack)) return ids;

		NBTTagList list = stack.getTagCompound().getTagList(KEY_FLYBYS, 8);
		for(int i = 0; i < list.tagCount(); i++) {
			String id = list.getStringTagAt(i);
			if(id != null && !id.isEmpty()) ids.add(id);
		}

		return ids;
	}

	public static long getDepartTick(ItemStack stack) {
		if(!isWritten(stack)) return 0L;
		return stack.getTagCompound().getLong(KEY_DEPART);
	}

	public static int getDeltaV(ItemStack stack) {
		if(!isWritten(stack)) return 0;
		return stack.getTagCompound().getInteger(KEY_DELTA_V);
	}

	public static long getFlightTicks(ItemStack stack) {
		if(!isWritten(stack)) return 0L;
		return stack.getTagCompound().getLong(KEY_FLIGHT);
	}

	public static boolean isSameBody(ItemStack stack) {
		if(!isWritten(stack)) return false;
		NBTTagCompound tag = stack.getTagCompound();
		return tag.getString(KEY_FROM).equals(tag.getString(KEY_TARGET));
	}

	public static boolean isExpired(ItemStack stack, long nowTick) {
		if(!isWritten(stack)) return false;
		return nowTick > getDepartTick(stack) + EXPIRY_TOLERANCE_TICKS;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		if(!isWritten(stack)) {
			list.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("desc.route_plate.empty"));
			return;
		}

		list.add(I18nUtil.resolveKey("desc.route_plate.route", bodyName(getFromId(stack)), bodyName(getTargetId(stack))));

		if(hasStation(stack)) {
			list.add(I18nUtil.resolveKey("desc.route_plate.station", getStationX(stack), getStationZ(stack)));
		}

		List<String> flybyIds = getFlybyIds(stack);
		if(!flybyIds.isEmpty()) {
			list.add(I18nUtil.resolveKey("desc.route_plate.flybys", formatRoute(flybyIds)));
		}

		list.add(I18nUtil.resolveKey("desc.route_plate.delta_v", getDeltaV(stack)));
		list.add(I18nUtil.resolveKey("desc.route_plate.flight", formatFlight(getFlightTicks(stack))));

		if(!isSameBody(stack)) {
			long nowTick = RouteLaunch.nowTick(player != null ? player.worldObj : null);
			if(isExpired(stack, nowTick)) {
				list.add(EnumChatFormatting.RED + I18nUtil.resolveKey("desc.route_plate.expired"));
			} else {
				list.add(I18nUtil.resolveKey("desc.route_plate.departure", formatFromNow(getDepartTick(stack) - nowTick)));
			}
		}
	}

	@SideOnly(Side.CLIENT)
	public static String formatRoute(List<String> ids) {
		List<String> names = new ArrayList<String>(ids.size());
		for(int i = 0; i < ids.size(); i++) names.add(bodyName(ids.get(i)));
		return String.join(" -> ", names);
	}

	public static String formatFlight(long ticks) {
		long seconds = Math.max(0L, ticks) / 20L;
		return String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L);
	}

	public static String formatFromNow(long ticks) {
		long minutes = Math.max(0L, ticks) / 1200L;
		return String.format(Locale.US, "%02d:%02d", minutes / 60L, minutes % 60L);
	}

	@SideOnly(Side.CLIENT)
	public static String bodyName(String id) {
		if(id == null || id.isEmpty()) return "?";
		return I18nUtil.resolveKey("body." + id);
	}
}
