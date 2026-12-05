package com.hbm.blocks.generic;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.BlockMulti;
import com.hbm.blocks.IBlockMultiPass;
import com.hbm.lib.RefStrings;
import com.hbm.render.block.RenderBlockMultipass;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;

// Ores embedded in a host rock, drawn as the host rock with a transparent ore overlay on top. Works for any host
// rock so the same class powers Grav's travertine and the Mun's rock. Each meta mines exactly like its base ore,
// hardness included, and drops or silk-touches into the variant item itself. The variants are registered in the
// ore dictionary and the furnace alongside their base ores, so smelting and NTM processing keep working.
public class BlockHostRockOre extends BlockMulti implements IBlockMultiPass {

	private static final List<BlockHostRockOre> INSTANCES = new ArrayList<BlockHostRockOre>();

	private final Block host;
	private final String[] keys;
	private final Block[] bases;

	@SideOnly(Side.CLIENT)
	private IIcon[] icons;

	public BlockHostRockOre(Block host, String[] keys, Block[] bases) {
		super(Material.rock);
		this.host = host;
		this.keys = keys;
		this.bases = bases;
		INSTANCES.add(this);
	}

	private Block base(int meta) {
		return bases[rectify(meta)];
	}

	public static void registerOres() {
		for(BlockHostRockOre ore : INSTANCES) {
			for(int meta = 0; meta < ore.bases.length; meta++) {
				Block base = ore.bases[meta];
				ItemStack variant = new ItemStack(ore, 1, meta);
				ItemStack baseStack = new ItemStack(base);

				for(int id : OreDictionary.getOreIDs(baseStack)) {
					OreDictionary.registerOre(OreDictionary.getOreName(id), variant);
				}

				ItemStack result = FurnaceRecipes.smelting().getSmeltingResult(baseStack);
				if(result != null) {
					float xp = FurnaceRecipes.smelting().func_151398_b(baseStack);
					FurnaceRecipes.smelting().func_151394_a(variant, result, xp);
				}
			}
		}
	}

	public static List<ItemStack> variantsOf(Block base) {
		List<ItemStack> variants = new ArrayList<ItemStack>();
		for(BlockHostRockOre ore : INSTANCES) {
			for(int meta = 0; meta < ore.bases.length; meta++) {
				if(ore.bases[meta] == base) {
					variants.add(new ItemStack(ore, 1, meta));
				}
			}
		}
		return variants;
	}

	@Override
	public int getSubCount() {
		return keys.length;
	}

	@Override
	public String getUnlocalizedName(ItemStack stack) {
		return getUnlocalizedName() + "." + keys[rectify(stack.getItemDamage())];
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister reg) {
		icons = new IIcon[keys.length];
		for(int i = 0; i < keys.length; i++) {
			icons[i] = reg.registerIcon(RefStrings.MODID + ":ore_overlay." + keys[i]);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getIcon(int side, int meta) {
		if(RenderBlockMultipass.currentPass == 1) return icons[rectify(meta)];
		return host.getIcon(side, 0);
	}

	@Override
	public int getRenderType() {
		return IBlockMultiPass.getRenderType();
	}

	@Override
	public int getPasses() {
		return 2;
	}

	@Override
	public boolean shouldRenderItemMulti() {
		return true;
	}

	@Override
	public ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
		Block base = base(meta);
		ArrayList<ItemStack> drops = base.getDrops(world, x, y, z, 0, fortune);
		Item item = Item.getItemFromBlock(base);

		for(int i = 0; i < drops.size(); i++) {
			ItemStack stack = drops.get(i);
			if(stack.getItem() == item) {
				drops.set(i, new ItemStack(this, stack.stackSize, meta));
			}
		}

		return drops;
	}

	@Override
	public int getExpDrop(IBlockAccess world, int meta, int fortune) {
		return base(meta).getExpDrop(world, 0, fortune);
	}

	@Override
	public String getHarvestTool(int meta) {
		return "pickaxe";
	}

	@Override
	public int getHarvestLevel(int meta) {
		return base(meta).getHarvestLevel(0);
	}

	@Override
	public float getBlockHardness(World world, int x, int y, int z) {
		return base(world.getBlockMetadata(x, y, z)).getBlockHardness(world, x, y, z);
	}
}
