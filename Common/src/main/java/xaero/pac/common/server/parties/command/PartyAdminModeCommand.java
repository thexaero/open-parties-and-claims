/*
 * Open Parties and Claims - adds chunk claims and player parties to Minecraft
 * Copyright (C) 2026, Xaero <xaero1996@gmail.com> and contributors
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
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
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
import xaero.pac.common.server.command.CommandRequirementHelper;
import xaero.pac.common.server.command.requirement.api.RequirementTestResult;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.data.api.ServerPlayerDataAPI;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;
import xaero.pac.common.server.player.permission.api.IPlayerPermissionSystemAPI;
import xaero.pac.common.server.player.permission.api.UsedPermissionNodes;
import xaero.pac.common.server.world.ServerLevelHelper;

import java.util.function.Function;

public class PartyAdminModeCommand {

	public void register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment, CommandRequirementProvider commandRequirementProvider) {
		Function<CommandSourceStack, RequirementTestResult> requirement = CommandRequirementHelper.onServerThread(context -> {
			if(CommandPermissionLevels.LEVEL_GAMEMASTERS.check(context.permissions()))
				return RequirementTestResult.PASS;
			try {
				ServerPlayer player = context.getPlayerOrException();
				MinecraftServer server = ServerLevelHelper.getServer(player);
				IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
						serverData = ServerData.from(server);
				if(ServerPlayerDataAPI.from(player).isPartiesAdminMode())//lets you turn off admin mode even if you're not op
					return RequirementTestResult.PASS;
				IPlayerPermissionSystemAPI usedPermissionSystem = serverData.getPlayerPermissionSystemManager().getUsedSystem();
				if(usedPermissionSystem == null)
					return RequirementTestResult.NO_PERMISSION_GENERAL;
				if(usedPermissionSystem.getPermission(player, UsedPermissionNodes.PARTIES_ADMIN_MODE))
					return RequirementTestResult.PASS;
			} catch (CommandSyntaxException e) {
			}
			return RequirementTestResult.NO_PERMISSION_GENERAL;
		});
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(PartyCommandRegister.COMMAND_PREFIX).then(Commands.literal("admin-mode")
				.executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					MinecraftServer server = ServerLevelHelper.getServer(player);
					IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>>
							serverData = ServerData.from(server);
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
					ServerPlayerData playerData = (ServerPlayerData) ServerPlayerDataAPI.from(player);
					playerData.setPartiesAdminMode(!playerData.isPartiesAdminMode());
					player.sendSystemMessage(adaptiveLocalizer.getFor(player, playerData.isPartiesAdminMode() ? "gui.xaero_parties_admin_mode_enabled" : "gui.xaero_parties_admin_mode_disabled"));
					return 1;
				}));
		dispatcher.register(command);
	}

}
