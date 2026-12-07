package com.hbm.entity.mob;

import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.world.World;

/**
 * Common base for the mod's custom creepers. Vanilla calls its own explode method with
 * invokespecial, so in the dev jar the subclass overrides never run and a plain creeper
 * explosion is used. We call the overridable method ourselves before vanilla's update.
 */
public abstract class EntityCreeperNT extends EntityCreeper {

	public EntityCreeperNT(World world) {
		super(world);
	}

	@Override
	public void onUpdate() {

		if(!worldObj.isRemote && this.isEntityAlive() && this.timeSinceIgnited + (this.func_146078_ca() ? 1 : this.getCreeperState()) >= this.fuseTime) {
			this.func_146077_cc();
		}

		super.onUpdate();
	}
}
