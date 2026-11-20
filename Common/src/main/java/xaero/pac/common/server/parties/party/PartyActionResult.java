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

package xaero.pac.common.server.parties.party;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import xaero.pac.common.parties.party.util.PartyConstants;

import java.util.function.Function;

public enum PartyActionResult {
	KICKING_NOT_MEMBER(false, targetName -> new TranslatableComponent("gui.xaero_parties_kick_not_member", targetName)),
	KICKING_OWNER(false, targetName -> new TranslatableComponent("gui.xaero_parties_kick_owner")),
	KICKING_HIGHER_RANK(false, targetName -> new TranslatableComponent("gui.xaero_parties_kick_higher_rank")),
	CANT_KICK(false, targetName -> new TranslatableComponent("gui.xaero_parties_cant_kick")),
	CANT_INVITE(false, targetName -> new TranslatableComponent("gui.xaero_parties_cant_invite")),
	RANKING_NOT_MEMBER(false, targetName -> new TranslatableComponent("gui.xaero_parties_rank_not_member")),
	RANKING_TARGET_HIGHEREQ(false, targetName -> new TranslatableComponent("gui.xaero_parties_rank_not_lower_rank_player")),
	RANKING_RANK_HIGHEREQ(false, targetName -> new TranslatableComponent("gui.xaero_parties_rank_not_lower_rank")),
	INVITING_ALREADY_YOUR_PARTY(false, targetName -> new TranslatableComponent("gui.xaero_parties_invite_already_your_party", targetName)),
	INVITING_ALREADY_A_PARTY(false, targetName -> new TranslatableComponent("gui.xaero_parties_invite_already_a_party", targetName)),
	INVITE_LIMIT(false, targetName -> new TranslatableComponent("gui.xaero_parties_invite_invite_limit")),
	MEMBER_LIMIT(false, targetName -> new TranslatableComponent("gui.xaero_parties_invite_member_limit")),
	INVITE_NOT_ONLINE(false, targetName -> new TranslatableComponent("gui.xaero_parties_invite_not_online", targetName)),
	LEAVING_OWN_PARTY(false, targetName -> new TranslatableComponent("gui.xaero_parties_leave_own_party")),
	PARTY_ALREADY_CREATED(false, targetName -> new TranslatableComponent("gui.xaero_parties_party_already_created")),
	DESTROYING_NOT_OWNER(false, targetName -> new TranslatableComponent("gui.xaero_parties_party_destroying_not_owner")),
	ALLY_TARGET_IN_YOUR_PARTY(false, targetName -> new TranslatableComponent("gui.xaero_parties_ally_player_target_in_your_party", targetName)),
	ALLY_TARGET_NOT_IN_PARTY(false, targetName -> new TranslatableComponent("gui.xaero_parties_ally_player_target_not_in_party", targetName)),
	ALREADY_ALLY(false, targetName -> new TranslatableComponent("gui.xaero_parties_ally_player_target_already_ally", targetName)),
	ALLY_LIMIT(false, targetName -> new TranslatableComponent("gui.xaero_parties_ally_limit")),
	UNALLY_NOT_FOUND(false, targetName -> new TranslatableComponent("gui.xaero_parties_unally_party_not_found", targetName)),
	RENAME_INVALID(false, targetName -> new TranslatableComponent("gui.xaero_parties_rename_invalid", PartyConstants.MAX_PARTY_NAME_LENGTH, PartyConstants.PARTY_NAME_SPECIAL_CHARS)),
	RENAME_DEFAULTED(false, targetName -> new TranslatableComponent("gui.xaero_parties_rename_defaulted")),
	RENAME_NOT_ADMIN(false, targetName -> new TranslatableComponent("gui.xaero_parties_rename_not_admin")),
	DISABLED(true, null),

	SUCCESS(true, null);
	private final boolean success;
	private final Function<String, Component> message;

	PartyActionResult(boolean success, Function<String, Component> message) {
		this.success = success;
		this.message = message;
	}

	public boolean isSuccess() {
		return success;
	}

	public Component getMessage(String targetName) {
		return message == null ? null : message.apply(targetName);
	}

}
