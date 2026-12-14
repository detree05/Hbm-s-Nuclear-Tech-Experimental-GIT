package com.hbm.sound;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.main.NTMSounds;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public class FluorescentHum {

	public static final FluorescentHum INSTANCE = new FluorescentHum();

	private static final int RANGE = 12; // audible distance in blocks and scan half-size
	private static final int SCAN_INTERVAL = 10; // ticks between lamp scans
	private static final float VOLUME = 0.03F; // one lamp at distance 0
	private static final float MAX_VOLUME = 0.06F; // cap for any number of lamps
	private static final double EMITTER_DISTANCE = 8D; // blocks; must stay below RANGE
	private static final double SPREAD = 2D; // blocks the virtual source is lifted
	private static final int SIDE = 2 * RANGE + 1;
	private static final int PAD = SIDE + 2;
	private static final int CELLS = PAD * PAD * PAD;
	private static final int[] STEPS = {1, -1, PAD, -PAD, PAD * PAD, -PAD * PAD};

	private final List<int[]> lamps = new ArrayList<int[]>();
	private final boolean[] lit = new boolean[CELLS];
	private final int[] queue = new int[CELLS];
	private World lastWorld;
	private int scanTimer;
	private LampSound sound;

	private FluorescentHum() {}

	private void silence() {
		if(sound != null) {
			sound.stop();
			sound = null;
		}
	}

	@SubscribeEvent
	public void onClientTick(ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;

		Minecraft mc = Minecraft.getMinecraft();
		if(mc.isGamePaused()) return;

		if(mc.theWorld == null || mc.thePlayer == null) {
			silence();
			lastWorld = null;
			return;
		}

		World world = mc.theWorld;
		EntityClientPlayerMP player = mc.thePlayer;

		if(world != lastWorld || scanTimer <= 0) {
			lamps.clear();

			int ox = (int)Math.floor(player.posX) - RANGE;
			int oy = (int)Math.floor(player.posY) - RANGE;
			int oz = (int)Math.floor(player.posZ) - RANGE;
			int yMin = Math.max(0, oy);
			int yMax = Math.min(255, oy + SIDE - 1);

			for(int x = ox; x < ox + SIDE; x++) {
				for(int y = yMin; y <= yMax; y++) {
					for(int z = oz; z < oz + SIDE; z++) {
						if(world.getBlock(x, y, z) == ModBlocks.spotlight_fluoro && (world.getBlockMetadata(x, y, z) & 1) == 0) {
							lit[(x - ox + 1) + (y - oy + 1) * PAD + (z - oz + 1) * PAD * PAD] = true;
						}
					}
				}
			}

			for(int start = 0; start < CELLS; start++) {
				if(!lit[start]) continue;

				int head = 0;
				int tail = 0;
				queue[tail++] = start;
				lit[start] = false;

				while(head < tail) {
					int cur = queue[head++];
					for(int step : STEPS) {
						int n = cur + step;
						if(lit[n]) {
							lit[n] = false;
							queue[tail++] = n;
						}
					}
				}

				int[] lamp = new int[tail * 3];
				for(int i = 0; i < tail; i++) {
					int cell = queue[i];
					lamp[i * 3] = ox + (cell % PAD) - 1;
					lamp[i * 3 + 1] = oy + ((cell / PAD) % PAD) - 1;
					lamp[i * 3 + 2] = oz + (cell / (PAD * PAD)) - 1;
				}
				lamps.add(lamp);
			}

			lastWorld = world;
			scanTimer = SCAN_INTERVAL;
		}
		scanTimer--;

		double px = player.posX;
		double py = player.posY;
		double pz = player.posZ;
		double totalW = 0D;
		double cx = 0D;
		double cy = 0D;
		double cz = 0D;

		for(int[] lamp : lamps) {
			double bestD2 = Double.MAX_VALUE;
			double nx = 0D;
			double ny = 0D;
			double nz = 0D;

			for(int i = 0; i < lamp.length; i += 3) {
				int bx = lamp[i];
				int by = lamp[i + 1];
				int bz = lamp[i + 2];
				double qx = Math.max(bx, Math.min(px, bx + 1));
				double qy = Math.max(by, Math.min(py, by + 1));
				double qz = Math.max(bz, Math.min(pz, bz + 1));
				double dx = px - qx;
				double dy = py - qy;
				double dz = pz - qz;
				double d2 = dx * dx + dy * dy + dz * dz;
				if(d2 < bestD2) {
					bestD2 = d2;
					nx = qx;
					ny = qy;
					nz = qz;
				}
			}

			double g = 1D - Math.sqrt(bestD2) / RANGE;
			if(g <= 0D) continue;

			double w = g * g;
			totalW += w;
			cx += nx * w;
			cy += ny * w;
			cz += nz * w;
		}

		if(totalW == 0D) {
			silence();
			return;
		}

		float volume = (float)Math.min(MAX_VOLUME, VOLUME * Math.sqrt(totalW));
		// Position only gives direction (volume is computed above); keep it far and lifted so per-tick
		// position updates don't swing it and a lamp at the ears stays centred.
		double vx = cx / totalW - px;
		double vy = cy / totalW - py + SPREAD;
		double vz = cz / totalW - pz;
		double len = Math.max(0.01D, Math.sqrt(vx * vx + vy * vy + vz * vz));
		double scale = EMITTER_DISTANCE / len;
		float x = (float)(px + vx * scale);
		float y = (float)(py + vy * scale);
		float z = (float)(pz + vz * scale);

		if(sound == null) sound = new LampSound();
		sound.setPosition(x, y, z);
		sound.setVolume(volume);
		if(!sound.isPlaying()) sound.start();
	}

	private static class LampSound extends AudioDynamic {

		LampSound() {
			super(new ResourceLocation(NTMSounds.FLUORESCENT_HUM_LOOP));
			setRange(RANGE);
		}

		@Override
		public float func(float dist) {
			return maxVolume;
		}
	}
}
