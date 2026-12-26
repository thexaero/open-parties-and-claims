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

package xaero.pac.common.server.parties.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.claims.player.IPlayerChunkClaim;
import xaero.pac.common.claims.player.IPlayerClaimPosList;
import xaero.pac.common.claims.player.IPlayerDimensionClaims;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.ServerData;
import xaero.pac.common.server.claims.IServerClaimsManager;
import xaero.pac.common.server.claims.IServerDimensionClaimsManager;
import xaero.pac.common.server.claims.IServerRegionClaims;
import xaero.pac.common.server.claims.player.IServerPlayerClaimInfo;
import xaero.pac.common.server.command.requirement.api.RequirementTestResult;
import xaero.pac.common.server.command.util.CommandUtils;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.parties.party.IPartyManager;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.parties.party.PartyActionResult;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

public class UnallyPartyCommand {
	
	public void register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment, CommandRequirementProvider commandRequirementProvider) {
		Function<CommandSourceStack, RequirementTestResult> requirement = commandRequirementProvider.getMemberRequirement((party, mi) -> mi.getRank().ordinal() >= PartyMemberRank.MODERATOR.ordinal());
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(PartyCommandRegister.COMMAND_PREFIX).then(Commands.literal("ally")
				.then(Commands.literal("remove")
				.then(Commands.argument("owner", StringArgument.word())
						.suggests(SuggestionProviders.serverOnly((server, context, builder) -> {
							//limited at 16 to reduce synced data for super large parties
							ServerPlayer commandPlayer = CommandUtils.getSuggestionContextPlayer(context);
							ServerPlayerData serverPlayerData = (ServerPlayerData) ServerPlayerData.from(commandPlayer);
							UUID contextPlayerId = serverPlayerData.getPartiesImpersonatedPlayerId();
							if(contextPlayerId == null)
								contextPlayerId = commandPlayer.getUUID();
							IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData = ServerData.from(server);
							IPartyManager<IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> partyManager = serverData.getPartyManager();
							IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly> playerParty = partyManager.getPartyByMember(contextPlayerId);
							if(playerParty == null)
								return SuggestionContext.suggest(Stream.empty(), builder);
							String lowercaseInput = builder.getRemainingLowerCase();
							Stream<IPartyAlly> partyAllyStream;
							if(playerParty.getAllyCount() > 1024) {
								IPartyAlly exactAlly = playerParty.getAlly(lowercaseInput);
								partyAllyStream = Stream.ofNullable(exactAlly);
							} else
								partyAllyStream = playerParty.getTypedAllyPartiesStream();
							//probably not a good idea to let players spam something like this somewhat easily, so it's limited at 1024
							return SuggestionContext.suggest(partyAllyStream
									.map(IPartyAlly::getPartyId)
									.map(partyManager::getPartyById)
									.filter(Objects::nonNull)
									.map(party -> party.getOwner().getUsername())
									.filter(ownerName -> ownerName.toLowerCase().startsWith(lowercaseInput))
									.limit(16),
									builder);
						}))
						.executes(context -> {
							ServerPlayer player = context.getSource().getPlayerOrException();
							MinecraftServer server = context.getSource().getServer();
							IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData = ServerData.from(server);
							AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
							if(!ServerConfig.CONFIG.partiesEnabled.getAsBoolean()){
								context.getSource().sendFailure(adaptiveLocalizer.getFor(player, RequirementTestResult.PARTIES_NOT_ENABLED.getMessage()));
								return 0;
							}
							RequirementTestResult requirementTestResult = requirement.apply(context.getSource());
							if(!requirementTestResult.passed()){
								context.getSource().sendFailure(adaptiveLocalizer.getFor(player, requirementTestResult.getMessage()));
								return 0;
							}
							ServerPlayerData serverPlayerData = (ServerPlayerData) ServerPlayerData.from(player);
							UUID contextPlayerId = serverPlayerData.getPartiesImpersonatedPlayerId();
							if(contextPlayerId == null)
								contextPlayerId = player.getUUID();
							IPartyManager<IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> partyManager = serverData.getPartyManager();
							IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly> playerParty = partyManager.getPartyByMember(contextPlayerId);
							
							String targetOwnerName = StringArgument.getString(context, "owner");
							IPartyAlly targetAlly = playerParty.getAlly(targetOwnerName);

							PartyActionResult result = playerParty.tryRemoveAlly(player, contextPlayerId, targetAlly == null ? null : targetAlly.getPartyId());
							if(!result.isSuccess()){
								Component failureMessage = result.getMessage(targetOwnerName);
								if(failureMessage != null)
									context.getSource().sendFailure(adaptiveLocalizer.getFor(player, failureMessage));
								return 0;
							}
							return 1;
						}))));
		dispatcher.register(command);
	}

}
