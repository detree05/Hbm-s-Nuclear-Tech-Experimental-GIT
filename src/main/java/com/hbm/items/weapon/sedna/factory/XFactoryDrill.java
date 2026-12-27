package com.hbm.items.weapon.sedna.factory;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

import com.hbm.blocks.ICustomBlockHighlight;
import com.hbm.blocks.ModBlocks;
import com.hbm.config.ServerConfig;
import com.hbm.config.RunningConfig.ConfigWrapper;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemToolAbility;
import com.hbm.items.weapon.sedna.Crosshair;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.LambdaContext;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.WeaponQuality;
import com.hbm.items.weapon.sedna.impl.ItemGunDrill;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineLiquidEngine;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;
import com.hbm.main.NTMSounds;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.ParticleBurstPacket;
import com.hbm.render.anim.BusAnimation;
import com.hbm.render.anim.BusAnimationSequence;
import com.hbm.render.anim.HbmAnimations;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.BusAnimationKeyframe.IType;
import com.hbm.util.EntityDamageUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S28PacketEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.world.BlockEvent;

public class XFactoryDrill {

	public static ConfigWrapper<Float> GUN_DRILL_DAMAGE =	new ConfigWrapper(10F);

	public static final String D_REACH =	"D_REACH";
	public static final String F_DTNEG =	"F_DTNEG";
	public static final String F_PIERCE =	"F_PIERCE";
	public static final String I_AOE =		"I_AOE";
	public static final String I_HARVEST =	"I_HARVEST";
	
	public static void initConfig() {
		ServerConfig.configMap.put("GUN_DOUBLE_BARREL_DAMAGE", GUN_DRILL_DAMAGE);
	}

	public static void init() {

		ModItems.gun_drill = new ItemGunDrill(WeaponQuality.UTILITY, new GunConfig()
				.dura(3_000).draw(10).inspect(55).hideCrosshair(false).crosshair(Crosshair.L_CIRCUMFLEX)
				.rec(new Receiver(0)
						.dmg(GUN_DRILL_DAMAGE).delay(20).dry(30).auto(true).jam(0)
						.mag(new MagazineLiquidEngine(0, 4_000, Fluids.GASOLINE, Fluids.GASOLINE_LEADED, Fluids.COALGAS, Fluids.COALGAS_LEADED))
						.offset(1, -0.0625 * 2.5, -0.25D)
						.canFire(Lego.LAMBDA_STANDARD_CAN_FIRE).fire(LAMBDA_DRILL_FIRE))
				.pp(Lego.LAMBDA_STANDARD_CLICK_PRIMARY).pr(Lego.LAMBDA_STANDARD_RELOAD).decider(GunStateDecider.LAMBDA_STANDARD_DECIDER)
				.anim(LAMBDA_DRILL_ANIMS).orchestra(Orchestras.ORCHESTRA_DRILL)
				).setUnlocalizedName("gun_drill");
	}
	
	public static BiConsumer<ItemStack, LambdaContext> LAMBDA_DRILL_FIRE = (stack, ctx) -> {
		doStandardFire(stack, ctx, GunAnimation.CYCLE, true);
	};

	public static void doStandardFire(ItemStack stack, LambdaContext ctx, GunAnimation anim, boolean calcWear) {
		EntityPlayer player = ctx.getPlayer();
		int index = ctx.configIndex;
		if(anim != null) ItemGunBaseNT.playAnimation(player, stack, anim, ctx.configIndex);

		Receiver primary = ctx.config.getReceivers(stack)[0];
		IMagazine mag = primary.getMagazine(stack);
		
		MovingObjectPosition mop = EntityDamageUtil.getMouseOver(ctx.getPlayer(), getModdableReach(stack, 5.0D));
		if(mop != null) {
			if(mop.typeOfHit == mop.typeOfHit.ENTITY) {
				float damage = primary.getBaseDamage(stack);
				if(mop.entityHit instanceof EntityLivingBase) {
					EntityDamageUtil.attackEntityFromNT((EntityLivingBase) mop.entityHit, DamageSource.causePlayerDamage(ctx.getPlayer()), damage, true, true, 0.1F, getModdableDTNegation(stack, 2F), getModdablePiercing(stack, 0.15F));
				} else {
					mop.entityHit.attackEntityFrom(DamageSource.causePlayerDamage(ctx.getPlayer()), damage);
				}
			}
			if(player != null && mop.typeOfHit == mop.typeOfHit.BLOCK) {
				
				int aoe = player.isSneaking() ? 0 : getModdableAoE(stack, 1);
				boolean quiet = aoe > 1;
				if(!hitsMachine(player, mop.blockX, mop.blockY, mop.blockZ, aoe) || HbmPlayerProps.getData(player).confirmAreaBreak(mop.blockX, mop.blockY, mop.blockZ, player.ticksExisted)) {
					breakExtraBlock(player.worldObj, mop.blockX, mop.blockY, mop.blockZ, player, true, quiet, false);
					for(int i = -aoe; i <= aoe; i++) for(int j = -aoe; j <= aoe; j++) for(int k = -aoe; k <= aoe; k++) {
						if(i == 0 && j == 0 && k == 0) continue;
						breakExtraBlock(player.worldObj, mop.blockX + i, mop.blockY + j, mop.blockZ + k, player, false, quiet, ItemToolAbility.isOnDiagonal(i, j, k));
					}
				}
				
				didPlink = false;
			}
		}

		int ammoToUse = 10;
		if(XWeaponModManager.hasUpgrade(stack, 0, XWeaponModManager.ID_ENGINE_ELECTRIC)) ammoToUse = 1_000; // that's 1,000 operations
		mag.useUpAmmo(stack, ctx.inventory, ammoToUse);
		if(calcWear) ItemGunBaseNT.setWear(stack, index, Math.min(ItemGunBaseNT.getWear(stack, index), ctx.config.getDurability(stack)));
	}
	
	private static boolean hitsMachine(EntityPlayer player, int x, int y, int z, int aoe) {
		for(int i = -aoe; i <= aoe; i++) for(int j = -aoe; j <= aoe; j++) for(int k = -aoe; k <= aoe; k++) {
			if(i == 0 && j == 0 && k == 0) continue;
			if(ItemToolAbility.isMachine(player.worldObj, x + i, y + j, z + k) && canBreak(player, x + i, y + j, z + k)) return true;
		}
		return false;
	}

	private static boolean canBreak(EntityPlayer player, int x, int y, int z) {
		World world = player.worldObj;
		Block block = world.getBlock(x, y, z);
		return block.canHarvestBlock(player, world.getBlockMetadata(x, y, z)) && !(block.getBlockHardness(world, x, y, z) == -1.0F && block.getPlayerRelativeBlockHardness(player, world, x, y, z) == 0.0F) && block != ModBlocks.stone_keyhole;
	}

	public static boolean didPlink = false;

	public static void breakExtraBlock(World world, int x, int y, int z, EntityPlayer playerEntity, boolean aimed, boolean quiet, boolean diagonal) {
		if(world.isAirBlock(x, y, z)) return;
		if(!(playerEntity instanceof EntityPlayerMP)) return;

		EntityPlayerMP player = (EntityPlayerMP) playerEntity;
		Block block = world.getBlock(x, y, z);
		int meta = world.getBlockMetadata(x, y, z);
		
		if(!canBreak(player, x, y, z)) {
			if(!didPlink) {
				world.playSoundAtEntity(player, NTMSounds.VANILLA_PLINK, 0.5F, 0.8F + world.rand.nextFloat() * 0.6F);
				didPlink = true;
			}
			return;
			
		}
		
		// extra blocks in a >3x3 area get no sound, only the aimed block keeps it; diagonal extras still show particles
		boolean harvested = harvest(player, x, y, z, block, meta, aimed || !quiet);
		if(harvested) {
			if(aimed) {
				// harvest() skips the miner, so send the aimed block's effect to them directly
				player.playerNetServerHandler.sendPacket(new S28PacketEffect(2001, x, y, z, Block.getIdFromBlock(block) + (meta << 12), false));
			} else if(!quiet) {
				PacketDispatcher.wrapper.sendTo(new ParticleBurstPacket(x, y, z, Block.getIdFromBlock(block), meta), player);
			} else if(diagonal) {
				ItemToolAbility.sendBreakParticles(world, x, y, z, block, meta);
			}
		}
	}

	// tryHarvestBlock always plays the 2001 effect, this copy can skip it
	private static boolean harvest(EntityPlayerMP player, int x, int y, int z, Block block, int meta, boolean effects) {
		World world = player.worldObj;
		BlockEvent.BreakEvent event = ForgeHooks.onBlockBreakEvent(world, player.theItemInWorldManager.getGameType(), player, x, y, z);
		if(event.isCanceled()) return false;

		ItemStack stack = player.getHeldItem();
		if(stack != null && stack.getItem().onBlockStartBreak(stack, x, y, z, player)) return false;

		if(effects) world.playAuxSFXAtEntity(player, 2001, x, y, z, Block.getIdFromBlock(block) + (meta << 12));

		boolean removed;

		if(player.theItemInWorldManager.isCreative()) {
			removed = ItemToolAbility.removeBlock(world, x, y, z, false, player);
			player.playerNetServerHandler.sendPacket(new S23PacketBlockChange(x, y, z, world));
		} else {
			boolean canHarvest = block.canHarvestBlock(player, meta);

			if(stack != null) {
				stack.func_150999_a(world, block, x, y, z, player);
				if(stack.stackSize == 0) player.destroyCurrentEquippedItem();
			}

			removed = ItemToolAbility.removeBlock(world, x, y, z, canHarvest, player);

			if(removed) {
				if(canHarvest) block.harvestBlock(world, player, x, y, z, meta);
				block.dropXpOnBlockBreak(world, x, y, z, event.getExpToDrop());
			}
		}

		return removed;
	}
	
	// this system technically doesn't need to be part of the GunCfg or Receiver or anything, we can just do this and it works the exact same
	public static double getModdableReach(ItemStack stack, double base) {		return XWeaponModManager.eval(base, stack, D_REACH, ModItems.gun_drill, 0); }
	public static float getModdableDTNegation(ItemStack stack, float base) {	return XWeaponModManager.eval(base, stack, F_DTNEG, ModItems.gun_drill, 0); }
	public static float getModdablePiercing(ItemStack stack, float base) {		return XWeaponModManager.eval(base, stack, F_PIERCE, ModItems.gun_drill, 0); }
	public static int getModdableAoE(ItemStack stack, int base) {				return XWeaponModManager.eval(base, stack, I_AOE, ModItems.gun_drill, 0); }
	public static int getModdableHarvestLevel(ItemStack stack, int base) {		return XWeaponModManager.eval(base, stack, I_HARVEST, ModItems.gun_drill, 0); }

	@SuppressWarnings("incomplete-switch") public static BiFunction<ItemStack, GunAnimation, BusAnimation> LAMBDA_DRILL_ANIMS = (stack, type) -> {
		switch(type) {
		case EQUIP: return new BusAnimation()
				.addBus("EQUIP", new BusAnimationSequence().setPos(-1, 0, 0).addPos(0, 0, 0, 750, IType.SIN_DOWN));
		case CYCLE:
			double deploy = HbmAnimations.getRelevantTransformation("DEPLOY")[0];
			double speed = HbmAnimations.getRelevantTransformation("SPEED")[0];
			double spin = HbmAnimations.getRelevantTransformation("SPIN")[0] % 360; // seamlessly continue from the previous animation state
			return new BusAnimation()
					.addBus("DEPLOY", new BusAnimationSequence().setPos(deploy, 0, 0).addPos(1, 0, 0, (int) (500 * (1 - deploy)), IType.SIN_FULL).hold(1000).addPos(0, 0, 0, 500, IType.SIN_FULL))
					.addBus("SPIN", new BusAnimationSequence().setPos(spin, 0, 0).addPos(spin + 360 * 1.5, 0, 0, 1500).addPos(360 * 3, 0, 0, 750 + (int) (1000 * (1D - spin / 360D)), IType.SIN_DOWN))
					.addBus("SPEED", new BusAnimationSequence().setPos(speed, 0, 0).addPos(1, 0, 0, 500).hold(1000).addPos(0, 0, 0, 750 + (int) (1000 * (1D - spin / 360D)), IType.SIN_DOWN));
		case CYCLE_DRY: return new BusAnimation()
				.addBus("DEPLOY", new BusAnimationSequence().addPos(0.25, 0, 0, 250, IType.SIN_FULL).addPos(0, 0, 0, 250, IType.SIN_FULL))
				.addBus("SPIN", new BusAnimationSequence().addPos(360 * 1, 0, 0, 1500, IType.SIN_DOWN))
				.addBus("SPEED", new BusAnimationSequence().addPos(0.75, 0, 0, 250).addPos(0, 0, 0, 1000, IType.SIN_DOWN));
		case INSPECT: return new BusAnimation()
				.addBus("LIFT", new BusAnimationSequence().addPos(-45, 0, 0, 500, IType.SIN_FULL).hold(1000).addPos(0, 0, 0, 500, IType.SIN_DOWN));
		}
		
		return null;
	};
	
	/**
	 * Called by the ModEventHandlerRenderer if the held item is a drill, cancels the tooltip so we an replace it with this.
	 * Should probably make an interface for stuff like this
	 * @param player
	 * @param drill
	 * @param interp
	 */
	@SideOnly(Side.CLIENT)
	public static void drawBlockHighlight(EntityPlayer player, ItemStack drill, float interp) {
		MovingObjectPosition mop = EntityDamageUtil.getMouseOver(player, getModdableReach(drill, 5.0D));
		
		if(mop != null && mop.typeOfHit == mop.typeOfHit.BLOCK) {
			double dX = player.lastTickPosX + (player.posX - player.lastTickPosX) * (double) interp;
			double dY = player.lastTickPosY + (player.posY - player.lastTickPosY) * (double) interp;
			double dZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * (double)interp;
			
			ICustomBlockHighlight.setup();

			int aoe = player.isSneaking() ? 0 : getModdableAoE(drill, 1);
			
			float exp = 0.002F;
			AxisAlignedBB aabb = AxisAlignedBB.getBoundingBox(0, 0, 0, 1, 1, 1);
			RenderGlobal.drawOutlinedBoundingBox(aabb.expand(exp, exp, exp).getOffsetBoundingBox(mop.blockX - dX, mop.blockY - dY, mop.blockZ - dZ), aoe > 0 ? -1 : 0x800000);
			
			if(aoe > 0) {
				aabb = AxisAlignedBB.getBoundingBox(-aoe, -aoe, -aoe, 1 + aoe, 1 + aoe, 1 + aoe);
				RenderGlobal.drawOutlinedBoundingBox(aabb.expand(exp, exp, exp).getOffsetBoundingBox(mop.blockX - dX, mop.blockY - dY, mop.blockZ - dZ), 0x800000);
			}
			
			ICustomBlockHighlight.cleanup();
		}
	}
}
