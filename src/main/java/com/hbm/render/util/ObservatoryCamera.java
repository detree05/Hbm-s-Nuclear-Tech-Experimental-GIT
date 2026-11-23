package com.hbm.render.util;

import java.lang.reflect.Field;
import java.util.EnumSet;

import com.hbm.render.tileentity.RenderObservatory;
import com.hbm.render.world.sky.SkyTargets;
import com.hbm.render.world.sky.SkyTargets.SkyTarget;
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
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent.ElementType;
import net.minecraftforge.client.event.RenderHandEvent;

@SideOnly(Side.CLIENT)
public class ObservatoryCamera {

	public static final ObservatoryCamera INSTANCE = new ObservatoryCamera();

	private static final double PIVOT_Y = RenderObservatory.PIVOT_Y;
	private static final double TIP_OFFSET_Y = 8.23116D - PIVOT_Y;
	private static final double TIP_OFFSET_Z = 2.24976D;
	private static final double TIP_LENGTH = Math.sqrt(TIP_OFFSET_Y * TIP_OFFSET_Y + TIP_OFFSET_Z * TIP_OFFSET_Z);
	private static final double CAMERA_PUSH = 0.3D;
	private static final float TRACK_BLEND_TICKS = 6F;
	private static final EnumSet<ElementType> HIDDEN_HUD = EnumSet.of(ElementType.CHAT, ElementType.HOTBAR, ElementType.TEXT, ElementType.HEALTH, ElementType.ARMOR, ElementType.FOOD, ElementType.AIR, ElementType.EXPERIENCE, ElementType.JUMPBAR, ElementType.HEALTHMOUNT, ElementType.CROSSHAIRS);

	private static final Field FOV_MODIFIER_HAND = findFovField("fovModifierHand", "field_78507_R");
	private static final Field FOV_MODIFIER_HAND_PREV = findFovField("fovModifierHandPrev", "field_78506_S");

	private static TileEntityObservatory telescope;
	private static TelescopeCamera camera;
	private static boolean active;
	private static int savedThirdPersonView;
	private static String lockedId;
	private static float trackingWeight;
	private static float prevTrackingWeight;
	private static float lockedAzimuth;
	private static float lockedElevation;
	private static boolean hasLockedAngles;
	private static float viewAzimuth;
	private static float viewElevation;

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
		lockedId = null;
		trackingWeight = 0F;
		prevTrackingWeight = 0F;
		hasLockedAngles = false;
		mc.renderViewEntity = camera;
		updateCamera(0F);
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
		lockedId = null;
		trackingWeight = 0F;
		prevTrackingWeight = 0F;
		hasLockedAngles = false;
		applyFov(1F);
	}

	public static void setLockedTarget(String id) {
		lockedId = id;
	}

	public static void clearLockedTarget() {
		lockedId = null;
	}

	public static float getViewAzimuth() {
		return viewAzimuth;
	}

	public static float getViewElevation() {
		return viewElevation;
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

		float weight = MathHelper.clamp_float(prevTrackingWeight + (trackingWeight - prevTrackingWeight) * partialTicks, 0F, 1F);
		if(weight > 0F) {
			if(lockedId != null && telescope.tracking) {
				SkyTarget target = SkyTargets.find(SkyTargets.get(mc.theWorld, partialTicks), lockedId);
				if(target != null) {
					lockedAzimuth = target.getAzimuth(facing);
					lockedElevation = MathHelper.clamp_float(target.getElevation(), 0F, 90F);
					hasLockedAngles = true;
				}
			}
			if(hasLockedAngles) {
				float delta = MathHelper.wrapAngleTo180_float(lockedAzimuth - azimuth);
				azimuth += delta * weight;
				elevation += (lockedElevation - elevation) * weight;
			}
		}
		azimuth %= 360F;
		if(azimuth < 0F) azimuth += 360F;
		elevation = MathHelper.clamp_float(elevation, 0F, 90F);
		viewAzimuth = azimuth;
		viewElevation = elevation;

		double azimuthRad = Math.toRadians(azimuth);
		double pitchRad = Math.toRadians((90D - elevation) - RenderObservatory.TUBE_PITCH_OFFSET);
		double facingRad = Math.toRadians(facing);

		// baked lens tip relative to the pivot, rotated back to vertical and then pitched towards +Z
		double y = TIP_OFFSET_Y * Math.cos(pitchRad) - TIP_OFFSET_Z * Math.sin(pitchRad);
		double z = TIP_OFFSET_Y * Math.sin(pitchRad) + TIP_OFFSET_Z * Math.cos(pitchRad);
		double x = -z * Math.sin(azimuthRad);
		z = z * Math.cos(azimuthRad);

		// same facing rotation as RenderObservatory
		double facingCos = Math.cos(facingRad);
		double facingSin = Math.sin(facingRad);
		double localX = x * facingCos + z * facingSin;
		double localZ = -x * facingSin + z * facingCos;

		double dirX = localX / TIP_LENGTH;
		double dirY = y / TIP_LENGTH;
		double dirZ = localZ / TIP_LENGTH;

		double posX = telescope.xCoord + 0.5D + localX + dirX * CAMERA_PUSH;
		double posY = telescope.yCoord + PIVOT_Y + y + dirY * CAMERA_PUSH;
		double posZ = telescope.zCoord + 0.5D + localZ + dirZ * CAMERA_PUSH;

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
		prevTrackingWeight = trackingWeight;
		boolean locked = lockedId != null && telescope != null && telescope.tracking;
		float step = 1F / TRACK_BLEND_TICKS;
		if(locked) trackingWeight = Math.min(1F, trackingWeight + step);
		else trackingWeight = Math.max(0F, trackingWeight - step);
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
