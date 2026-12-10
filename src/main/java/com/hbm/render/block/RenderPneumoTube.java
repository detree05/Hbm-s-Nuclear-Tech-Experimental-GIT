package com.hbm.render.block;

import org.lwjgl.opengl.GL11;

import com.gtnewhorizons.angelica.api.ThreadSafeISBRH;
import com.hbm.blocks.network.pneumatic.PneumoTube;
import com.hbm.lib.Library;
import com.hbm.render.util.RenderBlocksNT;
import com.hbm.tileentity.network.pneumatic.TileEntityPneumoTube;

import cpw.mods.fml.client.registry.ISimpleBlockRenderingHandler;
import net.minecraft.block.Block;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.util.ForgeDirection;

@ThreadSafeISBRH(perThread = false) // COMPAT(Angelica): meshed off the main thread
public class RenderPneumoTube implements ISimpleBlockRenderingHandler {

	@Override
	public void renderInventoryBlock(Block block, int metadata, int modelId, RenderBlocks renderer) {

		Tessellator tessellator = Tessellator.instance;
		PneumoTube duct = (PneumoTube) block;

		double lower = 0.3125D;
		double upper = 0.6875D;
		
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
		
		renderer.setRenderBounds(lower, lower, 0, upper, upper, 1);
		
		renderer.uvRotateTop = 2;
		renderer.uvRotateBottom = 1;
		
		tessellator.startDrawingQuads();
		tessellator.setNormal(0F, 1F, 0F);	renderer.renderFaceYPos(block, 0, 0, 0, duct.iconStraight);
		tessellator.setNormal(0F, -1F, 0F);	renderer.renderFaceYNeg(block, 0, 0, 0, duct.iconStraight);
		tessellator.setNormal(1F, 0F, 0F);	renderer.renderFaceXPos(block, 0, 0, 0, duct.iconStraight);
		tessellator.setNormal(-1F, 0F, 0F);	renderer.renderFaceXNeg(block, 0, 0, 0, duct.iconStraight);
		tessellator.setNormal(0F, 0F, 1F);	renderer.renderFaceZPos(block, 0, 0, 0, duct.iconConnector);
		tessellator.setNormal(0F, 0F, -1F);	renderer.renderFaceZNeg(block, 0, 0, 0, duct.iconConnector);
		tessellator.draw();
		
		renderer.uvRotateTop = 0;
		renderer.uvRotateBottom = 0;
	}

	@Override
	public boolean renderWorldBlock(IBlockAccess world, int x, int y, int z, Block block, int modelId, RenderBlocks renderer) {

		renderer = RenderBlocksNT.forWorld(world);
		
		Tessellator tessellator = Tessellator.instance;
		tessellator.setBrightness(block.getMixedBrightnessForBlock(world, x, y, z));
		PneumoTube duct = (PneumoTube) block;
		PneumoTube.RenderState state = duct.renderState();
		TileEntity te = world.getTileEntity(x, y, z);
		TileEntityPneumoTube tile = te instanceof TileEntityPneumoTube ? (TileEntityPneumoTube) te : null;

		boolean pX = duct.canConnectTo(world, x, y, z, Library.POS_X);
		boolean nX = duct.canConnectTo(world, x, y, z, Library.NEG_X);
		boolean pY = duct.canConnectTo(world, x, y, z, Library.POS_Y);
		boolean nY = duct.canConnectTo(world, x, y, z, Library.NEG_Y);
		boolean pZ = duct.canConnectTo(world, x, y, z, Library.POS_Z);
		boolean nZ = duct.canConnectTo(world, x, y, z, Library.NEG_Z);

		int mask = 0 + (pX ? 32 : 0) + (nX ? 16 : 0) + (pY ? 8 : 0) + (nY ? 4 : 0) + (pZ ? 2 : 0) + (nZ ? 1 : 0);
		
		double lower = 0.3125D;
		double upper = 0.6875D;
		
		boolean hasConnections = tile != null && (tile.isCompressor() || tile.isEndpoint());
		
		//Straight along X
		if(mask == 0b110000 && !hasConnections) {
			renderer.setRenderBounds(0.0D, lower, lower, 1.0D, upper, upper);
			state.sides[4] = false;
			state.sides[5] = false;
			state.icon = duct.iconStraight;
			renderer.renderStandardBlock(block, x, y, z);
			state.reset();

		// Straight along Z
		} else if(mask == 0b000011 && !hasConnections) {
			renderer.setRenderBounds(lower, lower, 0.0D, upper, upper, 1.0D);
			state.sides[2] = false;
			state.sides[3] = false;
			state.icon = duct.iconStraight;
			renderer.uvRotateTop = 2;
			renderer.uvRotateBottom = 1;
			renderer.renderStandardBlock(block, x, y, z);
			state.reset();
			renderer.uvRotateTop = 0;
			renderer.uvRotateBottom = 0;
			
		//Straight along Y
		} else if(mask == 0b001100 && !hasConnections) {
			renderer.setRenderBounds(lower, 0.0D, lower, upper, 1.0D, upper);
			state.sides[0] = false;
			state.sides[1] = false;
			state.icon = duct.iconStraight;
			renderer.uvRotateNorth = 2;
			renderer.uvRotateSouth = 2;
			renderer.uvRotateEast = 2;
			renderer.uvRotateWest = 2;
			renderer.renderStandardBlock(block, x, y, z);
			state.reset();
			renderer.uvRotateNorth = 0;
			renderer.uvRotateSouth = 0;
			renderer.uvRotateEast = 0;
			renderer.uvRotateWest = 0;
		//Any
		} else {
			renderer.setRenderBounds(lower, lower, lower, upper, upper, upper);
			state.sides[5] = !pX;
			state.sides[4] = !nX;
			state.sides[1] = !pY;
			state.sides[0] = !nY;
			state.sides[3] = !pZ;
			state.sides[2] = !nZ;
			renderer.renderStandardBlock(block, x, y, z);
			state.reset();
			if(pX) { state.sides[5] = false; state.sides[4] = false; renderer.setRenderBounds(upper, lower, lower, 1, upper, upper); renderer.renderStandardBlock(block, x, y, z); state.reset(); }
			if(nX) { state.sides[4] = false; state.sides[5] = false; renderer.setRenderBounds(0, lower, lower, lower, upper, upper); renderer.renderStandardBlock(block, x, y, z); state.reset(); }
			if(pY) { state.sides[1] = false; state.sides[0] = false; renderer.setRenderBounds(lower, upper, lower, upper, 1, upper); renderer.renderStandardBlock(block, x, y, z); state.reset(); }
			if(nY) { state.sides[0] = false; state.sides[1] = false; renderer.setRenderBounds(lower, 0, lower, upper, lower, upper); renderer.renderStandardBlock(block, x, y, z); state.reset(); }
			if(pZ) { state.sides[3] = false; state.sides[2] = false; renderer.setRenderBounds(lower, lower, upper, upper, upper, 1); renderer.renderStandardBlock(block, x, y, z); state.reset(); }
			if(nZ) { state.sides[2] = false; state.sides[3] = false; renderer.setRenderBounds(lower, lower, 0, upper, upper, lower); renderer.renderStandardBlock(block, x, y, z); state.reset(); }
		}
		
		if(tile != null) {
			renderCon(duct, state, x, y, z, renderer, tile.insertionDir, duct.iconIn);
			renderCon(duct, state, x, y, z, renderer, tile.ejectionDir, duct.iconOut);
			for(ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				if(duct.canConnectToAir(world, x, y, z, dir)) renderCon(duct, state, x, y, z, renderer, dir, duct.iconConnector);
			}
		}
		
		state.icon = null;
		
		return true;
	}
	
	protected static void renderCon(PneumoTube duct, PneumoTube.RenderState state, int x, int y, int z, RenderBlocks renderer, ForgeDirection dir, IIcon newIcon) {

		double lower = 0.3125D;
		double upper = 0.6875D;
		double cLower = 0.25D;
		double cUpper = 0.75D;
		double nLower = 0.25D;
		double nUpper = 0.75D;

		if(dir == Library.POS_X) {
			state.sides[5] = false;
			state.sides[4] = false;
			renderer.setRenderBounds(upper, lower, lower, cUpper, upper, upper);
			renderer.renderStandardBlock(duct, x, y, z); state.reset();
			state.icon = newIcon;
			renderer.setRenderBounds(cUpper, nLower, nLower, 1, nUpper, nUpper);
			renderer.renderStandardBlock(duct, x, y, z);
		}
		if(dir == Library.NEG_X) {
			state.sides[5] = false;
			state.sides[4] = false;
			renderer.setRenderBounds(cLower, lower, lower, lower, upper, upper);
			renderer.renderStandardBlock(duct, x, y, z); state.reset();
			state.icon = newIcon;
			renderer.setRenderBounds(0, nLower, nLower, nLower, nUpper, nUpper);
			renderer.renderStandardBlock(duct, x, y, z);
		}

		if(dir == Library.POS_Y) {
			state.sides[1] = false;
			state.sides[0] = false;
			renderer.setRenderBounds(lower, upper, lower, upper, cUpper, upper);
			renderer.renderStandardBlock(duct, x, y, z); state.reset();
			state.icon = newIcon;
			renderer.setRenderBounds(nLower, cUpper, nLower, nUpper, 1, nUpper);
			renderer.renderStandardBlock(duct, x, y, z);
		}
		if(dir == Library.NEG_Y) {
			state.sides[1] = false;
			state.sides[0] = false;
			renderer.setRenderBounds(lower, cLower, lower, upper, lower, upper);
			renderer.renderStandardBlock(duct, x, y, z); state.reset();
			state.icon = newIcon;
			renderer.setRenderBounds(nLower, 0, nLower, nUpper, nLower, nUpper);
			renderer.renderStandardBlock(duct, x, y, z);
		}

		if(dir == Library.POS_Z) {
			state.sides[3] = false;
			state.sides[2] = false;
			renderer.setRenderBounds(lower, lower, upper, upper, upper, cUpper);
			renderer.renderStandardBlock(duct, x, y, z); state.reset();
			state.icon = newIcon;
			renderer.setRenderBounds(nLower, nLower, cUpper, nUpper, nUpper, 1);
			renderer.renderStandardBlock(duct, x, y, z);
		}
		if(dir == Library.NEG_Z) {
			state.sides[3] = false;
			state.sides[2] = false;
			renderer.setRenderBounds(lower, lower, cLower, upper, upper, lower);
			renderer.renderStandardBlock(duct, x, y, z); state.reset();
			state.icon = newIcon;
			renderer.setRenderBounds(nLower, nLower, 0, nUpper, nUpper, cLower);
			renderer.renderStandardBlock(duct, x, y, z);
		}
		
		state.icon = null;
	}

	@Override
	public boolean shouldRender3DInInventory(int modelId) {
		return true;
	}

	@Override
	public int getRenderId() {
		return PneumoTube.renderID;
	}
}
