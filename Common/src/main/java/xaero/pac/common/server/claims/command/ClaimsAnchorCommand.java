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

package xaero.pac.common.server.claims.command;

import com.google.common.collect.Sets;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.neoforged.neoforge.common.ModConfigSpec;
import xaero.pac.common.claims.player.IPlayerChunkClaim;
import xaero.pac.common.claims.player.IPlayerClaimPosList;
import xaero.pac.common.claims.player.IPlayerDimensionClaims;
import xaero.pac.common.claims.player.mode.ClaimingMode;
import xaero.pac.common.claims.player.mode.api.ClaimingModes;
import xaero.pac.common.claims.result.api.AreaClaimResult;
import xaero.pac.common.claims.result.api.ClaimResult;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.ServerData;
import xaero.pac.common.server.claims.IServerClaimsManager;
import xaero.pac.common.server.claims.IServerDimensionClaimsManager;
import xaero.pac.common.server.claims.IServerRegionClaims;
import xaero.pac.common.server.claims.player.IServerPlayerClaimInfo;
import xaero.pac.common.server.claims.sync.ClaimsManagerSynchronizer;
import xaero.pac.common.server.command.AbstractChunkCommand;
import xaero.pac.common.server.command.requirement.api.RequirementTestResult;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.data.api.ServerPlayerDataAPI;
import xaero.pac.common.server.player.localization.AdaptiveLocalizer;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

public class ClaimsAnchorCommand extends AbstractChunkCommand {

	private final ClaimingMode mode;

	public ClaimsAnchorCommand(boolean add, ClaimingMode mode) {
		super(
				ClaimsCommandRegister.COMMAND_PREFIX, add,
				mode == null || mode.canBeImpersonated(),
				mode == null ? null : mode.getId(), "anchor", "unanchor",
				null, null,
				false, !add
		);
		this.mode = mode;
	}

	@Override
	protected Command<CommandSourceStack> createChunkCommand(
			boolean shouldApply,
			boolean another,
			boolean opForce,
			boolean confirmed,
			Function<CommandSourceStack, RequirementTestResult> requirement
	) {
		return context -> {
			ServerPlayer player = null;
			try {
				player = context.getSource().getPlayerOrException();
			} catch (CommandSyntaxException cse){
			}
			final ServerPlayer finalPlayer = player;

			MinecraftServer server = context.getSource().getServer();
			IServerData<IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>>, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData = ServerData.from(server);
			IServerClaimsManager<IPlayerChunkClaim, IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IServerDimensionClaimsManager<IServerRegionClaims>> claimsManager = serverData.getServerClaimsManager();
			AdaptiveLocalizer adaptiveLocalizer = serverData.getAdaptiveLocalizer();
			RequirementTestResult requirementTestResult = requirement.apply(context.getSource());
			if(!requirementTestResult.passed()){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(player, requirementTestResult.getMessage()));
				return 0;
			}
			if(!shouldApply && !confirmed){
				context.getSource().sendFailure(adaptiveLocalizer.getFor(player, Component.translatable("gui.xaero.claims_unanchor_command_unconfirmed")));
				return 0;
			}
			ServerLevel world;
			try {
				world = DimensionArgument.getDimension(context, "dimension");
			} catch(IllegalArgumentException iae) {
				if(player == null){
					context.getSource().sendFailure(adaptiveLocalizer.getFor(player, Component.translatable("gui.xaero.claims_anchor_command_unknown_dimension")));
					return 0;
				}
				world = player.level();
			}
			int chunkX;
			int chunkZ;
			try {
				ColumnPos columnPos = ColumnPosArgument.getColumnPos(context, "block-pos");
				chunkX = columnPos.x() >> 4;
				chunkZ = columnPos.z() >> 4;
			} catch(IllegalArgumentException iae) {
				if(player == null){
					context.getSource().sendFailure(adaptiveLocalizer.getFor(player, Component.translatable("gui.xaero.claims_anchor_command_unknown_pos")));
					return 0;
				}
				chunkX = player.chunkPosition().x();
				chunkZ = player.chunkPosition().z();
			}
			ServerPlayerData playerData = player == null ? null : (ServerPlayerData) ServerPlayerDataAPI.from(player);
			boolean shouldForce = opForce;
			if(player != null) {
				if(serverData.getServerTickHandler().getTickCounter() == playerData.getClaimActionRequestHandler().getLastRequestTickCounter())
					return 0;//going too fast
				playerData.getClaimActionRequestHandler().setLastRequestTickCounter(serverData.getServerTickHandler().getTickCounter());
				claimsManager.getPermissionHandler().ensureAdminModeStatusPermission(player, playerData);
				shouldForce = shouldForce || playerData.isClaimsAdminMode();
				if(!shouldForce && shouldApply){
					ClaimResult.Type permissionResult = serverData.getServerClaimsManager().getPermissionHandler()
							.checkClaimingPermission(player, serverData);
					if(permissionResult != null){
						context.getSource().sendFailure(adaptiveLocalizer.getFor(player, permissionResult.message));
						((ClaimsManagerSynchronizer) claimsManager.getClaimsManagerSynchronizer()).syncToPlayerClaimActionResult(
								new AreaClaimResult(Sets.newHashSet(permissionResult), Collections.emptySet(), world.dimension().identifier(), chunkX, chunkZ, chunkX, chunkZ),
								player);
						return 0;
					}
				}
			}
			ClaimingMode finalMode = mode == null ?
					(another || player == null ? (ClaimingMode) ClaimingModes.PLAYER : playerData.getClaimingMode()) : mode;
			UUID contextPlayerId = ClaimsClaimCommands.getClaimInputPlayerId(
					context, player,
					"gui.xaero_claims_anchor_command_too_many_targets",
					"gui.xaero_claims_anchor_command_invalid_target",
					serverData, another, finalMode
			);
			if(contextPlayerId == null)
				return 0;
			if(finalMode.getPermissionChecker() != null) {
				ClaimResult.Type failureType = finalMode.getPermissionChecker().apply(contextPlayerId, serverData.getServerClaimsManager());
				if(failureType != null) {
					if(player != null && finalMode == playerData.getRawClaimingMode())
						serverData.getServerClaimsManager().getPermissionHandler().resetClaimingMode(player);
					context.getSource().sendFailure(adaptiveLocalizer.getFor(player, failureType.message));
					return 0;
				}
			}
			UUID claimPlayerId = contextPlayerId;
			if(finalMode.getForcedUUIDGetter() != null)
				claimPlayerId = finalMode.getForcedUUIDGetter().apply(claimPlayerId, serverData.getServerClaimsManager());
			if(claimPlayerId == null) {
				//shouldn't actually happen, so no failure is sent,
				// but won't hurt to catch this anyway
				return 0;
			}

			UUID sourceUUID = player == null ? PlayerConfig.SERVER_CLAIM_UUID : player.getUUID();
			boolean impersonating = !another && !contextPlayerId.equals(sourceUUID);
			Identifier fromDimension = player == null ? world.dimension().identifier() : player.level().dimension().identifier();
			int fromX = player == null ? chunkX : player.chunkPosition().x();
			int fromZ = player == null ? chunkZ : player.chunkPosition().z();

			ClaimResult<?> result = null;
			try {
				Consumer<AreaClaimResult> futureResultListener = null;
				if(!shouldApply) {
					Component unanchorEndMessage = Component.translatable(
							"gui.xaero_claims_unanchor_command_area_end", chunkX, chunkZ
					);
					futureResultListener = r -> ClaimsClaimCommands.sendResult(
							context.getSource(), server, finalPlayer,
							r, unanchorEndMessage, serverData
					);
				}
				result = claimsManager.tryAnchor(
						world.dimension().identifier(), claimPlayerId, fromDimension, fromX, fromZ,
						chunkX, chunkZ, shouldApply, shouldForce, futureResultListener
				);

				if(!result.getResultType().success) {
					Component message = adaptiveLocalizer.getFor(player, result.getMessage());
					if(result.getResultType().fail)
						context.getSource().sendFailure(message);
					else
						context.getSource().sendSuccess(() -> message, true);
					return 0;
				}

				if(shouldApply)
					context.getSource().sendSuccess(adaptiveLocalizer.supplierFor(player, "gui.xaero_claims_anchored_at", chunkX, chunkZ, world.dimension().identifier().toString()), true);
				else
					context.getSource().sendSuccess(adaptiveLocalizer.supplierFor(player, "gui.xaero_claims_began_unanchoring_at", chunkX, chunkZ, world.dimension().identifier().toString()), true);
				return 1;
			} finally {
				if(result != null && player != null) {
					Set<Component> customReasons = new HashSet<>();
					if(result.getCustomReason() != null)
						customReasons.add(result.getCustomReason());
					((ClaimsManagerSynchronizer) claimsManager.getClaimsManagerSynchronizer()).syncToPlayerClaimActionResult(
							new AreaClaimResult(Sets.newHashSet(result.getResultType()), customReasons, world.dimension().identifier(), chunkX, chunkZ, chunkX, chunkZ),
							player);
				}
			}
		};
	}

	@Override
	protected ModConfigSpec.BooleanValue getFeatureConfigOption() {
		return ServerConfig.CONFIG.claimsEnabled;
	}

	@Override
	protected RequirementTestResult getFeatureConfigOptionDisabledResult() {
		return RequirementTestResult.CLAIMS_NOT_ENABLED;
	}

	@Override
	protected Function<CommandSourceStack, RequirementTestResult> getImpersonationRequirement() {
		return ClaimsClaimCommands.getImpersonationRequirement();
	}

	@Override
	protected Function<CommandSourceStack, RequirementTestResult> getRequirement() {
		return s -> {
			if(!ServerConfig.CONFIG.anchorBasedClaiming.get())
				return RequirementTestResult.ANCHORS_NOT_ENABLED;
			if(mode == null)
				return RequirementTestResult.PASS;
			Function<CommandSourceStack, RequirementTestResult> req = mode.getCommandRequirement();
			return req.apply(s);
		};
	}

	@Override
	protected PermissionProviderCheck<PermissionSetSupplier> getVanillaRequirement() {
		return mode == null ? Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL) : mode.getCommandVisibilityRequirement();
	}

}
