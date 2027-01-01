package com.hbm.particle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.hbm.dim.SkyFrameState;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.entity.missile.EntityMissileAntiBallistic;
import com.hbm.entity.missile.EntityMissileBaseNT;
import com.hbm.entity.missile.EntityMissileCustom;
import com.hbm.entity.missile.EntityRocketApollo;
import com.hbm.entity.missile.EntityRocketBase;
import com.hbm.entity.missile.EntityRocketLambda;
import com.hbm.entity.missile.EntityRocketSoyuz;
import com.hbm.items.weapon.ItemCustomMissilePart.FuelType;
import com.hbm.lib.RefStrings;
import com.hbm.main.ModEventHandlerRenderer;
import com.hbm.render.entity.effect.RenderTorex;
import com.hbm.render.loader.HFRWavefrontObjectVBO;
import com.hbm.render.tileentity.RenderArcFurnace;
import com.hbm.render.world.sky.SkyTargets;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.DataWatcher;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/**
 * Engine flares of rockets and, COMPAT(DistantHorizons), their models, trails and flares past the vanilla render distance.
 * DH calls collectFar and renderFar at the end of the frame, captures the quads and draws them over its LODs. The models
 * it captures once per getModelKey from the entity renderers and then draws by itself from getModelState and getModelLight.
 */
@SideOnly(Side.CLIENT)
public class FarRocketEffects {

	private static final ResourceLocation smoke = new ResourceLocation(RefStrings.MODID + ":textures/particle/particle_base.png");
	private static final ResourceLocation flare = new ResourceLocation(RefStrings.MODID + ":textures/particle/flare_soft.png");

	private static final int MAX_PARTICLES = 8000;
	// smallest half-size per block of distance, 0.001 is about 0.8 pixels at 1080p
	static final double MIN_PARTICLE_SIZE = 0.0011D;
	private static final double MIN_FLARE_SIZE = 0.005D;
	private static final double FADE_DISTANCE = 4000D;
	// blocks of air at 1 atm past the vanilla range that tint a model by 63% with the fog colour
	private static final double HAZE_DISTANCE = 450D;

	private static final List<EntityFX> particles = new ArrayList<EntityFX>();
	private static final List<Entity> rockets = new ArrayList<Entity>();

	/** Whether DH draws the rocket or particle at this camera-relative point, so the vanilla pass must not. */
	public static boolean isDrawnByDh(double dx, double dy, double dz) {
		return RenderTorex.dhFarPass && RenderTorex.isFar(dx, dy, dz);
	}

	/** Hands the particle to the vanilla effect renderer or, when it is too far for it, keeps it for DH. */
	public static <T extends EntityFX & IFarParticle> void addEffect(T fx) {

		if(!isDrawnByDh(fx.posX - RenderManager.renderPosX, fx.posY - RenderManager.renderPosY, fx.posZ - RenderManager.renderPosZ)) {
			Minecraft.getMinecraft().effectRenderer.addEffect(fx);
			return;
		}

		// flames are spawned densely enough for half of them to do
		if(fx instanceof ParticleRocketFlame && fx.worldObj.rand.nextBoolean()) return;
		if(particles.size() >= MAX_PARTICLES) return;

		fx.noClip = true;
		particles.add(fx);
	}

	/** Client tick; also drops the particles of a world that was left. */
	public static void update(World world) {
		particles.removeIf(fx -> {
			if(fx.worldObj != world) return true;
			fx.onUpdate();
			return fx.isDead;
		});
	}

	/** Called by DH: finds the far rockets of this frame, returns whether renderFar has anything to draw. */
	public static boolean collectFar(double camX, double camY, double camZ) {

		rockets.clear();
		for(Object o : Minecraft.getMinecraft().theWorld.loadedEntityList) {
			if(!(o instanceof EntityMissileBaseNT || o instanceof EntityMissileAntiBallistic || o instanceof EntityRocketBase)) continue;
			Entity rocket = (Entity) o;
			if(rocket.ticksExisted >= 2 && isDrawnByDh(rocket.posX - camX, rocket.posY - camY, rocket.posZ - camZ)) rockets.add(rocket);
		}

		return !rockets.isEmpty() || !particles.isEmpty();
	}

	/** Called by DH between collectFar and renderFar. */
	public static List<Entity> getFarRockets() {
		return rockets;
	}

	/** Called by DH: rockets with equal keys look the same apart from their position and the heading and tilt of getModelState. */
	public static Object getModelKey(Entity rocket) {

		Class<?> type = rocket.getClass();
		DataWatcher data = rocket.getDataWatcher();
		if(rocket instanceof EntityRocketSoyuz) return Arrays.asList(type, data.getWatchableObjectInt(8));
		if(rocket instanceof EntityRocketApollo) return Arrays.asList(type, ((EntityRocketApollo) rocket).getPadRotation());
		if(rocket instanceof EntityMissileCustom) return Arrays.asList(type, data.getWatchableObjectInt(9), data.getWatchableObjectInt(10), data.getWatchableObjectInt(11), data.getWatchableObjectInt(12));
		if(rocket instanceof EntityMissileBaseNT) return Arrays.asList(type, data.getWatchableObjectByte(3));
		return type;
	}

	/**
	 * Called by DH: camera-relative x, y, z, heading, tilt, opacity, scale, share of the fog colour. The upright model is turned by tilt degrees around
	 * the z axis, which itself is turned by heading degrees around y.
	 */
	public static float[] getModelState(Entity rocket, double camX, double camY, double camZ, float interp) {

		double x = rocket.lastTickPosX + (rocket.posX - rocket.lastTickPosX) * interp - camX;
		double y = rocket.lastTickPosY + (rocket.posY - rocket.lastTickPosY) * interp - camY;
		double z = rocket.lastTickPosZ + (rocket.posZ - rocket.lastTickPosZ) * interp - camZ;
		float pitch = rocket.prevRotationPitch + (rocket.rotationPitch - rocket.prevRotationPitch) * interp;
		double distance = Math.sqrt(x * x + y * y + z * z);
		float opacity = (float) Math.exp(-distance / FADE_DISTANCE) * fogVisibility(x, y, z);
		CBT_Atmosphere atmosphere = SkyFrameState.get(rocket.worldObj, interp).getAtmosphere();
		double pressure = atmosphere != null ? Math.min(atmosphere.getPressure(), 2D) : 0D;
		// starts at the vanilla range, or the model would change colour where DH takes over
		double hazePath = Math.max(distance - Minecraft.getMinecraft().gameSettings.renderDistanceChunks * 16D, 0D);
		float haze = 1F - (float) Math.exp(-hazePath * pressure / HAZE_DISTANCE);
		float scale = (float) farScale(distance);

		if(rocket instanceof EntityRocketBase) return new float[] { (float) x, (float) y, (float) z, 0F, -pitch, opacity * ((EntityRocketBase) rocket).getFade(), scale, haze };

		float yaw = rocket.prevRotationYaw + (rocket.rotationYaw - rocket.prevRotationYaw) * interp;
		return new float[] { (float) x, (float) y, (float) z, yaw - 90F, pitch, opacity, scale, haze };
	}

	/** What the fog of thick air, weather and soot leaves visible of something at this camera-relative point. */
	static float fogVisibility(double x, double y, double z) {
		return (float) Math.exp(-Math.sqrt(x * x + y * y + z * z) * ModEventHandlerRenderer.farFogDensity);
	}

	/** At true size a rocket stays too prominent over the LODs, so it shrinks faster than perspective: to a half at twice the vanilla range. */
	private static double farScale(double distance) {
		return Math.min(1D, RenderTorex.farDistance() / distance);
	}

	/** How much the rocket at this world position is shrunk, its exhaust has to start from the shrunken engines. */
	public static double getExhaustScale(double posX, double posY, double posZ) {

		double x = posX - RenderManager.renderPosX;
		double y = posY - RenderManager.renderPosY;
		double z = posZ - RenderManager.renderPosZ;
		return isDrawnByDh(x, y, z) ? farScale(Math.sqrt(x * x + y * y + z * z)) : 1D;
	}

	/** Called by DH: direction to the sun, how much of the light comes from it (0 at night), total brightness, fog colour. */
	public static float[] getModelLight(float interp) {

		World world = Minecraft.getMinecraft().theWorld;
		double[] sun = SkyTargets.getStarDirection(world, interp);
		return new float[] { (float) sun[0], (float) sun[1], (float) sun[2], MathHelper.clamp_float((float) sun[1] * 5F + 0.5F, 0F, 1F), 0.05F + 0.95F * world.getSunBrightness(interp),
				ModEventHandlerRenderer.lastFogRed, ModEventHandlerRenderer.lastFogGreen, ModEventHandlerRenderer.lastFogBlue };
	}

	/** Called by DH, which restores the GL state afterwards. Vertices are relative to the camera. */
	public static void renderFar(double camX, double camY, double camZ, float interp) {

		TextureManager textures = Minecraft.getMinecraft().getTextureManager();
		Tessellator tess = Tessellator.instance;

		GL11.glDisable(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glDepthMask(false);
		RenderHelper.disableStandardItemLighting();

		OpenGlHelper.glBlendFunc(770, 771, 1, 0);
		textures.bindTexture(smoke);
		tess.startDrawingQuads();
		float smokeLight = 0.15F + 0.65F * Minecraft.getMinecraft().theWorld.getSunBrightness(interp);
		for(EntityFX fx : particles) ((IFarParticle) fx).renderFar(tess, camX, camY, camZ, interp, smokeLight);
		tess.draw();

		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		textures.bindTexture(flare);
		tess.startDrawingQuads();
		for(Entity rocket : rockets) tessellateFarFlare(tess, rocket, camX, camY, camZ, interp);
		tess.draw();

		// or they would keep a world that was left in memory
		rockets.clear();
	}

	private static void tessellateFarFlare(Tessellator tess, Entity rocket, double camX, double camY, double camZ, float interp) {

		double x = rocket.lastTickPosX + (rocket.posX - rocket.lastTickPosX) * interp - camX;
		double y = rocket.lastTickPosY + (rocket.posY - rocket.lastTickPosY) * interp - camY;
		double z = rocket.lastTickPosZ + (rocket.posZ - rocket.lastTickPosZ) * interp - camZ;

		if(rocket instanceof EntityRocketBase) {
			float fade = ((EntityRocketBase) rocket).getFade();
			// shrinks with distance to orbit
			double scale = flareScale(rocket, interp) * (0.3D + 0.7D * fade);
			tessellateFlare(tess, x, y, z, 7D * scale, MIN_FLARE_SIZE * scale, isBalefire(rocket), fade * fogVisibility(x, y, z));
		} else {
			double scale = flareScale(rocket, interp);
			tessellateFlare(tess, x, y, z, missileFlareSize(rocket) * scale, MIN_FLARE_SIZE * 0.7D * scale, isBalefire(rocket), fogVisibility(x, y, z));
		}
	}

	/** Flare of a missile in the vanilla pass, x/y/z as in Render.doRender. */
	public static void renderMissileFlare(Entity missile, double x, double y, double z, float interp) {

		// half a block towards the player so it doesn't clip into the model
		double toPlayer = 0.5D / Math.max(0.5D, Math.sqrt(x * x + y * y + z * z));
		GL11.glPushMatrix();
		GL11.glTranslated(x - x * toPlayer, y - y * toPlayer, z - z * toPlayer);
		renderFlare(missile, interp, missileFlareSize(missile), isBalefire(missile), 1F);
		GL11.glPopMatrix();
	}

	/** Soft glow of a burning engine at the GL origin in the vanilla pass, size is its radius in blocks. */
	public static void renderFlare(Entity rocket, float interp, double size, boolean balefire, float alpha) {

		// COMPAT(DistantHorizons): DH is capturing the model
		if(rocket.ticksExisted < 2 || HFRWavefrontObjectVBO.renderThroughTessellator) return;
		RenderArcFurnace.fullbright(true);
		boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
		GL11.glDisable(GL11.GL_FOG);
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
		GL11.glDisable(GL11.GL_ALPHA_TEST);
		GL11.glDepthMask(false);
		RenderHelper.disableStandardItemLighting();

		Minecraft.getMinecraft().getTextureManager().bindTexture(flare);
		Tessellator tess = Tessellator.instance;
		tess.startDrawingQuads();
		tessellateFlare(tess, 0D, 0D, 0D, size * flareScale(rocket, interp), 0D, balefire, alpha);
		tess.draw();

		RenderHelper.enableStandardItemLighting();
		GL11.glDepthMask(true);
		GL11.glEnable(GL11.GL_ALPHA_TEST);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GL11.glDisable(GL11.GL_BLEND);
		if(fog) GL11.glEnable(GL11.GL_FOG);
		RenderArcFurnace.fullbright(false);
		GL11.glEnable(GL11.GL_CULL_FACE); // fullbright turns it off
	}

	/** White-hot core fading into a coloured halo. */
	private static void tessellateFlare(Tessellator tess, double x, double y, double z, double size, double minSize, boolean balefire, float alpha) {

		if(balefire) tess.setColorRGBA_F(0.35F, 1F, 0.4F, alpha);
		else tess.setColorRGBA_F(1F, 0.72F, 0.3F, alpha);
		tessellate(tess, x, y, z, size, minSize);

		tess.setColorRGBA_F(1F, 1F, 1F, alpha);
		tessellate(tess, x, y, z, size * 0.6D, minSize * 0.6D);
	}

	/** Grows after the ignition and flickers. */
	private static double flareScale(Entity rocket, float interp) {
		return Math.min(1D, (rocket.ticksExisted + interp - 2D) * 0.1D) * (0.9D + rocket.worldObj.rand.nextDouble() * 0.2D);
	}

	private static double missileFlareSize(Entity missile) {
		return missile instanceof EntityMissileBaseNT ? 5D * ((EntityMissileBaseNT) missile).getContrailScale() : 2.5D;
	}

	private static boolean isBalefire(Entity rocket) {
		return rocket instanceof EntityRocketLambda && ((EntityRocketLambda) rocket).balefireFlame()
				|| rocket instanceof EntityMissileCustom && ((EntityMissileCustom) rocket).getFuelType() == FuelType.BALEFIRE;
	}

	/** Camera-facing quad, shrunk like the rockets but never smaller than minSize per block of distance. */
	static void tessellate(Tessellator tess, double x, double y, double z, double size, double minSize) {

		double distance = Math.sqrt(x * x + y * y + z * z);
		double scale = Math.max(size * farScale(distance), distance * minSize);
		double rightX = ActiveRenderInfo.rotationX * scale;
		double rightZ = ActiveRenderInfo.rotationZ * scale;
		double upX = ActiveRenderInfo.rotationYZ * scale;
		double upY = ActiveRenderInfo.rotationXZ * scale;
		double upZ = ActiveRenderInfo.rotationXY * scale;

		tess.addVertexWithUV(x - rightX - upX, y - upY, z - rightZ - upZ, 1, 1);
		tess.addVertexWithUV(x - rightX + upX, y + upY, z - rightZ + upZ, 1, 0);
		tess.addVertexWithUV(x + rightX + upX, y + upY, z + rightZ + upZ, 0, 0);
		tess.addVertexWithUV(x + rightX - upX, y - upY, z + rightZ - upZ, 0, 1);
	}
}
