package com.hbm.items.armor;

import java.util.List;

import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.ArmorModHandler;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;

public class ItemModLodestone extends ItemArmorMod {

	int range;
	
	public ItemModLodestone(int range) {
		super(ArmorModHandler.extra, true, true, true, true);
		this.range = range;
	}
	
	@Override
	public void addInformation(ItemStack itemstack, EntityPlayer player, List list, boolean bool) {

		list.add(EnumChatFormatting.DARK_GRAY + "Attracts nearby items and experience");
		list.add(EnumChatFormatting.DARK_GRAY + "Ignores items you dropped, inactive while sneaking");
		list.add(EnumChatFormatting.DARK_GRAY + "Item attraction range: " + range);
		list.add("");
		super.addInformation(itemstack, player, list, bool);
	}

	@Override
	public void addDesc(List list, ItemStack stack, ItemStack armor) {
		list.add(EnumChatFormatting.DARK_GRAY + "  " + stack.getDisplayName() + " (Magnetic range: " + range + ")");
	}
	
	@Override
	public void modUpdate(EntityLivingBase entity, ItemStack armor) {

		if(entity.worldObj.isRemote || !(entity instanceof EntityPlayer)) return;
		
		EntityPlayer player = (EntityPlayer) entity;
		if(player.isSneaking() || !HbmPlayerProps.getData(player).isMagnetActive()) return;

		AxisAlignedBB area = player.boundingBox.expand(range, range, range);
		// always inside the vanilla pickup box, items in here don't need to be moved
		AxisAlignedBB reach = player.boundingBox.expand(1, 0, 1);
		
		List<EntityItem> items = player.worldObj.getEntitiesWithinAABB(EntityItem.class, area);
		
		for(EntityItem item : items) {
			
			// machines set a pickup delay on items they just consumed to prevent dupes, so dead ones have to be left alone
			if(item.isDead || player.getCommandSenderName().equals(item.func_145800_j())) continue;
			
			EntityPlayer closest = player.worldObj.getClosestPlayerToEntity(item, range);
			if(closest != null && closest != player) continue;
			
			item.delayBeforeCanPickup = 0;
			
			if(!item.boundingBox.intersectsWith(reach)) {
				item.motionX = item.motionY = item.motionZ = 0;
				item.setPosition(player.posX, player.posY + 0.5, player.posZ);
			}
		}
		
		List<EntityXPOrb> orbs = player.worldObj.getEntitiesWithinAABB(EntityXPOrb.class, area);
		
		for(EntityXPOrb orb : orbs) {
			if(orb.isDead) continue;
			player.xpCooldown = 0;
			orb.onCollideWithPlayer(player);
		}
	}
}
