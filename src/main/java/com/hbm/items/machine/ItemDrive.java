package com.hbm.items.machine;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.items.ItemEnumMulti;
import com.hbm.lib.RefStrings;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;

public class ItemDrive extends ItemEnumMulti {

	@SideOnly(Side.CLIENT) protected Map<String, IIcon> planetIcons;

	public ItemDrive() {
		super(EnumDriveType.class, true, true);
	}

	public static enum EnumDriveType {
		FLASH_EMPTY,
		DISK_EMPTY,
		
		FLASH_FLIGHTSIM,			// precalc for spaceflight
		FLASH_PARTICLESIM,			// precalc for fusion

		DISK_FLIGHTDATA,			// raw data from satellite
		DISK_FLIGHTDATA_PROCESSED,	// processed data from satellite
		DISK_ORBITDATA,				// raw sensor relay data
		DISK_ORBITDATA_PROCESSED,	// processed data from sensor relay
		
		KLAUS,						// kkklanker
		FLASH_PLANET,				// planetary scan / triangulation data
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean requiresMultipleRenderPasses() {
		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getRenderPasses(int meta) {
		return meta == EnumDriveType.FLASH_PLANET.ordinal() ? 2 : 1;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerIcons(IIconRegister reg) {
		super.registerIcons(reg);

		planetIcons = new HashMap<String, IIcon>();
		for(CelestialBody body : CelestialRegistry.all()) {
			if(!PlanetaryData.isFlashBody(body)) continue;
			planetIcons.put(body.id, reg.registerIcon(RefStrings.MODID + ":flash_planet/" + body.id));
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(ItemStack stack, int pass) {
		if(pass == 1 && stack.getItemDamage() == EnumDriveType.FLASH_PLANET.ordinal()) return planetIcons.get(getDisplayBody(stack).id);
		return getIconFromDamageForRenderPass(stack.getItemDamage(), pass);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getColorFromItemStack(ItemStack stack, int pass) {
		if(pass == 0 && stack.getItemDamage() == EnumDriveType.FLASH_PLANET.ordinal()) {
			CelestialBody body = getDisplayBody(stack);
			return Math.round(body.color[0] * 255F) << 16 | Math.round(body.color[1] * 255F) << 8 | Math.round(body.color[2] * 255F);
		}
		return 0xFFFFFF;
	}

	/** A planet flash without a body (e.g. a recipe preview) renders as the Kerbin flash */
	@SideOnly(Side.CLIENT)
	private static CelestialBody getDisplayBody(ItemStack stack) {
		CelestialBody body = PlanetaryData.getBody(stack);
		return body != null ? body : CelestialRegistry.kerbin();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void getSubItems(Item item, CreativeTabs tab, List list) {
		super.getSubItems(item, tab, list);

		for(int i = list.size() - 1; i >= 0; i--) {
			if(((ItemStack) list.get(i)).getItemDamage() == EnumDriveType.FLASH_PLANET.ordinal()) list.remove(i);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		if(!PlanetaryData.isPlanetFlash(stack)) return;

		if(PlanetaryData.getStage(stack) == PlanetaryData.STAGE_TRIANGULATION) {
			CelestialBody body = PlanetaryData.getBody(stack);
			if(body != null) list.add(I18nUtil.resolveKey("desc.drive.planet.body", I18nUtil.resolveKey("body." + body.id)));
			list.add(I18nUtil.resolveKey("desc.drive.planet.triangulation"));
			list.add(EnumChatFormatting.AQUA + I18nUtil.resolveKey("desc.drive.planet.accuracy", String.format(Locale.US, "%.1f", PlanetaryData.getAccuracy(stack) * 100F)));
			if(PlanetaryData.getSupercomputed(stack)) list.add(EnumChatFormatting.GREEN + I18nUtil.resolveKey("desc.drive.planet.supercomputed"));
		} else {
			list.add(I18nUtil.resolveKey("desc.drive.planet.scan"));
		}
	}
}
