package com.hbm.handler;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.hbm.config.GeneralConfig;
import com.hbm.config.RadiationConfig;
import com.hbm.config.ServerConfig;
import com.hbm.config.WorldConfig;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.orbit.WorldProviderOrbit;
import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.dim.trait.CBT_Temperature;
import com.hbm.entity.mob.EntityCreeperNuclear;
import com.hbm.entity.mob.EntityCyberCrab;
import com.hbm.entity.mob.EntityDuck;
import com.hbm.entity.mob.EntityQuackos;
import com.hbm.entity.mob.glyphid.EntityGlyphid;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.extprop.HbmLivingProps.ContaminationEffect;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.handler.pollution.PollutionHandler;
import com.hbm.handler.pollution.PollutionHandler.PollutionType;
import com.hbm.handler.radiation.ChunkRadiationManager;
import com.hbm.handler.threading.PacketThreading;
import com.hbm.interfaces.IArmorModDash;
import com.hbm.items.armor.ArmorFSB;
import com.hbm.items.weapon.sedna.factory.ConfettiUtil;
import com.hbm.lib.ModDamageSource;
import com.hbm.main.MainRegistry;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.AuxParticlePacketNT;
import com.hbm.packet.toclient.ExtPropPacket;
import com.hbm.packet.toclient.PlayerInformPacket;
import com.hbm.particle.helper.FlameCreator;
import com.hbm.potion.HbmPotion;
import com.hbm.util.ArmorRegistry;
import com.hbm.util.ArmorUtil;
import com.hbm.util.ChatBuilder;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ArmorRegistry.HazardClass;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;
import com.hbm.world.biome.BiomeGenCraterBase;

import api.hbm.entity.ISuffocationImmune;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

public class EntityEffectHandler {

	public static void onUpdate(EntityLivingBase entity) {

		if(entity.ticksExisted % 20 == 0) {
			HbmLivingProps.setRadBuf(entity, HbmLivingProps.getRadEnv(entity));
			HbmLivingProps.setRadEnv(entity, 0);
		}

		if(entity instanceof EntityPlayer && entity == MainRegistry.proxy.me()) {
			EntityPlayer player = MainRegistry.proxy.me();
			if(player != null) {
				BiomeGenBase biome = player.worldObj.getBiomeGenForCoords((int) Math.floor(player.posX), (int) Math.floor(player.posZ));
				if(biome == BiomeGenCraterBase.craterBiome || biome == BiomeGenCraterBase.craterInnerBiome) {
					Random rand = player.getRNG();
					for(int i = 0; i < 3; i++) player.worldObj.spawnParticle("townaura", player.posX + rand.nextGaussian() * 3, player.posY + rand.nextGaussian() * 2, player.posZ + rand.nextGaussian() * 3, 0, 0, 0);
				}
			}
		}

		if(entity instanceof EntityPlayerMP) {
			HbmLivingProps props = HbmLivingProps.getData(entity);
			HbmPlayerProps pprps = HbmPlayerProps.getData((EntityPlayerMP) entity);

			if(pprps.shield < pprps.getEffectiveMaxShield() && entity.ticksExisted > pprps.lastDamage + 60) {
				int tsd = entity.ticksExisted - (pprps.lastDamage + 60);
				pprps.shield += Math.min(pprps.getEffectiveMaxShield() - pprps.shield, 0.005F * tsd);
			}

			if(pprps.shield > pprps.getEffectiveMaxShield())
				pprps.shield = pprps.getEffectiveMaxShield();

			PacketThreading.createSendToThreadedPacket(new ExtPropPacket(props, pprps), (EntityPlayerMP) entity);
		}

		if(!entity.worldObj.isRemote) {
			
			// Post-respawn grace: freeze body heat and oxygen so spawning into lethal cold/vacuum doesn't instakill
			int respawnGrace = HbmLivingProps.getRespawnGrace(entity);
			boolean inRespawnGrace = respawnGrace > 0;
			if(inRespawnGrace) {
				HbmLivingProps.setRespawnGrace(entity, respawnGrace - 1);
			}
			
			//only sets players on fire so mod compatibility doesnt die
			if(GeneralConfig.enable528NetherBurn && entity instanceof EntityPlayer && !entity.isImmuneToFire() && entity.worldObj.provider.isHellWorld) {
				entity.setFire(5);
			}

			BiomeGenBase biome = entity.worldObj.getBiomeGenForCoords((int) Math.floor(entity.posX), (int) Math.floor(entity.posZ));
			float radiation = 0;
			if(biome == BiomeGenCraterBase.craterOuterBiome) radiation = WorldConfig.craterBiomeOuterRad;
			if(biome == BiomeGenCraterBase.craterBiome) radiation = WorldConfig.craterBiomeRad;
			if(biome == BiomeGenCraterBase.craterInnerBiome) radiation = WorldConfig.craterBiomeInnerRad;

			if(entity.isWet()) radiation *= WorldConfig.craterBiomeWaterMult;

			if(radiation > 0) {
				ContaminationUtil.contaminate(entity, HazardType.RADIATION, ContaminationType.CREATIVE, radiation / 20F);
			}

			// Sample the ambient temperature once per second (and immediately on spawn) so the per-tick
			// body-heat balance doesn't have to redo the biome/altitude lookup every tick
			int tx = (int)Math.floor(entity.posX);
			int ty = (int)Math.floor(entity.posY);
			int tz = (int)Math.floor(entity.posZ);
			CelestialBody temperatureBody = CBT_Temperature.getBodyAt(entity.worldObj, tx, tz);
			if(temperatureBody != null) {
				if(entity.ticksExisted == 1 || entity.ticksExisted % 20 == 0) {
					HbmLivingProps.setLocalTemperature(entity, CBT_Temperature.getLocalTemperature(entity.worldObj, temperatureBody, tx, ty, tz));
				}
				// Still update the thermometer reading during grace, just don't apply heat changes
				if(!inRespawnGrace) handleEnvironmentalTemperature(entity, HbmLivingProps.getLocalTemperature(entity));
			} else {
				// No celestial body overhead: no ambient heat source, so existing body heat just decays
				if(!inRespawnGrace) handleEnvironmentalTemperature(entity, 20F);
			}

			// Atmosphere/pressure must be sampled every tick even during grace so they don't go stale after respawn
			CBT_Atmosphere atmosphere = getAtmosphereCached(entity);
			// Oxygen is neither consumed nor restored while the grace period is active
			if(!inRespawnGrace) handleOxy(entity, atmosphere);
		}

		handleContamination(entity);
		handleAnthrax(entity);
		handleContagion(entity);
		handleRadiationEffect(entity);
		handleRadiationFX(entity);
		handleTemperatureEffect(entity);
		handleDigamma(entity);
		handleLungDisease(entity);
		handleOil(entity);
		handlePollution(entity);
		handleTemperature(entity);

		handleDashing(entity);
		handlePlinking(entity);

		if(entity instanceof EntityPlayer) handleFauxLadder((EntityPlayer) entity);
	}

	private static void handleFauxLadder(EntityPlayer player) {

		HbmPlayerProps props = HbmPlayerProps.getData(player);

		if(props.isOnLadder) {
			double climbSpeed = 0.15;

			if(player.motionX < -climbSpeed) player.motionX = -climbSpeed;
			if(player.motionX > climbSpeed) player.motionX = climbSpeed;
			if(player.motionZ < -climbSpeed) player.motionZ = -climbSpeed;
			if(player.motionZ > climbSpeed) player.motionZ = climbSpeed;

			player.fallDistance = 0.0F;

			if(player.motionY < -climbSpeed) player.motionY = -climbSpeed;
			if(player.isSneaking() && player.motionY < 0.0D) player.motionY = 0.0D;
			if(player.isCollidedHorizontally) player.motionY = 0.2D;

			props.isOnLadder = false;

			if(!player.worldObj.isRemote) ArmorUtil.resetFlightTime(player);
		}
	}

	private static CBT_Atmosphere getAtmosphereCached(EntityLivingBase entity) {
		// Update non-player entities once per second
		if(entity instanceof EntityPlayerMP || entity.ticksExisted % 20 == 0) {
			CBT_Atmosphere atmosphere = ChunkAtmosphereManager.proxy.getAtmosphere(entity);
			HbmLivingProps.setAtmosphere(entity, atmosphere);
			// Sync total pressure to the client for sound muffling. Other mods' dimensions have no atmosphere
			// to sample, but everyone breathes freely there, so treat them as normal pressure instead of vacuum.
			if(isFreeAirDimension(entity.worldObj)) {
				HbmLivingProps.setPressure(entity, 1.0F);
			} else {
				HbmLivingProps.setPressure(entity, atmosphere != null ? (float) atmosphere.getPressure() : 0);
			}
			return atmosphere;
		}

		return HbmLivingProps.getAtmosphere(entity);
	}

	/** Dimensions that handleOxy treats as having free air: anything that isn't an orbit or a known celestial body. */
	private static boolean isFreeAirDimension(World world) {
		return !(world.provider instanceof WorldProviderOrbit) && CelestialRegistry.getBody(world) == null;
	}

	private static void handleOxy(EntityLivingBase entity, CBT_Atmosphere atmosphere) {
		if(entity.worldObj.isRemote) return;
		if(entity instanceof ISuffocationImmune) return;

		// Only dimensions with a known atmosphere can suffocate, anywhere else (other mods) everyone breathes freely
		if(isFreeAirDimension(entity.worldObj)) {
			if(HbmLivingProps.getOxy(entity) != 100) HbmLivingProps.setOxy(entity, 100);
			return;
		}

		if(!ArmorUtil.checkForOxy(entity, atmosphere)) {
			HbmLivingProps.setOxy(entity, HbmLivingProps.getOxy(entity) - 1);
		} else {
			HbmLivingProps.setOxy(entity, 100); // 5 seconds until vacuum damage
		}
	}

	private static void handleContamination(EntityLivingBase entity) {

		if(entity.worldObj.isRemote)
			return;

		List<ContaminationEffect> contamination = HbmLivingProps.getCont(entity);
		List<ContaminationEffect> rem = new ArrayList();

		for(ContaminationEffect con : contamination) {
			ContaminationUtil.contaminate(entity, HazardType.RADIATION, con.ignoreArmor ? ContaminationType.RAD_BYPASS : ContaminationType.CREATIVE, con.getRad());
			con.time--;
			if(con.time <= 0) rem.add(con);
		}

		contamination.removeAll(rem);
	}

	/** Ensures the entity cannot regenerate */
	private static void handleAnthrax(EntityLivingBase entity) {
		if(HbmLivingProps.hasAnthrax(entity) && entity.isEntityAlive()) {
			float lastHealth = HbmLivingProps.getAnthraxLastHealth(entity);
			float health = entity.getHealth();
			
			if(lastHealth > health || lastHealth == 0) HbmLivingProps.setAnthraxLastHealth(entity, health);
			if(lastHealth < health) entity.setHealth(lastHealth);
			
			HbmLivingProps.decrementAnthrax(entity);
		}
	}

	/** Handles entity transformation via radiation and applied potion effects */
	private static void handleRadiationEffect(EntityLivingBase entity) {

		if(entity.isDead) return;
		if(entity.worldObj.isRemote) return;
		if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode) return;
		
		World world = entity.worldObj;

		float eRad = HbmLivingProps.getRadiation(entity);

		/// TRANSFORMATIONS ///
		if(entity.getClass().equals(EntityCreeper.class) && eRad >= 200 && entity.getHealth() > 0) {

			if(world.rand.nextInt(3) == 0) {
				EntityCreeperNuclear creep = new EntityCreeperNuclear(world);
				creep.setLocationAndAngles(entity.posX, entity.posY, entity.posZ, entity.rotationYaw, entity.rotationPitch);
				world.spawnEntityInWorld(creep);
				entity.setDead();
			} else {
				entity.attackEntityFrom(ModDamageSource.radiation, 100F);
			}
			return;
		} else if(entity instanceof EntityCow && !(entity instanceof EntityMooshroom) && eRad >= 50) {
			EntityMooshroom cow = new EntityMooshroom(world);
			cow.setLocationAndAngles(entity.posX, entity.posY, entity.posZ, entity.rotationYaw, entity.rotationPitch);
			world.spawnEntityInWorld(cow);
			entity.setDead();
			return;
		} else if(entity instanceof EntityVillager && eRad >= 500) {
			EntityZombie zomb = new EntityZombie(world);
			zomb.setLocationAndAngles(entity.posX, entity.posY, entity.posZ, entity.rotationYaw, entity.rotationPitch);
			world.spawnEntityInWorld(zomb);
			entity.setDead();
			return;
		} else if(entity.getClass().equals(EntityDuck.class) && eRad >= 200) {
			EntityQuackos quacc = new EntityQuackos(world);
			quacc.setLocationAndAngles(entity.posX, entity.posY, entity.posZ, entity.rotationYaw, entity.rotationPitch);
			world.spawnEntityInWorld(quacc);
			entity.setDead();
			return;
		}

		if(eRad < 200 || ContaminationUtil.isRadImmune(entity)) return;
		if(eRad > 2500) HbmLivingProps.setRadiation(entity, 2500);

		/// EFFECTS ///
		if(eRad >= 1000) {

			entity.attackEntityFrom(ModDamageSource.radiation, 1000F);
			HbmLivingProps.setRadiation(entity, 0);

			if(entity.getHealth() > 0 && !(entity instanceof EntityPlayer)) {
				entity.setHealth(0);
				entity.onDeath(ModDamageSource.radiation);
			}

			if(entity instanceof EntityPlayer && entity.getHealth() <= 0) ((EntityPlayer) entity).triggerAchievement(MainRegistry.achRadDeath);

		} else if(eRad >= 800) {
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.confusion.id, 5 * 30, 0));
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 10 * 20, 2));
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.weakness.id, 10 * 20, 2));
			if(world.rand.nextInt(500) == 0) entity.addPotionEffect(new PotionEffect(Potion.poison.id, 3 * 20, 2));
			if(world.rand.nextInt(700) == 0) entity.addPotionEffect(new PotionEffect(Potion.wither.id, 3 * 20, 1));

		} else if(eRad >= 600) {
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.confusion.id, 5 * 30, 0));
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 10 * 20, 2));
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.weakness.id, 10 * 20, 2));
			if(world.rand.nextInt(500) == 0) entity.addPotionEffect(new PotionEffect(Potion.poison.id, 3 * 20, 1));

		} else if(eRad >= 400) {
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.confusion.id, 5 * 30, 0));
			if(world.rand.nextInt(500) == 0) entity.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 5 * 20, 0));
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.weakness.id, 5 * 20, 1));

		} else if(eRad >= 200) {
			if(world.rand.nextInt(300) == 0) entity.addPotionEffect(new PotionEffect(Potion.confusion.id, 5 * 20, 0));
			if(world.rand.nextInt(500) == 0) entity.addPotionEffect(new PotionEffect(Potion.weakness.id, 5 * 20, 0));

			if(entity instanceof EntityPlayer) ((EntityPlayer) entity).triggerAchievement(MainRegistry.achRadPoison);
		}
	}

	/** Handles contamination from the chunk, the dimension as well as particle effects related to radiation sickness */
	private static void handleRadiationFX(EntityLivingBase entity) {

		World world = entity.worldObj;

		if(!world.isRemote) {

			if(ContaminationUtil.isRadImmune(entity)) return;

			int ix = (int)MathHelper.floor_double(entity.posX);
			int iy = (int)MathHelper.floor_double(entity.posY);
			int iz = (int)MathHelper.floor_double(entity.posZ);

			float rad = ChunkRadiationManager.proxy.getRadiation(world, ix, iy, iz);

			if(world.provider.isHellWorld && RadiationConfig.hellRad > 0 && rad < RadiationConfig.hellRad)
				rad = (float) RadiationConfig.hellRad;

			if(rad > 0) ContaminationUtil.contaminate(entity, HazardType.RADIATION, ContaminationType.CREATIVE, rad / 20F);

			if(entity instanceof EntityPlayer && ((EntityPlayer)entity).capabilities.isCreativeMode) return;

			Random rand = new Random(entity.getEntityId());

			int r600 = rand.nextInt(600);
			int r1200 = rand.nextInt(1200);

			if(HbmLivingProps.getRadiation(entity) > 600) {

				if((world.getTotalWorldTime() + r600) % 600 < 20 && canVomit(entity)) {
					NBTTagCompound nbt = new NBTTagCompound();
					nbt.setString("type", "vomit");
					nbt.setString("mode", "blood");
					nbt.setInteger("count", 25);
					nbt.setInteger("entity", entity.getEntityId());
					PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(nbt, 0, 0, 0),  new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));

					if((world.getTotalWorldTime() + r600) % 600 == 1) {
						world.playSoundEffect(ix, iy, iz, "hbm:player.vomit", 1.0F, 1.0F);
						entity.addPotionEffect(new PotionEffect(Potion.hunger.id, 60, 19));
					}
				}

			} else if(HbmLivingProps.getRadiation(entity) > 200 && (world.getTotalWorldTime() + r1200) % 1200 < 20 && canVomit(entity)) {

				NBTTagCompound nbt = new NBTTagCompound();
				nbt.setString("type", "vomit");
				nbt.setString("mode", "normal");
				nbt.setInteger("count", 15);
				nbt.setInteger("entity", entity.getEntityId());
				PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(nbt, 0, 0, 0),  new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));

				if((world.getTotalWorldTime() + r1200) % 1200 == 1) {
					world.playSoundEffect(ix, iy, iz, "hbm:player.vomit", 1.0F, 1.0F);
					entity.addPotionEffect(new PotionEffect(Potion.hunger.id, 60, 19));
				}

			}

			if(HbmLivingProps.getRadiation(entity) > 900 && (world.getTotalWorldTime() + rand.nextInt(10)) % 10 == 0) {

				NBTTagCompound nbt = new NBTTagCompound();
				nbt.setString("type", "sweat");
				nbt.setInteger("count", 1);
				nbt.setInteger("block", Block.getIdFromBlock(Blocks.redstone_block));
				nbt.setInteger("entity", entity.getEntityId());
				PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(nbt, 0, 0, 0),  new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));

			}
		} else {
			float radiation = HbmLivingProps.getRadiation(entity);

			if(entity instanceof EntityPlayer && radiation > 600) {

				NBTTagCompound nbt = new NBTTagCompound();
				nbt.setString("type", "radiation");
				nbt.setInteger("count", radiation > 900 ? 4 : radiation > 800 ? 2 : 1);
				MainRegistry.proxy.effectNT(nbt);
			}
		}
	}

	private static void handleDigamma(EntityLivingBase entity) {

		if(!entity.worldObj.isRemote) {

			float digamma = HbmLivingProps.getDigamma(entity);

			if(digamma < 0.01F)
				return;

			int chance = Math.max(10 - (int)(digamma), 1);

			if(chance == 1 || entity.getRNG().nextInt(chance) == 0) {

				NBTTagCompound data = new NBTTagCompound();
				data.setString("type", "sweat");
				data.setInteger("count", 1);
				data.setInteger("block", Block.getIdFromBlock(Blocks.soul_sand));
				data.setInteger("entity", entity.getEntityId());
				PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(data, 0, 0, 0),  new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));
			}
		}
	}

	private static void handleContagion(EntityLivingBase entity) {
		if(!ServerConfig.ENABLE_MKU.get()) return;

		World world = entity.worldObj;

		if(!entity.worldObj.isRemote) {

			Random rand = entity.getRNG();
			int minute = 60 * 20;
			int hour = 60 * minute;

			int contagion = HbmLivingProps.getContagion(entity);

			if(entity instanceof EntityPlayer) {

				EntityPlayer player = (EntityPlayer) entity;
				int randSlot = rand.nextInt(player.inventory.mainInventory.length);
				ItemStack stack = player.inventory.getStackInSlot(randSlot);

				if(rand.nextInt(100) == 0) {
					stack = player.inventory.armorItemInSlot(rand.nextInt(4));
				}

				//only affect unstackables (e.g. tools and armor) so that the NBT tag's stack restrictions isn't noticeable
				if(stack != null && stack.getMaxStackSize() == 1) {

					if(contagion > 0) {

						if(!stack.hasTagCompound())
							stack.stackTagCompound = new NBTTagCompound();

						stack.stackTagCompound.setBoolean("ntmContagion", true);

					} else {

						if(stack.hasTagCompound() && stack.stackTagCompound.getBoolean("ntmContagion")) {
							if(!ArmorUtil.checkForHaz2(player) || !ArmorRegistry.hasProtection(player, 3, HazardClass.BACTERIA)) //liable to change to hazmat 1 at bob's pleasure
								HbmLivingProps.setContagion(player, 3 * hour);
						}
					}
				}
			}

			if(contagion > 0) {
				HbmLivingProps.setContagion(entity, contagion - 1);

				//aerial transmission only happens once a second 5 minutes into the contagion
				if(contagion < (2 * hour + 55 * minute) && contagion % 20 == 0) {

					double range = entity.isWet() ? 16D : 2D; //avoid rain, just avoid it

					List<Entity> list = world.getEntitiesWithinAABBExcludingEntity(entity, entity.boundingBox.expand(range, range, range));

					for(Entity ent : list) {

						if(ent instanceof EntityLivingBase) {
							EntityLivingBase living = (EntityLivingBase) ent;
							if(HbmLivingProps.getContagion(living) <= 0) {
								if(!ArmorUtil.checkForHaz2(living) || !ArmorRegistry.hasProtection(living, 3, HazardClass.BACTERIA)) //liable to change to hazmat 1 at bob's pleasure
									HbmLivingProps.setContagion(living, 3 * hour);
							}
						}

						if(ent instanceof EntityItem) {
							ItemStack stack = ((EntityItem)ent).getEntityItem();

							if(!stack.hasTagCompound())
								stack.stackTagCompound = new NBTTagCompound();

							stack.stackTagCompound.setBoolean("ntmContagion", true);
						}
					}
				}

				//one hour in, add rare and subtle screen fuckery
				if(contagion < 2 * hour && rand.nextInt(1000) == 0) {
					entity.addPotionEffect(new PotionEffect(Potion.confusion.id, 20, 0));
				}

				//two hours in, give 'em the full blast
				if(contagion < 1 * hour && rand.nextInt(100) == 0) {
					entity.addPotionEffect(new PotionEffect(Potion.confusion.id, 60, 0));
					entity.addPotionEffect(new PotionEffect(Potion.weakness.id, 300, 4));
				}

				//T-30 minutes, take damage every 20 seconds
				if(contagion < 30 * minute && rand.nextInt(400) == 0) {
					entity.attackEntityFrom(ModDamageSource.mku, 1F);
				}

				//T-5 minutes, take damage every 5 seconds
				if(contagion < 5 * minute && rand.nextInt(100) == 0) {
					entity.attackEntityFrom(ModDamageSource.mku, 2F);
				}

				if(contagion < 30 * minute && (contagion + entity.getEntityId()) % 200 < 20 && canVomit(entity)) {
					NBTTagCompound nbt = new NBTTagCompound();
					nbt.setString("type", "vomit");
					nbt.setString("mode", "blood");
					nbt.setInteger("count", 25);
					nbt.setInteger("entity", entity.getEntityId());
					PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(nbt, 0, 0, 0),  new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));

					if((contagion + entity.getEntityId()) % 200 == 19)
						world.playSoundEffect(entity.posX, entity.posY, entity.posZ, "hbm:player.vomit", 1.0F, 1.0F);
				}

				//end of contagion, drop dead
				if(contagion == 0) {
					entity.attackEntityFrom(ModDamageSource.mku, 1000F);
				}
			}
		}
	}

	private static void handleLungDisease(EntityLivingBase entity) {

		if(entity.worldObj.isRemote)
			return;

		if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode) {
			HbmLivingProps.setBlackLung(entity, 0);
			HbmLivingProps.setAsbestos(entity, 0);
			return;
		} else {

			int bl = HbmLivingProps.getBlackLung(entity);

			if(bl > 0 && bl < HbmLivingProps.maxBlacklung * 0.5)
				HbmLivingProps.setBlackLung(entity, HbmLivingProps.getBlackLung(entity) - 1);
		}

		double blacklung = Math.min(HbmLivingProps.getBlackLung(entity), HbmLivingProps.maxBlacklung);
		double asbestos = Math.min(HbmLivingProps.getAsbestos(entity), HbmLivingProps.maxAsbestos);
		double soot = PollutionHandler.getPollution(entity.worldObj, (int) Math.floor(entity.posX), (int) Math.floor(entity.posY + entity.getEyeHeight()), (int) Math.floor(entity.posZ), PollutionType.SOOT);

		if(!(entity instanceof EntityPlayer)) soot = 0;

		if(ArmorRegistry.hasProtection(entity, 3, HazardClass.PARTICLE_COARSE)) soot = 0;

		boolean coughs = blacklung / HbmLivingProps.maxBlacklung > 0.25D || asbestos / HbmLivingProps.maxAsbestos > 0.25D || soot > 30;

		if(!coughs)
			return;

		boolean coughsCoal = blacklung / HbmLivingProps.maxBlacklung > 0.5D;
		boolean coughsALotOfCoal = blacklung / HbmLivingProps.maxBlacklung > 0.8D;
		boolean coughsBlood = asbestos / HbmLivingProps.maxAsbestos > 0.75D || blacklung / HbmLivingProps.maxBlacklung > 0.75D;

		double blacklungDelta = 1D - (blacklung / (double)HbmLivingProps.maxBlacklung);
		double asbestosDelta = 1D - (asbestos / (double)HbmLivingProps.maxAsbestos);
		double sootDelta = 1D - Math.min(soot / 100, 1D);

		double total = 1 - (blacklungDelta * asbestosDelta);

		World world = entity.worldObj;

		if(total > 0.75D) {
			entity.addPotionEffect(new PotionEffect(Potion.weakness.id, 100, 2));
		}

		if(total > 0.95D) {
			entity.addPotionEffect(new PotionEffect(Potion.confusion.id, 100, 0));
		}

		total = 1 - (blacklungDelta * asbestosDelta * sootDelta);
		int freq = Math.max((int) (1000 - 950 * total), 20);

		if(world.getTotalWorldTime() % freq == entity.getEntityId() % freq) {
			world.playSoundEffect(entity.posX, entity.posY, entity.posZ, "hbm:player.cough", 1.0F, 1.0F);

			if(coughsBlood) {
				NBTTagCompound nbt = new NBTTagCompound();
				nbt.setString("type", "vomit");
				nbt.setString("mode", "blood");
				nbt.setInteger("count", 5);
				nbt.setInteger("entity", entity.getEntityId());
				PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(nbt, 0, 0, 0),  new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));
			}

			if(coughsCoal) {
				NBTTagCompound nbt = new NBTTagCompound();
				nbt.setString("type", "vomit");
				nbt.setString("mode", "smoke");
				nbt.setInteger("count", coughsALotOfCoal ? 50 : 10);
				nbt.setInteger("entity", entity.getEntityId());
				PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(nbt, 0, 0, 0),  new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));
			}
		}
	}

	private static void handleOil(EntityLivingBase entity) {

		if(entity.worldObj.isRemote)
			return;

		int oil = HbmLivingProps.getOil(entity);

		if(oil > 0) {

			if(entity.isBurning()) {
				HbmLivingProps.setOil(entity, 0);
				entity.worldObj.newExplosion(null, entity.posX, entity.posY + entity.height / 2, entity.posZ, 3F, false, true);
			} else {
				HbmLivingProps.setOil(entity, oil - 1);
			}

			if(entity.ticksExisted % 5 == 0) {
				NBTTagCompound nbt = new NBTTagCompound();
				nbt.setString("type", "sweat");
				nbt.setInteger("count", 1);
				nbt.setInteger("block", Block.getIdFromBlock(Blocks.coal_block));
				nbt.setInteger("entity", entity.getEntityId());
				PacketThreading.createAllAroundThreadedPacket(new AuxParticlePacketNT(nbt, 0, 0, 0), new TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, 25));
			}
		}
	}

	private static void handlePollution(EntityLivingBase entity) {

		if(!RadiationConfig.enablePollution) return;

		if(RadiationConfig.enablePoison && !ArmorRegistry.hasProtection(entity, 3, HazardClass.GAS_BLISTERING) && entity.ticksExisted % 60 == 0) {

			float poison = PollutionHandler.getPollution(entity.worldObj, (int) Math.floor(entity.posX), (int) Math.floor(entity.posY + entity.getEyeHeight()), (int) Math.floor(entity.posZ), PollutionType.POISON);

			if(poison > 10) {

				if(poison < 25) {
					entity.addPotionEffect(new PotionEffect(Potion.poison.id, 100, 0));
				} else if(poison < 50) {
					entity.addPotionEffect(new PotionEffect(Potion.poison.id, 100, 1));
				} else {
					entity.addPotionEffect(new PotionEffect(Potion.wither.id, 100, 2));
				}
			}
		}

		if(RadiationConfig.enableLeadPoisoning && !ArmorRegistry.hasProtection(entity, 3, HazardClass.PARTICLE_FINE) && entity.ticksExisted % 60 == 0) {

			float poison = PollutionHandler.getPollution(entity.worldObj, (int) Math.floor(entity.posX), (int) Math.floor(entity.posY + entity.getEyeHeight()), (int) Math.floor(entity.posZ), PollutionType.HEAVYMETAL);

			if(poison > 25) {

				if(poison < 50) {
					entity.addPotionEffect(new PotionEffect(HbmPotion.lead.id, 100, 0));
				} else if(poison < 75) {
					entity.addPotionEffect(new PotionEffect(HbmPotion.lead.id, 100, 2));
				} else {
					entity.addPotionEffect(new PotionEffect(HbmPotion.lead.id, 100, 2));
				}
			}
		}
	}

	public static final float TEMP_HOT_THRESHOLD = 40F;
	public static final float TEMP_COLD_THRESHOLD = -40F;
	private static final float TEMP_DECAY = 0.98F;		// per-second pull toward 0 while ambient is survivable
	private static final float TEMP_RECOVERY_BOOST = 3.0F;	// extra push when the environment opposes the current bodyHeat, so e.g. a furnace thaws a frozen body
	private static final float TEMP_WARN_MARK = 100F;	// |bodyHeat| must reach this before the hot/cold warning fires

	// bodyHeat gained per second grows exponentially with how far the ambient temperature is past the ±40 threshold:
	// 10/s right at the boundary, x10 for each further TEMP_ACCUM_DOUBLE degrees (so 100/s at ±80, 1000/s at ±120).
	private static final float TEMP_ACCUM_BASE = 10.0F;		// units/second at exactly the threshold (excess == 0)
	private static final float TEMP_ACCUM_DECADE = 40.0F;	// degrees of excess per 10x increase in accumulation rate

	// Exponential accumulation curve: TEMP_ACCUM_BASE * 10^(excess / TEMP_ACCUM_DECADE), where excess is how many
	// degrees the ambient temperature sits past the survivable threshold (always >= 0).
	private static float temperatureAccumRate(float excess) {
		return (float)(TEMP_ACCUM_BASE * Math.pow(10.0, excess / TEMP_ACCUM_DECADE));
	}

	// Environmental temperature drives the personal bodyHeat meter up (hot) or down (cold),
	// scaled by cladding resistance. Runs once per tick with the ambient value sampled by the caller.
	private static void handleEnvironmentalTemperature(EntityLivingBase entity, float temperature) {
		if(entity instanceof EntityGlyphid) return;
		if(entity instanceof EntityCyberCrab) return;
		if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode) return;

		float bodyHeat = HbmLivingProps.getBodyHeat(entity);

		if(temperature > TEMP_HOT_THRESHOLD) {
			float push = temperatureAccumRate(temperature - TEMP_HOT_THRESHOLD) * ContaminationUtil.calculateTemperatureMod(entity);
			// If the body is currently frozen, a hot environment thaws it faster than it would heat a neutral body
			if(bodyHeat < 0) push *= TEMP_RECOVERY_BOOST;
			HbmLivingProps.incrementBodyHeat(entity, push);
			float newHeat = HbmLivingProps.getBodyHeat(entity);
			if(newHeat > bodyHeat && newHeat >= TEMP_WARN_MARK) informTemperature(entity, true);
		} else if(temperature < TEMP_COLD_THRESHOLD) {
			float push = temperatureAccumRate(TEMP_COLD_THRESHOLD - temperature) * ContaminationUtil.calculateTemperatureMod(entity);
			// Likewise, a freezing environment cools an overheated body faster
			if(bodyHeat > 0) push *= TEMP_RECOVERY_BOOST;
			HbmLivingProps.incrementBodyHeat(entity, -push);
			float newHeat = HbmLivingProps.getBodyHeat(entity);
			if(newHeat < bodyHeat && newHeat <= -TEMP_WARN_MARK) informTemperature(entity, false);
		} else {
			HbmLivingProps.setBodyHeat(entity, bodyHeat * TEMP_DECAY);
		}
	}

	// Warns the player once when their body heat tips into the hot/cold range, mirroring the gas-hazard notice
	private static void informTemperature(EntityLivingBase entity, boolean hot) {
		if(!(entity instanceof EntityPlayerMP)) return;

		String key = hot ? "info.temphot" : "info.tempcold";
		EnumChatFormatting color = hot ? EnumChatFormatting.RED : EnumChatFormatting.AQUA;
		PacketDispatcher.wrapper.sendTo(new PlayerInformPacket(ChatBuilder.start("").nextTranslation(key).color(color).flush(), MainRegistry.proxy.ID_TEMPERATURE, 3000), (EntityPlayerMP) entity);
	}

	private static final float TEMP_DAMAGE_THRESHOLD = 200F;	// |bodyHeat| below this is harmless
	private static final int TEMP_INTERVAL_SLOW = 100;			// ticks between hits at the damage threshold
	private static final int TEMP_INTERVAL_FAST = 10;			// ticks between hits approaching lethal

	private static void handleTemperatureEffect(EntityLivingBase entity) {
		if(entity.isDead) return;
		if(entity.worldObj.isRemote) return;
		if(HbmLivingProps.getRespawnGrace(entity) > 0) return; // no temperature damage during the post-respawn grace
		if(entity instanceof EntityPlayer && ((EntityPlayer) entity).capabilities.isCreativeMode) return;

		float heat = HbmLivingProps.getBodyHeat(entity);
		float magnitude = Math.abs(heat);
		if(magnitude < TEMP_DAMAGE_THRESHOLD) return;

		DamageSource source = heat > 0 ? ModDamageSource.hyperthermia : ModDamageSource.hypothermia;

		if(magnitude >= HbmLivingProps.MAX_BODY_HEAT) {
			// If the hit was rejected (e.g. vanilla respawn invulnerability) leave everything untouched and retry next tick,
			// otherwise forcing death here bypasses invulnerability and produces an empty combat tracker => generic death message
			if(!entity.attackEntityFrom(source, 1000F)) return;
			HbmLivingProps.setBodyHeat(entity, 0);

			if(entity.getHealth() > 0) {
				entity.setHealth(0);
				entity.onDeath(source);
			}
			return;
		}

		float severity = (magnitude - TEMP_DAMAGE_THRESHOLD) / (HbmLivingProps.MAX_BODY_HEAT - TEMP_DAMAGE_THRESHOLD);
		int interval = Math.round(TEMP_INTERVAL_SLOW + (TEMP_INTERVAL_FAST - TEMP_INTERVAL_SLOW) * severity);
		if(interval < TEMP_INTERVAL_FAST) interval = TEMP_INTERVAL_FAST;

		if(entity.ticksExisted % interval == 0) {
			entity.attackEntityFrom(source, 1);
		}
	}

	private static void handleTemperature(Entity entity) {

		if(!(entity instanceof EntityLivingBase)) return;
		if(entity.worldObj.isRemote) return;

		EntityLivingBase living = (EntityLivingBase) entity;
		HbmLivingProps props = HbmLivingProps.getData(living);
		Random rand = living.getRNG();

		if(!entity.isEntityAlive()) return;

		if(living.isImmuneToFire()) {
			props.fire = 0;
			props.phosphorus = 0;
		}

		double x = living.posX;
		double y = living.posY;
		double z = living.posZ;

		if(living.isInWater() || living.isWet()) props.fire = 0;

		if(props.fire > 0) {
			props.fire--;
			if((living.ticksExisted + living.getEntityId()) % 15 == 0) living.worldObj.playSoundEffect(living.posX, living.posY + living.height / 2, living.posZ, "random.fizz", 1F, 1.5F + rand.nextFloat() * 0.5F);
			if((living.ticksExisted + living.getEntityId()) % 40 == 0) living.attackEntityFrom(DamageSource.onFire, 2F);
			FlameCreator.composeEffect(entity.worldObj, x - living.width / 2 + living.width * rand.nextDouble(), y + rand.nextDouble() * living.height, z - living.width / 2 + living.width * rand.nextDouble(), FlameCreator.META_FIRE);
		}

		if(props.phosphorus > 0) {
			props.phosphorus--;
			if((living.ticksExisted + living.getEntityId()) % 15 == 0) living.worldObj.playSoundEffect(living.posX, living.posY + living.height / 2, living.posZ, "random.fizz", 1F, 1.5F + rand.nextFloat() * 0.5F);
			if((living.ticksExisted + living.getEntityId()) % 40 == 0) living.attackEntityFrom(DamageSource.onFire, 5F);
			FlameCreator.composeEffect(entity.worldObj, x - living.width / 2 + living.width * rand.nextDouble(), y + rand.nextDouble() * living.height, z - living.width / 2 + living.width * rand.nextDouble(), FlameCreator.META_FIRE);
		}

		if(props.balefire > 0) {
			props.balefire--;
			if((living.ticksExisted + living.getEntityId()) % 15 == 0) living.worldObj.playSoundEffect(living.posX, living.posY + living.height / 2, living.posZ, "random.fizz", 1F, 1.5F + rand.nextFloat() * 0.5F);
			ContaminationUtil.contaminate(living, HazardType.RADIATION, ContaminationType.CREATIVE, 5F);
			if((living.ticksExisted + living.getEntityId()) % 20 == 0) living.attackEntityFrom(DamageSource.onFire, 5F);
			FlameCreator.composeEffect(entity.worldObj, x - living.width / 2 + living.width * rand.nextDouble(), y + rand.nextDouble() * living.height, z - living.width / 2 + living.width * rand.nextDouble(), FlameCreator.META_BALEFIRE);
		}

		if(props.blackFire > 0) {
			props.blackFire--;
			if((living.ticksExisted + living.getEntityId()) % 10 == 0) living.worldObj.playSoundEffect(living.posX, living.posY + living.height / 2, living.posZ, "random.fizz", 1F, 1.5F + rand.nextFloat() * 0.5F);
			ContaminationUtil.contaminate(living, HazardType.RADIATION, ContaminationType.CREATIVE, 5F);
			if((living.ticksExisted + living.getEntityId()) % 10 == 0) living.attackEntityFrom(DamageSource.onFire, 10F);
			FlameCreator.composeEffect(entity.worldObj, x - living.width / 2 + living.width * rand.nextDouble(), y + rand.nextDouble() * living.height, z - living.width / 2 + living.width * rand.nextDouble(), FlameCreator.META_BLACK);
		}

		if(props.fire > 0 || props.phosphorus > 0 || props.balefire > 0 || props.blackFire > 0) if(!entity.isEntityAlive()) ConfettiUtil.decideConfetti(living, DamageSource.onFire);
	}

	private static void handleDashing(Entity entity) {

		//AAAAAAAAAAAAAAAAAAAAEEEEEEEEEEEEEEEEEEEE
		if(entity instanceof EntityPlayer) {
			EntityPlayer player = (EntityPlayer)entity;

			HbmPlayerProps props = HbmPlayerProps.getData(player);

			props.setDashCount(0);

			ArmorFSB chestplate = null;

			int armorDashCount = 0;
			int armorModDashCount = 0;

			if(ArmorFSB.hasFSBArmor(player)) {
				ItemStack plate = player.inventory.armorInventory[2];

				chestplate = (ArmorFSB)plate.getItem();
			}

			if(chestplate != null)
				armorDashCount = chestplate.dashCount;

			for(int armorSlot = 0; armorSlot < 4; armorSlot++) {
				ItemStack armorStack = player.inventory.armorInventory[armorSlot];

				if(armorStack != null && armorStack.getItem() instanceof ItemArmor) {

					for(int modSlot = 0; modSlot < 8; modSlot++) {
						ItemStack mod = ArmorModHandler.pryMods(armorStack)[modSlot];

						if(mod != null && mod.getItem() instanceof IArmorModDash) {
							int count = ((IArmorModDash)mod.getItem()).getDashes();
							armorModDashCount += count;
						}
					}
				}
			}

			int dashCount = armorDashCount + armorModDashCount;
			boolean dashActivated = props.getKeyPressed(EnumKeybind.DASH);

			if(dashCount * 30 < props.getStamina()) props.setStamina(dashCount * 30);

			if(dashCount > 0) {

				int perDash = 30;
				int stamina = props.getStamina();
				
				props.setDashCount(dashCount);

				if(props.getDashCooldown() <= 0) {

					if(dashActivated && stamina >= perDash) {

						Vec3 lookingIn = player.getLookVec();
						Vec3 strafeVec = player.getLookVec();
						strafeVec.rotateAroundY((float)Math.PI * 0.5F);

						int forward = (int) Math.signum(player.moveForward);
						int strafe = (int) Math.signum(player.moveStrafing);

						if(forward == 0 && strafe == 0) forward = 1;

						player.addVelocity(lookingIn.xCoord * forward + strafeVec.xCoord * strafe, 0, lookingIn.zCoord * forward + strafeVec.zCoord * strafe);
						player.motionY = 0;
						player.fallDistance = 0F;
						player.playSound("hbm:weapon.rocketFlame", 1.0F, 1.0F);

						props.setDashCooldown(HbmPlayerProps.dashCooldownLength);
						stamina -= perDash;
					}
				} else {
					props.setDashCooldown(props.getDashCooldown() - 1);
					props.setKeyPressed(EnumKeybind.DASH, false);
				}

				if(stamina < props.getDashCount() * perDash) {
					stamina++;

					if(stamina % perDash == perDash-1) {
						player.playSound("hbm:item.techBoop", 1.0F, (1.0F + ((1F/12F)*(stamina/perDash))));
						stamina++;
					}
				}

				props.setStamina(stamina);
			}
		}
	}

	private static void handlePlinking(Entity entity) {

		if(entity instanceof EntityPlayer) {
			EntityPlayer player = (EntityPlayer)entity;
			HbmPlayerProps props = HbmPlayerProps.getData(player);

			if(props.plinkCooldown > 0)
				props.plinkCooldown--;
		}
	}

	private static boolean canVomit(Entity e) {
		if(e.isCreatureType(EnumCreatureType.waterCreature, false)) return false;
		return true;
	}
}
