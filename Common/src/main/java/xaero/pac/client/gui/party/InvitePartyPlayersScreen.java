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

package xaero.pac.client.gui.party;

import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.gui.IncludeElementScreen;
import xaero.pac.client.parties.party.IClientParty;
import xaero.pac.client.player.util.ClientPlayerUtils;
import xaero.pac.common.packet.parties.ServerboundPartyInvitePacket;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public class InvitePartyPlayersScreen extends IncludeElementScreen<GameProfile> {

	private static final Component TITLE =
			new TranslatableComponent("gui.xaero_pac_ui_party_screen_invite_players");
	private static final Component SELECTION_MENU =
			new TranslatableComponent("gui.xaero_pac_ui_party_screen_invite_players_selection_menu");
	private static final Component HINT =
			new TranslatableComponent("gui.xaero_pac_ui_party_screen_invite_players_hint");
	private static final Component ALL_INVITED =
			new TranslatableComponent("gui.xaero_pac_ui_party_screen_invite_players_all_invited")
					.withStyle(s -> s.withColor(ChatFormatting.RED));

	protected InvitePartyPlayersScreen(
			Screen escape,
			Screen parent,
			Consumer<GameProfile> listener,
			GameProfile[] options,
			String[] optionNames,
			boolean allowManualInput,
			int manualInputMaxLength,
			int maxSelections
	) {
		super(
				escape, parent, TITLE,
				listener, options, optionNames, SELECTION_MENU,
				HINT, ALL_INVITED, allowManualInput,
				null, null, manualInputMaxLength,
				maxSelections
		);
	}

	@Override
	protected GameProfile getValueForManualInput(String manualInput) {
		return null;
	}

	@Override
	protected boolean onInclusion(GameProfile input) {
		return true;
	}

	@Override
	protected boolean isAlreadyIncluded(GameProfile input) {
		IClientParty<?, ?, ?> party = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getParty();
		if(party == null)
			return false;
		return party.getMemberInfo(input.getId()) != null || party.isInvited(input.getId());
	}

	@Override
	protected Object createPacket(GameProfile input) {
		return new ServerboundPartyInvitePacket(input.getId());
	}

	@Override
	protected boolean stringInputIsValid(String input) {
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	public static final class Builder extends IncludeElementScreen.Builder<GameProfile, Builder> {

		private Builder(){}

		@Override
		protected InvitePartyPlayersScreen buildInternally(Screen escape){
			Minecraft mc = Minecraft.getInstance();
			if(mc.player == null)
				return null;
			IClientParty<?, ?, ?> party = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getParty();
			if(party == null)
				return null;
			String excludedName = mc.player.getGameProfile().getName();
			List<GameProfile> filteredOnlinePlayers = ClientPlayerUtils.getOnlinePlayers()
					.filter(p -> {
						String playerUsername = p.getName();
						return !playerUsername.equals(excludedName) &&
								party.searchUnrankedMembers(playerUsername) < 0 &&
								party.searchRankedMembers(playerUsername) < 0;//purposely not checking invites, so they can be resent
					})
					.sorted(Comparator.comparing(p -> p.getName().toLowerCase()))
					.toList();
			GameProfile[] options = filteredOnlinePlayers.toArray(new GameProfile[0]);
			String[] optionNames = filteredOnlinePlayers.stream()
					.map(GameProfile::getName).toList().toArray(new String[0]);
			return new InvitePartyPlayersScreen(
					escape, parent, listener, options, optionNames,
					allowManualInput, manualInputMaxLength,
					maxSelections
			);
		}

		public static Builder begin(){
			return new Builder().setDefault();
		}

	}
}
