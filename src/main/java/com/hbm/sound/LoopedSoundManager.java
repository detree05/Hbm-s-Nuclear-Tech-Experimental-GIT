package com.hbm.sound;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hbm.config.GeneralConfig;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

@SideOnly(Side.CLIENT)
public class LoopedSoundManager {

	private static final LoopedSoundManager INSTANCE = new LoopedSoundManager();
	private static final double HYSTERESIS = 2.0D;
	private static final double AUDIBLE_BONUS = 2.0D;

	private static final Field SOUND_MANAGER_FIELD = ReflectionHelper.findField(SoundHandler.class, "sndManager", "field_147694_f");
	private static final Field PLAYING_SOUNDS_FIELD = ReflectionHelper.findField(SoundManager.class, "playingSounds", "field_148629_h");

	private final List<AudioDynamic> sounds = new ArrayList<AudioDynamic>();

	public static LoopedSoundManager getInstance() {
		return INSTANCE;
	}

	public void register(AudioDynamic sound) {
		if(sound != null && !this.sounds.contains(sound)) {
			this.sounds.add(sound);
		}
	}

	public void unregister(AudioDynamic sound) {
		this.sounds.remove(sound);
	}

	public boolean isRegistered(AudioDynamic sound) {
		return this.sounds.contains(sound);
	}

	@SuppressWarnings("unchecked")
	@SubscribeEvent
	public void onClientTick(ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;

		Minecraft mc = Minecraft.getMinecraft();
		if(mc.isGamePaused()) return;

		EntityClientPlayerMP player = mc.thePlayer;

		if(mc.theWorld == null || player == null) {
			this.stopAll();
			return;
		}

		Map<String, ISound> playingSounds = null;
		try {
			SoundManager sndManager = (SoundManager) SOUND_MANAGER_FIELD.get(mc.getSoundHandler());
			if(sndManager != null) {
				playingSounds = (Map<String, ISound>) PLAYING_SOUNDS_FIELD.get(sndManager);
			}
		} catch(Exception ex) {
			playingSounds = null;
		}

		List<AudioDynamic> snapshot = new ArrayList<AudioDynamic>(this.sounds);

		for(AudioDynamic sound : snapshot) {
			sound.tickKeepAlive();
		}

		snapshot = new ArrayList<AudioDynamic>(this.sounds);

		int availableChannels = GeneralConfig.enableSoundExtension ? GeneralConfig.normalSoundChannels : 28;
		int globalCap = Math.max(4, Math.min(GeneralConfig.maxSimultaneousLoopedSounds, availableChannels - 16));
		int perTypeCap = Math.max(1, GeneralConfig.maxLoopedSoundsPerType);

		List<Candidate> candidates = new ArrayList<Candidate>();

		for(AudioDynamic sound : snapshot) {
			boolean audible = playingSounds != null ? playingSounds.containsValue(sound) : sound.isSoundHandlerPlaying();
			boolean attachedToPlayer = sound.parentEntity == player;
			double distance = this.distanceToPlayer(sound, player);

			boolean eligible = attachedToPlayer || distance <= sound.range || (audible && distance <= sound.range + HYSTERESIS);

			if(eligible) {
				candidates.add(new Candidate(sound, distance, audible));
			}
		}

		Collections.sort(candidates, new Comparator<Candidate>() {
			@Override
			public int compare(Candidate a, Candidate b) {
				return Double.compare(a.sortKey, b.sortKey);
			}
		});

		Map<ResourceLocation, Integer> perType = new HashMap<ResourceLocation, Integer>();
		Set<AudioDynamic> selected = new HashSet<AudioDynamic>();
		int count = 0;

		for(Candidate candidate : candidates) {
			if(count >= globalCap) break;

			ResourceLocation location = candidate.sound.getSoundLocation();
			Integer used = perType.get(location);

			if(used != null && used >= perTypeCap) continue;

			perType.put(location, used == null ? 1 : used + 1);
			selected.add(candidate.sound);
			count++;

			if(!candidate.audible) {
				// a stopped sound is no longer ticked by the sound handler, so its volume is stale (<= 0 after being culled
				// at the edge of its range) and SoundManager.playSound would skip it as silent forever
				candidate.sound.update();
				mc.getSoundHandler().playSound(candidate.sound);
			}
		}

		for(AudioDynamic sound : snapshot) {
			if(!selected.contains(sound) && (playingSounds != null ? playingSounds.containsValue(sound) : sound.isSoundHandlerPlaying())) {
				mc.getSoundHandler().stopSound(sound);
			}
		}
	}

	private double distanceToPlayer(AudioDynamic sound, EntityClientPlayerMP player) {
		Entity parent = sound.parentEntity;

		if(parent == player) return 0D;

		if(parent != null) {
			return this.distance(player, parent.posX, parent.posY, parent.posZ);
		}

		return this.distance(player, sound.getXPos(), sound.getYPos(), sound.getZPos());
	}

	private double distance(Entity player, double x, double y, double z) {
		double dx = player.posX - x;
		double dy = player.posY - y;
		double dz = player.posZ - z;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private void stopAll() {
		List<AudioDynamic> snapshot = new ArrayList<AudioDynamic>(this.sounds);

		for(AudioDynamic sound : snapshot) {
			sound.stop();
		}

		this.sounds.clear();
	}

	private static class Candidate {

		final AudioDynamic sound;
		final double sortKey;
		final boolean audible;

		Candidate(AudioDynamic sound, double distance, boolean audible) {
			this.sound = sound;
			this.audible = audible;
			this.sortKey = distance - (audible ? AUDIBLE_BONUS : 0D);
		}
	}
}
