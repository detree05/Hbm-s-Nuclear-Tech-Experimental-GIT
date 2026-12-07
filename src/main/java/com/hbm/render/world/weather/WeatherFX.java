package com.hbm.render.world.weather;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public enum WeatherFX {

	RAIN(0.9F, 0.4F, 0.8F, 0.75F, WeatherAtlas.RAIN, 16, 1F, false, Column.RAIN, Shape.STRETCHED, 0F),
	HEAVY_RAIN(1F, 0.4F, 0.8F, 0.75F, WeatherAtlas.HEAVY_RAIN, 4, 1F, true, Column.RAIN, Shape.STRETCHED, 0F),
	SNOW(0.05F, 0.01F, 0.1F, 0.75F, WeatherAtlas.SNOW, 16, 0.5F, false, Column.SNOW, Shape.FACING, 0.4F),
	HEAVY_SNOW(0.1F, 0.01F, 0.1F, 0.75F, WeatherAtlas.HEAVY_SNOW, 4, 0.4F, true, Column.SNOW, Shape.FACING, 0F),
	// fallout ash: falls under a fallout cloud at any weather, not tinted
	ASH(0.08F, 0.05F, 0.05F, 0.75F, WeatherAtlas.ASH, 16, 0.6F, false, null, Shape.FACING, 0.3F, Spawn.SKY, 0F, 0, 1F, 0F, Weather.FALLOUT),
	DUST(0.1F, 0.7F, 1F, 0.25F, WeatherAtlas.DUST, 3, 1F, false, Column.DUST, Shape.FACING, 0.1F),
	SKITTERING_DUST(0.5F, 0.8F, 1F, 0.2F, WeatherAtlas.DUST, 3, 0.2F, false, Column.DUST, Shape.FACING, 1F, Spawn.GROUND, 0.15F, 60, 1F, 0F, Weather.RAIN),
	DUST_HAZE(0.1F, 0.5F, 0.8F, 0.2F, WeatherAtlas.CLOUD, 1, 1F, false, Column.DUST, Shape.FACING, 0.1F, Spawn.SURFACE, 0.15F, 100, 0.4F, 1F, Weather.RAIN),
	// low fog: still, 250 ticks, grows with distance
	FOG(0F, 0F, 0F, 2F, WeatherAtlas.CLOUD, 1, 0.5F, false, Column.RAIN, Shape.HORIZONTAL, 0F, Spawn.SURFACE, 0F, 250, 0.15F, 0.1F, Weather.ALWAYS),
	VERTICAL_FOG(0F, 0F, 0F, 2F, WeatherAtlas.CLOUD, 1, 0.5F, false, Column.RAIN, Shape.VERTICAL, 0F, Spawn.SURFACE, 0F, 250, 0.15F, 0.1F, Weather.ALWAYS),
	FOG_AFTER_RAIN(0F, 0F, 0F, 2F, WeatherAtlas.CLOUD, 1, 0.5F, false, Column.RAIN, Shape.HORIZONTAL, 0F, Spawn.SURFACE, 0F, 250, 0.15F, 0.1F, Weather.AFTER_RAIN),
	VERTICAL_FOG_AFTER_RAIN(0F, 0F, 0F, 2F, WeatherAtlas.CLOUD, 1, 0.5F, false, Column.RAIN, Shape.VERTICAL, 0F, Spawn.SURFACE, 0F, 250, 0.15F, 0.1F, Weather.AFTER_RAIN);

	// which sampled columns this kind appears in: rainy biome, cold rainy biome, dry biome on sand-like ground
	public enum Column { RAIN, SNOW, DUST }

	// quad along the velocity, billboard facing the camera with roll, flat quad lying level, upright quad turned to the camera around Y only
	public enum Shape { STRETCHED, FACING, HORIZONTAL, VERTICAL }

	// sphere around the camera, just above column tops within WEATHER_SURFACE_RANGE, on column tops within WEATHER_PARTICLE_DISTANCE
	public enum Spawn { SKY, SURFACE, GROUND }

	// when the kind spawns: while it rains (alpha follows the rain strength), at any weather, for a while after the rain stops; ALWAYS and AFTER_RAIN kinds are fog: they fade in and out over their lifetime and darken while it rains; FALLOUT: while the camera stands under a fallout cloud
	public enum Weather { RAIN, ALWAYS, AFTER_RAIN, FALLOUT }

	// falling speed; for bouncing kinds it is the gravity factor (vy -= 0.04 * fallSpeed per tick)
	public final float fallSpeed;
	public final float wind;
	public final float stormWind;
	public final float size;
	public final int firstSprite;
	public final int spriteCount;
	// chance that one spawn sample makes this kind
	public final float density;
	// true = only while it storms
	public final boolean storm;
	// which sampled columns this kind appears in, null = every column (ash)
	public final Column column;
	// how the quad is oriented
	public final Shape shape;
	// largest roll change per block travelled
	public final float spin;
	// where particles spawn
	public final Spawn spawn;
	// 0 = squashes on any hit; above 0 = gravity physics and bounces
	public final float bounce;
	// ticks before the particle is removed, 0 = until it hits or leaves the range
	public final int lifetime;
	// alpha multiplier for this kind
	public final float opacity;
	// drawn size = size * (1 + distanceScaling * distance to camera)
	public final float distanceScaling;
	// when the kind spawns, see Weather
	public final Weather weather;

	private WeatherFX(float fallSpeed, float wind, float stormWind, float size, int firstSprite, int spriteCount, float density, boolean storm, Column column, Shape shape, float spin) {
		this(fallSpeed, wind, stormWind, size, firstSprite, spriteCount, density, storm, column, shape, spin, Spawn.SKY, 0F, 0, 1F, 0F, Weather.RAIN);
	}

	private WeatherFX(float fallSpeed, float wind, float stormWind, float size, int firstSprite, int spriteCount, float density, boolean storm, Column column, Shape shape, float spin, Spawn spawn, float bounce, int lifetime, float opacity, float distanceScaling, Weather weather) {
		this.fallSpeed = fallSpeed;
		this.wind = wind;
		this.stormWind = stormWind;
		this.size = size;
		this.firstSprite = firstSprite;
		this.spriteCount = spriteCount;
		this.density = density;
		this.storm = storm;
		this.column = column;
		this.shape = shape;
		this.spin = spin;
		this.spawn = spawn;
		this.bounce = bounce;
		this.lifetime = lifetime;
		this.opacity = opacity;
		this.distanceScaling = distanceScaling;
		this.weather = weather;
	}

	public float windMultiplier(float thunder) {
		return wind + (stormWind - wind) * thunder;
	}
}
