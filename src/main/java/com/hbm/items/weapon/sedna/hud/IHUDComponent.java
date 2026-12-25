package com.hbm.items.weapon.sedna.hud;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;

public interface IHUDComponent {

	public int getComponentHeight(EntityPlayer player, ItemStack stack);
	/** Right edge in pixels from the screen's center, 0 if the component sits left of the hotbar */
	public int getRightEdge(EntityPlayer player, ItemStack stack, int gunIndex);
	public void renderHUDComponent(Pre event, ElementType type, EntityPlayer player, ItemStack stack, int bottomOffset, int gunIndex);
}
