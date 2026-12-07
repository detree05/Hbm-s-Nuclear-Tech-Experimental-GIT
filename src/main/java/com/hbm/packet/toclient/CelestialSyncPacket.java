package com.hbm.packet.toclient;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hbm.dim.CelestialBody;
import com.hbm.dim.CelestialRegistry;
import com.hbm.dim.state.BodyState;
import com.hbm.dim.state.ClientCelestialState;
import com.hbm.dim.state.ClientCelestialState.BodyUpdate;
import com.hbm.dim.trait.CelestialBodyTrait;
import com.hbm.dim.trait.CelestialTraitRegistry;
import com.hbm.dim.trait.CelestialTraitRegistry.TraitEntry;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class CelestialSyncPacket implements IMessage {

	private boolean full;
	private List<BodyUpdate> bodies = new ArrayList<BodyUpdate>();

	public CelestialSyncPacket() { }

	public CelestialSyncPacket(boolean full, Collection<BodyState> states) {
		this.full = full;
		if(states == null) return;

		for(BodyState state : states) {
			if(state == null || state.body == null) continue;
			if(CelestialRegistry.netIdOf(state.body) < 0) continue;

			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> snapshot = state.overrides;
			Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits = null;
			if(snapshot != null) {
				traits = new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>(snapshot);
			}

			bodies.add(new BodyUpdate(state.body, state.revision, snapshot != null, traits));
		}
	}

	@Override
	public void toBytes(ByteBuf buf) {
		buf.writeBoolean(full);
		buf.writeShort(bodies.size());

		for(BodyUpdate entry : bodies) {
			buf.writeShort(CelestialRegistry.netIdOf(entry.body));
			buf.writeInt(entry.revision);
			buf.writeBoolean(entry.hasOverride);

			// every trait is length prefixed so a receiver can skip traits it does not know
			List<ByteBuf> payloads = new ArrayList<ByteBuf>();
			List<Integer> payloadIds = new ArrayList<Integer>();

			if(entry.hasOverride && entry.traits != null) {
				for(Map.Entry<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> trait : entry.traits.entrySet()) {
					int traitNetId = CelestialTraitRegistry.netIdOf(trait.getKey());
					if(traitNetId < 0) continue;

					ByteBuf payload = Unpooled.buffer();
					trait.getValue().writeToBytes(payload);
					if(payload.readableBytes() > Short.MAX_VALUE) {
						MainRegistry.logger.error("Celestial trait " + trait.getKey().getName() + " is too large to sync (" + payload.readableBytes() + " bytes), skipping");
						continue;
					}

					payloads.add(payload);
					payloadIds.add(traitNetId);
				}
			}

			buf.writeByte(payloads.size());
			for(int t = 0; t < payloads.size(); t++) {
				ByteBuf payload = payloads.get(t);
				buf.writeByte(payloadIds.get(t));
				buf.writeShort(payload.readableBytes());
				buf.writeBytes(payload);
			}
		}
	}

	@Override
	public void fromBytes(ByteBuf buf) {
		try {
			full = buf.readBoolean();
			int count = buf.readShort();
			bodies = new ArrayList<BodyUpdate>(Math.max(count, 0));

			for(int i = 0; i < count; i++) {
				int bodyNetId = buf.readShort();
				int revision = buf.readInt();
				boolean hasOverride = buf.readBoolean();
				int traitCount = buf.readByte() & 0xFF;

				Map<Class<? extends CelestialBodyTrait>, CelestialBodyTrait> traits =
					new LinkedHashMap<Class<? extends CelestialBodyTrait>, CelestialBodyTrait>();

				for(int t = 0; t < traitCount; t++) {
					int traitNetId = buf.readByte() & 0xFF;
					int length = buf.readShort() & 0xFFFF;
					ByteBuf payload = buf.readSlice(length);

					TraitEntry<CelestialBodyTrait> entry = CelestialTraitRegistry.byNetId(traitNetId);
					if(entry == null) {
						MainRegistry.logger.warn("Skipping unknown celestial trait net id " + traitNetId);
						continue;
					}

					CelestialBodyTrait trait = entry.create();
					trait.readFromBytes(payload);
					traits.put(entry.type, trait);
				}

				CelestialBody body = CelestialRegistry.byNetId(bodyNetId);
				if(body == null) {
					MainRegistry.logger.warn("Skipping celestial sync for unknown body net id " + bodyNetId);
					continue;
				}

				bodies.add(new BodyUpdate(body, revision, hasOverride, hasOverride ? traits : null));
			}
		} catch(Exception ex) {
			MainRegistry.logger.error("Could not decode celestial sync packet, dropping it", ex);
			full = false;
			bodies = new ArrayList<BodyUpdate>();
		}
	}

	public static class Handler implements IMessageHandler<CelestialSyncPacket, IMessage> {

		@Override
		@SideOnly(Side.CLIENT)
		public IMessage onMessage(CelestialSyncPacket m, MessageContext ctx) {
			ClientCelestialState.apply(m.full, m.bodies);
			return null;
		}
	}
}
