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

package xaero.pac.client.gui.group;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import xaero.pac.client.gui.IncludeElementScreen;
import xaero.pac.client.player.config.PlayerConfigClientStorage;
import xaero.pac.common.player.config.group.custom.CustomPlayerConfigGroupData;

import java.util.function.Consumer;

public abstract class IncludeGroupElementScreen extends IncludeElementScreen<String> {

	protected final PlayerConfigClientStorage configData;
	protected final CustomPlayerConfigGroupData groupData;

	protected IncludeGroupElementScreen(
			Screen escape,
			Screen parent,
			Component title,
			PlayerConfigClientStorage configData,
			CustomPlayerConfigGroupData groupData,
			Consumer<String> listener,
			String[] options,
			String[] optionNames,
			Component selectionMenuNarration,
			Component selectionMenuHint,
			Component allIncludedErrorMessage,
			boolean allowManualInput,
			Component manualInputNarration,
			Component manualInputHint,
			int manualInputMaxLength,
			int maxSelections
	) {
		super(escape, parent, title, listener, options, optionNames, selectionMenuNarration,
				selectionMenuHint, allIncludedErrorMessage, allowManualInput, manualInputNarration,
				manualInputHint, manualInputMaxLength, maxSelections);
		this.configData = configData;
		this.groupData = groupData;
	}

	@Override
	protected boolean onInclusion(String input) {
		return !input.isEmpty();
	}

	@Override
	protected String getValueForManualInput(String manualInput) {
		return manualInput;
	}

	public static abstract class Builder<B extends Builder<B>> extends IncludeElementScreen.Builder<String, B>{

		protected PlayerConfigClientStorage configData;
		protected CustomPlayerConfigGroupData groupData;

		public B setDefault(){
			super.setDefault();
			setConfigData(null);
			setGroupData(null);
			return self;
		}

		public B setConfigData(PlayerConfigClientStorage configData) {
			this.configData = configData;
			return self;
		}

		public B setGroupData(CustomPlayerConfigGroupData groupData) {
			this.groupData = groupData;
			return self;
		}

		public IncludeGroupElementScreen build(){
			if(configData == null || groupData == null)
				throw new IllegalStateException();
			return (IncludeGroupElementScreen) super.build();
		}

		@Override
		protected abstract IncludeGroupElementScreen buildInternally(Screen escape);

	}


}
