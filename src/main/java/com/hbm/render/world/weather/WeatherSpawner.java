package com.hbm.render.world.weather;

import java.util.Random;

import com.hbm.blocks.ModBlocks;
import com.hbm.config.ClientConfig;
import com.hbm.entity.effect.EntityFalloutRain;
import com.hbm.world.biome.BiomeGenCraterBase;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;

@SideOnly(Side.CLIENT)
class WeatherSpawner {

	private final Random random = new Random();

	private boolean raining; // whether it rains this tick
	private int afterRainTicks; // ticks of after-rain fog left
	private int soundCounter; // ticks since the last weather sound, like vanilla rainSoundCounter

	void reset() {
		raining = false;
		afterRainTicks = 0;
		soundCounter = 0;
	}

	void tick(World world, EntityLivingBase camera, WeatherParticles particles) {
		float rainStrength = world.getRainStrength(1F);
		boolean nowRaining = rainStrength > 0F;

		if(nowRaining != raining) {
			afterRainTicks = nowRaining ? 0 : random.nextInt(6000);
			raining = nowRaining;
		} else if(afterRainTicks > 0) {
			afterRainTicks--;
		}

		Minecraft mc = Minecraft.getMinecraft();

		int amount = MathHelper.clamp_int(ClientConfig.WEATHER_PARTICLE_AMOUNT.get(), 0, WeatherParticles.CAPACITY);
		int particleSetting = mc.gameSettings.particleSetting;
		if(particleSetting == 1) amount /= 2;
		else if(particleSetting == 2) amount /= 4;
		if(!mc.gameSettings.fancyGraphics) amount /= 2;

		double speedX = camera.posX - camera.lastTickPosX;
		double speedY = camera.posY - camera.lastTickPosY;
		double speedZ = camera.posZ - camera.lastTickPosZ;
		double speed = Math.sqrt(speedX * speedX + speedY * speedY + speedZ * speedZ);

		float thunder = world.getWeightedThunderStrength(1F);
		boolean storm = thunder > 0F && rainStrength > 0.9F;
		boolean fallout = underFallout(world, camera);

		// noon fog colour of the dimension (celestial bodies tint it); the lightmap darkens it at night; null = fog off
		Vec3 fogColor = ClientConfig.WEATHER_FOG.get() ? world.provider.getFogColor(0F, 1F) : null;

		spawnSurface(world, camera, particles, WeatherFX.Spawn.SURFACE, amount / 200F, WeatherParticles.surfaceRange(), amount, thunder, fogColor);

		if(raining) {
			playSound(world, camera, rainStrength);

			spawnSurface(world, camera, particles, WeatherFX.Spawn.GROUND, amount / 50F, WeatherParticles.radius(), amount, thunder, null);
		}

		if(!raining && !fallout) return;

		float density = amount / 25F * (1F + 0.5F * thunder) * (1F + 2F * (float) speed);
		int attempts = (int) density;
		if(random.nextFloat() < density - attempts) attempts++;

		Vec3 foreign = WeatherParticles.getForeignRainColor(world);

		int radius = WeatherParticles.radius();

		for(int attempt = 0; attempt < attempts; attempt++) {
			if(particles.count() >= amount) break;

			double dirX = random.nextGaussian();
			double dirY = random.nextGaussian();
			double dirZ = random.nextGaussian();
			double dirLength = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);

			if(dirLength < 1.0E-4D) continue;

			dirX /= dirLength;
			dirY /= dirLength;
			dirZ /= dirLength;

			if(speed < 0.8D) dirY = Math.abs(dirY);

			double distance = radius * random.nextFloat();
			double particleX = camera.posX + dirX * distance;
			double particleY = camera.posY + dirY * distance;
			double particleZ = camera.posZ + dirZ * distance;

			int blockX = MathHelper.floor_double(particleX);
			int blockZ = MathHelper.floor_double(particleZ);
			if(world.getChunkFromBlockCoords(blockX, blockZ).isEmpty()) continue;
			int height = world.getPrecipitationHeight(blockX, blockZ);

			if(particleY < height) continue;
			if(particleY > world.provider.getCloudHeight()) continue;

			BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);

			if(fallout) spawnKind(particles, WeatherFX.Spawn.SKY, null, particleX, particleY, particleZ, 1F, 1F, 1F, random.nextFloat(), false, thunder, amount, biome);

			if(!raining) continue;

			WeatherFX.Column column = column(world, biome, blockX, height, blockZ);

			if(column == null) continue;

			float chance = random.nextFloat();

			Vec3 color = column == WeatherFX.Column.DUST ? dustColor(world, biome, blockX, height, blockZ) : (foreign != null ? foreign : (column == WeatherFX.Column.SNOW ? Vec3.createVectorHelper(1D, 1D, 1D) : WeatherAtlas.INSTANCE.getWaterRainColor(world, blockX, blockZ)));
			float red = (float) color.xCoord;
			float green = (float) color.yCoord;
			float blue = (float) color.zCoord;
			spawnKind(particles, WeatherFX.Spawn.SKY, column, particleX, particleY, particleZ, red, green, blue, chance, storm, thunder, amount, biome);
		}
	}

	// the camera stands inside a fallout cloud, same test as RenderFallout
	private boolean underFallout(World world, EntityLivingBase camera) {
		for(Object o : world.loadedEntityList) {
			if(o instanceof EntityFalloutRain) {
				EntityFalloutRain e = (EntityFalloutRain) o;
				double scale = e.getScale();
				if(camera.getDistanceSqToEntity(e) <= scale * scale) return true;
			}
		}

		return false;
	}

	// one sound every two or three ticks at a random spot near the camera where precipitation lands, like vanilla rain;
	// snow and sandstorm sounds are from Particle Rain
	private void playSound(World world, EntityLivingBase camera, float rainStrength) {
		if(random.nextInt(3) >= soundCounter++) return;
		soundCounter = 0;

		int cameraX = MathHelper.floor_double(camera.posX);
		int cameraY = MathHelper.floor_double(camera.posY);
		int cameraZ = MathHelper.floor_double(camera.posZ);
		boolean roofed = world.getPrecipitationHeight(cameraX, cameraZ) > cameraY;

		for(int attempt = 0; attempt < 10; attempt++) {
			int x = cameraX + random.nextInt(10) - random.nextInt(10);
			int z = cameraZ + random.nextInt(10) - random.nextInt(10);

			if(world.getChunkFromBlockCoords(x, z).isEmpty()) continue;

			int height = world.getPrecipitationHeight(x, z);

			if(Math.abs(height - cameraY) > 10 || height > world.provider.getCloudHeight()) continue;

			// heard through the roof: muffled, lower pitch
			boolean above = roofed && height > camera.posY + 1D;
			BiomeGenBase biome = world.getBiomeGenForCoords(x, z);
			String sound;
			float soundVolume;

			if(biome.canSpawnLightningBolt() || biome.getEnableSnow()) {
				boolean snow = snows(world, biome, x, height, z);

				if(snow) {
					sound = "hbm:weather.snow";
					soundVolume = 0.1F;
				} else {
					sound = "hbm:weather.rain";
					soundVolume = above ? 0.1F : 0.2F;
				}
			} else if(biome.temperature > 0.25F) {
				// dry biome: sandstorm, but not in cold deserts
				sound = above ? "hbm:weather.sandstormAbove" : "hbm:weather.sandstorm";
				soundVolume = 0.1F;
			} else {
				continue;
			}

			world.playSound(x + random.nextFloat(), height + 0.1D, z + random.nextFloat(), sound, soundVolume * rainStrength, above ? 0.5F : 1F, false);
			return;
		}
	}

	private void spawnSurface(World world, EntityLivingBase camera, WeatherParticles particles, WeatherFX.Spawn spawn, float density, int range, int amount, float thunder, Vec3 fogColor) {
		int attempts = (int) density;
		if(random.nextFloat() < density - attempts) attempts++;

		for(int attempt = 0; attempt < attempts; attempt++) {
			if(particles.count() >= amount) break;

			double x = camera.posX + (random.nextDouble() - random.nextDouble()) * range;
			double z = camera.posZ + (random.nextDouble() - random.nextDouble()) * range;
			int blockX = MathHelper.floor_double(x);
			int blockZ = MathHelper.floor_double(z);

			if(world.getChunkFromBlockCoords(blockX, blockZ).isEmpty()) continue;

			int height = world.getPrecipitationHeight(blockX, blockZ);
			BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
			WeatherFX.Column column = column(world, biome, blockX, height, blockZ);
			Vec3 color;

			if(column == WeatherFX.Column.DUST) {
				// craters: no dust haze, only the small dust
				if(spawn == WeatherFX.Spawn.SURFACE && biome instanceof BiomeGenCraterBase) continue;
				color = dustColor(world, biome, blockX, height, blockZ);
			} else if(column == WeatherFX.Column.RAIN && fogColor != null && soil(world, blockX, height, blockZ)) {
				color = fogColor;
			} else {
				continue;
			}

			double y = spawn == WeatherFX.Spawn.SURFACE ? height + random.nextDouble() + 0.1D : height + 0.01D;

			float chance = random.nextFloat();
			float red = (float) color.xCoord;
			float green = (float) color.yCoord;
			float blue = (float) color.zCoord;

			spawnKind(particles, spawn, column, x, y, z, red, green, blue, chance, false, thunder, amount, biome);
		}
	}

	private void spawnKind(WeatherParticles particles, WeatherFX.Spawn spawn, WeatherFX.Column column, double x, double y, double z, float red, float green, float blue, float chance, boolean storm, float thunder, int amount, BiomeGenBase biome) {
		particles.wind(x, y, z);
		double baseWindX = particles.windX * 49D;
		double baseWindZ = particles.windZ * 49D;

		// craters get half the dust density
		float densityScale = column == WeatherFX.Column.DUST && biome instanceof BiomeGenCraterBase ? 0.5F : 1F;

		for(int k = 0; k < WeatherParticles.FX.length; k++) {
			if(particles.count() >= amount) break;

			WeatherFX fx = WeatherParticles.FX[k];

			if(fx.spawn != spawn) continue;
			if(fx.column != column) continue;
			if(!allowed(fx.weather, biome)) continue;
			if(fx.storm && !storm) continue;
			if(fx.density * densityScale <= chance) continue;

			float multiplier = fx.windMultiplier(thunder);
			float velocityX = (float) (baseWindX * multiplier);
			float velocityZ = (float) (baseWindZ * multiplier);
			float velocityY = spawn == WeatherFX.Spawn.SKY ? -fx.fallSpeed : fx.bounce;
			int sprite = fx.firstSprite + random.nextInt(fx.spriteCount);
			float spin = fx.spin * (random.nextFloat() * 2F - 1F);

			float roll = fx.shape == WeatherFX.Shape.HORIZONTAL ? (float) (Math.PI / 2D) * random.nextInt(4) : 0F;

			particles.add(fx, x, y, z, velocityX, velocityY, velocityZ, sprite, red, green, blue, spin, roll);
		}
	}

	// RAIN kinds need rain; fog lies in wet and spooky biomes at any weather and, for a while after rain, everywhere but plains and mountains
	private boolean allowed(WeatherFX.Weather weather, BiomeGenBase biome) {
		switch(weather) {
		case ALWAYS:
			return BiomeDictionary.isBiomeOfType(biome, Type.WET) || BiomeDictionary.isBiomeOfType(biome, Type.SPOOKY);
		case AFTER_RAIN:
			return afterRainTicks > 0 && !BiomeDictionary.isBiomeOfType(biome, Type.PLAINS) && !BiomeDictionary.isBiomeOfType(biome, Type.MOUNTAIN);
		case FALLOUT:
			// ash is only sampled under a fallout cloud
			return true;
		default:
			return raining;
		}
	}

	WeatherFX.Column column(World world, BiomeGenBase biome, int x, int height, int z) {
		if(!biome.canSpawnLightningBolt() && !biome.getEnableSnow()) {
			// craters get an ash storm
			return (biome instanceof BiomeGenCraterBase || dusty(world, x, height, z)) ? WeatherFX.Column.DUST : null;
		}

		return snows(world, biome, x, height, z) ? WeatherFX.Column.SNOW : WeatherFX.Column.RAIN;
	}

	// cold enough at this height for precipitation to fall as snow (vanilla's 0.15 threshold)
	boolean snows(World world, BiomeGenBase biome, int x, int height, int z) {
		float temperature = biome.getFloatTemperature(x, height, z);
		return world.getWorldChunkManager().getTemperatureAtHeight(temperature, height) < 0.15F;
	}

	// ground that fog lies on
	private boolean soil(World world, int x, int height, int z) {
		Block block = world.getBlock(x, height - 1, z);
		Material material = block.getMaterial();
		return material == Material.grass || material == Material.ground || block == Blocks.stone;
	}

	private boolean dusty(World world, int x, int height, int z) {
		Block block = world.getBlock(x, height - 1, z);
		int meta = world.getBlockMetadata(x, height - 1, z);

		if(block.getMaterial() == Material.sand) return true;
		if(block == Blocks.hardened_clay || block == Blocks.stained_hardened_clay || block == Blocks.sandstone) return true;

		return block == Blocks.dirt && meta == 1;
	}

	Vec3 dustColor(World world, BiomeGenBase biome, int x, int height, int z) {
		Block block = world.getBlock(x, height - 1, z);
		int meta = world.getBlockMetadata(x, height - 1, z);
		int color = block.getMapColor(meta).colorValue;

		// fallout ash and craters use the ash texture colour
		if(block == ModBlocks.fallout || biome instanceof BiomeGenCraterBase) color = 0x4D514C;

		float factor = 0.8F + 0.2F * random.nextFloat();
		float red = (color >> 16 & 255) / 255F * factor;
		float green = (color >> 8 & 255) / 255F * factor;
		float blue = (color & 255) / 255F * factor;

		return Vec3.createVectorHelper(red, green, blue);
	}
}
