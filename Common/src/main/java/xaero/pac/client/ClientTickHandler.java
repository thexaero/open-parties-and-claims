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

package xaero.pac.client;

import net.minecraft.client.Minecraft;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.event.api.OPACClientAddonRegisterEventContext;
import xaero.pac.client.gui.MainMenu;
import xaero.pac.client.gui.party.PartyScreen;

public class ClientTickHandler {

	private boolean firstTickHandled;
	
	public void tick(IClientData<?,?,?> clientData) {
		if(!firstTickHandled){
			OPACClientAddonRegisterEventContext addonRegisterEventContext = new OPACClientAddonRegisterEventContext(clientData.getClaimsManager().getTracker(), clientData.getClaimsManager().getClaimResultTracker());
			OpenPartiesAndClaims.INSTANCE.getClientEvents().fireAddonRegisterEvent(addonRegisterEventContext);
			firstTickHandled = true;
		}
		if(clientData.getKeyBindings().openModMenu.consumeClick())
			Minecraft.getInstance().gui.setScreen(new MainMenu(null, null));
		if(clientData.getKeyBindings().openPartyScreen.consumeClick()) {
			PartyScreen partyScreen = new PartyScreen(null, null);
			Minecraft.getInstance().gui.setScreen(partyScreen);
		}
	}

}	
