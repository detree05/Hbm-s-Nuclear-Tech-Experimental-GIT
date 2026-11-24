package com.hbm.dim.orbit;

import com.hbm.dim.SkyFrameState;
import com.hbm.render.world.RenderOrbitSky;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.Vec3;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.WorldChunkManagerHell;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.client.IRenderHandler;

public class WorldProviderOrbit extends WorldProvider {

	// Mirrors of SkyFrameState (the single source of truth), refreshed once per frame in updateSky
	private double eclipseAmount;
	private float celestialAngle;

	@SideOnly(Side.CLIENT)
	private IRenderHandler skyRenderer;

	public float getSunPower(int x, int z) {
		OrbitalStation station = OrbitalStation.getStationFromPosition(x, z);

		double progress = station.getTransferProgress(0);
		float sunPower = station.orbiting.getSunPower();
		if(progress > 0) {
			return (float)(sunPower + (station.target.getSunPower() - sunPower) * progress);
		}

		double eclipseAmount = station.getEclipseAmount(worldObj);

		return sunPower * (1 - (float)eclipseAmount);
	}

	// Client memoises the eclipse per frame in updateSky; the server reads it off the station, which caches per tick
	public double getEclipseAmount(int x, int z) {
		if(worldObj == null) return 0;
		if(worldObj.isRemote) return eclipseAmount;
		return OrbitalStation.getStationFromPosition(x, z).getEclipseAmount(worldObj);
	}

	@Override
	public void registerWorldChunkManager() {
		this.worldChunkMgr = new WorldChunkManagerHell(BiomeGenOrbit.biome, 0.0F);
	}

	@Override
	public String getDimensionName() {
		return "Orbit";
	}

	@Override
	public IChunkProvider createChunkGenerator() {
		return new ChunkProviderOrbit(this.worldObj);
	}

	@Override
	public void updateWeather() {
		isHellWorld = !worldObj.isRemote;

		worldObj.prevRainingStrength = 0.0F;
		worldObj.rainingStrength = 0.0F;
		worldObj.prevThunderingStrength = 0.0F;
		worldObj.thunderingStrength = 0.0F;
	}

	// This is called once, at the beginning of every frame
	// so we use this to memoise expensive calcs.
	// The calculation itself lives in SkyFrameState (which also feeds the sky renderer); we only mirror
	// the two values the provider needs, so that calculateCelestialAngle never calls back into it.
	@SideOnly(Side.CLIENT)
	protected void updateSky(float partialTicks) {
		if(worldObj == null) return;

		SkyFrameState frame = SkyFrameState.get(worldObj, partialTicks);
		celestialAngle = frame.getSolarAngle();
		eclipseAmount = frame.getEclipseAmount();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Vec3 getFogColor(float x, float y) {
		return Vec3.createVectorHelper(0, 0, 0);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public Vec3 getSkyColor(Entity camera, float partialTicks) {
		// getSkyColor is called first on every frame, so if you want to memoise anything, do it here
		updateSky(partialTicks);

		return Vec3.createVectorHelper(0, 0, 0);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float[] calcSunriseSunsetColors(float solarAngle, float partialTicks) {
		return null;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getStarBrightness(float par1) {
		// Stars look cool in orbit, but obvs at Moho we don't want the big fuckoff sun to not extinguish
		// Stars become visible during the day part of orbit just before Kerbin
		// And are fully visible during the day beyond the orbit of Duna
		float distanceStart = 9_000_000;
		float distanceEnd = 30_000_000;

		OrbitalStation station = OrbitalStation.clientStation;
		if(station == null || station.orbiting == null || station.target == null) return 0;

		double progress = station.getTransferProgress(par1);
		float semiMajorAxisKm = (float)station.orbiting.getPlanet().semiMajorAxisKm;
		if(progress > 0) {
			semiMajorAxisKm = (float)(semiMajorAxisKm + (station.target.getPlanet().semiMajorAxisKm - semiMajorAxisKm) * MathHelper.clamp_double(progress, 0, 1));
		}

		float distanceFactor = MathHelper.clamp_float((semiMajorAxisKm - distanceStart) / (distanceEnd - distanceStart), 0F, 1F);

		float starBrightness = (float)eclipseAmount;

		return MathHelper.clamp_float(starBrightness, distanceFactor, 1F);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getSunBrightness(float par1) {
		return 1.0F - (float)eclipseAmount;
	}

	@Override
	public boolean canDoLightning(Chunk chunk) {
		return false;
	}

	@Override
	public boolean canDoRainSnowIce(Chunk chunk) {
		return false;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public float getCloudHeight() {
		return -99999;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IRenderHandler getSkyRenderer() {
		if(skyRenderer == null) skyRenderer = new RenderOrbitSky();
		return skyRenderer;
	}

	// Just fetches a memoised angle instead, for speed
	@Override
	public float calculateCelestialAngle(long worldTime, float partialTicks) {
		return celestialAngle;
	}

	@Override
	public int getRespawnDimension(EntityPlayerMP player) {
		return 0;
	}

	@Override
	public boolean canRespawnHere() {
		return false;
	}

}
