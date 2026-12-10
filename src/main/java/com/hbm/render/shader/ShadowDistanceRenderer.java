package com.hbm.render.shader;

import java.util.Map;

import com.hbm.config.ClientConfig;
import com.hbm.util.Compat;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/**
 * COMPAT(Angelica): Angelica 2.1.60 has no tile entity shadow distance cap and ~200 NTM tile entities
 * answer 256 blocks in getMaxRenderDistanceSquared, so this wrapper skips far NTM renderers in the shadow pass.
 */
@SideOnly(Side.CLIENT)
public final class ShadowDistanceRenderer extends TileEntitySpecialRenderer {

	private final TileEntitySpecialRenderer delegate;

	private ShadowDistanceRenderer(TileEntitySpecialRenderer delegate) {
		this.delegate = delegate;
	}

	/** Call after the item renderers are registered, they look renderers up in the map. */
	public static void install() {
		if(!Compat.isModLoaded(Compat.MOD_ANG)) return;

		Map<Class, TileEntitySpecialRenderer> renderers = TileEntityRendererDispatcher.instance.mapSpecialRenderers;
		for(Map.Entry<Class, TileEntitySpecialRenderer> entry : renderers.entrySet()) {
			TileEntitySpecialRenderer renderer = entry.getValue();
			if(renderer.getClass().getName().startsWith("com.hbm.")) entry.setValue(new ShadowDistanceRenderer(renderer));
		}
	}

	@Override
	public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
		int limit = ClientConfig.RENDER_SHADOW_TILE_DISTANCE.get();
		if(limit > 0 && x * x + y * y + z * z > (double) limit * limit && ShaderPackCompat.isShadowPass()) return;
		delegate.renderTileEntityAt(tile, x, y, z, partialTicks);
	}

	@Override
	public void func_147496_a(World world) {
		delegate.func_147496_a(world);
	}
}
