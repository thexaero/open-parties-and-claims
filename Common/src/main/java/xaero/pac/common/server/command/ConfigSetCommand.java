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

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.apache.commons.lang3.function.TriFunction;
import xaero.pac.common.claims.player.IPlayerChunkClaim;
import xaero.pac.common.claims.player.IPlayerClaimPosList;
import xaero.pac.common.claims.player.IPlayerDimensionClaims;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.player.config.PlayerConfigConstants;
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
import xaero.pac.common.server.player.config.IPlayerConfigManager;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.config.PlayerConfigOptionSpec;
import xaero.pac.common.server.player.config.api.PlayerConfigType;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI.SetResult;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigOptionSpecAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;
import xaero.pac.common.server.player.config.sub.PlayerSubConfig;
import xaero.pac.common.server.player.config.util.ServerPlayerConfigUtils;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;

import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static xaero.pac.common.server.command.ConfigCommandUtil.*;

public class ConfigSetCommand {
	
	private <T> SetResult tryAction(
			CommandContext<CommandSourceStack> context,
			ServerPlayer player,
			AdaptiveLocalizer adaptiveLocalizer,
			IPlayerConfig effectivePlayerConfig,
			PlayerConfigOptionSpec<T> option,
			T value,
			Type commandType
	) {
		SetResult result;
		result = commandType.action.apply(effectivePlayerConfig, option, value);
		if(result == SetResult.INVALID)
			context.getSource().sendFailure(adaptiveLocalizer.getFor(player, "gui.xaero_pac_config_option_set_invalid_value"));
		return result;
	}

	private <T> int executorHelper(
			CommandContext<CommandSourceStack> context,
			ServerPlayer sourcePlayer,
			NameAndId inputPlayer,
			AdaptiveLocalizer adaptiveLocalizer,
			IPlayerConfig effectivePlayerConfig,
			PlayerConfigOptionSpec<T> option,
			String valueInput,
			Type commandType,
			PlayerConfigType configType
	) {
		if(!commandType.supportsOption.test(option)){
			context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_set_unsupported_action"));
			return 0;
		}
		T parsedValue = null;
		if(commandType.hasArgument){
			try {
				parsedValue = option.getCommandInputParser().apply(valueInput);
			} catch (Throwable t) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_set_invalid_value_format"));
				return 0;
			}
		}
		@SuppressWarnings("unchecked")
		T wantedValue = (T) commandType.resultingValueGetter.apply(effectivePlayerConfig, option, parsedValue);
		SetResult result = tryAction(context, sourcePlayer, adaptiveLocalizer, effectivePlayerConfig, option, wantedValue, commandType);
		if(result == SetResult.INVALID)
			return 0;
		if(result == SetResult.ILLEGAL_OPTION){
			context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_set_illegal_option"));
			return 0;
		}
		Object actualValue = effectivePlayerConfig.getFromEffectiveConfig(option);
		if(effectivePlayerConfig instanceof PlayerSubConfig<?> subConfig && subConfig.isInherited(option))
			actualValue = null;
		Component wantedValueName = option.getValueDisplayName(wantedValue);
		if (configType == PlayerConfigType.PLAYER)
			context.getSource().sendSuccess(adaptiveLocalizer.supplierFor(sourcePlayer, "gui.xaero_pac_config_option_set", inputPlayer.name(), option.getId(), wantedValueName), true);
		else
			context.getSource().sendSuccess(adaptiveLocalizer.supplierFor(sourcePlayer, "gui.xaero_pac_config_option_set", configType.getName(), option.getId(), wantedValueName), true);
		if (result == SetResult.DEFAULTED && wantedValue != null && wantedValue != actualValue) {
			Component actualValueName = option.getValueDisplayName(actualValue);
			context.getSource().sendSuccess(adaptiveLocalizer.supplierFor(sourcePlayer, "gui.xaero_pac_config_option_set_server_force", actualValueName), true);
		}
		return 1;
	}
	
	public void register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment) {
		SuggestionProvider<CommandSourceStack> optionSuggestor = ConfigGetOrHelpCommand.getOptionSuggestor();
		SuggestionProvider<CommandSourceStack> playerSubConfigSuggestionProvider = getSubConfigSuggestionProvider(PlayerConfigType.PLAYER);
		for (Type commandType : Type.values()) {
			registerSetCommands(commandType, dispatcher, optionSuggestor, playerSubConfigSuggestionProvider);
		}
	}

	private void registerSetCommands(
			Type commandType,
			CommandDispatcher<CommandSourceStack> dispatcher,
			SuggestionProvider<CommandSourceStack> optionSuggestor,
			SuggestionProvider<CommandSourceStack> playerSubConfigSuggestionProvider
	){
		String literalPrefix = commandType.literal;

		for (PlayerConfigType configType : PlayerConfigType.values()) {
			Command<CommandSourceStack> executor = getExecutor(configType, commandType);
			SuggestionProvider<CommandSourceStack> valueSuggestor = getValueSuggestor(configType);
			Predicate<CommandSourceStack> prefixVisibilityRequirement = configType.getWriteCommandVisibilityRequirementCast();
			Predicate<CommandSourceStack> mainVisibilityRequirement = Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL);
			if(configType.readAndWriteReqsDiffer()) {
				prefixVisibilityRequirement = configType.getReadCommandVisibilityRequirementCast();
				mainVisibilityRequirement = configType.getWriteCommandVisibilityRequirementCast();
			}

			LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(CommonCommandRegister.COMMAND_PREFIX)
					.then(Commands.literal(configType.getCommandPrefix())
					.requires(prefixVisibilityRequirement)
					.then(Commands.literal(literalPrefix).requires(mainVisibilityRequirement)
					.then(addValueArgumentIfNeeded(commandType, executor, valueSuggestor, Commands.argument("key", StringArgument.word())
					.suggests(optionSuggestor)))));
			dispatcher.register(command);

			if(!configType.supportsSubConfigs())
				continue;
			SuggestionProvider<CommandSourceStack> subConfigSuggestionProvider = getSubConfigSuggestionProvider(configType);
			//sub version of this ^
			command = Commands.literal(CommonCommandRegister.COMMAND_PREFIX)
					.then(Commands.literal(configType.getCommandPrefix())
					.requires(prefixVisibilityRequirement)
					.then(Commands.literal("sub")
					.then(Commands.literal(literalPrefix).requires(mainVisibilityRequirement)
					.then(Commands.argument("sub-id", configType.hasDimensionSubConfigs() ? StringArgument.string() : StringArgument.word())
					.suggests(subConfigSuggestionProvider)
					.then(addValueArgumentIfNeeded(commandType, executor, valueSuggestor, Commands.argument("key", StringArgument.word())
					.suggests(optionSuggestor)))))));
			dispatcher.register(command);
		}

		Command<CommandSourceStack> regularExecutor = getExecutor(PlayerConfigType.PLAYER, commandType);
		SuggestionProvider<CommandSourceStack> regularValueSuggestor = getValueSuggestor(PlayerConfigType.PLAYER);

		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(CommonCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal(PlayerConfigType.PLAYER.getCommandPrefix())
				.then(Commands.literal("for")
				.then(Commands.argument("player", StringArgument.word())
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal(literalPrefix)
				.then(addValueArgumentIfNeeded(commandType, regularExecutor, regularValueSuggestor, Commands.argument("key", StringArgument.word())
				.suggests(optionSuggestor)))))));
		dispatcher.register(command);

		//sub version of this ^
		command = Commands.literal(CommonCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal(PlayerConfigType.PLAYER.getCommandPrefix())
				.then(Commands.literal("for")
				.then(Commands.argument("player", StringArgument.word())
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("sub")
				.then(Commands.literal(literalPrefix)
				.then(Commands.argument("sub-id", StringArgument.word())
				.suggests(playerSubConfigSuggestionProvider)
				.then(addValueArgumentIfNeeded(commandType, regularExecutor, regularValueSuggestor, Commands.argument("key", StringArgument.word())
				.suggests(optionSuggestor)))))))));
		dispatcher.register(command);
	}

	private <T extends ArgumentBuilder<CommandSourceStack, T>> T addValueArgumentIfNeeded(
			Type commandType,
			Command<CommandSourceStack> executor,
			SuggestionProvider<CommandSourceStack> suggestor,
			T builder
	){
		if(!commandType.hasArgument)
			return builder.executes(executor);
		else {
			return builder.then(Commands.argument("value", StringArgument.string())
							.suggests(suggestor)
							.executes(executor));
		}
	}
	
	public Command<CommandSourceStack> getExecutor(PlayerConfigType type, Type commandType){
		return context -> {
			ServerPlayer sourcePlayer = null;
			try {
				sourcePlayer = context.getSource().getPlayerOrException();
			} catch(CommandSyntaxException cse){
			}
			String targetConfigOptionId = StringArgument.getString(context, "key");
			MinecraftServer server = context.getSource().getServer();
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
					serverData = ServerData.from(server);
			AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
			RequirementTestResult requirementTestResult = type.getWriteCommandRequirement().apply(context.getSource());
			if(!requirementTestResult.passed()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, requirementTestResult.getMessage()));
				return 0;
			}
			PlayerConfigOptionSpec<?> option = (PlayerConfigOptionSpec<?>) serverData.getPlayerConfigManager().getOptionForId(targetConfigOptionId);
			if(option == null) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_set_invalid_key"));
				return 0;
			}
			if(!option.isDirectlyConfigurable()) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, PlayerConfigConstants.OPTION_NOT_DIRECTLY_CONFIGURABLE));
				return 0;
			}
			if(!option.getConfigTypeFilter().test(type)){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_set_illegal_option"));
				return 0;
			}
			NameAndId inputPlayer = null;
			UUID configPlayerUUID = null;
			if(type == PlayerConfigType.PLAYER) {
				inputPlayer = getConfigInputPlayer(context, sourcePlayer,
						"gui.xaero_pac_config_option_set_too_many_targets",
						"gui.xaero_pac_config_option_set_invalid_target", adaptiveLocalizer);
				if(inputPlayer == null)
					return 0;
				configPlayerUUID = inputPlayer.id();
			}

			String valueInput = !commandType.hasArgument ? null : StringArgument.getString(context, "value");

			UUID callerId = sourcePlayer == null ? PlayerConfig.SERVER_CLAIM_UUID : sourcePlayer.getUUID();
			IPlayerConfig playerConfig = ServerPlayerConfigUtils.getTargetConfig(
					configPlayerUUID, callerId, type, serverData.getPlayerConfigManager()
			);
			if(playerConfig == null) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_invalid_config"));
				return 0;
			}
			configPlayerUUID = playerConfig.getPlayerId();
			IPlayerConfig effectivePlayerConfig = getEffectiveConfig(context, playerConfig);
			if(effectivePlayerConfig == null) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_set_invalid_sub"));
				return 0;
			}
			boolean isOP = CommandPermissionLevels.LEVEL_GAMEMASTERS.check(context.getSource().permissions());
			if(!isOP && PlayerConfig.isOptionOPConfigurable(option)) {
				//such options are not redirected to the default config, so they need a separate check
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_op_option"));
				return 0;
			}
			if(ServerConfig.CONFIG.claimsEnabled.get()) {
				if(!isOP && option != PlayerConfigOptions.BONUS_CHUNK_CLAIMS && option != PlayerConfigOptions.BONUS_CLAIMING_ANCHORS &&
						ServerPlayerConfigUtils.isOverEitherClaimingLimit(effectivePlayerConfig)) {
					context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_claim_count_over_limit"));
					return 0;
				}
			}
			return executorHelper(context, sourcePlayer, inputPlayer, adaptiveLocalizer, effectivePlayerConfig, option, valueInput, commandType, type);
		};
	}

	public SuggestionProvider<CommandSourceStack> getValueSuggestor(PlayerConfigType type){
		return SuggestionProviders.serverOnly((server, context, builder) -> {
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
					serverData = ServerData.from(server);
			IPlayerConfigManager configs = serverData.getPlayerConfigManager();
			String optionKey;
			try {
				optionKey = context.getArgument("key", String.class);
			} catch (IllegalArgumentException iae){
				return SuggestionContext.suggest(Stream.empty(), builder);
			}
			IPlayerConfigOptionSpecAPI<?> option = configs.getOptionForId(optionKey);
			if (option == null)
				return SuggestionContext.suggest(Stream.empty(), builder);
			ServerPlayer sourcePlayer = CommandUtils.getSuggestionContextPlayer(context);
			UUID configPlayerUUID = type == PlayerConfigType.SERVER ? PlayerConfig.SERVER_CLAIM_UUID : null;
			if (type == PlayerConfigType.PLAYER) {
				NameAndId inputPlayer = getConfigInputPlayer(
						context, sourcePlayer, null, null, null);
				if (inputPlayer == null)
					return SuggestionContext.suggest(Stream.empty(), builder);
				configPlayerUUID = inputPlayer.id();
			}
			UUID callerId = sourcePlayer == null ? configPlayerUUID : sourcePlayer.getUUID();
			IPlayerConfig playerConfig = ServerPlayerConfigUtils.getTargetConfig(
					configPlayerUUID, callerId, type, configs
			);
			if (playerConfig == null)
				return SuggestionContext.suggest(Stream.empty(), builder);
			Stream<String> suggestionStream =
					((PlayerConfigOptionSpec<?>) option).getCommandSuggestions((PlayerConfig<?>) playerConfig);
			if (suggestionStream == null)
				return SuggestionContext.suggest(Stream.empty(), builder);
			return SuggestionContext.suggest(suggestionStream, builder);
		});
	}

	public enum Type {
		SET("set", true, (c, o, v) -> v, Type::setNormally, o -> true),
		RESET("reset", false, (c, o, v) -> c.getDefaultRawValue(o), (c, o, v) -> c.tryToReset(o), o -> true),
		APPEND("append", true, Type::addValueGetter, Type::setNormally, o -> ((PlayerConfigOptionSpec<?>) o).getValueType().getAdder() != null),
		DEDUCT("deduct", true, Type::subtractValueGetter, Type::setNormally, o -> ((PlayerConfigOptionSpec<?>) o).getValueType().getSubtracter() != null);

		private final String literal;
		private final boolean hasArgument;
		private final TriFunction<IPlayerConfig, IPlayerConfigOptionSpecAPI<?>, Object, Object> resultingValueGetter;
		private final TriFunction<IPlayerConfig, IPlayerConfigOptionSpecAPI<?>, Object, SetResult> action;
		private final Predicate<IPlayerConfigOptionSpecAPI<?>> supportsOption;

		Type(
				String literal,
				boolean hasArgument,
				TriFunction<IPlayerConfig, IPlayerConfigOptionSpecAPI<?>, Object, Object> resultingValueGetter,
				TriFunction<IPlayerConfig, IPlayerConfigOptionSpecAPI<?>, Object, SetResult> action,
				Predicate<IPlayerConfigOptionSpecAPI<?>> supportsOption
		) {
			this.literal = literal;
			this.hasArgument = hasArgument;
			this.resultingValueGetter = resultingValueGetter;
			this.action = action;
			this.supportsOption = supportsOption;
		}

		@SuppressWarnings("unchecked")
		private static <T> SetResult setNormally(IPlayerConfig config, IPlayerConfigOptionSpecAPI<T> option, Object value){
			T valueCast = (T) value;
			return config.tryToSet(option, valueCast);
		}

		@SuppressWarnings("unchecked")
		private static <T> T addValueGetter(IPlayerConfig config, IPlayerConfigOptionSpecAPI<T> option, Object value){
			T current = config.getEffective(option);
			BiFunction<T, T, T> adder = ((PlayerConfigOptionSpec<T>) option).getValueType().getAdder();
			if(adder == null || value == null)
				return current;
			T valueCast = (T) value;
			return adder.apply(current, valueCast);
		}

		@SuppressWarnings("unchecked")
		private static <T> T subtractValueGetter(IPlayerConfig config, IPlayerConfigOptionSpecAPI<T> option, Object value){
			T current = config.getEffective(option);
			BiFunction<T, T, T> subtracter = ((PlayerConfigOptionSpec<T>) option).getValueType().getSubtracter();
			if(subtracter == null || value == null)
				return current;
			T valueCast = (T) value;
			return subtracter.apply(current, valueCast);
		}

	}

}
