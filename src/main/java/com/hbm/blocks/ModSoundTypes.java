package com.hbm.blocks;

import com.hbm.main.MainRegistry;
import net.minecraft.block.Block;

public class ModSoundTypes {
	
	public static final ModSoundType grate = ModSoundType.customStep(Block.soundTypeStone, "hbm:step.metalBlock", 0.5F, 1.0F);
	public static final ModSoundType pipe = ModSoundType.customDig(Block.soundTypeMetal, "hbm:block.pipePlaced", 0.85F, 0.85F).enveloped(MainRegistry.instance.rand).pitchFunction((in, rand, type) -> {
		if(type == ModSoundType.SubType.BREAK) in -= 0.15F;
		return in + rand.nextFloat() * 0.2F;
	});
	public static final ModSoundType flesh = ModSoundType.placeBreakStep("hbm:block.flesh", "hbm:block.flesh", "hbm:block.flesh", 0.5F, 1.0F);
	public static final ModSoundType platemetal = ModSoundType.placeBreakStep("hbm:block.platemetalPlace", "hbm:block.platemetalPlace", "hbm:step.platemetal", 1.0F, 1.0F);
	public static final ModSoundType moss = ModSoundType.placeBreakStep("hbm:block.mossBreak", "hbm:block.mossBreak", "hbm:step.moss", 1.0F, 1.0F);
	public static final ModSoundType mossCarpet = ModSoundType.placeBreakStep("hbm:block.mossCarpetBreak", "hbm:block.mossCarpetBreak", "hbm:step.mossCarpet", 1.0F, 1.0F);
	public static final ModSoundType amethyst = ModSoundType.placeBreakStep("hbm:block.amethyst.place", "hbm:block.amethyst.break", "hbm:block.amethyst.step", 1F, 1F);
	public static final ModSoundType amethystCluster = ModSoundType.placeBreakStep("hbm:block.amethystCluster.place", "hbm:block.amethystCluster.break", "hbm:block.amethyst.step", 1F, 1F);
	public static final ModSoundType amethystLargeBud = ModSoundType.placeBreakStep("hbm:block.amethystLargeBud.place", "hbm:block.amethystLargeBud.break", "hbm:block.amethyst.step", 1F, 1F);
	public static final ModSoundType amethystMediumBud = ModSoundType.placeBreakStep("hbm:block.amethystMediumBud.place", "hbm:block.amethystMediumBud.break", "hbm:block.amethyst.step", 1F, 1F);
	public static final ModSoundType amethystSmallBud = ModSoundType.placeBreakStep("hbm:block.amethystSmallBud.place", "hbm:block.amethystSmallBud.break", "hbm:block.amethyst.step", 1F, 1F);
}
