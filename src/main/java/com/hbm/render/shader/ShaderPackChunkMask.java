package com.hbm.render.shader;

import java.lang.reflect.Method;
import java.util.Arrays;

import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.util.Compat;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * COMPAT(DistantHorizons): tells the shaderpack which chunks vanilla draws, so its dh_terrain program hides
 * LODs only there and not over chunks that are still loading.
 *
 * A chunk counts as drawn once Celeritas, Angelica's chunk renderer, has built its topmost non-empty section.
 * Celeritas builds only the sections its visibility pass reaches, so a chunk that loaded off-screen counts as
 * not drawn until the camera turns to it. The topmost non-empty section stands for the whole column because
 * that is the part that faces the sky.
 *
 * The texture is 128 by 128 RGBA texels. Texel (x, y) is chunk (chunkX & 127, chunkZ & 127), so its data
 * index is (chunkZ & 127) * 128 + (chunkX & 127). The value 0xFFFFFF00, alpha 255 with red 255 and green 255,
 * means vanilla draws the chunk. The value 0xFF00FF00, alpha 255 with green 255 and red 0, means it does not.
 * Green is 255 on every texel to tell the pack the mask is real, since Angelica's missing texture has green 0.
 *
 * Client only. Does nothing while Distant Horizons is missing or no shaderpack is in use.
 */
@SideOnly(Side.CLIENT)
public class ShaderPackChunkMask {

	public static final ShaderPackChunkMask INSTANCE = new ShaderPackChunkMask();

	private static final int SIZE = 128;
	private static final int DRAWN = 0xFFFFFF00;
	private static final int NOT_DRAWN = 0xFF00FF00;

	private boolean resolved;
	private Method getInstance;
	private Method getRenderSectionManager;
	private Method isSectionBuilt;

	private DynamicTexture texture;

	private ShaderPackChunkMask() { }

	@SubscribeEvent
	public void onClientTick(TickEvent.ClientTickEvent event) {
		if(event.phase != TickEvent.Phase.END) return;
		// COMPAT(DistantHorizons): the mask only matters when Distant Horizons and a shaderpack are both present
		if(!Compat.isModLoaded(Compat.MOD_DH)) return;
		if(!ShaderPackCompat.isShaderPackInUse()) return;

		Minecraft mc = Minecraft.getMinecraft();
		World world = mc.theWorld;
		if(world == null || mc.renderViewEntity == null) return;

		resolve();
		if(isSectionBuilt == null) return;

		int r = Math.min(mc.gameSettings.renderDistanceChunks, 63);
		int cx = MathHelper.floor_double(mc.renderViewEntity.posX) >> 4;
		int cz = MathHelper.floor_double(mc.renderViewEntity.posZ) >> 4;

		try {
			Object renderer = getInstance.invoke(null);
			if(renderer == null) return;
			Object manager = getRenderSectionManager.invoke(renderer);
			if(manager == null) return;

			if(texture == null) {
				texture = new DynamicTexture(SIZE, SIZE);
				mc.getTextureManager().loadTexture(new ResourceLocation(RefStrings.MODID, "shaderpack/chunks"), texture);
			}

			int[] data = texture.getTextureData();
			Arrays.fill(data, NOT_DRAWN);

			for(int x = cx - r; x <= cx + r; x++) {
				for(int z = cz - r; z <= cz + r; z++) {
					Chunk chunk = world.getChunkFromChunkCoords(x, z);
					if(chunk.isEmpty()) continue;

					ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
					int y = -1;
					for(int i = sections.length - 1; i >= 0; i--) {
						if(sections[i] != null && !sections[i].isEmpty()) {
							y = i;
							break;
						}
					}
					if(y < 0) continue;

					if((Boolean) isSectionBuilt.invoke(manager, x, y, z)) {
						data[(z & 127) * SIZE + (x & 127)] = DRAWN;
					}
				}
			}
		} catch(Throwable t) {
			disableCeleritas(t);
			return;
		}

		texture.updateDynamicTexture();
	}

	private void resolve() {
		if(resolved) return;
		resolved = true;

		try {
			// COMPAT(Angelica): reach the Celeritas chunk renderer only through reflection, no compile dependency
			Class<?> cls = Class.forName("com.gtnewhorizons.angelica.rendering.celeritas.CeleritasWorldRenderer");
			getInstance = cls.getMethod("getInstanceOrNull");
			getRenderSectionManager = cls.getMethod("getRenderSectionManager");
			Class<?> managerType = getRenderSectionManager.getReturnType();
			isSectionBuilt = managerType.getMethod("isSectionBuilt", int.class, int.class, int.class);
		} catch(Throwable t) {
			MainRegistry.logger.error("Failed to access the Angelica chunk renderer, the shaderpack chunk mask is disabled", t);
		}
	}

	private void disableCeleritas(Throwable t) {
		isSectionBuilt = null;
		MainRegistry.logger.error("Failed to query the Angelica chunk renderer, the shaderpack chunk mask is disabled", t);

		if(texture != null) {
			Arrays.fill(texture.getTextureData(), 0);
			texture.updateDynamicTexture();
		}
	}
}
