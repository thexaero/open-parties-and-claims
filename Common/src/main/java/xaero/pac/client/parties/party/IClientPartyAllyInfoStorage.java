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

import xaero.pac.client.parties.party.api.IClientPartyAllyInfoStorageAPI;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

public interface IClientPartyAllyInfoStorage<A extends IClientPartyAllyInfo> extends IClientPartyAllyInfoStorageAPI {
	
	//internal api


	@Nullable
	@Override
	A get(@Nonnull UUID id);
	public void remove(UUID id);
	public void add(A ally);
	public void clear();
	public IClientPartyAllyInfo getAllyInfo(int index);
	public int getAllyIndex(String partyName);
	public int getCount();
	
}
