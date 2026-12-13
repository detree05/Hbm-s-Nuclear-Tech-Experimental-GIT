package com.hbm.entity.missile;

import com.hbm.items.ModItems;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class EntityRocketLambdaFtl extends EntityRocketLambda {

	public EntityRocketLambdaFtl(World world) {
		super(world);
	}

	@Override
	protected ItemStack getRocketItem() {
		return new ItemStack(ModItems.missile_lambda_ftl);
	}

	@Override
	protected boolean balefireFlame() {
		return true;
	}
}
