package com.hbm.blocks.machine;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.hbm.blocks.BlockDummyable;
import com.hbm.blocks.ILookOverlay;
import com.hbm.handler.MultiblockHandlerXR;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.machine.TileEntityRadiator;
import com.hbm.util.Clock;
import com.hbm.util.EntityDamageUtil;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent.Pre;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineRadiator extends BlockDummyable implements ILookOverlay {

	public MachineRadiator(Material mat) {
		super(mat);
	}

	private static ForgeDirection getVerticalForPitch(float pitch) {
		if(pitch > 45) return ForgeDirection.UP;
		if(pitch < -45) return ForgeDirection.DOWN;
		return ForgeDirection.UNKNOWN;
	}

	@Override
	public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase player, ItemStack itemStack) {

		ForgeDirection vertical = getVerticalForPitch(player.rotationPitch);

		if(!(player instanceof EntityPlayer) || vertical == ForgeDirection.UNKNOWN) {
			super.onBlockPlacedBy(world, x, y, z, player, itemStack);
			return;
		}

		EntityPlayer pl = (EntityPlayer) player;

		safeRem = true;
		world.setBlockToAir(x, y, z);
		safeRem = false;

		int i = MathHelper.floor_double(player.rotationYaw * 4.0F / 360.0F + 0.5D) & 3;
		ForgeDirection dir = ForgeDirection.NORTH;

		if(i == 0) dir = ForgeDirection.getOrientation(2);
		if(i == 1) dir = ForgeDirection.getOrientation(5);
		if(i == 2) dir = ForgeDirection.getOrientation(3);
		if(i == 3) dir = ForgeDirection.getOrientation(4);

		int[] dims = new int[] {0, 0, 1, 1, 1, 1};

		if(!MultiblockHandlerXR.checkSpace(world, x, y, z, dims, x, y, z, dir)) {
			refundPlacement(pl);
			return;
		}

		if(!world.isRemote) {
			world.setBlock(x, y, z, this, dir.ordinal() + offset, 3);

			TileEntity core = world.getTileEntity(x, y, z);
			if(core instanceof TileEntityRadiator) ((TileEntityRadiator) core).vertical = vertical;

			MultiblockHandlerXR.fillSpace(world, x, y, z, dims, this, dir);

			makeExtra(world, x + 1, y, z + 1);
			makeExtra(world, x + 1, y, z - 1);
			makeExtra(world, x - 1, y, z + 1);
			makeExtra(world, x - 1, y, z - 1);
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void drawPlacementHighlight(EntityPlayer player, float interp) {

		ForgeDirection vertical = getVerticalForPitch(player.rotationPitch);

		if(vertical == ForgeDirection.UNKNOWN) {
			super.drawPlacementHighlight(player, interp);
			return;
		}

		MovingObjectPosition mop = EntityDamageUtil.getMouseOver(player, 5.0D);

		if(mop != null && mop.typeOfHit == mop.typeOfHit.BLOCK) {
			double dX = player.lastTickPosX + (player.posX - player.lastTickPosX) * (double) interp;
			double dY = player.lastTickPosY + (player.posY - player.lastTickPosY) * (double) interp;
			double dZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * (double) interp;

			ForgeDirection sideHit = ForgeDirection.getOrientation(mop.sideHit);
			int x = mop.blockX + sideHit.offsetX;
			int y = mop.blockY + sideHit.offsetY;
			int z = mop.blockZ + sideHit.offsetZ;

			boolean canPlace = MultiblockHandlerXR.checkSpace(player.worldObj, x, y, z, new int[] {0, 0, 1, 1, 1, 1}, x, y, z, ForgeDirection.NORTH);

			double timer = (Clock.get_ms() % (1000D * Math.PI)) / 250D;
			double sine = Math.sin(timer);
			int color = (int) (255 * (sine * 0.25 + 0.75));

			GL11.glPushMatrix();
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glDisable(GL11.GL_TEXTURE_2D);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
			GL11.glLineWidth(2.0F);
			GL11.glDepthMask(false);

			AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x - 1, y, z - 1, x + 2, y + 1, z + 2);
			RenderGlobal.drawOutlinedBoundingBox(box.getOffsetBoundingBox(-dX, -dY, -dZ), canPlace ? (color << 8) : (color << 16));

			GL11.glDepthMask(true);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, OpenGlHelper.lastBrightnessX, OpenGlHelper.lastBrightnessY);
			GL11.glEnable(GL11.GL_TEXTURE_2D);
			GL11.glDisable(GL11.GL_LIGHTING);
			GL11.glPopMatrix();
		}
	}

	@Override
	public TileEntity createNewTileEntity(World world, int meta) {
		if(meta >= 12) return new TileEntityRadiator();
		if(meta >= 6) return new TileEntityProxyCombo(false, false, true);
		return null;
	}

	@Override
	public void fillSpace(World world, int x, int y, int z, ForgeDirection dir, int o) {
		super.fillSpace(world, x, y, z, dir, o);

		ForgeDirection rot = dir.getRotation(ForgeDirection.UP);
		x = x + dir.offsetX * o;
		z = z + dir.offsetZ * o;

		makeExtra(world, x + rot.offsetX, y + 1, z + rot.offsetZ);
		makeExtra(world, x + rot.offsetX, y - 1, z + rot.offsetZ);
		makeExtra(world, x - rot.offsetX, y + 1, z - rot.offsetZ);
		makeExtra(world, x - rot.offsetX, y - 1, z - rot.offsetZ);
	}

	@Override
	public int[] getDimensions() {
		return new int[] {1, 1, 0, 0, 1, 1};
	}

	@Override
	public int getOffset() {
		return 0;
	}

	@Override
	public int getHeightOffset() {
		return 1;
	}

	@Override
	public void printHook(Pre event, World world, int x, int y, int z) {
		int[] pos = this.findCore(world, x, y, z);

		if(pos == null)
			return;

		TileEntity te = world.getTileEntity(pos[0], pos[1], pos[2]);

		if(!(te instanceof TileEntityRadiator)) return;

		TileEntityRadiator radiator = (TileEntityRadiator) te;
		List<String> text = new ArrayList();

		for(int i = 0; i < radiator.tanks.length; i++)
			text.add((i < 1 ? (EnumChatFormatting.GREEN + "-> ") : (EnumChatFormatting.RED + "<- ")) + EnumChatFormatting.RESET + radiator.tanks[i].getTankType().getLocalizedName() + ": " + radiator.tanks[i].getFill() + "/" + radiator.tanks[i].getMaxFill() + "mB");

		ILookOverlay.printGeneric(event, I18nUtil.resolveKey(getUnlocalizedName() + ".name"), 0xffff00, 0x404000, text);
	}
}
