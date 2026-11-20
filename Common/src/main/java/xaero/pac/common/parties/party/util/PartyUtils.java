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

package xaero.pac.common.parties.party.util;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.client.font.util.TextSplitter;

import java.util.ArrayList;
import java.util.List;

public class PartyUtils {

	public static Component getKickMessage(ServerPlayer callerPlayer, String targetName){
		return new TranslatableComponent(
				"gui.xaero_parties_kick_party_message",
				new TextComponent(callerPlayer.getGameProfile().getName()).withStyle(s -> s.withColor(ChatFormatting.DARK_GREEN)),
				new TextComponent(targetName).withStyle(s -> s.withColor(ChatFormatting.RED))
		);
	}

	public static List<Component> splitMessage(Component message, int chatWidth, Font font, List<Component> destination) {
		if(destination == null)
			destination = new ArrayList<>();
		TextSplitter.splitTextIntoLines(
				destination, 0, chatWidth - 10,
				message, null, 0,
				font, true, "  "
		);
		return destination;
	}

}
