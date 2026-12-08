package com.hbm.render.world.weather;

import java.util.Random;

import com.hbm.config.ClientConfig;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Distance fog of snowfall and dust storms: white where it snows, the colour of the sand where dust blows.
 * Its strength follows the share of snowing or dusty columns around the camera, the rain strength and how open the sky
 * is above the camera. ModEventHandlerRenderer pulls the fog in to visibility() and tints it, WorldProviderCelestial
 * tints the sky.
 */
@SideOnly(Side.CLIENT)
public class WeatherFog {

	private final Random random = new Random();

	private float snowShare; // running share of sampled columns where it snows
	private float dustShare; // running share of sampled columns where dust blows

	private float snow; // snow fog strength, 0..1
	private float prevSnow;
	private float dust; // dust fog strength, 0..1
	private float prevDust;

	private float dustRed = 1F; // running colour of the dusty columns
	private float dustGreen = 1F;
	private float dustBlue = 1F;

	void reset() {
		snowShare = 0F;
		dustShare = 0F;
		snow = 0F;
		prevSnow = 0F;
		dust = 0F;
		prevDust = 0F;
		dustRed = 1F;
		dustGreen = 1F;
		dustBlue = 1F;
	}

	void tick(World world, EntityLivingBase camera, WeatherSpawner spawner) {
		prevSnow = snow;
		prevDust = dust;

		int cameraX = MathHelper.floor_double(camera.posX);
		int cameraY = MathHelper.floor_double(camera.posY);
		int cameraZ = MathHelper.floor_double(camera.posZ);

		// a few random columns within 32 blocks per tick; the running shares smooth over about a second
		for(int i = 0; i < 4; i++) {
			int x = MathHelper.floor_double(camera.posX + (random.nextDouble() * 2D - 1D) * 32D);
			int z = MathHelper.floor_double(camera.posZ + (random.nextDouble() * 2D - 1D) * 32D);

			if(world.getChunkFromBlockCoords(x, z).isEmpty()) continue;

			int height = world.getPrecipitationHeight(x, z);
			BiomeGenBase biome = world.getBiomeGenForCoords(x, z);
			WeatherFX.Column column = spawner.column(world, biome, x, height, z);

			// snow or rain is decided at the camera's altitude, where the air one looks through is
			boolean snowing = column != null && column != WeatherFX.Column.DUST && spawner.snows(world, biome, x, cameraY, z);

			snowShare += ((snowing ? 1F : 0F) - snowShare) * 0.01F;
			dustShare += ((column == WeatherFX.Column.DUST ? 1F : 0F) - dustShare) * 0.01F;

			if(column == WeatherFX.Column.DUST) {
				Vec3 color = spawner.dustColor(world, biome, x, height, z);
				dustRed += ((float) color.xCoord - dustRed) * 0.05F;
				dustGreen += ((float) color.yCoord - dustGreen) * 0.05F;
				dustBlue += ((float) color.zCoord - dustBlue) * 0.05F;
			}
		}

		// open sky above the camera: none in caves and above the clouds, little indoors
		float exposure = Math.max(0, world.getSavedLightValue(EnumSkyBlock.Sky, cameraX, cameraY, cameraZ) - 7) / 8F;
		if(camera.posY > world.provider.getCloudHeight()) exposure = 0F;

		float strength = ClientConfig.WEATHER_FOG.get() ? world.getRainStrength(1F) * exposure : 0F;
		snow += (snowShare * strength - snow) * 0.05F;
		dust += (dustShare * strength - dust) * 0.05F;
	}

	private float snow(float partialTicks) {
		return prevSnow + (this.snow - prevSnow) * partialTicks;
	}

	private float dust(float partialTicks) {
		return prevDust + (this.dust - prevDust) * partialTicks;
	}

	/**
	 * 0..1: how much weather fog there is at the camera.
	 */
	public float amount(float partialTicks) {
		return Math.min(1F, snow(partialTicks) + dust(partialTicks));
	}

	/**
	 * How far one sees through it, in blocks: 64 in snowfall, 48 in a dust storm, half of that in a thunderstorm.
	 */
	public float visibility(World world, float partialTicks) {
		float snowAmount = snow(partialTicks);
		float dustAmount = dust(partialTicks);

		float total = snowAmount + dustAmount;
		float distance = total > 0F ? (snowAmount * 64F + dustAmount * 48F) / total : 64F;

		return distance * (1F - 0.5F * world.getWeightedThunderStrength(partialTicks));
	}

	/**
	 * A fog or sky colour pulled towards the weather colour by amount(): light grey snow (the rain colour on bodies whose rain
	 * is not water) or the dust colour, lit by daylight only (vanilla's rain darkening of the fog would turn the snow grey).
	 */
	public Vec3 tint(World world, float partialTicks, double red, double green, double blue) {
		float amount = amount(partialTicks);
		if(amount <= 0F) return Vec3.createVectorHelper(red, green, blue);

		float snowAmount = snow(partialTicks);
		float dustAmount = dust(partialTicks);
		float total = snowAmount + dustAmount;

		Vec3 snowColor = WeatherParticles.getForeignRainColor(world);
		// snow fog is a light grey, pure white looked too bright
		double snowRed = snowColor == null ? 0.85D : snowColor.xCoord;
		double snowGreen = snowColor == null ? 0.85D : snowColor.yCoord;
		double snowBlue = snowColor == null ? 0.85D : snowColor.zCoord;

		double targetRed = (snowRed * snowAmount + dustRed * dustAmount) / total;
		double targetGreen = (snowGreen * snowAmount + dustGreen * dustAmount) / total;
		double targetBlue = (snowBlue * snowAmount + dustBlue * dustAmount) / total;

		// daylight on the snow or dust: vanilla's day curve for fog, without its rain darkening, so a snowstorm stays white by day and dark at night
		float day = MathHelper.clamp_float(MathHelper.cos(world.getCelestialAngle(partialTicks) * (float) Math.PI * 2F) * 2F + 0.5F, 0F, 1F);
		double brightness = day * 0.94D + 0.06D;

		return Vec3.createVectorHelper(
			red + (targetRed * brightness - red) * amount,
			green + (targetGreen * brightness - green) * amount,
			blue + (targetBlue * brightness - blue) * amount
		);
	}
}
