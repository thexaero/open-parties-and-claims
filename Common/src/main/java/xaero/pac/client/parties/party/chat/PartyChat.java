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

package xaero.pac.client.parties.party.chat;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import xaero.pac.client.gui.party.PartyScreen;
import xaero.pac.common.parties.party.util.PartyUtils;

import java.util.ArrayList;
import java.util.List;

public class PartyChat implements IPartyChat {

	public static final int DEFAULT_MAX_LINE_COUNT = 30;
	private List<Component> lines;
	private final int maxLines;

	private PartyChat(List<Component> lines, int maxLines) {
		this.lines = lines;
		this.maxLines = maxLines;
	}

	public void addLines(Component message) {
		PartyUtils.splitMessage(message, PartyScreen.CHAT_WIDTH, Minecraft.getInstance().font, lines);
		int linesToRemove = Math.max(0, lines.size() - maxLines);
		if(linesToRemove > 0) {
			List<Component> newLines = new ArrayList<>(maxLines * 2);
			newLines.addAll(lines.subList(linesToRemove, lines.size()));
			lines = newLines;
		}
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onChatUpdate(linesToRemove);
	}

	public int getLineCount(){
		return lines.size();
	}

	public Component get(int index){
		return lines.get(index);
	}

	public void clear(){
		lines.clear();
	}

	public static final class Builder {

		private int maxLines;

		private Builder(){}

		public Builder setDefault(){
			setMaxLines(DEFAULT_MAX_LINE_COUNT);
			return this;
		}

		public Builder setMaxLines(int maxLines){
			this.maxLines = maxLines;
			return this;
		}

		public PartyChat build(){
			return new PartyChat(new ArrayList<>(maxLines * 2), maxLines);
		}

		public static Builder begin(){
			return new Builder().setDefault();
		}

	}

}
