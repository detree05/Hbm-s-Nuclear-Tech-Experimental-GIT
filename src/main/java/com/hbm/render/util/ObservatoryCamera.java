package com.hbm.render.util;

import java.lang.reflect.Field;
import java.util.EnumSet;

import com.hbm.tileentity.deco.TileEntityObservatory;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderHandEvent;

@SideOnly(Side.CLIENT)
public class ObservatoryCamera {

	public static final ObservatoryCamera INSTANCE = new ObservatoryCamera();

	private static final EnumSet<ElementType> HIDDEN_HUD = EnumSet.of(ElementType.CHAT, ElementType.HOTBAR, ElementType.TEXT, ElementType.HEALTH, ElementType.ARMOR, ElementType.FOOD, ElementType.AIR, ElementType.EXPERIENCE, ElementType.JUMPBAR, ElementType.HEALTHMOUNT, ElementType.CROSSHAIRS);

	private static final Field FOV_MODIFIER_HAND = findFovField("fovModifierHand", "field_78507_R");
	private static final Field FOV_MODIFIER_HAND_PREV = findFovField("fovModifierHandPrev", "field_78506_S");

	private static TileEntityObservatory telescope;
	private static TelescopeCamera camera;
	private static boolean active;
	private static int savedThirdPersonView;

	private ObservatoryCamera() { }

	private static Field findFovField(String... names) {
		try {
			return ReflectionHelper.findField(EntityRenderer.class, names);
		} catch(Throwable t) {
			return null;
		}
	}

	public static void activate(TileEntityObservatory te) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.theWorld == null || mc.thePlayer == null || te == null || te.isInvalid() || te.getWorldObj() != mc.theWorld) return;

		telescope = te;
		if(camera == null) {
			camera = new TelescopeCamera(mc.theWorld);
		}
		if(!active) savedThirdPersonView = mc.gameSettings.thirdPersonView;
		mc.gameSettings.thirdPersonView = 0;
		active = true;
		mc.renderViewEntity = camera;
		updateCamera(0F);
	}

	public static boolean isActive() {
		return active;
	}

	public static void deactivate() {
		Minecraft mc = Minecraft.getMinecraft();
		if(active && mc.renderViewEntity == camera && mc.thePlayer != null) {
			mc.renderViewEntity = mc.thePlayer;
		}
		if(active) mc.gameSettings.thirdPersonView = savedThirdPersonView;
		active = false;
		telescope = null;
		camera = null;
		applyFov(1F);
	}

	private static void applyFov(float fov) {
		Minecraft mc = Minecraft.getMinecraft();
		if(mc.entityRenderer == null) return;
		try {
			if(FOV_MODIFIER_HAND != null) FOV_MODIFIER_HAND.setFloat(mc.entityRenderer, fov);
			if(FOV_MODIFIER_HAND_PREV != null) FOV_MODIFIER_HAND_PREV.setFloat(mc.entityRenderer, fov);
		} catch(Throwable t) {
			// the camera itself still works without the zoom override
		}
	}

	private static void updateCamera(float partialTicks) {
		if(!active) return;

		Minecraft mc = Minecraft.getMinecraft();
		if(camera == null || telescope == null || telescope.isInvalid() || mc.theWorld == null || telescope.getWorldObj() != mc.theWorld || mc.thePlayer == null) {
			deactivate();
			return;
		}

		mc.renderViewEntity = camera;

		float azimuth = telescope.getInterpAzimuth(partialTicks);
		float elevation = telescope.getInterpElevation(partialTicks);
		float zoom = telescope.getInterpZoom(partialTicks);
		float facing = telescope.getFacingAngle();

		double azimuthRad = Math.toRadians(azimuth);
		double pitchRad = Math.toRadians((90D - elevation) - 40F);
		double facingRad = Math.toRadians(facing);

		// baked lens tip relative to the pivot, rotated back to vertical and then pitched towards +Z
		double tipOffsetY = 8.23116D - 5.55F;
		double y = tipOffsetY * Math.cos(pitchRad) - 2.24976D * Math.sin(pitchRad);
		double z = tipOffsetY * Math.sin(pitchRad) + 2.24976D * Math.cos(pitchRad);
		double x = -z * Math.sin(azimuthRad);
		z = z * Math.cos(azimuthRad);

		// same facing rotation as RenderObservatory
		double facingCos = Math.cos(facingRad);
		double facingSin = Math.sin(facingRad);
		double localX = x * facingCos + z * facingSin;
		double localZ = -x * facingSin + z * facingCos;

		double tipLength = Math.sqrt(tipOffsetY * tipOffsetY + 2.24976D * 2.24976D);
		double dirX = localX / tipLength;
		double dirY = y / tipLength;
		double dirZ = localZ / tipLength;

		double posX = telescope.xCoord + 0.5D + localX + dirX * 0.3D;
		double posY = telescope.yCoord + 5.55F + y + dirY * 0.3D;
		double posZ = telescope.zCoord + 0.5D + localZ + dirZ * 0.3D;

		camera.setPosition(posX, posY, posZ);
		camera.prevPosX = camera.lastTickPosX = posX;
		camera.prevPosY = camera.lastTickPosY = posY;
		camera.prevPosZ = camera.lastTickPosZ = posZ;

		float yaw = azimuth - facing;
		float pitch = -elevation;
		camera.rotationYaw = camera.prevRotationYaw = yaw;
		camera.rotationPitch = camera.prevRotationPitch = pitch;

		applyFov(1F / Math.max(1F, zoom));
	}

	@SubscribeEvent
	public void onRenderTick(TickEvent.RenderTickEvent event) {
		if(event.phase == Phase.START && active) updateCamera(event.renderTickTime);
	}

	@SubscribeEvent
	public void onClientTick(TickEvent.ClientTickEvent event) {
		if(event.phase != Phase.END || !active) return;
		updateCamera(1F);
	}

	@SubscribeEvent
	public void onRenderHand(RenderHandEvent event) {
		if(active) event.setCanceled(true);
	}

	@SubscribeEvent
	public void onRenderOverlay(RenderGameOverlayEvent.Pre event) {
		if(active && HIDDEN_HUD.contains(event.type)) event.setCanceled(true);
	}

	private static class TelescopeCamera extends EntityLivingBase {

		private TelescopeCamera(World world) {
			super(world);
			this.yOffset = 1.62F;
			this.noClip = true;
			this.ignoreFrustumCheck = true;
		}

		@Override public ItemStack getHeldItem() { return null; }
		@Override public ItemStack getEquipmentInSlot(int slot) { return null; }
		@Override public void setCurrentItemOrArmor(int slot, ItemStack stack) { }
		@Override public ItemStack[] getLastActiveItems() { return new ItemStack[0]; }
	}
}
