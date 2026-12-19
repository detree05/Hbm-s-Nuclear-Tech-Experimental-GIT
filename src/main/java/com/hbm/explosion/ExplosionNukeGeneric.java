package com.hbm.explosion;

import java.util.List;
import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGrass;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings.GameType;
import net.minecraftforge.common.util.ForgeDirection;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.VersatileConfig;
import com.hbm.entity.projectile.EntityBulletBaseNT;
import com.hbm.entity.grenade.EntityGrenadeUniversal;
import com.hbm.entity.projectile.EntityB92Beam;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.interfaces.Spaghetti;
import com.hbm.items.weapon.sedna.factory.ConfettiUtil;
import com.hbm.lib.Library;
import com.hbm.lib.ModDamageSource;
import com.hbm.util.ClaimCompat;
import com.hbm.util.Compat;
import com.hbm.util.EntityDamageUtil;

import api.hbm.energymk2.IEnergyHandlerMK2;
import cofh.api.energy.IEnergyProvider;

@Spaghetti("this sucks ass")
public class ExplosionNukeGeneric {

	private final static Random random = new Random();

	private static final int SHIELD = 8;

	public static int walkColumn(World world, int x, int z, int startY, int dir, int limitY) {
		if(dir > 0 ? startY >= limitY : startY <= limitY) return limitY;

		int y = startY;
		int run = 0;

		while(true) {
			Block b = world.getBlock(x, y, z);

			if(b.isNormalCube()) run++;
			else run = 0;

			if(run >= SHIELD) return y;
			if(y == limitY) return y;

			int next = y + dir;
			if(next < 0 || next > 255) return y;
			y = next;
		}
	}

	public static boolean isVented(World world, int x, int y, int z) {
		return walkColumn(world, x, z, y, 1, 255) == 255;
	}

	// True when the snow or fallout layer above has lost its support because the block below is being removed without neighbour updates.
	public static boolean isUnsupportedLayerAbove(World world, int x, int y, int z) {
		Block above = world.getBlock(x, y + 1, z);
		return (above == Blocks.snow_layer || above == ModBlocks.fallout) && !above.canPlaceBlockAt(world, x, y + 1, z);
	}

	public static void empBlast(World world, int x, int y, int z, int bombStartStrength) {
		int r = bombStartStrength;
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int yy = -r; yy < r; yy++) {
				int Y = yy + y;
				int YY = XX + yy * yy;
				for (int zz = -r; zz < r; zz++) {
					int Z = zz + z;
					int ZZ = YY + zz * zz;
					if (ZZ < r22) {
						emp(world, X, Y, Z);
					}
				}
			}
		}
	}
	
	public static void dealDamage(World world, double x, double y, double z, double radius) {
		dealDamage(world, x, y, z, radius, 250F);
	}
	
	public static void dealDamage(World world, double x, double y, double z, double radius, float maxDamage) {

		List<Entity> list = world.getEntitiesWithinAABBExcludingEntity(null, AxisAlignedBB.getBoundingBox(x, y, z, x, y, z).expand(radius, radius, radius));
		
		for(Entity e : list) {
			
			double dist = e.getDistance(x, y, z);
			
			if(dist <= radius) {
				
				double entX = e.posX;
				double entY = e.posY + e.getEyeHeight();
				double entZ = e.posZ;
				
				if(!isExplosionExempt(e) && !Library.isObstructed(world, x, y, z, entX, entY, entZ)) {
					
					boolean doKnockback = true;
					double damage = maxDamage * (radius - dist) / radius;
					if(e instanceof EntityLivingBase && e.isEntityAlive()) {
						EntityLivingBase living = (EntityLivingBase) e;
						doKnockback = EntityDamageUtil.attackEntityFromNT(living, ModDamageSource.nuclearBlast, (float) damage, true, true, 0, 100F, 0);
						if(!e.isEntityAlive()) ConfettiUtil.decideConfetti(living, ModDamageSource.nuclearBlast);
					} else {
						e.attackEntityFrom(ModDamageSource.nuclearBlast, (float) damage);
					}
					
					e.setFire(5);
					
					if(doKnockback) {
						double knockX = e.posX - x;
						double knockY = e.posY + e.getEyeHeight() - y;
						double knockZ = e.posZ - z;
						
						Vec3 knock = Vec3.createVectorHelper(knockX, knockY, knockZ);
						knock = knock.normalize();
						
						e.motionX += knock.xCoord * 0.2D;
						e.motionY += knock.yCoord * 0.2D;
						e.motionZ += knock.zCoord * 0.2D;
					}
				}
			}
		}
	}
	
	@Spaghetti("just look at it")
	private static boolean isExplosionExempt(Entity e) {
		
		if (e instanceof EntityOcelot ||
				e instanceof EntityB92Beam ||
				e instanceof EntityBulletBaseNT ||
				e instanceof EntityBulletBaseMK4 ||
				e instanceof EntityGrenadeUniversal) {
			return true;
		}
		
		if (e instanceof EntityPlayerMP && ((EntityPlayerMP)e).theItemInWorldManager.getGameType() == GameType.CREATIVE) {
			return true;
		}
		
		return false;
	}

	public static void vapor(World world, int x, int y, int z, int bombStartStrength) {
		int r = bombStartStrength * 2;
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int yy = -r; yy < r; yy++) {
				int Y = yy + y;
				int YY = XX + yy * yy;
				for (int zz = -r; zz < r; zz++) {
					int Z = zz + z;
					int ZZ = YY + zz * zz;
					if (ZZ < r22)
						vaporDest(world, X, Y, Z);
				}
			}
		}
	}

	public static int destruction(World world, int x, int y, int z) {
		if(!ClaimCompat.explosionsAllowed(world, x, z)) return 0;
		int rand;
		if (!world.isRemote) {
			Block b = world.getBlock(x,y,z);
			if (b.getExplosionResistance(null)>=200f) {	//500 is the resistance of liquids
				//blocks to be spared
				int protection = (int)(b.getExplosionResistance(null)/300f);
				if (b == ModBlocks.brick_concrete) {
					rand = random.nextInt(8);
					if (rand == 0) {
						world.setBlock(x, y, z, Blocks.gravel, 0, 3);
						return 0;
					}
				} else if (b == ModBlocks.brick_light) {
					rand = random.nextInt(3);
					if (rand == 0) {
						world.setBlock(x, y, z, ModBlocks.waste_planks, 0, 3);
						return 0;
					}else if (rand == 1){
						world.setBlock(x,y,z,ModBlocks.block_scrap,0,3);
						return 0;
					}
				} else if (b == ModBlocks.brick_obsidian) {
					rand = random.nextInt(20);
					if (rand == 0) {
						world.setBlock(x, y, z, Blocks.obsidian, 0, 3);
					}
				} else if (b == Blocks.obsidian) {
					world.setBlock(x, y, z, ModBlocks.gravel_obsidian, 0, 3);
					return 0;
				} else if(random.nextInt(protection+3)==0){
					world.setBlock(x, y, z, ModBlocks.block_scrap,0,3);
				}
				return protection;
			}else{//otherwise, kill the block!
				world.setBlock(x, y, z, Blocks.air,0, 2);
			}
		}
		return 0;
	}

	public static int vaporDest(World world, int x, int y, int z) {
		if(!ClaimCompat.explosionsAllowed(world, x, z)) return 0;
		if (!world.isRemote) {
			Block b = world.getBlock(x,y,z);
			if (b.getExplosionResistance(null)<0.5f //most light things
					|| b == Blocks.web || b == ModBlocks.red_cable
					|| b instanceof BlockLiquid) {
				world.setBlock(x, y, z, Blocks.air,0, 2);
				return 0;
			} else if (b.getExplosionResistance(null)<=3.0f && !b.isOpaqueCube()){
				if(b != Blocks.chest && b != Blocks.farmland){
					//destroy all medium resistance blocks that aren't chests or farmland
					world.setBlock(x, y, z, Blocks.air,0,2);
					return 0;
				}
			}
			
			if (b.isFlammable(world, x, y, z, ForgeDirection.UP)
					&& world.getBlock(x, y + 1, z) == Blocks.air) {
				world.setBlock(x, y + 1, z, Blocks.fire,0,2);
			}
			return (int)( b.getExplosionResistance(null)/300f);
		}
		return 0;
	}

	public static void waste(World world, int x, int y, int z, int radius) {
		int r = radius;
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int yy = -r; yy < r; yy++) {
				int Y = yy + y;
				int YY = XX + yy * yy;
				for (int zz = -r; zz < r; zz++) {
					int Z = zz + z;
					int ZZ = YY + zz * zz;
					if (ZZ < r22 + world.rand.nextInt(r22 / 5)) {
						if (world.getBlock(X, Y, Z) != Blocks.air)
							wasteDest(world, X, Y, Z);
					}
				}
			}
		}
	}

	public static void wasteDest(World world, int x, int y, int z) {
		if(!ClaimCompat.explosionsAllowed(world, x, z)) return;
		if (!world.isRemote) {
			int rand;
			Block b = world.getBlock(x,y,z);
			if (b == Blocks.wooden_door || b == Blocks.iron_door) {
				world.setBlock(x, y, z, Blocks.air,0,2);
			}

			else if (b instanceof BlockGrass) {
				world.setBlock(x, y, z, ModBlocks.waste_earth);
			}

			else if (b == Blocks.mycelium) {
				world.setBlock(x, y, z, ModBlocks.waste_mycelium);
			}

			else if (b == Blocks.sand) {
				rand = random.nextInt(20);
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 0) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite);
				}
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 1) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite_red);
				}
			}

			else if (b == Blocks.clay) {
				world.setBlock(x, y, z, Blocks.hardened_clay);
			}

			else if (b == Blocks.mossy_cobblestone) {
				world.setBlock(x, y, z, Blocks.coal_ore);
			}

			else if (b == Blocks.coal_ore) {
				rand = random.nextInt(10);
				if (rand == 1 || rand == 2 || rand == 3) {
					world.setBlock(x, y, z, Blocks.diamond_ore);
				}
				if (rand == 9) {
					world.setBlock(x, y, z, Blocks.emerald_ore);
				}
			}

			else if (b == Blocks.log || b == Blocks.log2) {
				world.setBlock(x, y, z, ModBlocks.waste_log);
			}

			else if (b == Blocks.brown_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air,0,2);
				}
			}

			else if (b == Blocks.red_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air,0,2);
				}
			}
			
			else if (b.getMaterial() == Material.wood && b.isOpaqueCube() && b != ModBlocks.waste_log) {
				world.setBlock(x, y, z, ModBlocks.waste_planks);
			}

			else if (b == ModBlocks.ore_uranium) {
				rand = random.nextInt(VersatileConfig.getSchrabOreChance());
				if (rand == 1) {
					world.setBlock(x, y, z, ModBlocks.ore_schrabidium);
				} else {
					world.setBlock(x, y, z, ModBlocks.ore_uranium_scorched);
				}
			}

			else if (b == ModBlocks.ore_nether_uranium) {
				rand = random.nextInt(VersatileConfig.getSchrabOreChance());
				if (rand == 1) {
					world.setBlock(x, y, z, ModBlocks.ore_nether_schrabidium);
				} else {
					world.setBlock(x, y, z, ModBlocks.ore_nether_uranium_scorched);
				}
			}

			else if (b == ModBlocks.ore_gneiss_uranium) {
				rand = random.nextInt(VersatileConfig.getSchrabOreChance());
				if (rand == 1) {
					world.setBlock(x, y, z, ModBlocks.ore_gneiss_schrabidium);
				} else {
					world.setBlock(x, y, z, ModBlocks.ore_gneiss_uranium_scorched);
				}
			}

		}
	}

	public static void wasteNoSchrab(World world, int x, int y, int z, int radius) {
		int r = radius;
		int r2 = r * r;
		int r22 = r2 / 2;
		for (int xx = -r; xx < r; xx++) {
			int X = xx + x;
			int XX = xx * xx;
			for (int yy = -r; yy < r; yy++) {
				int Y = yy + y;
				int YY = XX + yy * yy;
				for (int zz = -r; zz < r; zz++) {
					int Z = zz + z;
					int ZZ = YY + zz * zz;
					if (ZZ < r22 + world.rand.nextInt(r22 / 5)) {
						if (world.getBlock(X, Y, Z) != Blocks.air)
							wasteDestNoSchrab(world, X, Y, Z);
					}
				}
			}
		}
	}

	public static void wasteDestNoSchrab(World world, int x, int y, int z) {
		if(!ClaimCompat.explosionsAllowed(world, x, z)) return;
		if (!world.isRemote) {
			int rand;

			if (world.getBlock(x, y, z) == Blocks.glass || world.getBlock(x, y, z) == Blocks.stained_glass
					|| world.getBlock(x, y, z) == Blocks.wooden_door || world.getBlock(x, y, z) == Blocks.iron_door
					|| world.getBlock(x, y, z) == Blocks.leaves || world.getBlock(x, y, z) == Blocks.leaves2) {
				world.setBlock(x, y, z, Blocks.air);
			}

			else if (world.getBlock(x, y, z) instanceof BlockGrass) {
				world.setBlock(x, y, z, ModBlocks.waste_earth);
			}

			else if (world.getBlock(x, y, z) == Blocks.mycelium) {
				world.setBlock(x, y, z, ModBlocks.waste_mycelium);
			}

			else if (world.getBlock(x, y, z) == Blocks.sand) {
				rand = random.nextInt(20);
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 0) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite);
				}
				if (rand == 1 && world.getBlockMetadata(x, y, z) == 1) {
					world.setBlock(x, y, z, ModBlocks.waste_trinitite_red);
				}
			}

			else if (world.getBlock(x, y, z) == Blocks.clay) {
				world.setBlock(x, y, z, Blocks.hardened_clay);
			}

			else if (world.getBlock(x, y, z) == Blocks.mossy_cobblestone) {
				world.setBlock(x, y, z, Blocks.coal_ore);
			}

			else if (world.getBlock(x, y, z) == Blocks.coal_ore) {
				rand = random.nextInt(30);
				if (rand == 1 || rand == 2 || rand == 3) {
					world.setBlock(x, y, z, Blocks.diamond_ore);
				}
				if (rand == 29) {
					world.setBlock(x, y, z, Blocks.emerald_ore);
				}
			}

			else if (world.getBlock(x, y, z) == Blocks.log || world.getBlock(x, y, z) == Blocks.log2) {
				world.setBlock(x, y, z, ModBlocks.waste_log);
			}

			else if (world.getBlock(x, y, z) == Blocks.planks) {
				world.setBlock(x, y, z, ModBlocks.waste_planks);
			}

			else if (world.getBlock(x, y, z) == Blocks.brown_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air,0,2);
				}
			}

			else if (world.getBlock(x, y, z) == Blocks.red_mushroom_block) {
				if (world.getBlockMetadata(x, y, z) == 10) {
					world.setBlock(x, y, z, ModBlocks.waste_log);
				} else {
					world.setBlock(x, y, z, Blocks.air,0,2);
				}
			}
		}
	}

	public static void scorchVegetation(World world, double x, double y, double z, int radius) {
		if(world.isRemote) return;

		int x0 = (int) Math.floor(x);
		int y0 = (int) Math.floor(y);
		int z0 = (int) Math.floor(z);

		boolean vented = isVented(world, x0, y0, z0);

		Random rand = world.rand;
		double tau = Math.PI * 2D;

		double[] wobFreq = new double[] { 2D, 3D, 5D };
		double[] wobAmp = new double[] { 0.04D, 0.024D, 0.016D };
		double[] wobPhase = new double[3];
		for(int i = 0; i < 3; i++) wobPhase[i] = rand.nextDouble() * tau;

		int spikeCount = 12 + rand.nextInt(9);
		double[] spikeAngle = new double[spikeCount];
		double[] spikeHalf = new double[spikeCount];
		double[] spikeLen = new double[spikeCount];
		for(int i = 0; i < spikeCount; i++) {
			spikeAngle[i] = rand.nextDouble() * tau;
			spikeHalf[i] = Math.toRadians(3D + rand.nextDouble() * 5D);
			spikeLen[i] = 0.15D + rand.nextDouble() * 0.25D;
		}

		int reach = (int) Math.ceil(radius * 1.5D);

		for(int dx = -reach; dx <= reach; dx++) {
			int X = x0 + dx;
			for(int dz = -reach; dz <= reach; dz++) {
				int Z = z0 + dz;
				double dist = Math.sqrt(dx * dx + dz * dz);
				if(dist >= radius * 1.5D) continue;
				if(!ClaimCompat.explosionsAllowed(world, X, Z)) continue;

				double theta = Math.atan2(dz, dx);
				if(theta < 0) theta += tau;

				double edge = 1D;
				for(int i = 0; i < 3; i++) edge += wobAmp[i] * Math.sin(wobFreq[i] * theta + wobPhase[i]);
				for(int i = 0; i < spikeCount; i++) {
					double delta = Math.abs(theta - spikeAngle[i]);
					if(delta > Math.PI) delta = tau - delta;
					if(delta < spikeHalf[i]) edge += spikeLen[i] * (1D - delta / spikeHalf[i]);
				}

				double t = dist / (radius * edge);
				if(t >= 1D) continue;
				if(t >= 0.8D && rand.nextDouble() >= (1D - t) / 0.2D) continue;

				boolean inner = t < 0.5D + (rand.nextFloat() - 0.5F) * 0.2F;
				int lowest = Integer.MAX_VALUE;

				if(vented) {
					int surface = world.getHeightValue(X, Z);
					if(Math.abs(surface - y0) <= radius) {
						int top = world.getChunkFromBlockCoords(X, Z).getTopFilledSegment() + 15;
						int startY = Math.min(y0 + radius, top);

						for(int Y = startY; Y >= y0 - radius && Y > 0; Y--) {
							lowest = Y;
							Block b = world.getBlock(X, Y, Z);
							if(b == Blocks.air) continue;

							if(scorchPlant(world, X, Y, Z, b, inner)) continue;

							if(b instanceof BlockGrass) world.setBlock(X, Y, Z, ModBlocks.waste_earth, 0, 2);
							else if(inner && b == Blocks.mycelium) world.setBlock(X, Y, Z, ModBlocks.waste_mycelium, 0, 2);
							break;
						}
					}
				}

				int capTop = Math.min(255, Math.min(y0 + radius, lowest - 1));
				int capBottom = Math.max(1, y0 - radius);

				int bandTop = walkColumn(world, X, Z, y0, 1, capTop);
				int bandBottom = walkColumn(world, X, Z, Math.min(y0, capTop), -1, capBottom);

				if(bandTop < bandBottom) continue;

				for(int Y = bandTop; Y >= bandBottom; Y--) {
					Block b = world.getBlock(X, Y, Z);
					if(b == Blocks.air) continue;

					if(scorchPlant(world, X, Y, Z, b, inner)) continue;

					if(b instanceof BlockGrass) {
						if(!world.getBlock(X, Y + 1, Z).isNormalCube()) world.setBlock(X, Y, Z, ModBlocks.waste_earth, 0, 2);
					} else if(b == Blocks.mycelium) {
						if(inner && !world.getBlock(X, Y + 1, Z).isNormalCube()) world.setBlock(X, Y, Z, ModBlocks.waste_mycelium, 0, 2);
					}
				}
			}
		}
	}

	private static boolean scorchPlant(World world, int X, int Y, int Z, Block b, boolean inner) {
		if(b.isWood(world, X, Y, Z)) {
			if(inner) world.setBlock(X, Y, Z, ModBlocks.waste_log, 0, 2);
			return true;
		}

		if(b.getMaterial() == Material.leaves) {
			if(inner) {
				world.setBlock(X, Y, Z, Blocks.air, 0, 2);
				if(isUnsupportedLayerAbove(world, X, Y, Z)) world.setBlock(X, Y + 1, Z, Blocks.air, 0, 2);
			}
			else if(b != ModBlocks.waste_leaves) world.setBlock(X, Y, Z, ModBlocks.waste_leaves, 0, 2);
			return true;
		}

		if(b.getMaterial() == Material.plants || b.getMaterial() == Material.vine || b.getMaterial() == ModBlocks.thick_foliage || b == ModBlocks.moss_block || b == ModBlocks.moss_carpet) {
			world.setBlock(X, Y, Z, Blocks.air, 0, 2);
			if(isUnsupportedLayerAbove(world, X, Y, Z)) world.setBlock(X, Y + 1, Z, Blocks.air, 0, 2);
			return true;
		}

		return false;
	}

	public static void emp(World world, int x, int y, int z) {
		if(!ClaimCompat.explosionsAllowed(world, x, z)) return;
		if (!world.isRemote) {
			
			TileEntity te = Compat.getTileStandard(world, x, y, z);
			if(te == null) return;
			
			if(te instanceof IEnergyHandlerMK2) {
				((IEnergyHandlerMK2)te).setPower(0);
				if(random.nextInt(5) < 1) world.setBlock(x, y, z, ModBlocks.block_electrical_scrap);
			}
			if(te instanceof IEnergyProvider) {

				((IEnergyProvider)te).extractEnergy(ForgeDirection.UP, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.UP), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.DOWN, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.DOWN), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.NORTH, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.NORTH), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.SOUTH, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.SOUTH), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.EAST, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.EAST), false);
				((IEnergyProvider)te).extractEnergy(ForgeDirection.WEST, ((IEnergyProvider)te).getEnergyStored(ForgeDirection.WEST), false);
				
				if(random.nextInt(5) <= 1) world.setBlock(x, y, z, ModBlocks.block_electrical_scrap);
			}
		}
	}

	public static void solinium(World world, int x, int y, int z) {
		if(!ClaimCompat.explosionsAllowed(world, x, z)) return;
		if (!world.isRemote) {
			Block b = world.getBlock(x,y,z);
			Material m = b.getMaterial();
			
			if(b == Blocks.grass || b == Blocks.mycelium || b == ModBlocks.waste_earth || b == ModBlocks.waste_mycelium) {
				world.setBlock(x, y, z, Blocks.dirt);
				return;
			}
			
			if(m == Material.cactus || m == Material.coral || m == Material.leaves || m == Material.plants || m == Material.sponge || m == Material.vine || m == Material.gourd || m == Material.wood) {
				world.setBlockToAir(x, y, z);
			}
		}
	}
}
