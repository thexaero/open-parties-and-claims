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

package xaero.pac.common.server.claims.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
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
import xaero.pac.common.server.claims.ServerClaimsPermissionHandler;
import xaero.pac.common.server.claims.player.IServerPlayerClaimInfo;
import xaero.pac.common.server.claims.player.task.PlayerClaimClearSpreadoutTask;
import xaero.pac.common.server.command.requirement.api.RequirementTestResult;
import xaero.pac.common.server.command.util.CommandUtils;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;
import xaero.pac.common.server.world.ServerLevelHelper;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

public class ClaimsClearCommand {

	public void register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment) {
		Function<CommandSourceStack, RequirementTestResult> targetRequirement = context -> {
			if (CommandPermissionLevels.LEVEL_GAMEMASTERS.check(context.permissions()))
				return RequirementTestResult.PASS;
			try {
				ServerPlayer player = context.getPlayerOrException();
				MinecraftServer server = ServerLevelHelper.getServer(player);
				IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
						serverData = ServerData.from(server);
				if(serverData.getServerClaimsManager().getPermissionHandler().playerHasAdminModePermission(player))
					return RequirementTestResult.PASS;
			} catch (CommandSyntaxException e) {
			}
			return RequirementTestResult.NO_PERMISSION_GENERAL;
		};
		SuggestionProvider<CommandSourceStack> targetSuggestions = CommandUtils.getPlayerNameSuggestionProvider();

		LiteralArgumentBuilder<CommandSourceStack> selfNoConfirmCommand = Commands.literal(ClaimsCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal("clear")
				.executes(getExecutor(false, true, null)));
		dispatcher.register(selfNoConfirmCommand);
		LiteralArgumentBuilder<CommandSourceStack> selfCommand = Commands.literal(ClaimsCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal("clear")
				.then(Commands.literal("confirm")
				.executes(getExecutor(true, true, null))));
		dispatcher.register(selfCommand);

		LiteralArgumentBuilder<CommandSourceStack> targetNoConfirmCommand = Commands.literal(ClaimsCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal("clear")
				.then(Commands.literal("for")
				.then(Commands.argument("profile", StringArgument.word())
				.suggests(targetSuggestions)
				.executes(getExecutor(false, false, targetRequirement)))));
		dispatcher.register(targetNoConfirmCommand);
		LiteralArgumentBuilder<CommandSourceStack> targetCommand = Commands.literal(ClaimsCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal("clear")
				.then(Commands.literal("for")
				.then(Commands.argument("profile", StringArgument.word())
				.suggests(targetSuggestions)
				.then(Commands.literal("confirm")
				.executes(getExecutor(true, false, targetRequirement))))));
		dispatcher.register(targetCommand);
	}

	private Command<CommandSourceStack> getExecutor(boolean confirmed, boolean self, Function<CommandSourceStack, RequirementTestResult> targetRequirement){
		return context -> {
			ServerPlayer casterPlayer = null;
			try {
				casterPlayer = context.getSource().getPlayerOrException();
			} catch(CommandSyntaxException cse){
			}
			ServerPlayerData playerData = casterPlayer == null ? null : (ServerPlayerData) ServerPlayerData.from(casterPlayer);
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
					serverData = ServerData.from(context.getSource().getServer());
			AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
			if(!ServerConfig.CONFIG.claimsEnabled.getAsBoolean()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, RequirementTestResult.CLAIMS_NOT_ENABLED.getMessage()));
				return 0;
			}
			if(!self){
				RequirementTestResult requirementTestResult = targetRequirement.apply(context.getSource());
				if(!requirementTestResult.passed()){
					context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, requirementTestResult.getMessage()));
					return 0;
				}
			}
			NameAndId targetProfile = null;
			NameAndId casterPlayerProfile = casterPlayer == null ? PlayerConfig.SERVER_CLAIM_PROFILE : casterPlayer.nameAndId();
			if(self) {
				ServerClaimsPermissionHandler permissionHandler = serverData.getServerClaimsManager().getPermissionHandler();
				if(!confirmed && casterPlayer != null)//don't want to switch off impersonation when using the confirm command
					permissionHandler.ensureImpersonationPermission(casterPlayer, playerData);
				UUID impersonatedId = casterPlayer == null ? null : playerData.getClaimsImpersonationInfo().getPlayerId();
				if(impersonatedId != null) {
					if(confirmed && !permissionHandler.playerHasImpersonationPermission(casterPlayer)){
						context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, "gui.xaero_claims_no_impersonation_permission"));
						return 0;
					}
					targetProfile = ServerLevelHelper.getServer(casterPlayer).services().nameToIdCache().get(impersonatedId).orElse(null);
					if(targetProfile == null){
						context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, "gui.xaero_claims_clear_invalid_impersonated_player"));
						return 0;
					}
				} else
					targetProfile = casterPlayerProfile;
			} else try {
				String playerNameArgument = StringArgument.getString(context, "profile");
				Optional<NameAndId> profile = context.getSource().getServer().services().nameToIdCache().get(playerNameArgument);
				if(profile.isPresent())
					targetProfile = profile.get();
			} catch(IllegalArgumentException iae) {
			}
			if(targetProfile == null) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, "gui.xaero_claims_clear_invalid_player"));
				return 0;
			}
			boolean effectivelySelf = targetProfile.equals(casterPlayerProfile);
			if(!effectivelySelf && casterPlayer != null && !playerData.isClaimsAdminMode()) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, "gui.xaero_claims_clear_not_admin_mode", targetProfile.name()));
				return 0;
			}
			if(!confirmed){
				String primaryPartySystem = serverData.getPlayerPartySystemManager().getPrimarySystemName();
				Component primaryPartyName = !ServerConfig.CONFIG.partyOwnedClaims.get() ? null :
						serverData.getPlayerPartySystemManager().getPrimaryPartyNameByOwner(targetProfile.id());
				if(primaryPartyName == null)
					primaryPartyName = Component.translatable(effectivelySelf ?
							"gui.xaero_claims_clear_needs_confirmation_self_no_party_owned" :
							"gui.xaero_claims_clear_needs_confirmation_other_no_party_owned"
					);
				Component message = Component.translatable(
						effectivelySelf ? "gui.xaero_claims_clear_needs_confirmation_self" :
								"gui.xaero_claims_clear_needs_confirmation_other",
						targetProfile.name(), primaryPartySystem, primaryPartyName
				);
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, message));
				return 0;
			}
			IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>
					claimsManager = serverData.getServerClaimsManager();
			IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>> targetPlayerInfo =
					claimsManager.getPlayerInfo(targetProfile.id());
			if(targetPlayerInfo.isAreaClaimTaskInProgress()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(
						casterPlayer, "gui.xaero_claims_area_action_task_in_progress")
				);
				return 0;
			}
			if(targetPlayerInfo.isReplacementInProgress()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(
						casterPlayer, "gui.xaero_claims_replacement_in_progress")
				);
				return 0;
			}
			if(targetPlayerInfo.isTransferInProgress()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(
						casterPlayer, "gui.xaero_claims_transfer_in_progress")
				);
				return 0;
			}
			if(targetPlayerInfo.getClaimCount() == 0){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(
						casterPlayer, effectivelySelf ?
								"gui.xaero_claims_clear_no_claims_self" :
								"gui.xaero_claims_clear_no_claims"
				));
				return 0;
			}
			Component targetName = Component.literal(targetProfile.name()).withStyle(ChatFormatting.GREEN);
			context.getSource().sendSuccess(() -> Component.translatable("gui.xaero_claims_clear_start", targetName), true);
			targetPlayerInfo.addReplacementTask(
					PlayerClaimClearSpreadoutTask.Builder.begin()
							.setCallerUUID(casterPlayerProfile.id())
							.setServer(serverData.getServer())
							.setTargetPlayerProfile(targetProfile)
							.setTargetPlayerInfo(targetPlayerInfo)
							.setIncludeAnchors(false)//non-anchors first so that the server shutting down mid-way doesn't leave unanchored claims
							.build(),
					serverData
			);
			targetPlayerInfo.addReplacementTask(
					PlayerClaimClearSpreadoutTask.Builder.begin()
							.setCallerUUID(casterPlayerProfile.id())
							.setServer(serverData.getServer())
							.setTargetPlayerProfile(targetProfile)
							.setTargetPlayerInfo(targetPlayerInfo)
							.setIncludeAnchors(true)
							.build(),
					serverData
			);
			return 1;
		};
	}

}
