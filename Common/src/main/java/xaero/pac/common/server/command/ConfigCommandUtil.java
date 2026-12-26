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

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.StringArgument;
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
import xaero.pac.common.server.command.requirement.api.RequirementTestResult;
import xaero.pac.common.server.command.util.CommandUtils;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.player.config.IPlayerConfig;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.config.api.PlayerConfigType;
import xaero.pac.common.server.player.config.util.ServerPlayerConfigUtils;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;
import xaero.pac.common.server.player.util.ServerPlayerUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;

public class ConfigCommandUtil {

	static IPlayerConfig getEffectiveConfig(CommandContext<CommandSourceStack> context, IPlayerConfig playerConfig){
		IPlayerConfig effectivePlayerConfig = playerConfig;
		try {
			String subConfigId = StringArgument.getString(context, "sub-id");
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
				context, sourcePlayer,
				tooManyTargetMessage, invalidTargetMessage, adaptiveLocalizer,
				sourcePlayer == null || CommandPermissionLevels.LEVEL_GAMEMASTERS.check(sourcePlayer.permissions())
		);
	}

	public static NameAndId getConfigInputPlayer(
			CommandContext<?> context,
			ServerPlayer sourcePlayer,
			String tooManyTargetMessage,
			String invalidTargetMessage,
			AdaptiveLocalizer adaptiveLocalizer,
			boolean unknownProfilesAllowed
	) throws CommandSyntaxException {
		return getConfigInputPlayer(
				context, sourcePlayer, null,
				tooManyTargetMessage, invalidTargetMessage, adaptiveLocalizer,
				unknownProfilesAllowed
		);
	}

	public static NameAndId getConfigInputPlayer(
			CommandContext<?> context,
			ServerPlayer sourcePlayer,
			CommandSourceStack sourceStack,
			String tooManyTargetMessage,
			String invalidTargetMessage,
			AdaptiveLocalizer adaptiveLocalizer,
			boolean unknownProfilesAllowed
	) throws CommandSyntaxException {
		NameAndId inputPlayer;
		try {
			if(sourceStack == null)
				sourceStack = CommandUtils.getOrCreateSourceStack(context, sourcePlayer);
			if(sourceStack == null)
				return null;
			String playerNameArgument = StringArgument.getString(context, "player");
			if(!unknownProfilesAllowed && !ServerPlayerUtils.playerNameIsKnown(sourceStack.getServer(), playerNameArgument))
				return null;
			Optional<NameAndId> profile = sourceStack.getServer().services().nameToIdCache().get(playerNameArgument);
			if(profile.isEmpty()) {
				if(adaptiveLocalizer != null && invalidTargetMessage != null)
					sourceStack.sendFailure(adaptiveLocalizer.getFor(sourcePlayer, invalidTargetMessage));
				return null;
			}
			inputPlayer = profile.get();
		} catch(IllegalArgumentException e) {
			if(sourcePlayer == null)
				return PlayerConfig.SERVER_CLAIM_PROFILE;
			inputPlayer = sourcePlayer.nameAndId();
		}
		return inputPlayer;
	}

	public static SuggestionProvider<CommandSourceStack> getSubConfigSuggestionProvider(PlayerConfigType type, BiFunction<CommandContext<?>, IServerData<?,?>, UUID> inputPlayerSupplier, boolean wordSubId) {
		return getSubConfigSuggestionProvider(type, inputPlayerSupplier, type.getReadCommandRequirement(), wordSubId);
	}

	public static SuggestionProvider<CommandSourceStack> getSubConfigSuggestionProvider(PlayerConfigType type, BiFunction<CommandContext<?>, IServerData<?,?>, UUID> inputPlayerSupplier, Function<CommandSourceStack, RequirementTestResult> requirement, boolean wordSubId){
		return SuggestionProviders.serverOnly((server, context, builder) -> {
			ServerPlayer sourcePlayer = CommandUtils.getSuggestionContextPlayer(context);
			CommandSourceStack commandSourceStack = CommandUtils.getOrCreateSourceStack(context, sourcePlayer);
			if(commandSourceStack == null || !requirement.apply(commandSourceStack).passed())
				return SuggestionContext.suggest(Stream.empty(), builder);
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

	public static Function<CommandSourceStack, RequirementTestResult> getPartyClaimsRequirement(boolean edit){
		return sourceStack -> {
			if(!ServerConfig.CONFIG.claimsEnabled.get())
				return RequirementTestResult.CLAIMS_NOT_ENABLED;
			if(!ServerConfig.CONFIG.partyOwnedClaims.get())
				return RequirementTestResult.PARTY_OWNED_CLAIMS_NOT_ENABLED;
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
				return RequirementTestResult.NOT_IN_PARTY;
			if(!edit)
				return RequirementTestResult.PASS;
			if(CommandPermissionLevels.LEVEL_GAMEMASTERS.check(sourceStack.permissions()))
				return RequirementTestResult.PASS;
			if(sourcePlayerId.equals(partyConfigOwner))
				return RequirementTestResult.PASS;
			if(serverData.getPlayerPartySystemManager().canEditPartyConfig(sourcePlayerId))
				return RequirementTestResult.PASS;
			return RequirementTestResult.NO_PERMISSION_GENERAL;
		};
	}

}
