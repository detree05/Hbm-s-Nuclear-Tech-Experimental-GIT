package com.hbm.items.tool;

import java.util.List;

import com.hbm.dim.CelestialRegistry;
import com.hbm.inventory.FluidStack;
import com.hbm.items.special.CelestialBedrockOre;
import com.hbm.items.special.CelestialBedrockOreType;
import com.hbm.items.special.ItemBedrockOreBase;
import com.hbm.main.ServerProxy;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.PlayerInformPacket;
import com.hbm.util.ChatBuilder;
import com.hbm.world.feature.BedrockOre;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;

public class ItemOreDensityScanner extends Item {

	@Override
	public void onUpdate(ItemStack stack, World world, Entity entity, int i, boolean bool) {
		
		if(!(entity instanceof EntityPlayerMP) || world.getTotalWorldTime() % 5 != 0) return;
		
		EntityPlayerMP player = (EntityPlayerMP) entity;
		String bodyId = CelestialRegistry.getBodyId(world);
		List<CelestialBedrockOreType> types = CelestialBedrockOre.get(bodyId);
		if(types.isEmpty()) return;

		double totalLevel = 0D;
		
		for(CelestialBedrockOreType type : types) {
			double level = ItemBedrockOreBase.getOreLevel((int) Math.floor(player.posX), (int) Math.floor(player.posZ), type);
			PacketDispatcher.wrapper.sendTo(new PlayerInformPacket(
					ChatBuilder.startTranslation("item.bedrock_ore.type." + type.suffix + ".name")
					.next(": " + ((int) (level * 100) / 100D) + " (")
					.nextTranslation(translateDensity(level)).color(getColor(level))
					.next(")").color(EnumChatFormatting.RESET).flush(),
			ServerProxy.ID_ORE_SCANNER_DYN + type.index, 4000), player);
			totalLevel += level;
		}
		totalLevel /= types.size();
		
		int tier = BedrockOre.getTier(totalLevel);
		FluidStack boreFluid = BedrockOre.getBoreFluid(world, totalLevel);
		
		ChatBuilder builder = ChatBuilder.start("Tier " + tier).color(EnumChatFormatting.YELLOW);
		if(boreFluid != null) {
			builder.next(" - " + boreFluid.fill + "mB ")
			.nextTranslation(boreFluid.type.getUnlocalizedName());
		}
		
		PacketDispatcher.wrapper.sendTo(new PlayerInformPacket(builder.flush(), ServerProxy.ID_ORE_SCANNER_DYN + CelestialBedrockOre.getAllTypes().size(), 4000), player);
	}
	
	public static String translateDensity(double density) {
		if(density <= 0.1) return "item.ore_density_scanner.verypoor";
		if(density <= 0.35) return "item.ore_density_scanner.poor";
		if(density <= 0.75) return "item.ore_density_scanner.low";
		if(density >= 1.9) return "item.ore_density_scanner.excellent";
		if(density >= 1.65) return "item.ore_density_scanner.veryhigh";
		if(density >= 1.25) return "item.ore_density_scanner.high";
		return "item.ore_density_scanner.moderate";
	}
	
	public static EnumChatFormatting getColor(double density) {
		if(density <= 0.1) return EnumChatFormatting.DARK_RED;
		if(density <= 0.35) return EnumChatFormatting.RED;
		if(density <= 0.75) return EnumChatFormatting.GOLD;
		if(density > 2) return EnumChatFormatting.LIGHT_PURPLE; // only for BO items that got mined with fortune
		if(density >= 1.9) return EnumChatFormatting.AQUA;
		if(density >= 1.65) return EnumChatFormatting.BLUE;
		if(density >= 1.25) return EnumChatFormatting.GREEN;
		return EnumChatFormatting.YELLOW;
	}
}
