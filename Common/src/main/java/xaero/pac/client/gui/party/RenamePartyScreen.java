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

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.gui.SimpleCreationScreen;
import xaero.pac.common.packet.parties.ServerboundPartyRenamePacket;
import xaero.pac.common.parties.party.util.PartyConstants;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

public final class RenamePartyScreen extends SimpleCreationScreen<RenamePartyScreen.InputValidity> {

	private static final Component TITLE =
			new TranslatableComponent("gui.xaero_pac_ui_party_rename_screen");
	private static final Component CHOOSE_ID =
			new TranslatableComponent("gui.xaero_pac_ui_party_choose_name");
	private static final Component RULES_1 =
			new TranslatableComponent("gui.xaero_pac_ui_party_name_rules1", PartyConstants.MAX_PARTY_NAME_LENGTH);
	private static final Component RULES_2 =
			new TranslatableComponent("gui.xaero_pac_ui_party_name_rules2", PartyConstants.PARTY_NAME_SPECIAL_CHARS);
	private static final Component EDIT_BOX_NAME =
			new TranslatableComponent("gui.xaero_pac_ui_party_name_edit_box");

	private RenamePartyScreen(
			Screen escape,
			Screen parent,
			Component title,
			Component chooseId,
			Component rules1,
			Component rules2,
			Component editBoxName,
			int maxInputLength,
			String initialInput
	) {
		super(
				escape, parent, title, chooseId,
				rules1, rules2, editBoxName, maxInputLength,
				initialInput
		);
	}

	@Override
	protected InputValidity getInputValidity(String input) {
		if(input.isEmpty())
			return InputValidity.EMPTY;
		if(!PlayerConfigOptions.PARTY_NAME.getClientSideValidator().test(null, input))
			return InputValidity.INVALID;
		return InputValidity.VALID;
	}

	@Override
	protected boolean isValid(InputValidity validity) {
		return validity == InputValidity.VALID;
	}

	@Override
	protected Component getValidityMessage(InputValidity validity) {
		return validity.message;
	}

	@Override
	protected void handleConfirmation(String input) {
		OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyRenamePacket(input));
		minecraft.setScreen(parent);
	}

	public enum InputValidity {
		VALID(null),
		EMPTY(null),
		INVALID(new TranslatableComponent("gui.xaero_pac_ui_party_name_not_valid"));

		private final Component message;

		InputValidity(Component message) {
			this.message = message;
		}
	}

	public static final class Builder extends SimpleCreationScreen.Builder<InputValidity, Builder> {

		private Builder(){
			super();
		}

		@Override
		public Builder setDefault() {
			super.setDefault();
			setTitle(TITLE);
			setChooseId(CHOOSE_ID);
			setEditBoxName(EDIT_BOX_NAME);
			return self;
		}

		@Override
		public Builder setMaxInputLength(int maxInputLength) {
			if(maxInputLength != 0)
				throw new UnsupportedOperationException();
			return super.setMaxInputLength(maxInputLength);
		}

		@Override
		public Builder setRules1(Component rules1) {
			if(rules1 != null)
				throw new UnsupportedOperationException();
			return super.setRules1(rules1);
		}

		@Override
		public Builder setRules2(Component rules2) {
			if(rules2 != null)
				throw new UnsupportedOperationException();
			return super.setRules2(rules2);
		}

		@Override
		public SimpleCreationScreen<InputValidity> build() {
			super.setMaxInputLength(PartyConstants.MAX_PARTY_NAME_LENGTH);
			super.setRules1(RULES_1);
			super.setRules2(RULES_2);
			return super.build();
		}

		@Override
		public Builder setInitialInput(String initialInput) {
			if(initialInput != null)
				throw new UnsupportedOperationException();
			return super.setInitialInput(initialInput);
		}

		@Override
		protected RenamePartyScreen buildInternally(Screen escape) {
			super.setInitialInput(OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getPartyName());
			return new RenamePartyScreen(
					escape, parent, title, chooseId, rules1, rules2,
					editBoxName, maxInputLength, initialInput
			);
		}

		public static Builder begin(){
			return new Builder().setDefault();
		}

	}

}
