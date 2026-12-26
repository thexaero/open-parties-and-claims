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

package xaero.pac.common.server.command.requirement.api;

import net.minecraft.network.chat.Component;

/**
 * Enum of all different chat command requirement check results.
 */
public enum RequirementTestResult {
	/**
	 * The requirement check was passed.
	 */
	PASS(null, true),
	/**
	 * The command was somehow used not on the server side.
	 */
	NOT_ON_SERVER("gui.xaero.command_requirement_result_not_on_server"),
	/**
	 * The claims feature of the mod is not enabled in the server config.
	 */
	CLAIMS_NOT_ENABLED("gui.xaero.command_requirement_result_claims_not_enabled"),
	/**
	 * The parties feature of the mod is not enabled in the server config.
	 */
	PARTIES_NOT_ENABLED("gui.xaero.command_requirement_result_parties_not_enabled"),
	/**
	 * The anchor-based claiming is not enabled in the server config.
	 */
	ANCHORS_NOT_ENABLED("gui.xaero.command_requirement_result_anchors_not_enabled"),
	/**
	 * Party-owned claims are not enabled in the server config.
	 */
	PARTY_OWNED_CLAIMS_NOT_ENABLED("gui.xaero.command_requirement_result_party_owned_claims_not_enabled"),
	/**
	 * The command was run not by a player but it's required.
	 */
	NEEDS_PLAYER("gui.xaero.command_requirement_result_needs_player"),
	/**
	 * The player using the command doesn't have the claim impersonation permission.
	 */
	NO_CLAIM_IMPERSONATION_PERMISSION("gui.xaero.command_requirement_result_no_claim_impersonation"),
	/**
	 * The player using the command doesn't have the party impersonation permission.
	 */
	NO_PARTY_IMPERSONATION_PERMISSION("gui.xaero.command_requirement_result_no_party_impersonation"),
	/**
	 * The player using the command is not in a party.
	 */
	NOT_IN_PARTY("gui.xaero.command_requirement_result_not_in_party"),
	/**
	 * The party rank of the plyer using the command is too low.
	 */
	PARTY_RANK_TOO_LOW("gui.xaero.command_requirement_result_party_rank_too_low"),
	/**
	 * The used command can't be used while in a party.
	 */
	IN_A_PARTY("gui.xaero.command_requirement_result_in_a_party"),
	/**
	 * The target player for the command is not online.
	 */
	TARGET_NOT_ONLINE("gui.xaero.command_requirement_result_target_not_online"),
	/**
	 * General indicator of not having permission to run the command.
	 */
	NO_PERMISSION_GENERAL("gui.xaero.command_requirement_result_no_permission_general");

	private final Component message;
	private final boolean passed;

	RequirementTestResult(Component message, boolean passed) {
		this.message = message;
		this.passed = passed;
	}

	RequirementTestResult(Component message) {
		this(message, false);
	}

	RequirementTestResult(String messageKey) {
		this(Component.translatable(messageKey));
	}

	/**
	 * Gets the message associated with the result.
	 *
	 * @return the message Component, null for passing results.
	 */
	public Component getMessage() {
		return message;
	}

	/**
	 * Checks whether this is a passing result.
	 */
	public boolean passed() {
		return passed;
	}

}
