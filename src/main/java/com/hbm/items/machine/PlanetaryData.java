package com.hbm.items.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemDrive.EnumDriveType;

import net.minecraft.entity.player.InventoryPlayer;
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

	/** Returns the main inventory slot of the first empty flash drive, or -1 if there is none. */
	public static int findEmptyFlash(InventoryPlayer inventory) {
		for(int i = 0; i < inventory.mainInventory.length; i++) {
			ItemStack stack = inventory.mainInventory[i];
			if(stack != null && stack.stackSize > 0 && stack.getItem() == ModItems.drive && stack.getItemDamage() == EnumDriveType.FLASH_EMPTY.ordinal()) return i;
		}
		return -1;
	}

	public static boolean isScannable(CelestialBody body) {
		return body != null && !body.isStandalone() && body.parent != null;
	}

	public static CelestialBody getBody(ItemStack stack) {
		if(!isPlanetFlash(stack)) return null;
		CelestialBody body = CelestialRegistry.byId(stack.stackTagCompound.getString("body"));
		return isScannable(body) ? body : null;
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
		if(stack == null || stack.getItem() != ModItems.drive || !isScannable(body)) return;

		stack.setItemDamage(EnumDriveType.FLASH_PLANET.ordinal());
		NBTTagCompound tag = getOrCreateTag(stack);
		tag.setString("body", body.id);
		tag.setByte("stage", STAGE_SCAN);
		tag.setFloat("accuracy", 0F);
		tag.setBoolean("supercomputed", false);
	}

	public static void setTriangulated(ItemStack stack, float accuracy) {
		if(stack == null || stack.getItem() != ModItems.drive) return;

		stack.setItemDamage(EnumDriveType.FLASH_PLANET.ordinal());
		NBTTagCompound tag = getOrCreateTag(stack);
		tag.setByte("stage", STAGE_TRIANGULATION);
		tag.setFloat("accuracy", Math.max(0F, Math.min(1F, accuracy)));
	}

	public static void setSupercomputed(ItemStack stack, boolean supercomputed) {
		if(!isPlanetFlash(stack)) return;
		stack.stackTagCompound.setBoolean("supercomputed", supercomputed);
	}

	public static void clearFlash(ItemStack stack) {
		if(stack == null) return;
		stack.setItemDamage(EnumDriveType.FLASH_EMPTY.ordinal());
		stack.setTagCompound(null);
	}

	public static List<String> getDiskBodies(ItemStack stack) {
		List<String> bodies = new ArrayList<String>();
		if(stack == null || !stack.hasTagCompound()) return bodies;

		NBTTagList list = stack.stackTagCompound.getTagList("bodies", 8);
		for(int i = 0; i < list.tagCount(); i++) bodies.add(list.getStringTagAt(i));
		return bodies;
	}

	public static boolean hasBody(ItemStack disk, String id) {
		if(id == null) return false;
		for(String body : getDiskBodies(disk)) {
			if(id.equals(body)) return true;
		}
		return false;
	}

	public static void addBody(ItemStack disk, String id) {
		if(disk == null || id == null) return;

		NBTTagCompound tag = getOrCreateTag(disk);
		NBTTagList list = tag.getTagList("bodies", 8);
		list.appendTag(new NBTTagString(id));
		tag.setTag("bodies", list);
	}

	public static List<String> writeFlashToDisk(ItemStack flash, ItemStack disk, Random rand) {
		List<String> added = new ArrayList<String>();

		CelestialBody body = getBody(flash);
		if(body == null || getStage(flash) != STAGE_TRIANGULATION || disk == null) return added;

		float accuracy = getAccuracy(flash);
		if(!hasBody(disk, body.id)) {
			addBody(disk, body.id);
			added.add(body.id);
		}

		for(CelestialBody satellite : body.satellites) {
			if(!hasBody(disk, satellite.id) && rand.nextFloat() < accuracy) {
				addBody(disk, satellite.id);
				added.add(satellite.id);
			}
		}

		clearFlash(flash);
		return added;
	}

	public static List<String> copyDisk(ItemStack from, ItemStack to) {
		List<String> added = new ArrayList<String>();
		if(from == null || to == null) return added;

		for(String id : getDiskBodies(from)) {
			if(!hasBody(to, id)) {
				addBody(to, id);
				added.add(id);
			}
		}
		return added;
	}

	private static NBTTagCompound getOrCreateTag(ItemStack stack) {
		if(!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
		return stack.stackTagCompound;
	}
}
