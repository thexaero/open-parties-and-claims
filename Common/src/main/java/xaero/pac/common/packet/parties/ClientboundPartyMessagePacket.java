/*
 * Open Parties and Claims - adds chunk claims and player parties to Minecraft
 * Copyright (C) 2026, Xaero <xaero1996@gmail.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of version 3 of the GNU Lesser General Public License
 * (LGPL-3.0-only) as published by the Free Software Foundation.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received copies of the GNU Lesser General Public License
 * and the GNU General Public License along with this program.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package xaero.pac.common.packet.parties;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.common.util.json.XaeroJsonUtils;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public class ClientboundPartyMessagePacket {

	private final Component message;

	public ClientboundPartyMessagePacket(Component message) {
		super();
		this.message = message;
	}
	
	public static class Codec implements BiConsumer<ClientboundPartyMessagePacket, FriendlyByteBuf>, Function<FriendlyByteBuf, ClientboundPartyMessagePacket> {

		@Override
		public ClientboundPartyMessagePacket apply(FriendlyByteBuf input) {
			try {
				if(input.readableBytes() > 262144)
					return null;
				CompoundTag tag = (CompoundTag) input.readNbt(NbtAccounter.unlimitedHeap());
				if(tag == null)
					return null;
				String messageJson = tag.getStringOr("m", "");
				Component message = XaeroJsonUtils.fromJson(messageJson);
				return new ClientboundPartyMessagePacket(message);
			} catch(Throwable t){
				OpenPartiesAndClaims.LOGGER.error("invalid packet", t);
				return null;
			}
		}

		@Override
		public void accept(ClientboundPartyMessagePacket t, FriendlyByteBuf u) {
			CompoundTag tag = new CompoundTag();
			String messageJson = XaeroJsonUtils.toJson(t.message);
			tag.putString("m", messageJson);
			u.writeNbt(tag);
		}
		
	}
	
	public static class ClientHandler implements Consumer<ClientboundPartyMessagePacket> {
		
		@Override
		public void accept(ClientboundPartyMessagePacket t) {
			if(t == null)
				return;
			OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getChat().addLines(t.message);
		}
		
	}
	
}
