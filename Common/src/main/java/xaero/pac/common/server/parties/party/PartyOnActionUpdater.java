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
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.player.config.IPlayerConfigManager;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

public class PartyOnActionUpdater {

	public <M extends IPartyMember, I extends IPartyPlayerInfo, A extends IPartyAlly> void update(
			ServerPlayer commandCaller,
			IServerData<?,?> serverData,
			IServerParty<M, I, A> party,
			IPlayerConfigManager configs,
			Predicate<IPartyMember> shouldUpdateCommandsForMember,
			Component serverMessageContent
	) {
		update(commandCaller, serverData, party, configs, shouldUpdateCommandsForMember, null, serverMessageContent, null);
	}

	public <M extends IPartyMember, I extends IPartyPlayerInfo, A extends IPartyAlly> void update(
			ServerPlayer commandCaller,
			IServerData<?,?> serverData,
			IServerParty<M, I, A> party,
			IPlayerConfigManager configs,
			Predicate<IPartyMember> shouldUpdateCommandsForMember,
			Component messageSenderName,
			PlayerChatMessage playerChatMessage
	) {
		update(commandCaller, serverData, party, configs, shouldUpdateCommandsForMember, messageSenderName, null, playerChatMessage);
	}
	
	private <M extends IPartyMember, I extends IPartyPlayerInfo, A extends IPartyAlly> void update(
			ServerPlayer commandCaller,
			IServerData<?,?> serverData,
			IServerParty<M, I, A> party,
			IPlayerConfigManager configs,
			Predicate<IPartyMember> shouldUpdateCommandsForMember,
			Component messageSenderName,
			Component serverMessageContent,
			PlayerChatMessage playerChatMessage
	) {
		String partyName = party.getDefaultName();
		String partyCustomName = configs.getLoadedConfig(party.getOwner().getUUID()).getEffective(PlayerConfigOptions.PARTY_NAME);
		if(!partyCustomName.isEmpty())
			partyName = partyCustomName;
		Component partyNameComponent = Component.literal("[" + partyName + "]").withStyle(s ->
				s.withColor(ChatFormatting.GOLD).withHoverEvent(
						new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(party.getDefaultName()))
				)
		);

		if(ServerConfig.CONFIG.partyChatLogging.get()) {
			String logMessage = partyNameComponent.getString() + " ";
			if(playerChatMessage != null)
				logMessage += playerChatMessage.signedContent();
			else
				logMessage += serverMessageContent.getString();
			OpenPartiesAndClaims.LOGGER.info(logMessage);
		}
		MinecraftServer server = serverData.getServer();
		AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ServerPlayerData playerData = (ServerPlayerData) ServerPlayerData.from(player);
			UUID effectivePlayerId = playerData.getPartiesImpersonatedPlayerId() != null ?
					playerData.getPartiesImpersonatedPlayerId() : player.getUUID();
			M effectiveMemberInfo = party.getMemberInfo(effectivePlayerId);
			M actualMemberInfo = party.getMemberInfo(player.getUUID());
			if(effectiveMemberInfo != null || actualMemberInfo != null) {
				if(shouldUpdateCommandsForMember.test(effectiveMemberInfo))
					serverData.getPlayerPermissionChangeHandler().sendCommandsAndUpdatePermissions(player, serverData, false);
				sendMessage(
						messageSenderName, partyNameComponent, serverMessageContent, playerChatMessage, player, adaptiveLocalizer, serverData, commandCaller,
						actualMemberInfo != null
				);
				continue;
			}
			if(playerData.isPartiesAdminMode())
				sendMessage(
						messageSenderName, partyNameComponent, serverMessageContent, playerChatMessage, player, adaptiveLocalizer, serverData, commandCaller,
						false
				);
		}
	}

	private <M extends IPartyMember> void sendMessage(
			Component messageSenderName,
			Component partyNameComponent,
			Component serverMessageContent,
			PlayerChatMessage playerChatMessage,
			ServerPlayer memberPlayer,
			AdaptiveLocalizer adaptiveLocalizer,
			IServerData<?,?> serverData,
			ServerPlayer commandCaller,
			boolean packet
	) {
		Component adaptedServerMessage = serverMessageContent == null ? null : adaptiveLocalizer.getFor(memberPlayer, serverMessageContent);
		if(playerChatMessage == null) {
			Component serverMessageWithPartyName = Component.literal("");//can't reuse because onlineMember.sendMessage might not encode the message immediately, which can cause a race condition
			serverMessageWithPartyName.getSiblings().add(partyNameComponent);
			serverMessageWithPartyName.getSiblings().add(Component.literal(" "));
			serverMessageWithPartyName.getSiblings().add(adaptedServerMessage);
			memberPlayer.sendSystemMessage(serverMessageWithPartyName);
		} else {
			Registry<ChatType> chatTypeRegistry = commandCaller.level().registryAccess().registryOrThrow(Registries.CHAT_TYPE);
			Holder.Reference<ChatType> chatType = chatTypeRegistry.getHolderOrThrow(ChatType.TEAM_MSG_COMMAND_INCOMING);
			memberPlayer.sendChatMessage(
					OutgoingChatMessage.create(playerChatMessage),
					commandCaller.shouldFilterMessageTo(memberPlayer),
					new ChatType.Bound(chatType, messageSenderName, Optional.of(partyNameComponent))
			);
		}
		if(!packet)
			return;
		//party screen chat doesn't consider admin mode
		ServerPlayerData memberPlayerData = (ServerPlayerData) ServerPlayerData.from(memberPlayer);
		if(!memberPlayerData.hasMod())
			return;
		Component memberServerMessage = Component.literal("");//can't reuse because onlineMember.sendMessage might not encode the message immediately, which can cause a race condition
		if(playerChatMessage != null) {
			memberServerMessage.getSiblings().add(Component.literal("<"));
			memberServerMessage.getSiblings().add(messageSenderName);
			memberServerMessage.getSiblings().add(Component.literal("> "));
			memberServerMessage.getSiblings().add(playerChatMessage.decoratedContent());
		} else
			memberServerMessage.getSiblings().add(adaptedServerMessage);
		serverData.getPartyManager().getPartySynchronizer().sendPartyChatMessage(memberPlayer, memberServerMessage);
	}

}
