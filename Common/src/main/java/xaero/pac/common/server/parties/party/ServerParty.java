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

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import xaero.pac.common.claims.player.IPlayerChunkClaim;
import xaero.pac.common.claims.player.IPlayerClaimPosList;
import xaero.pac.common.claims.player.IPlayerDimensionClaims;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.Party;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.ally.PartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.parties.party.member.PartyInvite;
import xaero.pac.common.parties.party.member.PartyMember;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.parties.party.util.PartyUtils;
import xaero.pac.common.platform.Services;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.ServerData;
import xaero.pac.common.server.claims.IServerClaimsManager;
import xaero.pac.common.server.claims.IServerDimensionClaimsManager;
import xaero.pac.common.server.claims.IServerRegionClaims;
import xaero.pac.common.server.claims.player.IServerPlayerClaimInfo;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.expiration.ObjectManagerIOExpirableObject;
import xaero.pac.common.server.info.ServerInfo;
import xaero.pac.common.server.parties.command.PartyCommandRegister;
import xaero.pac.common.server.player.config.IPlayerConfig;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;
import xaero.pac.common.server.world.ServerLevelHelper;
import xaero.pac.common.util.linked.ILinkedChainNode;
import xaero.pac.common.util.linked.LinkedChain;
import xaero.pac.common.util.nbt.XaeroNbtUtil;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.stream.Stream;

public final class ServerParty extends Party implements IServerParty<PartyMember, PartyInvite, PartyAlly>, ObjectManagerIOExpirableObject, ILinkedChainNode<ServerParty> {

	private final PartyManager managedBy;
	private boolean dirty;
	private long registeredActivity;
	private ServerParty nextInChain;
	private ServerParty prevInChain;
	private boolean destroyed;
	private final Map<String, PartyMember> memberInfoByUsername;
	private final Map<String, PartyInvite> inviteByUsername;
	private final Map<String, PartyAlly> allyByUsername;
	private final Map<UUID, String> usernameByAlly;//because the actual party might be deleted

	protected ServerParty(PartyManager managedBy, PartyMember owner, UUID id, List<PartyMember> staffInfo, Map<UUID, PartyMember> memberInfo,
						  LinkedChain<PartyMember> linkedMemberInfo, Map<UUID, PartyInvite> invitedPlayers, LinkedChain<PartyInvite> linkedInvitedPlayers, Map<UUID, PartyAlly> allyParties, LinkedChain<PartyAlly> linkedAllyParties, Map<String, PartyMember> memberInfoByUsername, Map<String, PartyInvite> inviteByUsername, Map<String, PartyAlly> allyByUsername, Map<UUID, String> usernameByAlly) {
		super(owner, id, staffInfo, memberInfo, linkedMemberInfo, invitedPlayers, linkedInvitedPlayers, allyParties, linkedAllyParties);
		this.managedBy = managedBy;
		this.memberInfoByUsername = memberInfoByUsername;
		this.inviteByUsername = inviteByUsername;
		this.allyByUsername = allyByUsername;
		this.usernameByAlly = usernameByAlly;
		this.registeredActivity = managedBy.getExpirationHandler().getServerInfo().getTotalUseTime();
	}

	@Override
	public boolean changeOwner(UUID newOwnerId, String newOwnerUsername) {
		PartyMember oldOwner = getOwner();
		boolean result = super.changeOwner(newOwnerId, newOwnerUsername);
		if(result){
			memberInfoByUsername.put(oldOwner.getUsername().toLowerCase(), getMemberInfo(oldOwner.getUUID()));
			memberInfoByUsername.put(this.owner.getUsername().toLowerCase(), this.owner);
			if(managedBy != null) {
				managedBy.onOwnerChange(oldOwner, this.owner);
				if (managedBy.isLoaded()) {
					managedBy.getPartySynchronizer().syncToPartyUpdateOwner(this);
					IPlayerConfig newOwnerConfig = managedBy.getPlayerConfigs().getLoadedConfig(newOwnerId);
					managedBy.getPartySynchronizer().syncToPartyAndAlliersUpdateName(this, newOwnerConfig.getEffective(PlayerConfigOptions.PARTY_NAME));
					managedBy.getPartySynchronizer().syncPrimaryPartySwitchForAll(this);
				}
			}
			setDirty(true);
		}
		return result;
	}

	@Override
	public PartyMember addMember(@Nonnull UUID memberUUID, @Nullable PartyMemberRank rank, @Nonnull String playerUsername) {//if this party is not managed yet, then managedBy should be null
		if(managedBy != null) {
			if(managedBy.getPartyByMember(memberUUID) != null)
				return null;
		}
		PartyMember m = super.addMember(memberUUID, rank, playerUsername);
		if(m == null)
			return null;
		setDirty(true);
		return m;
	}
	
	public PartyMember addMemberClean(UUID memberUUID, PartyMemberRank rank, String playerUsername) {//if this party is not managed yet, then managedBy should be null
		PartyMember m = super.addMemberClean(memberUUID, rank, playerUsername);
		if(m == null)
			return null;
		String playerUsernameLowerCase = playerUsername.toLowerCase();
		PartyMember sameNameMember = memberInfoByUsername.get(playerUsernameLowerCase);
		if(sameNameMember != null)
			updateUsername(sameNameMember, sameNameMember.getUUID() + "");//the old member no longer has the name
		memberInfoByUsername.put(playerUsernameLowerCase, m);
		if(managedBy != null) {
			managedBy.onMemberAdded(this, m);
			if(managedBy.isLoaded())
				managedBy.getPartySynchronizer().syncToPartyAddMember(this, (PartyMember) m);
		}
		return m;
	}

	@Override
	public PartyMember removeMember(@Nonnull UUID memberUUID) {//if this party is not managed yet, then managedBy should be null
		PartyMember m = super.removeMember(memberUUID);
		if(m == null)
			return null;
		if(managedBy != null) {
			managedBy.onMemberRemoved(this, m);
			if(managedBy.isLoaded())
				managedBy.getPartySynchronizer().syncToPartyRemoveMember(this, m);
		}
		memberInfoByUsername.remove(m.getUsername().toLowerCase());
		setDirty(true);
		return m;
	}

	@Nullable
	@Override
	public PartyMember getMemberInfo(@Nonnull String username){
		return memberInfoByUsername.get(username.toLowerCase());
	}

	@Override
	public void addAllyParty(@Nonnull UUID partyId) {
		super.addAllyParty(partyId);
		setDirty(true);
	}
	
	public void addAllyPartyClean(UUID partyId) {
		super.addAllyPartyClean(partyId);
		if(managedBy.isLoaded())
			updateAllyNameMap(partyId, managedBy.getPartyById(partyId).getOwner().getUsername());
		managedBy.onAllyAdded(this, partyId);
	}

	@Override
	public void removeAllyParty(@Nonnull UUID partyId) {
		super.removeAllyParty(partyId);
		if(managedBy.isLoaded())
			updateAllyNameMap(partyId, null);
		setDirty(true);
		managedBy.onAllyRemoved(this, partyId, false);
	}

	public PartyAlly getAlly(String ownerUsername){
		return allyByUsername.get(ownerUsername.toLowerCase());
	}

	@Override
	public PartyInvite invitePlayer(@Nonnull UUID playerUUID, @Nonnull String playerUsername) {
		PartyInvite result = super.invitePlayer(playerUUID, playerUsername);
		if(result != null)
			setDirty(true);
		return result;
	}
	
	public PartyInvite invitePlayerClean(UUID playerUUID, String playerUsername) {
		PartyInvite playerInfo = super.invitePlayerClean(playerUUID, playerUsername);
		if(playerInfo == null)
			return null;
		String playerUsernameLowercase = playerUsername.toLowerCase();
		PartyInvite sameNameInvite = inviteByUsername.get(playerUsernameLowercase);
		if(sameNameInvite != null)
			sameNameInvite.setUsername(sameNameInvite.getUUID() + "");//this player no longer has the name
		inviteByUsername.put(playerUsernameLowercase, playerInfo);
		if(managedBy.isLoaded())
			managedBy.getPartySynchronizer().syncToPartyAddInvite(this, playerInfo);
		return playerInfo;
	}

	@Override
	public PartyInvite uninvitePlayer(@Nonnull UUID playerUUID) {
		PartyInvite playerInfo = super.uninvitePlayer(playerUUID);
		if(playerInfo == null)
			return null;
		setDirty(true);
		return playerInfo;
	}

	@Override
	protected PartyInvite removeInvitedPlayer(UUID playerId) {
		PartyInvite playerInfo = super.removeInvitedPlayer(playerId);
		if(playerInfo != null)
			inviteByUsername.remove(playerInfo.getUsername().toLowerCase());
		if(playerInfo != null && managedBy.isLoaded())
			managedBy.getPartySynchronizer().syncToPartyRemoveInvite(this, playerInfo);
		return playerInfo;
	}

	public PartyInvite getInvite(String username){
		return inviteByUsername.get(username.toLowerCase());
	}

	@Override
	public boolean isDirty() {
		return dirty;
	}

	@Override
	public void setDirty(boolean dirty) {
		if(!this.dirty && dirty && managedBy != null)
			managedBy.getToSave().add(this);
		this.dirty = dirty;
	}

	@Override
	public String getFileName() {
		return getId().toString();
	}

	@Override
	public boolean setRankTyped(@Nonnull PartyMember member, @Nonnull PartyMemberRank rank) {
		if(!super.setRankTyped(member, rank))
			return false;
		setDirty(true);
		if(managedBy.isLoaded())
			managedBy.getPartySynchronizer().syncToPartyUpdateMember(this, member);
		return true;
	}

	@Override
	public boolean updateUsername(PartyMember member, String username) {
		String oldName = member.getUsername();
		if(Objects.equals(oldName, username) || getMemberInfo(member.getUUID()) != member)
			return false;
		member.setUsername(username);
		memberInfoByUsername.remove(oldName.toLowerCase());
		memberInfoByUsername.put(username.toLowerCase(), member);
		setDirty(true);
		if(managedBy.isLoaded()) {
			if (owner != member)
				managedBy.getPartySynchronizer().syncToPartyUpdateMember(this, member);
			else {
				UUID partyId = getId();
				managedBy.getTypedPartiesThatAlly(partyId).forEach(allier -> allier.updateAllyNameMap(partyId, username));
				managedBy.getPartySynchronizer().syncToPartyUpdateOwner(this);
			}
		}
		return true;
	}

	public void updateAllyNameMap(UUID allyId, String username){
		String oldName = usernameByAlly.get(allyId);
		if(oldName != null)
			allyByUsername.remove(oldName);
		if(username == null){
			usernameByAlly.remove(allyId);
			return;
		}
		String usernameLowercase = username.toLowerCase();
		allyByUsername.put(usernameLowercase, getAlly(allyId));
		usernameByAlly.put(allyId, usernameLowercase);
	}

	@Override
	public PartyActionResult tryInvitePlayer(ServerPlayer byPlayer, UUID contextPlayerId, UUID targetPlayerId) {
		IPartyMember contextPlayerInfo = getMemberInfo(contextPlayerId);
		if(contextPlayerInfo.getRank().ordinal() < PartyMemberRank.MODERATOR.ordinal())
			return PartyActionResult.CANT_INVITE;
		if(getMemberInfo(targetPlayerId) != null)
			return PartyActionResult.INVITING_ALREADY_YOUR_PARTY;
		if(managedBy.getPartyByMember(targetPlayerId) != null)
			return PartyActionResult.INVITING_ALREADY_A_PARTY;
		else if(getInviteCount() >= ServerConfig.CONFIG.maxPartyInvites.get())
			return PartyActionResult.INVITE_LIMIT;
		if(getMemberCount() >= ServerConfig.CONFIG.maxPartyMembers.get())
			return PartyActionResult.MEMBER_LIMIT;

		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		ServerPlayer targetPlayer = server.getPlayerList().getPlayer(targetPlayerId);
		if(targetPlayer == null)
			return PartyActionResult.INVITE_NOT_ONLINE;

		String targetName = targetPlayer.nameAndId().name();
		invitePlayer(targetPlayerId, targetName);

		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
				serverData = ServerData.from(server);
		AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();

		Component callerName = Component.literal(byPlayer.nameAndId().name()).withStyle(ChatFormatting.DARK_GREEN);
		Component targetNameComponent = Component.literal(targetName).withStyle(ChatFormatting.YELLOW);

		Component acceptComponent = adaptiveLocalizer.getFor(targetPlayer, "gui.xaero_parties_invite_target_message", callerName, getDefaultName());
		acceptComponent.getSiblings().add(Component.literal(" "));
		acceptComponent.getSiblings().add(
				adaptiveLocalizer.getFor(targetPlayer, "gui.xaero_parties_invite_target_message_accept")
				.withStyle(s -> s.withColor(ChatFormatting.GREEN)
						.withClickEvent(new ClickEvent.RunCommand("/" + PartyCommandRegister.COMMAND_PREFIX + " join " + getId()))
						.withHoverEvent(new HoverEvent.ShowText(adaptiveLocalizer.getFor(targetPlayer, "gui.xaero_parties_invite_target_message_accept_tooltip")))
				)
		);
		targetPlayer.sendSystemMessage(acceptComponent);
		XaeroNbtUtil.putUUID(Services.PLATFORM.getEntityAccess().getPersistentData(targetPlayer), "xaero_OPAC_LastInviteId", getId());

		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false, Component.translatable("gui.xaero_parties_invite_party_message", callerName, targetNameComponent));
		return PartyActionResult.SUCCESS;
	}

	@Override
	public PartyActionResult tryKickPlayer(ServerPlayer byPlayer, UUID contextPlayerId, String targetUsername){
		IPartyPlayerInfo targetPlayerInfo = getMemberInfo(targetUsername);
		if(targetPlayerInfo == null)
			targetPlayerInfo = getInvite(targetUsername);
		if(targetPlayerInfo == null)
			return PartyActionResult.KICKING_NOT_MEMBER;
		IPartyMember contextPlayerInfo = getMemberInfo(contextPlayerId);
		if(contextPlayerInfo.getRank().ordinal() < PartyMemberRank.MODERATOR.ordinal())
			return PartyActionResult.CANT_KICK;
		boolean targetIsMember = targetPlayerInfo instanceof IPartyMember;
		boolean contextIsOwner = getOwner() == contextPlayerInfo;

		if(targetIsMember) {
			IPartyMember targetMember = (IPartyMember) targetPlayerInfo;
			if(targetMember == getOwner())
				return PartyActionResult.KICKING_OWNER;
			if(!contextIsOwner && targetMember.getRank().ordinal() > contextPlayerInfo.getRank().ordinal())
				return PartyActionResult.KICKING_HIGHER_RANK;
		}
		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
				serverData = ServerData.from(server);
		AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
		UUID targetPlayerId = targetPlayerInfo.getUUID();
		uninvitePlayer(targetPlayerId);
		if(targetIsMember) {
			removeMember(targetPlayerId);

			ServerPlayer kickedPlayer = server.getPlayerList().getPlayer(targetPlayerId);
			if(kickedPlayer != null) {
				serverData.getPlayerPermissionChangeHandler().sendCommandsAndUpdatePermissions(kickedPlayer, serverData, false);

				Component acceptComponent = adaptiveLocalizer.getFor(kickedPlayer, "gui.xaero_parties_kick_target_message", getDefaultName()).withStyle(s -> s.withColor(ChatFormatting.RED));
				kickedPlayer.sendSystemMessage(acceptComponent);
			}
		}
		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false,
				PartyUtils.getKickMessage(byPlayer, targetPlayerInfo.getUsername()));
		return PartyActionResult.SUCCESS;
	}

	@Override
	public PartyActionResult tryRankPlayer(ServerPlayer byPlayer, UUID contextPlayerId, String targetUsername, PartyMemberRank rank) {
		PartyMember targetMember = getMemberInfo(targetUsername);
		if(targetMember == null)
			return PartyActionResult.RANKING_NOT_MEMBER;
		IPartyMember contextPlayerInfo = getMemberInfo(contextPlayerId);
		boolean contextIsOwner = getOwner() == contextPlayerInfo;

		if(!contextIsOwner && targetMember.getRank().ordinal() >= contextPlayerInfo.getRank().ordinal() || targetMember == getOwner())
			return PartyActionResult.RANKING_TARGET_HIGHEREQ;

		if(!contextIsOwner && rank.ordinal() >= contextPlayerInfo.getRank().ordinal())
			return PartyActionResult.RANKING_RANK_HIGHEREQ;

		setRankTyped(targetMember, rank);

		UUID targetPlayerId = targetMember.getUUID();
		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
				serverData = ServerData.from(server);
		ServerPlayer rankedPlayer = server.getPlayerList().getPlayer(targetPlayerId);
		if(rankedPlayer != null)
			serverData.getPlayerPermissionChangeHandler().sendCommandsAndUpdatePermissions(rankedPlayer, serverData, false);

		Component callerName = Component.literal(byPlayer.nameAndId().name()).withStyle(ChatFormatting.DARK_GREEN);
		Component targetName = Component.literal(targetMember.getUsername()).withStyle(ChatFormatting.YELLOW);

		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false, Component.translatable("gui.xaero_parties_rank_party_message", callerName, targetName, Component.literal(rank.toString()).withStyle(s -> s.withColor(rank.getColor()))));
		return PartyActionResult.SUCCESS;
	}

	@Override
	public PartyActionResult trySendPartyMessage(ServerPlayer byPlayer, UUID contextPlayerId, PlayerChatMessage message) {
		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
				serverData = ServerData.from(server);
		IPartyMember contextPlayerInfo = getMemberInfo(contextPlayerId);
		Component rankComponent = Component.literal((contextPlayerInfo.isOwner() ? "OWNER" : contextPlayerInfo.getRank().toString()) + " ")
				.withStyle(s -> s.withColor(contextPlayerInfo.isOwner() ? ChatFormatting.YELLOW : contextPlayerInfo.getRank().getColor()));
		Component nameComponent = Component.literal(byPlayer.nameAndId().name());
//		Component contentComponent = Component.literal(message).withStyle(s -> s.withColor(ChatFormatting.GRAY));
		Component messageSenderComponent = Component.literal("");
		messageSenderComponent.getSiblings().add(rankComponent);
		messageSenderComponent.getSiblings().add(nameComponent);
//		messageComponent.getSiblings().add(contentComponent);
		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false, messageSenderComponent, message);
		return PartyActionResult.SUCCESS;
	}

	@Override
	public PartyActionResult tryLeave(ServerPlayer byPlayer, UUID contextPlayerId, String contextPlayerName){
		IPartyMember memberToRemove = getMemberInfo(contextPlayerId);
		if(memberToRemove == null)
			return PartyActionResult.KICKING_NOT_MEMBER;
		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData =
				ServerData.from(server);
		AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
		IPartyMember contextPlayerInfo = getMemberInfo(contextPlayerId);
		boolean contextIsOwner = getOwner() == contextPlayerInfo;
		if(contextIsOwner)
			return PartyActionResult.LEAVING_OWN_PARTY;
		removeMember(memberToRemove.getUUID());

		UUID byPlayerId = byPlayer.getUUID();
		Component message;
		if(byPlayerId.equals(contextPlayerId))
			message = Component.translatable("gui.xaero_parties_leave_party_message", Component.literal(memberToRemove.getUsername()).withStyle(s -> s.withColor(ChatFormatting.YELLOW)));
		else
			message = PartyUtils.getKickMessage(byPlayer, contextPlayerName);
		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false, message);

		serverData.getPlayerPermissionChangeHandler().sendCommandsAndUpdatePermissions(byPlayer, serverData, false);
		byPlayer.sendSystemMessage(adaptiveLocalizer.getFor(byPlayer, "gui.xaero_parties_leave_caster_message", getDefaultName()));
		return PartyActionResult.SUCCESS;
	}

	@Override
	public PartyActionResult tryAddAlly(ServerPlayer byPlayer, UUID contextPlayerId, UUID allyId) {
		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData =
				ServerData.from(server);
		ServerParty targetPlayerParty = allyId == null ? null : managedBy.getPartyById(allyId);
		if(targetPlayerParty == this)
			return PartyActionResult.ALLY_TARGET_IN_YOUR_PARTY;
		if(targetPlayerParty == null)
			return PartyActionResult.ALLY_TARGET_NOT_IN_PARTY;
		if(isAlly(targetPlayerParty.getId()))
			return PartyActionResult.ALREADY_ALLY;
		if(getAllyCount() >= ServerConfig.CONFIG.maxPartyAllies.get())
			return PartyActionResult.ALLY_LIMIT;
		addAllyParty(targetPlayerParty.getId());

		new PartyOnActionUpdater().update(byPlayer, serverData, targetPlayerParty, serverData.getPlayerConfigManager(), mi -> false, Component.translatable("gui.xaero_parties_ally_player_target_party_info", Component.literal(getDefaultName()).withStyle(s -> s.withColor(ChatFormatting.DARK_GREEN)), targetPlayerParty.getDefaultName()));

		Component callerName = Component.literal(byPlayer.nameAndId().name()).withStyle(ChatFormatting.DARK_GREEN);
		Component targetPartyName = Component.literal(targetPlayerParty.getDefaultName()).withStyle(ChatFormatting.YELLOW);
		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false, Component.translatable("gui.xaero_parties_ally_caster_party_info", callerName, targetPartyName));

		return PartyActionResult.SUCCESS;
	}

	@Override
	public PartyActionResult tryRemoveAlly(ServerPlayer byPlayer, UUID contextPlayerId, UUID allyId) {
		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData =
				ServerData.from(server);
		ServerParty targetPlayerParty = allyId == null ? null : managedBy.getPartyById(allyId);

		if(targetPlayerParty == null)
			return PartyActionResult.UNALLY_NOT_FOUND;

		removeAllyParty(targetPlayerParty.getId());

		Component targetName = Component.literal(targetPlayerParty.getDefaultName()).withStyle(ChatFormatting.YELLOW);

		new PartyOnActionUpdater().update(byPlayer, serverData, targetPlayerParty, serverData.getPlayerConfigManager(), mi -> false, Component.translatable("gui.xaero_parties_unally_target_party_message", Component.literal(getDefaultName()).withStyle(s -> s.withColor(ChatFormatting.DARK_GREEN)), targetName));

		Component callerName = Component.literal(byPlayer.nameAndId().name()).withStyle(ChatFormatting.DARK_GREEN);

		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false, Component.translatable("gui.xaero_parties_unally_caster_party_message", callerName, targetName));
		return PartyActionResult.SUCCESS;
	}

	@Override
	public PartyActionResult tryRename(ServerPlayer byPlayer, UUID contextPlayerId, String name) {
		IPartyMember contextMember = getMemberInfo(contextPlayerId);
		if(contextMember == null || contextMember.getRank().ordinal() < PartyMemberRank.ADMIN.ordinal())
			return PartyActionResult.RENAME_NOT_ADMIN;
		IPlayerConfig partyOwnerConfig = managedBy.getPlayerConfigs().getLoadedConfig(owner.getUUID());
		IPlayerConfigAPI.SetResult setResult = partyOwnerConfig.tryToSet(PlayerConfigOptions.PARTY_NAME, name);
		if(setResult == IPlayerConfigAPI.SetResult.DEFAULTED)
			return PartyActionResult.RENAME_DEFAULTED;
		if(setResult != IPlayerConfigAPI.SetResult.SUCCESS)
			return PartyActionResult.RENAME_INVALID;
		MinecraftServer server = ServerLevelHelper.getServer(byPlayer);
		IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData =
				ServerData.from(server);
		Component callerName = Component.literal(byPlayer.nameAndId().name()).withStyle(ChatFormatting.DARK_GREEN);
		Component nameComponent = Component.literal(name).withStyle(ChatFormatting.YELLOW);
		new PartyOnActionUpdater().update(byPlayer, serverData, this, serverData.getPlayerConfigManager(), mi -> false, Component.translatable("gui.xaero_parties_rename_success", callerName, nameComponent));
		return PartyActionResult.SUCCESS;
	}

	@Nonnull
	@Override
	public String getEffectiveName() {
		IPlayerConfig partyOwnerConfig = managedBy.getPlayerConfigs().getLoadedConfig(owner.getUUID());
		String configuredAllyName = partyOwnerConfig.getEffective(PlayerConfigOptions.PARTY_NAME);
		if(!configuredAllyName.isEmpty())
			return configuredAllyName;
		return getDefaultName();
	}

	@Nonnull
	@Override
	public Stream<ServerPlayer> getOnlineMemberStream() {
		PlayerList playerList = managedBy.getServer().getPlayerList();
		//iterates over the smaller count
		if(playerList.getPlayerCount() > getMemberCount())
			return getTypedMemberInfoStream().map(mi -> playerList.getPlayer(mi.getUUID())).filter(Objects::nonNull);
		else
			return playerList.getPlayers().stream().filter(p -> getMemberInfo(p.getUUID()) != null);
	}

	@Override
	public void registerActivity(ServerInfo serverInfo) {
		if(serverInfo.getTotalUseTime() < registeredActivity)
			return;
		registeredActivity = serverInfo.getTotalUseTime();
		setDirty(true);
	}
	
	public void setRegisteredActivity(long registeredActivity) {
		this.registeredActivity = registeredActivity;
	}
	
	@Override
	public long getRegisteredActivity() {
		return registeredActivity;
	}

	@Override
	public void setNext(ServerParty element) {
		this.nextInChain = element;
	}

	@Override
	public void setPrevious(ServerParty element) {
		this.prevInChain = element;
	}

	@Override
	public ServerParty getNext() {
		return nextInChain;
	}

	@Override
	public ServerParty getPrevious() {
		return prevInChain;
	}

	@Override
	public boolean isDestroyed() {
		return destroyed;
	}

	@Override
	public void onDestroyed() {
		destroyed = true;
	}

	public static final class Builder extends Party.Builder {
		
		private boolean managed;
		private PartyManager managedBy;
		
		private Builder() {
			managed = true;
		}

		@Override
		public Builder setDefault() {
			super.setDefault();
			setManaged(false);
			setManagedBy(null);
			return this;
		}
		
		public Builder setManaged(boolean managed) {
			this.managed = managed;
			return this;
		}
		
		public Builder setManagedBy(PartyManager managedBy) {
			this.managedBy = managedBy;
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
		public ServerParty build() {
			if(managed && managedBy == null)
				throw new IllegalStateException();
			return (ServerParty) super.build();
		}

		public static Builder begin() {
			return new Builder().setDefault();
		}

		@Override
		protected ServerParty buildInternally(List<PartyMember> staffInfo, LinkedChain<PartyMember> linkedMemberInfo, LinkedChain<PartyInvite> linkedInvitedPlayers, LinkedChain<PartyAlly> linkedAllyParties) {
			Map<String, PartyMember> memberInfoByUsername = new HashMap<>();
			Map<String, PartyInvite> inviteByUsername = new HashMap<>();
			Map<String, PartyAlly> allyByUsername = new HashMap<>();
			Map<UUID, String> usernameByAlly = new HashMap<>();
			memberInfoByUsername.put(owner.getUsername().toLowerCase(), owner);
			memberInfo.values().forEach(m -> memberInfoByUsername.put(m.getUsername().toLowerCase(), m));
			invitedPlayers.values().forEach(i -> inviteByUsername.put(i.getUsername().toLowerCase(), i));
			return new ServerParty(managedBy, owner, id, staffInfo, memberInfo, linkedMemberInfo, invitedPlayers, linkedInvitedPlayers, allyParties, linkedAllyParties, memberInfoByUsername, inviteByUsername, allyByUsername, usernameByAlly);
		}
		
	}
	
}
