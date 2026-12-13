package com.hbm.packet.toclient;

import java.util.LinkedHashMap;
import java.util.Map;

import com.hbm.dim.state.StarRingsClient;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.saveddata.StarRingsSavedData;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;

public class StarRingsSyncPacket implements IMessage {

	private Map<String, StarRingsSavedData.Star> stars;

	public StarRingsSyncPacket() { }

	public StarRingsSyncPacket(Map<String, StarRingsSavedData.Star> stars) {
		this.stars = stars;
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeInt(stars.size());

		for(Map.Entry<String, StarRingsSavedData.Star> entry : stars.entrySet()) {
			StarRingsSavedData.Star star = entry.getValue();
			ByteBufUtils.writeUTF8String(buf, entry.getKey());
			buf.writeInt(star.frequency);
			buf.writeInt(star.sections);
			buf.writeInt(star.fuel[0].getID());
			buf.writeInt(star.fuel[1].getID());
			buf.writeInt(star.fill[0]);
			buf.writeInt(star.fill[1]);
			buf.writeBoolean(star.lit);
		}
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		int count = buf.readInt();
		stars = new LinkedHashMap<String, StarRingsSavedData.Star>();

		for(int i = 0; i < count; i++) {
			StarRingsSavedData.Star star = new StarRingsSavedData.Star();
			String key = ByteBufUtils.readUTF8String(buf);
			star.frequency = buf.readInt();
			star.sections = buf.readInt();
			star.fuel[0] = Fluids.fromID(buf.readInt());
			star.fuel[1] = Fluids.fromID(buf.readInt());
			star.fill[0] = buf.readInt();
			star.fill[1] = buf.readInt();
			star.lit = buf.readBoolean();
			stars.put(key, star);
		}
	}

	public static class Handler implements IMessageHandler<StarRingsSyncPacket, IMessage> {

		@Override
		@SideOnly(Side.CLIENT)
		public IMessage onMessage(StarRingsSyncPacket m, MessageContext ctx) {
			StarRingsClient.receive(m.stars);
			return null;
		}
	}
}
