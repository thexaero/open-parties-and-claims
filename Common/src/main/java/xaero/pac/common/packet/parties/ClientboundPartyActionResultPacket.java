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

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.common.server.parties.party.PartyActionResult;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public class ClientboundPartyActionResultPacket {

	private final PartyActionResult result;
	private final String targetName;

	public ClientboundPartyActionResultPacket(PartyActionResult result, String targetName) {
		super();
		this.result = result;
		this.targetName = targetName;
	}
	
	public static class Codec implements BiConsumer<ClientboundPartyActionResultPacket, FriendlyByteBuf>, Function<FriendlyByteBuf, ClientboundPartyActionResultPacket> {

		@Override
		public ClientboundPartyActionResultPacket apply(FriendlyByteBuf input) {
			try {
				if(input.readableBytes() > 512)
					return null;
				CompoundTag tag = (CompoundTag) input.readNbt(NbtAccounter.unlimitedHeap());
				if(tag == null)
					return null;
				int resultIndex = tag.getIntOr("r", 0);
				PartyActionResult result = PartyActionResult.values()[resultIndex];
				String targetName = tag.getStringOr("n", "");
				return new ClientboundPartyActionResultPacket(result, targetName);
			} catch(Throwable t){
				OpenPartiesAndClaims.LOGGER.error("invalid packet", t);
				return null;
			}
		}

		@Override
		public void accept(ClientboundPartyActionResultPacket t, FriendlyByteBuf u) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("r", t.result.ordinal());
			if(t.targetName != null)
				tag.putString("n", t.targetName);
			u.writeNbt(tag);
		}
		
	}
	
	public static class ClientHandler implements Consumer<ClientboundPartyActionResultPacket> {
		
		@Override
		public void accept(ClientboundPartyActionResultPacket t) {
			if(t == null)
				return;
			Component resultMessage = t.result.getMessage(t.targetName);
			if(resultMessage == null)
				return;
			if(!t.result.isSuccess())
				resultMessage = resultMessage.copy().withStyle(ChatFormatting.RED);
			OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getChat().addLines(resultMessage);
		}
		
	}
	
}
