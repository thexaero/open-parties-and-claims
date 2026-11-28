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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.claims.player.IPlayerChunkClaim;
import xaero.pac.common.claims.player.IPlayerClaimPosList;
import xaero.pac.common.claims.player.IPlayerDimensionClaims;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.ServerData;
import xaero.pac.common.server.claims.IServerClaimsManager;
import xaero.pac.common.server.claims.IServerDimensionClaimsManager;
import xaero.pac.common.server.claims.IServerRegionClaims;
import xaero.pac.common.server.claims.player.IServerPlayerClaimInfo;
import xaero.pac.common.server.parties.party.IPartyManager;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.parties.party.PartyActionResult;
import xaero.pac.common.server.world.ServerLevelHelper;

import java.util.function.BiConsumer;
import java.util.function.Function;

public class ServerboundPartyLeavePacket {

	public ServerboundPartyLeavePacket() {
		super();
	}

	public static class Codec implements BiConsumer<ServerboundPartyLeavePacket, FriendlyByteBuf>, Function<FriendlyByteBuf, ServerboundPartyLeavePacket> {

		@Override
		public ServerboundPartyLeavePacket apply(FriendlyByteBuf input) {
			try {
				if(input.readableBytes() > 2048)
					return null;
				CompoundTag tag = (CompoundTag) input.readNbt(NbtAccounter.unlimitedHeap());
				if(tag == null)
					return null;
				return new ServerboundPartyLeavePacket();
			} catch(Throwable t) {
				return null;
			}
		}

		@Override
		public void accept(ServerboundPartyLeavePacket t, FriendlyByteBuf u) {
			CompoundTag tag = new CompoundTag();
			u.writeNbt(tag);
		}
		
	}
	
	public static class ServerHandler implements BiConsumer<ServerboundPartyLeavePacket,ServerPlayer> {
		
		@Override
		public void accept(ServerboundPartyLeavePacket t, ServerPlayer serverPlayer) {
			if(t == null)
				return;
			MinecraftServer server = ServerLevelHelper.getServer(serverPlayer);
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
					serverData = ServerData.from(server);
			IPartyManager<IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> partyManager = serverData.getPartyManager();
			IServerParty<?, ?, ?> party = partyManager.getPartyByMember(serverPlayer.getUUID());
			if(party == null)
				return;
			String username = serverPlayer.getGameProfile().name();
			PartyActionResult result = party.tryLeave(serverPlayer, serverPlayer.getUUID(), username);
			if(!result.isSuccess())
				partyManager.getPartySynchronizer().sendPartyActionResult(serverPlayer, result, username);
		}
		
	}
	
}
