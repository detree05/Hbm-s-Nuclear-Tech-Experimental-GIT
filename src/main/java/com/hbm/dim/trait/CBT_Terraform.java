package com.hbm.dim.trait;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.CelestialState;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.inventory.fluid.Fluids;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Terraforming progress of a body. {@link #progress} is greening, {@link #water} is how full
 * the hydrosphere is; both run from 0 to 1.
 */
public class CBT_Terraform extends CelestialBodyTrait {

	public float progress;
	public float water;

	@Override
	public CBT_Terraform copy() {
		CBT_Terraform copy = new CBT_Terraform();
		copy.progress = progress;
		copy.water = water;
		return copy;
	}

	/** Sets both values through the celestial state, clamped to 0..1. */
	public static void set(World world, CelestialBody body, float progress, float water) {
		float clampedProgress = MathHelper.clamp_float(progress, 0.0F, 1.0F);
		float clampedWater = MathHelper.clamp_float(water, 0.0F, 1.0F);

		CelestialState.edit(world, body, CBT_Terraform.class, terraform -> {
			terraform.progress = clampedProgress;
			terraform.water = clampedWater;
		});

		if(clampedWater >= 1.0F) {
			CelestialState.setTrait(world, body, new CBT_Liquid(Fluids.WATER));
		}
	}

	public static float progressOf(World world) {
		CBT_Terraform trait = CelestialState.getTrait(world, CelestialRegistry.getBody(world), CBT_Terraform.class);
		return trait != null ? trait.progress : 0.0F;
	}

	public static float waterOf(World world) {
		CBT_Terraform trait = CelestialState.getTrait(world, CelestialRegistry.getBody(world), CBT_Terraform.class);
		return trait != null ? trait.water : 0.0F;
	}

	// Whether the body supports terraforming at all; currently only Mun does
	public static boolean isTerraformable(CelestialBody body) {
		return body != null && "mun".equals(body.id);
	}

	// Whether the atmosphere can support plant growth: breathable and not toxic
	public static boolean isGrowthAllowed(World world, CelestialBody body) {
		CBT_Atmosphere atmosphere = CelestialState.getTrait(world, body, CBT_Atmosphere.class);
		return ChunkAtmosphereManager.proxy.canBreathe(atmosphere) && !ChunkAtmosphereManager.proxy.isToxic(atmosphere);
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		nbt.setFloat("progress", progress);
		nbt.setFloat("water", water);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		progress = nbt.getFloat("progress");
		water = nbt.getFloat("water");
	}

	@Override
	public void writeToBytes(ByteBuf buf) {
		buf.writeFloat(progress);
		buf.writeFloat(water);
	}

	@Override
	public void readFromBytes(ByteBuf buf) {
		progress = buf.readFloat();
		water = buf.readFloat();
	}
}
