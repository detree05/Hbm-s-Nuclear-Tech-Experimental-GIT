package com.hbm.blocks;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.IProjectile;
import net.minecraft.world.World;

public class BlockAmethyst extends Block {

	private static final Map<Entity, CrystalState> CRYSTAL_STATES = Collections.synchronizedMap(new WeakHashMap<Entity, CrystalState>());

	public BlockAmethyst() {
		super(Material.rock);
		this.setHardness(1.5F);
		this.setResistance(1.5F);
		this.setStepSound(ModSoundTypes.amethyst);
		this.setHarvestLevel("pickaxe", 0);
	}

	@Override
	public void onEntityWalking(World world, int x, int y, int z, Entity entity) {
		CrystalState state = CRYSTAL_STATES.get(entity);
		if(state == null) {
			state = new CrystalState();
			CRYSTAL_STATES.put(entity, state);
		}

		int ticks = entity.ticksExisted;
		if(ticks >= state.lastTick + 20) {
			state.intensity *= Math.pow(0.997D, ticks - state.lastTick);
			state.intensity = Math.min(1F, state.intensity + 0.07F);

			float pitch = 0.5F + state.intensity * world.rand.nextFloat() * 1.2F;
			float volume = 0.1F + state.intensity * 1.2F;
			state.lastTick = ticks;
			entity.playSound("hbm:block.amethyst.chime", volume, pitch);
		}
	}

	@Override
	public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
		if(world.isRemote || !(entity instanceof IProjectile)) return;

		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "hbm:block.amethyst.step", 1F, 0.5F + world.rand.nextFloat() * 1.2F);
		world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "hbm:block.amethyst.chime", 1F, 0.5F + world.rand.nextFloat() * 1.2F);
	}

	private static class CrystalState {
		float intensity;
		int lastTick;
	}
}
