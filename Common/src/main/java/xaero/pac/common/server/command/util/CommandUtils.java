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

package xaero.pac.common.server.command.util;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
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
import xaero.pac.common.server.parties.party.IServerParty;

public class CommandUtils {

	public static ServerPlayer getSuggestionContextPlayer(CommandContext<? extends SuggestionContext> context) throws CommandSyntaxException {
		Entity entity = context.getSource().entity();
		if(entity instanceof ServerPlayer player)
			return player;
		throw CommandSourceStack.ERROR_NOT_PLAYER.create();
	}

	public static CommandSourceStack getOrCreateSourceStack(CommandContext<?> context, ServerPlayer sourcePlayer){
		if(context.getSource() instanceof CommandSourceStack commandSourceStack)
			return commandSourceStack;
		if(context.getSource() instanceof SuggestionContext suggestionContext && sourcePlayer != null) {
			return new CommandSourceStack(
					sourcePlayer.commandSource(),
					suggestionContext.position(),
					sourcePlayer.getRotationVector(),
					sourcePlayer.level(),
					suggestionContext.permissions(),
					suggestionContext.server(),
					sourcePlayer
			);
		}
		return null;
	}

	public static SuggestionProvider<CommandSourceStack> getPlayerNameSuggestionProvider(){
		return SuggestionProviders.serverOnly((server, context, builder) -> {
			IServerData<
					IServerClaimsManager<
							IPlayerChunkClaim,
							IServerPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>,
							IServerDimensionClaimsManager<IServerRegionClaims>
							>,
					IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>
					> serverData = ServerData.from(server);
			return SuggestionContext.suggest(serverData.getServer().getPlayerList().getPlayers().stream()
					.map(ServerPlayer::getGameProfile)
					.map(GameProfile::name), builder);
		});
	}

}
