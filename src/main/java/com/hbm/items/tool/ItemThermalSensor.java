package com.hbm.items.tool;

import java.util.List;

import com.hbm.extprop.HbmLivingProps;
import com.hbm.main.MainRegistry;
import com.hbm.main.NTMSounds;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.PlayerInformPacket;
import com.hbm.util.ChatBuilder;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class ItemThermalSensor extends Item {

	// Ordinal is stored in NBT, so keep this order stable.
	public static enum ReadoutMode {
		CELESTIAL("celestial"),
		LOCAL("local"),
		PERSONAL("personal");

		public final String key;

		private ReadoutMode(String key) {
			this.key = key;
		}

		private static final ReadoutMode[] VALUES = values();

		public ReadoutMode next() {
			return VALUES[(this.ordinal() + 1) % VALUES.length];
		}
	}

	public static ReadoutMode getMode(ItemStack stack) {
		if(stack == null || !stack.hasTagCompound()) return ReadoutMode.CELESTIAL;
		int ordinal = stack.stackTagCompound.getByte("mode");
		if(ordinal < 0 || ordinal >= ReadoutMode.VALUES.length) return ReadoutMode.CELESTIAL;
		return ReadoutMode.VALUES[ordinal];
	}

	public static void setMode(ItemStack stack, ReadoutMode mode) {
		if(!stack.hasTagCompound()) stack.stackTagCompound = new NBTTagCompound();
		stack.stackTagCompound.setByte("mode", (byte) mode.ordinal());
	}

	// bodyHeat -MAX..+MAX maps to 28C..42C, with 0 at 36.6C. The halves scale independently
	// because the survivable band isn't symmetric around normal body temperature.
	public static float bodyHeatToCelsius(float bodyHeat) {
		float t = bodyHeat / HbmLivingProps.MAX_BODY_HEAT;
		if(t > 1F) t = 1F;
		if(t < -1F) t = -1F;

		if(t >= 0F) return 36.6F + t * (42.0F - 36.6F);
		return 36.6F + t * (36.6F - 28.0F);
	}

	public static float getBodyTemperature(EntityLivingBase entity) {
		return bodyHeatToCelsius(HbmLivingProps.getBodyHeat(entity));
	}

	@Override
	public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {

		ReadoutMode mode = getMode(stack).next();
		setMode(stack, mode);

		if(!world.isRemote) {
			world.playSoundAtEntity(player, NTMSounds.TECH_BOOP, 1.0F, 1.0F);
			PacketDispatcher.wrapper.sendTo(new PlayerInformPacket(ChatBuilder.start("")
					.nextTranslation("item.thermal_sensor.mode." + mode.key).color(EnumChatFormatting.YELLOW).flush(),
					MainRegistry.proxy.ID_TOOLMODE, 3000), (EntityPlayerMP) player);
		}

		return stack;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean bool) {
		list.add(EnumChatFormatting.YELLOW + I18nUtil.resolveKey("item.thermal_sensor.mode." + getMode(stack).key));
		list.add(EnumChatFormatting.GRAY + I18nUtil.resolveKey("item.thermal_sensor.cycle"));
	}
}
