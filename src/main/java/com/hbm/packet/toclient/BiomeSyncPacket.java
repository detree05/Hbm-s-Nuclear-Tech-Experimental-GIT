package com.hbm.packet.toclient;

import com.hbm.world.WorldUtil;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

public class BiomeSyncPacket implements IMessage {
	
	int[] chunkX;
	int[] chunkZ;
	short[][] biomeArrays;
	
	public BiomeSyncPacket() { }

	public BiomeSyncPacket(int[] chunkX, int[] chunkZ, short[][] biomeArrays) {
		this.chunkX = chunkX;
		this.chunkZ = chunkZ;
		this.biomeArrays = biomeArrays;
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeInt(this.chunkX.length);
		for(int c = 0; c < this.chunkX.length; c++) {
			buf.writeInt(this.chunkX[c]);
			buf.writeInt(this.chunkZ[c]);
			for(int i = 0; i < 256; i++) {
				buf.writeShort(this.biomeArrays[c][i]);
			}
		}
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		int count = buf.readInt();
		this.chunkX = new int[count];
		this.chunkZ = new int[count];
		this.biomeArrays = new short[count][];
		for(int c = 0; c < count; c++) {
			this.chunkX[c] = buf.readInt();
			this.chunkZ[c] = buf.readInt();
			this.biomeArrays[c] = new short[256];
			for(int i = 0; i < 256; i++) {
				this.biomeArrays[c][i] = buf.readShort();
			}
		}
	}

	public static class Handler implements IMessageHandler<BiomeSyncPacket, IMessage> {
		
		@Override
		@SideOnly(Side.CLIENT)
		public IMessage onMessage(BiomeSyncPacket m, MessageContext ctx) {
			
			World world = Minecraft.getMinecraft().theWorld;
			
			for(int c = 0; c < m.biomeArrays.length; c++) {
				int chunkX = m.chunkX[c];
				int chunkZ = m.chunkZ[c];
				if(!world.getChunkProvider().chunkExists(chunkX, chunkZ)) continue;
				Chunk chunk = world.getChunkFromChunkCoords(chunkX, chunkZ);
				chunk.isModified = true;

				if(WorldUtil.EIDS_LOADED) {
					System.arraycopy(m.biomeArrays[c], 0, WorldUtil.getBiomeShortArray(chunk), 0, 256);
				} else {
					byte[] target = chunk.getBiomeArray();
					for(int i = 0; i < 256; i++) {
						target[i] = (byte) m.biomeArrays[c][i];
					}
				}
				world.markBlockRangeForRenderUpdate(chunkX << 4, 0, chunkZ << 4, (chunkX << 4) + 15, 255, (chunkZ << 4) + 15);
			}
			
			return null;
		}
	}
}
