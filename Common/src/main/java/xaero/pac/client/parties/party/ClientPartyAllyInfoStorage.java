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

package xaero.pac.client.parties.party;

import net.minecraft.client.Minecraft;
import xaero.pac.client.gui.party.PartyScreen;
import xaero.pac.common.util.FastStringSortedList;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ClientPartyAllyInfoStorage implements IClientPartyAllyInfoStorage<ClientPartyAllyInfo> {

	private final Map<UUID, ClientPartyAllyInfo> allies;
	private final FastStringSortedList<ClientPartyAllyInfo> sortedAllies;

	private ClientPartyAllyInfoStorage(Map<UUID, ClientPartyAllyInfo> allies, FastStringSortedList<ClientPartyAllyInfo> sortedAllies) {
		super();
		this.allies = allies;
		this.sortedAllies = sortedAllies;
	}
	
	@Nullable
	@Override
	public ClientPartyAllyInfo get(@Nonnull UUID id) {
		return allies.get(id);
	}
	
	public void add(ClientPartyAllyInfo info) {
		ClientPartyAllyInfo current = allies.get(info.getAllyId());
		if(current != null)
			sortedAllies.remove(current.getEffectiveAllyName().toLowerCase(), current);
		allies.put(info.getAllyId(), info);
		sortedAllies.add(info.getEffectiveAllyName().toLowerCase(), info);
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onAlliesUpdate();
	}

	@Override
	public void remove(UUID id) {
		ClientPartyAllyInfo removedAlly = allies.remove(id);
		sortedAllies.remove(removedAlly.getEffectiveAllyName().toLowerCase(), removedAlly);
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onAlliesUpdate();
	}

	@Override
	public void clear() {
		allies.clear();
		sortedAllies.clear();
		if(Minecraft.getInstance().gui.screen() instanceof PartyScreen partyScreen)
			partyScreen.onAlliesUpdate();
	}

	@Override
	public ClientPartyAllyInfo getAllyInfo(int index){
		return sortedAllies.get(index);
	}

	@Override
	public int getAllyIndex(String partyName) {
		return sortedAllies.getIndex(partyName.toLowerCase());
	}

	public int getCount(){
		return sortedAllies.size();
	}
	
	public static final class Builder {
		
		private Builder() {}
		
		public ClientPartyAllyInfoStorage build() {
			return new ClientPartyAllyInfoStorage(new HashMap<>(), new FastStringSortedList<>(3));
		}
		
		public static Builder begin() {
			return new Builder();
		}
		
	}
	
}
