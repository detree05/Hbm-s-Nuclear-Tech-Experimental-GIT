package com.hbm.util;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;
import com.hbm.items.machine.ItemRoutePlate;
import com.hbm.items.machine.PlanetaryData;
import com.hbm.main.MainRegistry;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.Achievement;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;

public class AchievementHandler {

	public static HashMap<ComparableStack, Achievement> craftingAchievements = new HashMap();

	public static void register() {
		craftingAchievements.put(new ComparableStack(ModItems.piston_selenium), MainRegistry.achSelenium);
		craftingAchievements.put(new ComparableStack(ModItems.gun_b92), MainRegistry.achSelenium);
		craftingAchievements.put(new ComparableStack(ModItems.battery_potatos), MainRegistry.achPotato);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_press), MainRegistry.achBurnerPress);
		craftingAchievements.put(new ComparableStack(ModItems.rbmk_fuel_empty), MainRegistry.achRBMK);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_chemical_plant), MainRegistry.achChemplant);
		craftingAchievements.put(new ComparableStack(ModBlocks.concrete_smooth), MainRegistry.achConcrete);
		craftingAchievements.put(new ComparableStack(ModBlocks.concrete_asbestos), MainRegistry.achConcrete);
		craftingAchievements.put(new ComparableStack(ModItems.ingot_polymer), MainRegistry.achPolymer);
		craftingAchievements.put(new ComparableStack(ModItems.ingot_desh), MainRegistry.achDesh);
		craftingAchievements.put(new ComparableStack(ModItems.gem_tantalium), MainRegistry.achTantalum);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_gascent), MainRegistry.achGasCent);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_centrifuge), MainRegistry.achCentrifuge);
		craftingAchievements.put(new ComparableStack(ModItems.ingot_schrabidium), MainRegistry.achSchrab);
		craftingAchievements.put(new ComparableStack(ModItems.nugget_schrabidium), MainRegistry.achSchrab);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_crystallizer), MainRegistry.achAcidizer);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_silex), MainRegistry.achSILEX);
		craftingAchievements.put(new ComparableStack(ModItems.nugget_technetium), MainRegistry.achTechnetium);
		craftingAchievements.put(new ComparableStack(ModBlocks.struct_watz_core), MainRegistry.achWatz);
		craftingAchievements.put(new ComparableStack(ModItems.nugget_bismuth), MainRegistry.achBismuth);
		craftingAchievements.put(new ComparableStack(ModItems.nugget_am241), MainRegistry.achBreeding);
		craftingAchievements.put(new ComparableStack(ModItems.nugget_am242), MainRegistry.achBreeding);
		craftingAchievements.put(new ComparableStack(ModItems.missile_nuclear), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModItems.missile_nuclear_cluster), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModItems.missile_doomsday), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModItems.mp_warhead_10_nuclear), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModItems.mp_warhead_10_nuclear_large), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModItems.mp_warhead_15_nuclear), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModItems.mp_warhead_15_nuclear_shark), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModItems.mp_warhead_15_boxcar), MainRegistry.achRedBalloons);
		craftingAchievements.put(new ComparableStack(ModBlocks.struct_torus_core), MainRegistry.achFusion);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_blast_furnace), MainRegistry.achBlastFurnace);
		craftingAchievements.put(new ComparableStack(ModBlocks.machine_assembly_machine), MainRegistry.achAssembly);
		craftingAchievements.put(new ComparableStack(ModItems.billet_pu_mix), MainRegistry.achChicagoPile);
		craftingAchievements.put(new ComparableStack(ModItems.particle_digamma), MainRegistry.achOmega12);
		craftingAchievements.put(new ComparableStack(ModItems.circuit, 1, EnumCircuitType.SILICON_EUV), MainRegistry.achEuv);
		craftingAchievements.put(new ComparableStack(ModItems.ingot_osmiridium), MainRegistry.achOsmiridium);
		craftingAchievements.put(new ComparableStack(ModItems.sat_gerald), MainRegistry.achGerald);
		craftingAchievements.put(new ComparableStack(ModItems.circuit, 1, EnumCircuitType.CRYSTAL), MainRegistry.achCrystal);
	}

	public static void triggerNear(World world, double x, double y, double z, double range, Achievement achievement) {
		List<EntityPlayer> players = world.getEntitiesWithinAABB(EntityPlayer.class, AxisAlignedBB.getBoundingBox(x, y, z, x, y, z).expand(range, range, range));
		for(EntityPlayer player : players) player.triggerAchievement(achievement);
	}

	public static void checkInventory(EntityPlayer player) {
		for(ItemStack stack : player.inventory.mainInventory) {
			if(stack == null) continue;

			fire(player, stack);

			CelestialBody body = PlanetaryData.getBody(stack);
			if(body != null) {
				if(PlanetaryData.isStar(body)) {
					player.triggerAchievement(MainRegistry.achStar);
				} else {
					player.triggerAchievement(MainRegistry.achScan);
					if(PlanetaryData.getStage(stack) == PlanetaryData.STAGE_TRIANGULATION) player.triggerAchievement(MainRegistry.achTriangulation);
				}
			}

			if(PlanetaryData.isFtlDrive(stack) && !PlanetaryData.getFtlStars(stack).isEmpty()) {
				player.triggerAchievement(MainRegistry.achStar);
			}

			if(PlanetaryData.isDisk(stack) && !PlanetaryData.getDiskBodies(stack).isEmpty()) {
				player.triggerAchievement(MainRegistry.achHardDrive);
			}

			if(stack.getItem() == ModItems.route_plate && ItemRoutePlate.isWritten(stack)) {
				player.triggerAchievement(MainRegistry.achRoute);
			}
		}
	}

	public static void fire(EntityPlayer player, ItemStack stack) {
		if(player.worldObj.isRemote) return;
		ComparableStack comp = new ComparableStack(stack).makeSingular();
		Achievement achievement = craftingAchievements.get(comp);
		if(achievement != null) {
			player.triggerAchievement(achievement);
		}
	}
}
