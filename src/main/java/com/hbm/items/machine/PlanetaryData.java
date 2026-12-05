package com.hbm.items.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemDrive.EnumDriveType;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;

public class PlanetaryData {

	public static final byte STAGE_SCAN = 0;
	public static final byte STAGE_TRIANGULATION = 1;

	public static boolean isPlanetFlash(ItemStack stack) {
		return stack != null && stack.getItem() == ModItems.drive && stack.getItemDamage() == EnumDriveType.FLASH_PLANET.ordinal()
				&& stack.hasTagCompound() && stack.stackTagCompound.hasKey("body");
	}

	public static boolean isDisk(ItemStack stack) {
		return stack != null && stack.getItem() == ModItems.hard_drive;
	}

	public static boolean isEmptyFlash(ItemStack stack) {
		return stack != null && stack.getItem() == ModItems.drive && stack.getItemDamage() == EnumDriveType.FLASH_EMPTY.ordinal();
	}

	public static boolean isScannable(CelestialBody body) {
		return body != null && !body.isStandalone() && body.parent != null;
	}

	/** A star of a star system (Kerbol, Kerr), as opposed to a standalone body like the Nether or End. */
	public static boolean isStar(CelestialBody body) {
		return body != null && !body.isStandalone() && body.parent == null;
	}

	public static boolean isFlashBody(CelestialBody body) {
		return isScannable(body) || isStar(body);
	}

	public static boolean isStarFlash(ItemStack stack) {
		return isPlanetFlash(stack) && isStar(getBody(stack));
	}

	public static CelestialBody getBody(ItemStack stack) {
		if(!isPlanetFlash(stack)) return null;
		CelestialBody body = CelestialRegistry.byId(stack.stackTagCompound.getString("body"));
		return isFlashBody(body) ? body : null;
	}

	public static byte getStage(ItemStack stack) {
		if(!isPlanetFlash(stack)) return STAGE_SCAN;
		return stack.stackTagCompound.getByte("stage");
	}

	public static float getAccuracy(ItemStack stack) {
		if(!isPlanetFlash(stack)) return 0F;
		return stack.stackTagCompound.getFloat("accuracy");
	}

	public static boolean getSupercomputed(ItemStack stack) {
		if(!isPlanetFlash(stack)) return false;
		return stack.stackTagCompound.getBoolean("supercomputed");
	}

	public static void makeScan(ItemStack stack, CelestialBody body) {
		stack.setItemDamage(EnumDriveType.FLASH_PLANET.ordinal());
		NBTTagCompound tag = getOrCreateTag(stack);
		tag.setString("body", body.id);
	}

	public static void setTriangulated(ItemStack stack, float accuracy) {
		if(stack == null || stack.getItem() != ModItems.drive) return;

		stack.setItemDamage(EnumDriveType.FLASH_PLANET.ordinal());
		NBTTagCompound tag = getOrCreateTag(stack);
		tag.setByte("stage", STAGE_TRIANGULATION);
		tag.setFloat("accuracy", Math.max(0F, Math.min(1F, accuracy)));
	}

	public static void setSupercomputed(ItemStack stack) {
		if(!isPlanetFlash(stack)) return;
		stack.stackTagCompound.setBoolean("supercomputed", true);
	}

	private static void clearFlash(ItemStack stack) {
		stack.setItemDamage(EnumDriveType.FLASH_EMPTY.ordinal());
		stack.setTagCompound(null);
	}

	public static List<Integer> getDiskSatIds(ItemStack stack) {
		List<Integer> ids = new ArrayList<Integer>();
		if(!isDisk(stack) || !stack.hasTagCompound()) return ids;

		for(int id : stack.stackTagCompound.getIntArray("satIds")) ids.add(id);
		return ids;
	}

	public static boolean hasDiskSatId(ItemStack stack, int satId) {
		for(int id : getDiskSatIds(stack)) {
			if(id == satId) return true;
		}
		return false;
	}

	public static void addDiskSatId(ItemStack stack, int satId) {
		if(!isDisk(stack) || satId == 0 || hasDiskSatId(stack, satId)) return;

		List<Integer> ids = getDiskSatIds(stack);
		ids.add(satId);

		int[] array = new int[ids.size()];
		for(int i = 0; i < ids.size(); i++) array[i] = ids.get(i);
		getOrCreateTag(stack).setIntArray("satIds", array);
	}

	public static List<String> getDiskBodies(ItemStack stack) {
		List<String> bodies = new ArrayList<String>();
		if(stack == null || !stack.hasTagCompound()) return bodies;

		NBTTagList list = stack.stackTagCompound.getTagList("bodies", 8);
		for(int i = 0; i < list.tagCount(); i++) bodies.add(list.getStringTagAt(i));
		return bodies;
	}

	private static boolean hasBody(ItemStack disk, String id) {
		for(String body : getDiskBodies(disk)) {
			if(id.equals(body)) return true;
		}
		return false;
	}

	private static void addBody(ItemStack disk, String id) {
		NBTTagCompound tag = getOrCreateTag(disk);
		NBTTagList list = tag.getTagList("bodies", 8);
		list.appendTag(new NBTTagString(id));
		tag.setTag("bodies", list);
	}

	public static void writeFlashToDisk(ItemStack flash, ItemStack disk, Random rand) {
		CelestialBody body = getBody(flash);

		float accuracy = getAccuracy(flash);
		if(!hasBody(disk, body.id)) addBody(disk, body.id);

		for(CelestialBody satellite : body.satellites) {
			if(!hasBody(disk, satellite.id) && rand.nextFloat() < accuracy) addBody(disk, satellite.id);
		}

		clearFlash(flash);
	}

	public static void copyDisk(ItemStack from, ItemStack to) {
		for(String id : getDiskBodies(from)) {
			if(!hasBody(to, id)) addBody(to, id);
		}
		for(int id : getDiskSatIds(from)) addDiskSatId(to, id);
	}

	public static boolean isFtlDrive(ItemStack stack) {
		return stack != null && stack.getItem() == ModItems.ftl_drive;
	}

	public static List<String> getFtlStars(ItemStack stack) {
		List<String> stars = new ArrayList<String>();
		if(stack == null || !stack.hasTagCompound()) return stars;

		NBTTagList list = stack.stackTagCompound.getTagList("stars", 8);
		for(int i = 0; i < list.tagCount(); i++) stars.add(list.getStringTagAt(i));
		return stars;
	}

	private static boolean hasStar(ItemStack ftl, String id) {
		for(String star : getFtlStars(ftl)) {
			if(id.equals(star)) return true;
		}
		return false;
	}

	private static void addStar(ItemStack ftl, String id) {
		NBTTagCompound tag = getOrCreateTag(ftl);
		NBTTagList list = tag.getTagList("stars", 8);
		list.appendTag(new NBTTagString(id));
		tag.setTag("stars", list);
	}

	/** Loads a triangulated star flash onto an FTL drive. */
	public static void writeFlashToFtl(ItemStack flash, ItemStack ftl) {
		CelestialBody star = getBody(flash);

		if(!hasStar(ftl, star.id)) addStar(ftl, star.id);
		clearFlash(flash);
	}

	public static void copyFtl(ItemStack from, ItemStack to) {
		for(String id : getFtlStars(from)) {
			if(!hasStar(to, id)) addStar(to, id);
		}
	}

	private static NBTTagCompound getOrCreateTag(ItemStack stack) {
		if(!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
		return stack.stackTagCompound;
	}
}
