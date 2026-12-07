package com.hbm.dim.orbit;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.hbm.main.MainRegistry;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.util.MathHelper;
import net.minecraft.world.Teleporter;
import net.minecraft.world.WorldServer;

public class OrbitTeleporter extends Teleporter {

	private final WorldServer sourceServer;
	private final WorldServer targetServer;

	private double x;
	private double y;
	private double z;

	private boolean grounded; // Should we be placed directly on the first ground block below?

	private Entity entity;

	public OrbitTeleporter(WorldServer sourceServer, WorldServer targetServer, Entity entity, double x, double y, double z, boolean grounded) {
		super(targetServer);
		this.sourceServer = sourceServer;
		this.targetServer = targetServer;
		this.entity = entity;
		this.x = x;
		this.y = y;
		this.z = z;
		this.grounded = grounded;
	}

	@Override
	public void placeInPortal(Entity entity, double ox, double oy, double oz, float yaw) {
		int ix = (int)x;
		int iy = (int)y;
		int iz = (int)z;

		if(grounded) {
			for(int i = targetServer.getHeight(); i > 0; i--) {
				if(targetServer.getBlock(ix, i, iz) != Blocks.air) {
					y = i + 5;
					break;
				}
			}
		} else {
			targetServer.getBlock(ix, MathHelper.clamp_int(iy, 1, 255), iz); // dummy load to maybe gen chunk
		}

		entity.setPosition(x, y, z);
	}

	private void runTeleport() {
		MinecraftServer mcServer = MinecraftServer.getServer();
		ServerConfigurationManager manager = mcServer.getConfigurationManager();

		// If this entity got teleported with a player rider, switch to the rider!
		if(entity.riddenByEntity instanceof EntityPlayerMP) {
			entity = entity.riddenByEntity;
		}

		// Store these since they change after transfer
		int fromDimension = entity.dimension;

		entity.posX = x;
		entity.posZ = z;

		if(entity instanceof EntityPlayerMP) {
			EntityPlayerMP playerMP = (EntityPlayerMP) entity;

			manager.transferPlayerToDimension(playerMP, targetServer.provider.dimensionId, this);
		} else {
			entity.worldObj.removeEntity(entity);
			entity.isDead = false;

			manager.transferEntityToWorld(entity, fromDimension, sourceServer, targetServer, this);

			Entity newEntity = EntityList.createEntityByName(EntityList.getEntityString(entity), targetServer);
			if(newEntity != null) {
				newEntity.copyDataFrom(entity, true);
				newEntity.posX = x;
				newEntity.posZ = z;
				targetServer.spawnEntityInWorld(newEntity);
				newEntity.dimension = targetServer.provider.dimensionId;
			}

			entity.isDead = true;
			sourceServer.resetUpdateEntityTick();
			targetServer.resetUpdateEntityTick();
		}
	}

	public static void runQueuedTeleport() {
		int count = queue.size();
		for(int i = 0; i < count; i++) {
			OrbitTeleporter teleporter = queue.poll();
			if(teleporter == null) break;
			if(teleporter.entity.isDead) continue;
			if(teleporter.entity.worldObj != teleporter.sourceServer) continue;

			try {
				teleporter.runTeleport();
			} catch(Exception ex) {
				MainRegistry.logger.error("Failed to run queued orbit teleport", ex);
			}
		}
	}

	// Drained on the Server thread, where no world is ticking, so entities are never moved between two ticking worlds.
	private static Queue<OrbitTeleporter> queue = new ConcurrentLinkedQueue<OrbitTeleporter>();

	public static void teleport(Entity entity, int dim, double x, double y, double z, boolean grounded) {
		if(entity.dimension == dim) return; // ignore if we're teleporting to the same place

		MinecraftServer mcServer = MinecraftServer.getServer();
		Side sidex = FMLCommonHandler.instance().getEffectiveSide();
		if(sidex == Side.SERVER) {
			WorldServer sourceServer = mcServer.worldServerForDimension(entity.dimension);
			WorldServer targetServer = mcServer.worldServerForDimension(dim);

			queue.add(new OrbitTeleporter(sourceServer, targetServer, entity, x, y, z, grounded));
		}
	}

}
