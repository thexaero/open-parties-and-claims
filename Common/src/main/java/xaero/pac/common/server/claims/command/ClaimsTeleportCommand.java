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
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import xaero.pac.common.claims.api.ClaimLocation;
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
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;
import xaero.pac.common.server.player.util.ServerPlayerUtils;
import xaero.pac.common.server.world.ServerLevelHelper;

import java.util.Optional;

public class ClaimsTeleportCommand {

	public void register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment) {
		Command<CommandSourceStack> action = context -> {
			NameAndId targetProfile = null;
			ServerPlayer casterPlayer = context.getSource().getPlayerOrException();
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
					serverData = ServerData.from(ServerLevelHelper.getServer(casterPlayer));
			AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
			if(!ServerConfig.CONFIG.claimsEnabled.getAsBoolean()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, RequirementTestResult.CLAIMS_NOT_ENABLED.getMessage()));
				return 0;
			}
			if(
				!CommandPermissionLevels.LEVEL_GAMEMASTERS.check(context.getSource().permissions()) &&
				!serverData.getServerClaimsManager().getPermissionHandler().playerHasTeleportPermission(casterPlayer)
			) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, RequirementTestResult.NO_PERMISSION_GENERAL.getMessage()));
				return 0;
			}
			try {
				String playerNameArgument = StringArgument.getString(context, "profile");
				Optional<NameAndId> profile = context.getSource().getServer().services().nameToIdCache().get(playerNameArgument);
				if(profile.isPresent())
					targetProfile = profile.get();
			} catch(IllegalArgumentException iae) {
			}
			if(!casterPlayer.isCreative() && !casterPlayer.isInvulnerable()) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, "gui.xaero_claims_teleport_vulnerable"));
				return 0;
			}
			if(targetProfile == null) {
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, "gui.xaero_claims_teleport_invalid_player"));
				return 0;
			}
			final NameAndId profile = targetProfile;
			IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>
				claimsManager = serverData.getServerClaimsManager();
			IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>> playerInfo =
					claimsManager.getPlayerInfo(profile.id());
			ClaimLocation randomClaimPos = playerInfo.getRandomClaimPos(true);
			if(randomClaimPos == null){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(casterPlayer, "gui.xaero_claims_teleport_no_claims"));
				return 0;
			}
			ServerPlayerUtils.teleport(casterPlayer, randomClaimPos.getDimId(), (randomClaimPos.getChunkX() << 4) + 8, casterPlayer.getY(), (randomClaimPos.getChunkZ() << 4) + 8, casterPlayer.getYRot(), casterPlayer.getXRot());
			Component targetName = Component.literal(profile.name()).withStyle(ChatFormatting.GREEN);
			casterPlayer.sendSystemMessage(Component.translatable("gui.xaero_claims_teleport_success", targetName));
			return 1;
		};
		SuggestionProvider<CommandSourceStack> suggestions = SuggestionProviders.serverOnly((server, context, builder) -> {
			PlayerList playerlist = server.getPlayerList();
			return SuggestionContext.suggest(playerlist.getPlayers().stream()
					.map(targetPlayer -> targetPlayer.nameAndId().name()), builder);
		});
		LiteralArgumentBuilder<CommandSourceStack> opTargetCommand = Commands.literal(ClaimsCommandRegister.COMMAND_PREFIX)
				.then(Commands.literal("teleport")
				.then(Commands.argument("profile", StringArgument.word()).suggests(CommandUtils.getPlayerNameSuggestionProvider())
				.suggests(suggestions)
				.executes(action)));
		dispatcher.register(opTargetCommand);
	}

}
