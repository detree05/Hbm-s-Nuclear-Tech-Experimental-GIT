package com.hbm.packet.toclient;

import java.util.ArrayList;
import java.util.List;

import com.hbm.inventory.gui.GUISpaceElevatorLinker;
import com.hbm.items.tool.ItemSpaceElevatorLinker.ElevatorInfo;
import com.hbm.util.BufferUtil;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;

public class SpaceElevatorLinkerPacket implements IMessage {

	ElevatorInfo from;
	List<ElevatorInfo> list = new ArrayList<ElevatorInfo>();

	public SpaceElevatorLinkerPacket() { }

	public SpaceElevatorLinkerPacket(ElevatorInfo from, List<ElevatorInfo> list) {
		this.from = from;
		this.list = list;
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		from = readInfo(buf);

		int count = buf.readInt();
		list = new ArrayList<ElevatorInfo>(count);
		for(int i = 0; i < count; i++) {
			list.add(readInfo(buf));
		}
	}

	@Override
	public void toBytes(ByteBuf buf) {
		writeInfo(buf, from);

		buf.writeInt(list.size());
		for(ElevatorInfo info : list) {
			writeInfo(buf, info);
		}
	}

	private static void writeInfo(ByteBuf buf, ElevatorInfo info) {
		BufferUtil.writeString(buf, info.name);
		buf.writeInt(info.dim);
		buf.writeInt(info.x);
		buf.writeInt(info.y);
		buf.writeInt(info.z);
		BufferUtil.writeString(buf, info.bodyId);

		if(info.partner != null) {
			buf.writeBoolean(true);
			BufferUtil.writeIntArray(buf, info.partner);
		} else {
			buf.writeBoolean(false);
		}
	}

	private static ElevatorInfo readInfo(ByteBuf buf) {
		String name = BufferUtil.readString(buf);
		int dim = buf.readInt();
		int x = buf.readInt();
		int y = buf.readInt();
		int z = buf.readInt();
		String bodyId = BufferUtil.readString(buf);
		int[] partner = buf.readBoolean() ? BufferUtil.readIntArray(buf) : null;

		return new ElevatorInfo(name, dim, x, y, z, bodyId, partner);
	}

	public static class Handler implements IMessageHandler<SpaceElevatorLinkerPacket, IMessage> {

		@Override
		@SideOnly(Side.CLIENT)
		public IMessage onMessage(SpaceElevatorLinkerPacket m, MessageContext ctx) {
			Minecraft.getMinecraft().displayGuiScreen(new GUISpaceElevatorLinker(m.from, m.list));
			return null;
		}
	}
}
