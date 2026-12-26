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
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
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
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.player.config.IPlayerConfig;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.config.api.PlayerConfigType;
import xaero.pac.common.server.player.config.sub.PlayerSubConfig;
import xaero.pac.common.server.player.config.util.ServerPlayerConfigUtils;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;

import java.util.UUID;
import java.util.function.Predicate;

import static xaero.pac.common.server.command.ConfigCommandUtil.getConfigInputPlayer;

public class ConfigSubCreateCommand {

	public void register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment) {
		for (PlayerConfigType configType : PlayerConfigType.values()) {
			if(!configType.supportsSubConfigs())
				continue;
			Predicate<CommandSourceStack> prefixVisibilityRequirement = configType.getWriteCommandVisibilityRequirementCast();
			Predicate<CommandSourceStack> mainVisibilityRequirement = Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL);
			if(configType.readAndWriteReqsDiffer()) {
				prefixVisibilityRequirement = configType.getReadCommandVisibilityRequirementCast();
				mainVisibilityRequirement = configType.getWriteCommandVisibilityRequirementCast();
			}
			Command<CommandSourceStack> executor = getExecutor(configType);

			LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(CommonCommandRegister.COMMAND_PREFIX)
					.then(Commands.literal(configType.getCommandPrefix())
					.requires(prefixVisibilityRequirement)
					.then(getMainCommandPart(executor, mainVisibilityRequirement, !configType.hasDimensionSubConfigs())));
			dispatcher.register(command);
		}

		Command<CommandSourceStack> regularExecutor = getExecutor(PlayerConfigType.PLAYER);
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(CommonCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal(PlayerConfigType.PLAYER.getCommandPrefix())
				.then(Commands.literal("for")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.argument("player", StringArgument.word())
				.then(getMainCommandPart(regularExecutor)))));
		dispatcher.register(command);
	}

	private LiteralArgumentBuilder<CommandSourceStack> getMainCommandPart(
			Command<CommandSourceStack> executor
	){
		return getMainCommandPart(executor, Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL), true);
	}

	private LiteralArgumentBuilder<CommandSourceStack> getMainCommandPart(
			Command<CommandSourceStack> executor,
			Predicate<CommandSourceStack> requirement,
			boolean wordSubId
	){
		return Commands.literal("sub")
				.then(Commands.literal("create").requires(requirement)
				.then(Commands.argument("sub-id", wordSubId ? StringArgument.word() : StringArgument.string())
				.executes(executor)));
	}

	private static Command<CommandSourceStack> getExecutor(PlayerConfigType type){
		return context -> {
			ServerPlayer sourcePlayer = null;
			try {
				sourcePlayer = context.getSource().getPlayerOrException();
			} catch(CommandSyntaxException cse){
			}
			MinecraftServer server = context.getSource().getServer();
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData = ServerData.from(server);
			AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
			RequirementTestResult requirementTestResult = type.getWriteCommandRequirement().apply(context.getSource());
			if(!requirementTestResult.passed()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, requirementTestResult.getMessage()));
				return 0;
			}

			String inputSubId = StringArgument.getString(context, "sub-id");
			UUID configPlayerUUID = null;
			if(type == PlayerConfigType.PLAYER) {
				NameAndId inputPlayer = getConfigInputPlayer(context, sourcePlayer,
						"gui.xaero_pac_config_create_sub_too_many_targets",
						"gui.xaero_pac_config_create_sub_invalid_target", adaptiveLocalizer);
				if(inputPlayer == null)
					return 0;
				configPlayerUUID = inputPlayer.id();
			}

			if(sourcePlayer != null) {
				ServerPlayerData playerData = (ServerPlayerData) ServerPlayerData.from(sourcePlayer);
				if (serverData.getServerTickHandler().getTickCounter() == playerData.getLastSubConfigCreationTick())
					return 0;//going too fast
				playerData.setLastSubConfigCreationTick(serverData.getServerTickHandler().getTickCounter());
			}

			UUID callerId = sourcePlayer == null ? PlayerConfig.SERVER_CLAIM_UUID : sourcePlayer.getUUID();
			PlayerConfig<?> playerConfig = (PlayerConfig<?>) ServerPlayerConfigUtils.getTargetConfig(
					configPlayerUUID, callerId, type, serverData.getPlayerConfigManager()
			);
			if(playerConfig == null) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_option_invalid_config"));
				return 0;
			}
			boolean isOP = CommandPermissionLevels.LEVEL_GAMEMASTERS.check(context.getSource().permissions());
			if(ServerConfig.CONFIG.claimsEnabled.get()) {
				if(!isOP && ServerPlayerConfigUtils.isOverEitherClaimingLimit(playerConfig)) {
					context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_claim_count_over_limit"));
					return 0;
				}
			}
			configPlayerUUID = playerConfig.getPlayerId();
			if(playerConfig.getSubCount() >= playerConfig.getSubConfigLimit()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, "gui.xaero_pac_config_create_sub_id_limit_reached", playerConfig.getSubConfigLimit()));
				return 0;
			}
			if(playerConfig.getType().hasDimensionSubConfigs() && playerConfig.subConfigExists(inputSubId)){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer,
						Component.translatable("gui.xaero_pac_config_create_sub_id_dimension_already_exists")
				));
				return 0;
			}
			PlayerSubConfig<?> result = playerConfig.createSubConfig(inputSubId);
			if(result == null){
				Component subIdRulesComponent = playerConfig.getType() == PlayerConfigType.WILDERNESS ?
						Component.translatable("gui.xaero_pac_config_create_sub_id_dimension_rules") :
						Component.translatable("gui.xaero_pac_config_create_sub_id_rules", PlayerConfig.MAX_SUB_ID_LENGTH);
				context.getSource().sendFailure(adaptiveLocalizer.getFor(sourcePlayer, subIdRulesComponent));
				return 0;
			}
			if(sourcePlayer != null &&
					(type != PlayerConfigType.PLAYER || callerId.equals(configPlayerUUID)) &&
					type.getSubClaimOption() != null) {
				IPlayerConfig callerConfig = serverData.getPlayerConfigManager().getLoadedConfig(callerId);
				callerConfig.tryToSet(type.getSubClaimOption(), inputSubId);
			}
			context.getSource().sendSuccess(adaptiveLocalizer.supplierFor(sourcePlayer, "gui.xaero_pac_config_create_sub"), true);
			return 1;
		};
	}

}
