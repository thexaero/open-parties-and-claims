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

package xaero.pac.common.server.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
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
import xaero.pac.common.server.command.util.CommandUtils;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.player.config.IPlayerConfig;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.config.api.PlayerConfigType;
import xaero.pac.common.server.player.config.util.ServerPlayerConfigUtils;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.Stream;

public class ConfigCommandUtil {

	static IPlayerConfig getEffectiveConfig(CommandContext<CommandSourceStack> context, IPlayerConfig playerConfig){
		IPlayerConfig effectivePlayerConfig = playerConfig;
		try {
			String subConfigId = StringArgumentType.getString(context, "sub-id");
			effectivePlayerConfig = playerConfig.getSubConfig(subConfigId);
		} catch(IllegalArgumentException e){
		}
		return effectivePlayerConfig;
	}

	public static NameAndId getConfigInputPlayer(
			CommandContext<?> context,
			ServerPlayer sourcePlayer,
			String tooManyTargetMessage,
			String invalidTargetMessage,
			AdaptiveLocalizer adaptiveLocalizer
	) throws CommandSyntaxException {
		return getConfigInputPlayer(
				context, sourcePlayer, null,
				tooManyTargetMessage, invalidTargetMessage, adaptiveLocalizer
		);
	}

	public static NameAndId getConfigInputPlayer(
			CommandContext<?> context,
			ServerPlayer sourcePlayer,
			CommandSourceStack sourceStack,
			String tooManyTargetMessage,
			String invalidTargetMessage,
			AdaptiveLocalizer adaptiveLocalizer
	) throws CommandSyntaxException {
		NameAndId inputPlayer;
		try {
			if(sourceStack == null)
				sourceStack = CommandUtils.getOrCreateSourceStack(context, sourcePlayer);
			if(sourceStack == null)
				return null;
			GameProfileArgument.Result gameProfileArgument = context.getArgument("player", GameProfileArgument.Result.class);
			Collection<NameAndId> profiles = gameProfileArgument.getNames(sourceStack);
			if(profiles.size() > 1) {
				if(adaptiveLocalizer != null && tooManyTargetMessage != null)
					sourceStack.sendFailure(adaptiveLocalizer.getFor(sourcePlayer, tooManyTargetMessage));
				return null;
			} else if(profiles.isEmpty()) {
				if(adaptiveLocalizer != null && invalidTargetMessage != null)
					sourceStack.sendFailure(adaptiveLocalizer.getFor(sourcePlayer, invalidTargetMessage));
				return null;
			}
			inputPlayer = profiles.iterator().next();
		} catch(IllegalArgumentException e) {
			if(sourcePlayer == null)
				return PlayerConfig.SERVER_CLAIM_PROFILE;
			inputPlayer = sourcePlayer.nameAndId();
		}
		return inputPlayer;
	}

	public static SuggestionProvider<CommandSourceStack> getSubConfigSuggestionProvider(PlayerConfigType type, BiFunction<CommandContext<?>, IServerData<?,?>, UUID> inputPlayerSupplier, boolean wordSubId){
		return SuggestionProviders.serverOnly((server, context, builder) -> {
			ServerPlayer sourcePlayer = CommandUtils.getSuggestionContextPlayer(context);
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData = ServerData.from(server);
			AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
			UUID configOwnerId = sourcePlayer == null ? PlayerConfig.SERVER_CLAIM_UUID : sourcePlayer.getUUID();
			if(!type.isGlobal()) {
				if(inputPlayerSupplier != null)
					configOwnerId = inputPlayerSupplier.apply(context, serverData);
				else {
					NameAndId gameProfile = getConfigInputPlayer(context, sourcePlayer, null, null, adaptiveLocalizer);
					configOwnerId = gameProfile != null ? gameProfile.id() : null;
				}
				if(configOwnerId == null)
					return SuggestionContext.suggest(Stream.empty(), builder);
			}
			String lowerCaseInput = builder.getRemainingLowerCase();
			IPlayerConfig playerConfig = ServerPlayerConfigUtils.getTargetConfig(
					configOwnerId, configOwnerId, type, serverData.getPlayerConfigManager()
			);
			if(playerConfig == null)
				return SuggestionContext.suggest(Stream.empty(), builder);
			List<String> subConfigIds = playerConfig.getSubConfigIds();
			Stream<String> baseStream = subConfigIds.stream();
			if(!wordSubId)
				baseStream = baseStream.map(s -> "\"" + s + "\"");
			if(!lowerCaseInput.isEmpty())
				baseStream = baseStream.filter(s -> s.toLowerCase().startsWith(lowerCaseInput));
			return SuggestionContext.suggest(baseStream.limit(64), builder);
		});
	}

	public static SuggestionProvider<CommandSourceStack> getSubConfigSuggestionProvider(PlayerConfigType type){
		return getSubConfigSuggestionProvider(type, null, !type.hasDimensionSubConfigs());
	}

	public static Predicate<CommandSourceStack> getPartyClaimsRequirement(boolean edit){
		return CommandRequirementHelper.onServerThread(sourceStack -> {
			if(!ServerConfig.CONFIG.claimsEnabled.get())
				return false;
			if(!ServerConfig.CONFIG.partyOwnedClaims.get())
				return false;
			ServerPlayer sourcePlayer = null;
			try {
				sourcePlayer = sourceStack.getPlayerOrException();
			} catch (CommandSyntaxException e) {
			}
			UUID sourcePlayerId = sourcePlayer == null ? PlayerConfig.SERVER_CLAIM_UUID : sourcePlayer.getUUID();
			MinecraftServer server = sourceStack.getServer();
			IServerData<
					IServerClaimsManager<
							IPlayerChunkClaim,
							IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>,
							IServerDimensionClaimsManager<IServerRegionClaims>
							>,
					IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>
					> serverData = ServerData.from(server);
			UUID partyConfigOwner = serverData.getPlayerPartySystemManager().getPrimaryPartyOwnerByMember(sourcePlayerId);
			if(partyConfigOwner == null)//not in a party
				return false;
			if(!edit)
				return true;
			if(CommandPermissionLevels.LEVEL_GAMEMASTERS.check(sourceStack.permissions()))
				return true;
			if(sourcePlayerId.equals(partyConfigOwner))
				return true;
			return serverData.getPlayerPartySystemManager().canEditPartyConfig(sourcePlayerId);
		});
	}

}
