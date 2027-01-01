package com.hbm.blocks.machine;

import com.hbm.handler.ThreeInts;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.tileentity.machine.TileEntityCleanroomController;
import com.hbm.util.fauxpointtwelve.BlockPos;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

public class BlockCleanroomController extends BlockContainer implements ICleanroomBlock {

	@SideOnly(Side.CLIENT)
	private IIcon iconFront;

	@SideOnly(Side.CLIENT)
	private IIcon iconKeyboard;

	public BlockCleanroomController(Material mat) {
		super(mat);
	}

	@Override
	public int getRenderType() {
		return ICleanroomBlock.renderID;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void registerBlockIcons(IIconRegister iconRegister) {
		super.registerBlockIcons(iconRegister);
		this.iconFront = iconRegister.registerIcon(RefStrings.MODID + ":cleanroom_controller_front");
		this.iconKeyboard = iconRegister.registerIcon(RefStrings.MODID + ":cleanroom_controller_keyboard");
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon getCleanroomOverlay(IBlockAccess world, int x, int y, int z, int side, int metadata) {
		if(metadata < 2 || metadata > 5) return null;
		return side == metadata || side == (metadata ^ 1) ? this.iconFront : null;
	}

	@SideOnly(Side.CLIENT)
	public IIcon getKeyboardIcon() {
		return this.iconKeyboard;
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		return new TileEntityCleanroomController();
	}

	@Override
	public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase player, ItemStack stack) {
		super.onBlockPlacedBy(world, x, y, z, player, stack);

		int i = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
		int meta = i == 0 ? 2 : i == 1 ? 5 : i == 2 ? 3 : 4;
		world.setBlockMetadataWithNotify(x, y, z, meta, 2);
	}

	@Override
	public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX, float hitY, float hitZ) {
		if(player.isSneaking()) return false;
		if(!world.isRemote) world.playSoundAtEntity(player, "hbm:item.techBoop", 1.0F, 1.0F);

		TileEntity tile = world.getTileEntity(x, y, z);
		if(!(tile instanceof TileEntityCleanroomController)) return true;
		TileEntityCleanroomController controller = (TileEntityCleanroomController) tile;

		if(!world.isRemote) {
			controller.sendStatus(player);
		} else if(controller.getRoomSize() <= 0) {
			// The room can be on either side
			ThreeInts root = controller.getRootPosition();
			MainRegistry.proxy.showRoomLeak(world, new BlockPos(root.x, root.y, root.z), new BlockPos(2 * x - root.x, y, 2 * z - root.z));
		}
		return true;
	}
}
