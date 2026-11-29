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

package xaero.pac.client.parties.party;

import net.minecraft.client.Minecraft;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.gui.party.PartyScreen;
import xaero.pac.common.parties.party.Party;
import xaero.pac.common.parties.party.ally.PartyAlly;
import xaero.pac.common.parties.party.member.PartyInvite;
import xaero.pac.common.parties.party.member.PartyMember;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.util.FastStringSortedList;
import xaero.pac.common.util.linked.LinkedChain;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ClientParty extends Party implements IClientParty<PartyMember, PartyInvite, PartyAlly> {

	//don't see this type of storage (FastStringSortedList) being necessary but why not
	private final FastStringSortedList<PartyMember> sortedRankedMemberInfo;
	private final FastStringSortedList<PartyMember> sortedUnrankedMemberInfo;
	private final FastStringSortedList<PartyInvite> sortedInvites;

	protected ClientParty(PartyMember owner, UUID id, List<PartyMember> staffInfo, Map<UUID, PartyMember> memberInfo,
	                      LinkedChain<PartyMember> linkedMemberInfo, Map<UUID, PartyInvite> invitedPlayers,
	                      LinkedChain<PartyInvite> linkedInvitedPlayers, Map<UUID, PartyAlly> allyParties,
	                      LinkedChain<PartyAlly> linkedAllyParties,
						  FastStringSortedList<PartyMember> sortedRankedMemberInfo,
	                      FastStringSortedList<PartyMember> sortedUnrankedMemberInfo,
	                      FastStringSortedList<PartyInvite> sortedInvites
	) {
		super(owner, id, staffInfo, memberInfo, linkedMemberInfo, invitedPlayers, linkedInvitedPlayers, allyParties, linkedAllyParties);
		this.sortedRankedMemberInfo = sortedRankedMemberInfo;
		this.sortedUnrankedMemberInfo = sortedUnrankedMemberInfo;
		this.sortedInvites = sortedInvites;
	}

	@Override
	public boolean changeOwner(UUID newOwnerId, String newOwnerUsername) {
		PartyMember newOwnerOldInfo = getMemberInfo(newOwnerId);
		if(!super.changeOwner(newOwnerId, newOwnerUsername))
			return false;
		if(newOwnerOldInfo == null || newOwnerOldInfo.getRank() != PartyMemberRank.MEMBER)
			return true;
		String key = newOwnerOldInfo.getUsername().toLowerCase();
		sortedUnrankedMemberInfo.remove(key, newOwnerOldInfo);
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onMembersUpdate();
		return true;
	}

	@Override
	protected boolean addStaff(PartyMember m) {
		if(super.addStaff(m)){
			String key = m.getUsername().toLowerCase();
			sortedRankedMemberInfo.add(key, m);
			if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
				partyScreen.onMembersUpdate();
			return true;
		}
		return false;
	}

	@Override
	protected boolean removeStaff(PartyMember m) {
		if(super.removeStaff(m)){
			String key = m.getUsername().toLowerCase();
			sortedRankedMemberInfo.remove(key, m);
			if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
				partyScreen.onMembersUpdate();
			return true;
		}
		return false;
	}

	@Override
	public PartyMember addMemberClean(UUID memberUUID, PartyMemberRank rank, String playerUsername) {
		PartyMember addedMember = super.addMemberClean(memberUUID, rank, playerUsername);
		if(addedMember == null)
			return null;
		String key = addedMember.getUsername().toLowerCase();
		if(addedMember.getRank() != PartyMemberRank.MEMBER)
			return addedMember;
		sortedUnrankedMemberInfo.add(key, addedMember);
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onMembersUpdate();
		return addedMember;
	}

	@Override
	public PartyMember removeMember(UUID memberUUID) {
		PartyMember removedMember = super.removeMember(memberUUID);
		if(removedMember == null)
			return null;
		String key = removedMember.getUsername().toLowerCase();
		if(removedMember.getRank() != PartyMemberRank.MEMBER)
			return removedMember;
		sortedUnrankedMemberInfo.remove(key, removedMember);
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onMembersUpdate();
		return removedMember;
	}

	@Override
	public PartyInvite invitePlayerClean(UUID playerUUID, String playerUsername) {
		PartyInvite invite = super.invitePlayerClean(playerUUID, playerUsername);
		if(invite == null)
			return null;
		String key = invite.getUsername().toLowerCase();
		sortedInvites.add(key, invite);
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onInvitesUpdate();
		return invite;
	}

	@Override
	public PartyInvite uninvitePlayer(UUID playerUUID) {
		PartyInvite removedInvite = super.uninvitePlayer(playerUUID);
		if(removedInvite == null)
			return null;
		String key = removedInvite.getUsername().toLowerCase();
		sortedInvites.remove(key, removedInvite);
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onInvitesUpdate();
		return removedInvite;
	}

	@Nonnull
	@Override
	public PartyMember getRankedPartyMember(int index) {
		return sortedRankedMemberInfo.get(index);
	}

	@Nonnull
	public PartyMember getUnrankedPartyMember(int index){
		return sortedUnrankedMemberInfo.get(index);
	}

	public int getUnrankedMemberCount(){
		return sortedUnrankedMemberInfo.size();
	}

	@Override
	public int getRankedMemberCount() {
		return getMemberCount() - getUnrankedMemberCount();
	}

	@Nonnull
	@Override
	public PartyInvite getInvite(int index){
		return sortedInvites.get(index);
	}

	@Override
	public int searchRankedMembers(String playerName){
		String key = playerName.toLowerCase();
		return sortedRankedMemberInfo.getIndex(key);
	}

	@Override
	public int searchUnrankedMembers(String playerName){
		String key = playerName.toLowerCase();
		return sortedUnrankedMemberInfo.getIndex(key);
	}

	@Override
	public int searchInvites(String playerName){
		String key = playerName.toLowerCase();
		return sortedInvites.getIndex(key);
	}

	@Nonnull
	@Override
	public String getEffectiveName() {
		IClientPartyStorage<?,?,?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
		if(partyStorage.getParty() == this) {
			String customName = partyStorage.getPartyName();
			if (customName != null && !customName.isEmpty())
				return customName;
		}
		return getDefaultName();
	}

	public static final class Builder extends Party.Builder {
			
		private Builder() {
		}
		
		@Override
		public Builder setDefault() {
			super.setDefault();
			return this;
		}

		@Override
		public Builder setOwner(PartyMember owner) {
			super.setOwner(owner);
			return this;
		}

		@Override
		public Builder setId(UUID id) {
			super.setId(id);
			return this;
		}

		@Override
		public Builder setMemberInfo(Map<UUID, PartyMember> memberInfo) {
			super.setMemberInfo(memberInfo);
			return this;
		}

		@Override
		public Builder setInvitedPlayers(Map<UUID, PartyInvite> invitedPlayers) {
			super.setInvitedPlayers(invitedPlayers);
			return this;
		}

		@Override
		public Builder setAllyParties(Map<UUID, PartyAlly> allyParties) {
			super.setAllyParties(allyParties);
			return this;
		}

		@Override
		public ClientParty build() {
			return (ClientParty) super.build();
		}

		public static Builder begin() {
			return new Builder().setDefault();
		}

		@Override
		protected ClientParty buildInternally(List<PartyMember> staffInfo, LinkedChain<PartyMember> linkedMemberInfo, LinkedChain<PartyInvite> linkedInvitedPlayers, LinkedChain<PartyAlly> linkedAllyParties) {
			FastStringSortedList<PartyMember> sortedRankedMemberInfo = new FastStringSortedList<>(3);
			FastStringSortedList<PartyMember> sortedUnrankedMemberInfo = new FastStringSortedList<>(3);
			FastStringSortedList<PartyInvite> sortedInvites = new FastStringSortedList<>(3);
			return new ClientParty(
					owner, id, staffInfo, memberInfo, linkedMemberInfo,
					invitedPlayers, linkedInvitedPlayers, allyParties,
					linkedAllyParties, sortedRankedMemberInfo, sortedUnrankedMemberInfo,
					sortedInvites
			);
		}
		
	}

}
