package com.hbm.render.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.dim.trait.CBT_Atmosphere;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

@SideOnly(Side.CLIENT)
public class MunFootprints {

	public static final MunFootprints INSTANCE = new MunFootprints();

	private static final int MAX_PRINTS = 1024;
	private static final long LIFETIME_MS = 300_000L;
	private static final long FADE_MS = 30_000L;
	private static final float DARKEN = 0.55F;
	private static final double PRINT_SIZE = 0.25D;
	private static final double SIDE_OFFSET = 0.15D;
	private static final double MAX_DISTANCE_SQ = 64D * 64D;

	private final List<Print> prints = new ArrayList<Print>();
	private final Map<Integer, Tracker> trackers = new HashMap<Integer, Tracker>();

	private World lastWorld;
	private int lastLocalStep = -1;
	private Tracker localTracker;

	private MunFootprints() { }

	@SubscribeEvent
	public void clientTick(TickEvent.ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;

		Minecraft mc = Minecraft.getMinecraft();
		World world = mc.theWorld;

		if(world == null || mc.thePlayer == null) {
			reset();
			return;
		}

		if(world != lastWorld) {
			prints.clear();
			trackers.clear();
			lastWorld = world;
			lastLocalStep = -1;
			localTracker = new Tracker(mc.thePlayer.posX, mc.thePlayer.posZ);
			localTracker.grounded = mc.thePlayer.onGround;
		}

		if(!isMun(world)) return;

		CBT_Atmosphere atmosphere = CelestialState.getTrait(world, CelestialRegistry.getBody(world), CBT_Atmosphere.class);
		if(atmosphere != null && atmosphere.getPressure() > 0.2D) {
			prints.clear();
			return;
		}

		long now = System.currentTimeMillis();
		for(Iterator<Print> it = prints.iterator(); it.hasNext();) {
			if(now - it.next().placedAt >= LIFETIME_MS) it.remove();
		}

		updateLocalPlayer(mc.thePlayer, world);
		updateOtherPlayers(world);
	}

	private void updateLocalPlayer(EntityPlayer player, World world) {
		int step = (int) Math.floor(player.distanceWalkedOnStepModified);
		boolean stepDue = false;

		if(lastLocalStep < 0 || step < lastLocalStep) {
			lastLocalStep = step;
		} else if(step > lastLocalStep) {
			lastLocalStep = step;

			double dx = player.posX - localTracker.lastX;
			double dz = player.posZ - localTracker.lastZ;
			boolean moving = dx * dx + dz * dz > 1.0E-4D;

			stepDue = !(player.isSneaking() && !moving);
		}

		updatePlayer(player, world, localTracker, player.onGround, stepDue);
	}

	private void updatePlayer(EntityPlayer player, World world, Tracker tracker, boolean grounded, boolean stepDue) {
		double dx = player.posX - tracker.lastX;
		double dz = player.posZ - tracker.lastZ;
		tracker.lastX = player.posX;
		tracker.lastZ = player.posZ;

		boolean wasGrounded = tracker.grounded;
		tracker.grounded = grounded;

		boolean flying = player.capabilities.isFlying;
		boolean riding = player.ridingEntity != null;
		boolean stepPlaced = false;

		if(stepDue && grounded && !flying && !riding) {
			stepPlaced = addPrint(player, world, dx, dz, tracker.leftFoot);
			if(stepPlaced) tracker.leftFoot = !tracker.leftFoot;
		}

		if(!stepPlaced && !wasGrounded && grounded && !flying && !riding) {
			addPrint(player, world, dx, dz, true);
			addPrint(player, world, dx, dz, false);
		}
	}

	private void updateOtherPlayers(World world) {
		for(Object o : world.playerEntities) {
			if(!(o instanceof EntityOtherPlayerMP)) continue;

			EntityOtherPlayerMP player = (EntityOtherPlayerMP) o;
			Tracker tracker = trackers.get(player.getEntityId());

			if(tracker == null) {
				tracker = new Tracker(player.posX, player.posZ);
				tracker.grounded = isGrounded(world, player);
				trackers.put(player.getEntityId(), tracker);
				continue;
			}

			boolean grounded = isGrounded(world, player);
			boolean flying = player.capabilities.isFlying;
			boolean riding = player.ridingEntity != null;
			boolean stepDue = false;

			if(grounded && !flying && !riding) {
				double dx = player.posX - tracker.lastX;
				double dz = player.posZ - tracker.lastZ;
				tracker.distance += Math.sqrt(dx * dx + dz * dz) * 0.6D;
				if(tracker.distance >= 1D) {
					tracker.distance -= Math.floor(tracker.distance);
					stepDue = true;
				}
			}

			updatePlayer(player, world, tracker, grounded, stepDue);
		}

		for(Iterator<Integer> it = trackers.keySet().iterator(); it.hasNext();) {
			if(!(world.getEntityByID(it.next()) instanceof EntityOtherPlayerMP)) it.remove();
		}
	}

	private boolean addPrint(EntityPlayer player, World world, double dx, double dz, boolean leftFoot) {
		int y = MathHelper.floor_double(player.boundingBox.minY - 0.01D);

		double directionLength = Math.sqrt(dx * dx + dz * dz);
		double forwardX;
		double forwardZ;
		if(directionLength > 1.0E-4D) {
			forwardX = dx / directionLength;
			forwardZ = dz / directionLength;
		} else {
			double yaw = Math.toRadians(player.rotationYaw);
			forwardX = -Math.sin(yaw);
			forwardZ = Math.cos(yaw);
		}

		double sideUnitX = -forwardZ;
		double sideUnitZ = forwardX;
		double sign = leftFoot ? 1D : -1D;
		double centerX = player.posX + sideUnitX * SIDE_OFFSET * sign;
		double centerZ = player.posZ + sideUnitZ * SIDE_OFFSET * sign;
		double half = PRINT_SIZE * 0.5D;

		List<double[]> square = new ArrayList<double[]>(4);
		square.add(new double[] { centerX + forwardX * half + sideUnitX * half, centerZ + forwardZ * half + sideUnitZ * half });
		square.add(new double[] { centerX + forwardX * half - sideUnitX * half, centerZ + forwardZ * half - sideUnitZ * half });
		square.add(new double[] { centerX - forwardX * half - sideUnitX * half, centerZ - forwardZ * half - sideUnitZ * half });
		square.add(new double[] { centerX - forwardX * half + sideUnitX * half, centerZ - forwardZ * half + sideUnitZ * half });

		double extent = half * (Math.abs(forwardX) + Math.abs(forwardZ));
		double minX = centerX - extent;
		double maxX = centerX + extent;
		double minZ = centerZ - extent;
		double maxZ = centerZ + extent;

		List<Piece> pieces = new ArrayList<Piece>();
		int minCellX = MathHelper.floor_double(minX);
		int maxCellX = MathHelper.floor_double(maxX);
		int minCellZ = MathHelper.floor_double(minZ);
		int maxCellZ = MathHelper.floor_double(maxZ);
		double yPos = y + ModBlocks.moon_turf.getBlockBoundsMaxY() + 0.005D;

		for(int cx = minCellX; cx <= maxCellX; cx++) {
			for(int cz = minCellZ; cz <= maxCellZ; cz++) {
				Block block = world.getBlock(cx, y, cz);
				if(block != ModBlocks.moon_turf) continue;

				int meta = world.getBlockMetadata(cx, y, cz);
				if(world.getBlock(cx, y + 1, cz).isOpaqueCube()) continue;

				List<double[]> polygon = clipToRect(square, cx, cx + 1D, cz, cz + 1D);
				if(polygon.size() < 3) continue;

				pieces.add(new Piece(cx, cz, meta, block.colorMultiplier(world, cx, y, cz), polygon));
			}
		}

		if(pieces.isEmpty()) return false;

		if(prints.size() >= MAX_PRINTS) prints.remove(0);
		prints.add(new Print(centerX, centerZ, y, yPos, pieces));
		return true;
	}

	private static boolean isGrounded(World world, EntityPlayer player) {
		double feetY = player.boundingBox.minY;
		int x = MathHelper.floor_double(player.posX);
		int z = MathHelper.floor_double(player.posZ);
		int y = MathHelper.floor_double(feetY - 0.05D);

		Block block = world.getBlock(x, y, z);
		if(!block.isOpaqueCube()) return false;

		double top = y + block.getBlockBoundsMaxY();
		return top >= feetY - 0.05D && top <= feetY + 0.05D;
	}

	private static List<double[]> clipToRect(List<double[]> polygon, double minX, double maxX, double minZ, double maxZ) {
		List<double[]> result = clipEdge(polygon, 0, minX, true);
		result = clipEdge(result, 0, maxX, false);
		result = clipEdge(result, 1, minZ, true);
		result = clipEdge(result, 1, maxZ, false);
		return result;
	}

	private static List<double[]> clipEdge(List<double[]> polygon, int axis, double value, boolean keepGreater) {
		List<double[]> result = new ArrayList<double[]>(polygon.size() + 1);
		if(polygon.isEmpty()) return result;

		double[] previous = polygon.get(polygon.size() - 1);
		boolean previousInside = keepGreater ? previous[axis] >= value : previous[axis] <= value;

		for(int i = 0; i < polygon.size(); i++) {
			double[] current = polygon.get(i);
			boolean currentInside = keepGreater ? current[axis] >= value : current[axis] <= value;

			if(currentInside != previousInside) {
				double delta = current[axis] - previous[axis];
				double t = delta == 0D ? 0D : (value - previous[axis]) / delta;
				result.add(new double[] { previous[0] + (current[0] - previous[0]) * t, previous[1] + (current[1] - previous[1]) * t });
			}

			if(currentInside) result.add(current);

			previous = current;
			previousInside = currentInside;
		}

		return result;
	}

	@SubscribeEvent
	public void onRenderWorldLast(RenderWorldLastEvent event) {
		Minecraft mc = Minecraft.getMinecraft();
		World world = mc.theWorld;

		if(world == null || mc.thePlayer == null || prints.isEmpty()) return;
		if(world != lastWorld) return;

		EntityPlayer player = mc.thePlayer;
		float interp = event.partialTicks;
		double dx = player.prevPosX + (player.posX - player.prevPosX) * interp;
		double dy = player.prevPosY + (player.posY - player.prevPosY) * interp;
		double dz = player.prevPosZ + (player.posZ - player.prevPosZ) * interp;
		long now = System.currentTimeMillis();

		mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);

		GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_POLYGON_BIT);
		GL11.glPushMatrix();

		mc.entityRenderer.enableLightmap(interp);
		GL11.glTranslated(-dx, -dy, -dz);

		GL11.glEnable(GL11.GL_TEXTURE_2D);
		GL11.glEnable(GL11.GL_BLEND);
		OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
		GL11.glDepthMask(false);
		GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
		GL11.glPolygonOffset(-1F, -1F);
		GL11.glDisable(GL11.GL_CULL_FACE);
		GL11.glDisable(GL11.GL_LIGHTING);

		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawingQuads();
		for(Print print : prints) {
			renderPrint(tessellator, world, print, now, dx, dy, dz);
		}
		tessellator.draw();

		GL11.glPopMatrix();
		GL11.glPopAttrib();
		mc.entityRenderer.disableLightmap(interp);
	}

	private void renderPrint(Tessellator tessellator, World world, Print print, long now, double cameraX, double cameraY, double cameraZ) {
		double dx = print.centerX - cameraX;
		double dy = print.yPos - cameraY;
		double dz = print.centerZ - cameraZ;
		if(dx * dx + dy * dy + dz * dz > MAX_DISTANCE_SQ) return;

		float alpha = getAlpha(print, now);
		if(alpha <= 0F) return;

		for(Piece piece : print.pieces) {
			if(world.getBlock(piece.cx, print.y, piece.cz) != ModBlocks.moon_turf) continue;

			IIcon icon = ModBlocks.moon_turf.getIcon(1, piece.meta);

			int tint = piece.tint;
			float red = ((tint >> 16) & 0xFF) / 255F * DARKEN;
			float green = ((tint >> 8) & 0xFF) / 255F * DARKEN;
			float blue = (tint & 0xFF) / 255F * DARKEN;

			tessellator.setBrightness(world.getLightBrightnessForSkyBlocks(piece.cx, print.y + 1, piece.cz, 0));
			tessellator.setColorRGBA_F(red, green, blue, alpha);

			List<double[]> polygon = piece.polygon;
			double[] first = polygon.get(0);

			for(int i = 1; i < polygon.size() - 1; i++) {
				double[] second = polygon.get(i);
				double[] third = polygon.get(i + 1);
				addVertex(tessellator, print, piece, first, icon);
				addVertex(tessellator, print, piece, second, icon);
				addVertex(tessellator, print, piece, third, icon);
				addVertex(tessellator, print, piece, third, icon);
			}
		}
	}

	private static void addVertex(Tessellator tessellator, Print print, Piece piece, double[] vertex, IIcon icon) {
		tessellator.addVertexWithUV(vertex[0], print.yPos, vertex[1],
				icon.getInterpolatedU((vertex[0] - piece.cx) * 16D),
				icon.getInterpolatedV((vertex[1] - piece.cz) * 16D));
	}

	private static float getAlpha(Print print, long now) {
		long age = now - print.placedAt;
		long fadeStart = LIFETIME_MS - FADE_MS;
		if(age <= fadeStart) return 1F;
		return MathHelper.clamp_float(1F - (float) (age - fadeStart) / (float) FADE_MS, 0F, 1F);
	}

	private static boolean isMun(World world) {
		CelestialBody body = CelestialRegistry.getBody(world);
		return body != null && "mun".equals(body.id);
	}

	private void reset() {
		prints.clear();
		trackers.clear();
		lastWorld = null;
	}

	private static class Print {

		private final double centerX;
		private final double centerZ;
		private final int y;
		private final double yPos;
		private final List<Piece> pieces;
		private final long placedAt;

		private Print(double centerX, double centerZ, int y, double yPos, List<Piece> pieces) {
			this.centerX = centerX;
			this.centerZ = centerZ;
			this.y = y;
			this.yPos = yPos;
			this.pieces = pieces;
			this.placedAt = System.currentTimeMillis();
		}
	}

	private static class Piece {

		private final int cx;
		private final int cz;
		private final int meta;
		private final int tint;
		private final List<double[]> polygon;

		private Piece(int cx, int cz, int meta, int tint, List<double[]> polygon) {
			this.cx = cx;
			this.cz = cz;
			this.meta = meta;
			this.tint = tint;
			this.polygon = polygon;
		}
	}

	private static class Tracker {

		private double lastX;
		private double lastZ;
		private double distance;
		private boolean leftFoot;
		private boolean grounded;

		private Tracker(double lastX, double lastZ) {
			this.lastX = lastX;
			this.lastZ = lastZ;
		}
	}
}
