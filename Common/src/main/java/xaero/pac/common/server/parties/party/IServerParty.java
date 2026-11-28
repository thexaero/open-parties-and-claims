/*
 * Open Parties and Claims - adds chunk claims and player parties to Minecraft
 * Copyright (C) 2022-2026, Xaero <xaero1996@gmail.com> and contributors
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

package xaero.pac.common.server.parties.party;

import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.parties.party.IParty;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.ally.api.IPartyAllyAPI;
import xaero.pac.common.parties.party.api.IPartyPlayerInfoAPI;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.parties.party.member.api.IPartyMemberAPI;
import xaero.pac.common.server.expiration.ObjectManagerIOExpirableObject;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;
import java.util.stream.Stream;

public interface IServerParty
<
	M extends IPartyMember, 
	I extends IPartyPlayerInfo,
	A extends IPartyAlly
> extends IServerPartyAPI, IParty<M, I, A>, ObjectManagerIOExpirableObject {
	
	//internal api
	
	public boolean updateUsername(M member, String username);

	public A getAlly(String ownerUsername);

	public I getInvite(String username);

	@Override
	@Nullable
	public M getMemberInfo(@Nonnull String username);

	@Nonnull
	@Override
	@SuppressWarnings("unchecked")
	default Stream<IPartyMemberAPI> getMemberInfoStream() {
		return (Stream<IPartyMemberAPI>)(Object)getTypedMemberInfoStream();
	}

	@Nonnull
	@Override
	@SuppressWarnings("unchecked")
	default Stream<IPartyMemberAPI> getStaffInfoStream() {
		return (Stream<IPartyMemberAPI>)(Object)getTypedStaffInfoStream();
	}

	@Nonnull
	@Override
	@SuppressWarnings("unchecked")
	default Stream<IPartyMemberAPI> getNonStaffInfoStream() {
		return (Stream<IPartyMemberAPI>)(Object)getTypedNonStaffInfoStream();
	}

	@Nonnull
	@Override
	@SuppressWarnings("unchecked")
	default Stream<IPartyPlayerInfoAPI> getInvitedPlayersStream() {
		return (Stream<IPartyPlayerInfoAPI>)(Object)getTypedInvitedPlayersStream();
	}

	@Nonnull
	@Override
	@SuppressWarnings("unchecked")
	default Stream<IPartyAllyAPI> getAllyPartiesStream() {
		return (Stream<IPartyAllyAPI>)(Object)getTypedAllyPartiesStream();
	}

	@Override
	@SuppressWarnings("unchecked")
	default boolean setRank(@Nonnull IPartyMemberAPI member, @Nonnull PartyMemberRank rank) {
		return setRankTyped((M)member, rank);
	}

	PartyActionResult tryInvitePlayer(ServerPlayer byPlayer, UUID contextPlayerId, UUID targetPlayerId);

	PartyActionResult tryKickPlayer(ServerPlayer byPlayer, UUID contextPlayerId, String targetUsername);

	PartyActionResult tryRankPlayer(ServerPlayer byPlayer, UUID contextPlayerId, String targetUsername, PartyMemberRank rank);

	PartyActionResult trySendPartyMessage(ServerPlayer byPlayer, UUID contextPlayerId, PlayerChatMessage message);

	PartyActionResult tryLeave(ServerPlayer byPlayer, UUID contextPlayerId, String contextPlayerName);

	PartyActionResult tryAddAlly(ServerPlayer byPlayer, UUID contextPlayerId, UUID allyId);

	PartyActionResult tryRemoveAlly(ServerPlayer byPlayer, UUID contextPlayerId, UUID allyId);

	PartyActionResult tryRename(ServerPlayer byPlayer, UUID contextPlayerId, String name);

}
