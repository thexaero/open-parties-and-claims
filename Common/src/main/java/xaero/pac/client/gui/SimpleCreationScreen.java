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

package xaero.pac.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import org.lwjgl.glfw.GLFW;
import xaero.pac.client.gui.widget.FixedEditBox;

public abstract class SimpleCreationScreen<V> extends XPACScreen {

	private final Component chooseId;
	private final Component rules1;
	private final Component rules2;

	private final Component editBoxName;
	private final int maxInputLength;
	private final String initialInput;
	private EditBox idTextBox;
	private Button confirmButton;

	protected SimpleCreationScreen(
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
		super(escape, parent, title);
		this.chooseId = chooseId;
		this.rules1 = rules1;
		this.rules2 = rules2;
		this.editBoxName = editBoxName;
		this.maxInputLength = maxInputLength;
		this.initialInput = initialInput;
	}

	@Override
	protected void init() {
		super.init();
		String existingInput = idTextBox == null ? null : idTextBox.getValue();
		idTextBox = new FixedEditBox(
				font, width / 2 - 100, height / 7 + 60,
				200, 20,
				editBoxName
		);
		idTextBox.setMaxLength(maxInputLength);
		if(existingInput != null)
			idTextBox.setValue(existingInput);
		else if(initialInput != null)
			idTextBox.setValue(initialInput);
		addRenderableWidget(idTextBox);
		idTextBox.setResponder(this::onIdTextBox);
		addRenderableWidget(
				confirmButton = new Button(
						width / 2 - 105, height / 7 + 128,
						100, 20,
						new TranslatableComponent("gui.xaero_pac_confirm"), this::onConfirm
				)
		);
		addRenderableWidget(
				new Button(
						width / 2 + 5, this.height / 7 + 128,
						100, 20,
						new TranslatableComponent("gui.xaero_pac_cancel"), b -> goBack()
				)
		);
		setFocused(idTextBox);
		idTextBox.setFocus(true);
		updateButtons();
	}

	private void updateButtons(){
		confirmButton.active = confirmButtonIsActive();
	}

	private void onIdTextBox(String s) {
		updateButtons();
	}

	private void onConfirm(Button button) {
		if(!confirmButtonIsActive())
			return;
		String input = idTextBox.getValue();
		handleConfirmation(input);
	}

	private boolean confirmButtonIsActive(){
		return isValid(getInputValidity(idTextBox.getValue()));
	}

	@Override
	public void tick() {
		super.tick();
		idTextBox.tick();
	}

	@Override
	public boolean keyPressed(int code, int $$1, int $$2) {
		if(code == GLFW.GLFW_KEY_ENTER && confirmButtonIsActive()) {
			confirmButton.onPress();
			return true;
		}
		return super.keyPressed(code, $$1, $$2);
	}

	@Override
	public void render(PoseStack poseStack, int mouseX, int mouseY, float partial) {
		renderBackground(poseStack);
		super.render(poseStack, mouseX, mouseY, partial);
		drawCenteredString(poseStack, font, title, width / 2, height / 7 - 17, -1);
		drawCenteredString(poseStack, font, chooseId, width / 2, this.height / 7 + 25, -1);
		drawCenteredString(poseStack, font, rules1, width / 2, this.height / 7 + 35, 0xFFAAAAAA);
		drawCenteredString(poseStack, font, rules2, width / 2, this.height / 7 + 45, 0xFFAAAAAA);
		V inputValidity = getInputValidity(idTextBox.getValue());
		Component validityMessage = getValidityMessage(inputValidity);
		if(validityMessage != null)
			drawCenteredString(poseStack, font, validityMessage, width / 2, height / 7 + 86, 0xFFFF5555);
	}

	@Override
	protected void updateNarrationState(NarrationElementOutput output) {
		super.updateNarrationState(output);
		Component hintNarration = chooseId.copy();
		hintNarration.getSiblings().add(new TextComponent(" "));
		hintNarration.getSiblings().add(rules1);
		hintNarration.getSiblings().add(new TextComponent(" "));
		hintNarration.getSiblings().add(rules2);
		output.add(NarratedElementType.HINT, hintNarration);
	}

	protected abstract V getInputValidity(String input);
	protected abstract boolean isValid(V validity);
	protected abstract Component getValidityMessage(V validity);
	protected abstract void handleConfirmation(String input);

	public static abstract class Builder<V, B extends Builder<V, B>> {

		protected final B self;
		protected Screen parent;
		protected Component title;
		protected Component chooseId;
		protected Component rules1;
		protected Component rules2;
		protected Component editBoxName;
		protected int maxInputLength;
		protected String initialInput;

		@SuppressWarnings("unchecked")
		protected Builder(){
			self = (B) this;
		}

		public B setDefault(){
			setParent(null);
			setTitle(null);
			setChooseId(null);
			setMaxInputLength(0);
			setRules1(null);
			setRules2(null);
			setInitialInput(null);
			return self;
		}

		public B setParent(Screen parent) {
			this.parent = parent;
			return self;
		}

		public B setTitle(Component title) {
			this.title = title;
			return self;
		}

		public B setChooseId(Component chooseId) {
			this.chooseId = chooseId;
			return self;
		}

		public B setRules1(Component rules1) {
			this.rules1 = rules1;
			return self;
		}

		public B setRules2(Component rules2) {
			this.rules2 = rules2;
			return self;
		}

		public B setMaxInputLength(int maxInputLength) {
			this.maxInputLength = maxInputLength;
			return self;
		}

		public B setEditBoxName(Component editBoxName) {
			this.editBoxName = editBoxName;
			return self;
		}

		public B setInitialInput(String initialInput) {
			this.initialInput = initialInput;
			return self;
		}

		public SimpleCreationScreen<V> build(){
			if(title == null || chooseId == null ||
					rules1 == null || rules2 == null || editBoxName == null)
				throw new IllegalStateException();
			Screen escape = null;
			if(parent instanceof XPACScreen xpacScreen)
				escape = xpacScreen.getEscape();
			return buildInternally(escape);
		}

		protected abstract SimpleCreationScreen<V> buildInternally(Screen escape);

	}

}
