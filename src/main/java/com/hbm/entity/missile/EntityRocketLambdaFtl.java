package com.hbm.entity.missile;

import net.minecraft.world.World;

public class EntityRocketLambdaFtl extends EntityRocketLambda {

	public EntityRocketLambdaFtl(World world) {
		super(world);
	}

	@Override
	protected boolean balefireFlame() {
		return true;
	}
}
