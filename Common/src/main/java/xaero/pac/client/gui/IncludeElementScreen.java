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
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import org.apache.commons.lang3.tuple.Pair;
import org.lwjgl.glfw.GLFW;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.gui.widget.FixedEditBox;

import java.util.function.Consumer;

public abstract class IncludeElementScreen<O> extends XPACScreen {

	public static final ScrollableListLineType<Pair<String, String>, Component> INCLUSION_OPTION_LINE_TYPE = ScrollableListLineType.Builder
			.<Pair<String, String>, Component>begin()
			.setInitialDataGetter((c, m) -> new TextComponent(c.getRight()))
			.setNarrationUpdater(ScrollableListCommonLineTypes.CENTERED_TEXT.getNarrationUpdater())
			.setRenderer(ScrollableListCommonLineTypes.CENTERED_TEXT.getRenderer())
			.build();

	private final Consumer<O> listener;
	private final O[] options;
	private final String[] optionNames;
	private final Component selectionMenuNarration;
	private final Component selectionMenuHint;
	private final Component allIncludedErrorMessage;
	private final boolean allowManualInput;
	private final Component manualInputNarration;
	private final Component manualInputHint;
	private final int manualInputMaxLength;
	private final int maxSelections;
	private EditBox manualInputBox;
	private ScrollableLineList selectionMenu;
	private Button confirmButton;
	private boolean needsButtonUpdate;
	private int selectionMenuX;
	private int selectionMenuY;
	private int manualInputX;

	protected IncludeElementScreen(
			Screen escape,
			Screen parent,
			Component title,
			Consumer<O> listener,
			O[] options,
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
		super(escape, parent, title);
		this.listener = listener;
		this.options = options;
		this.optionNames = optionNames;
		this.selectionMenuNarration = selectionMenuNarration;
		this.selectionMenuHint = selectionMenuHint;
		this.allIncludedErrorMessage = allIncludedErrorMessage;
		this.allowManualInput = allowManualInput;
		this.manualInputNarration = manualInputNarration;
		this.manualInputHint = manualInputHint;
		this.manualInputMaxLength = manualInputMaxLength;
		this.maxSelections = maxSelections;
	}

	@Override
	protected void init() {
		super.init();
		selectionMenuX = width / 2 - 75;
		selectionMenuY = height / 7 + 25;
		if(allowManualInput){
			manualInputX = width / 2 + (options.length > 0 ? 5 : -75);
			String existingManualInput = manualInputBox == null ? null : manualInputBox.getValue();
			manualInputBox = new FixedEditBox(font, manualInputX, height / 7 + 60, 150, 20, manualInputNarration);
			manualInputBox.setMaxLength(manualInputMaxLength);
			addRenderableWidget(manualInputBox);
			if(existingManualInput != null)
				manualInputBox.setValue(existingManualInput);
			manualInputBox.setResponder(this::onManualInputBox);
			setFocused(manualInputBox);
			manualInputBox.setFocus(true);
			manualInputBox.setEditable(false);//so that space doesn't get typed when you enter the screen using it
			selectionMenuX -= 80;
		}
		if(options.length > 0) {
			if (selectionMenu == null) {
				selectionMenu = ScrollableLineList.Builder.begin()
						.setScreen(this)
						.setTitle(selectionMenuNarration)
						.setX(selectionMenuX)
						.setY(selectionMenuY)
						.setW(150)
						.setBackgroundColor(0x50000000)
						.setVisibleNumberOfLines(6)
						.setLineCountGetter(() -> options.length)
						.setElementGetter(i -> Pair.of(options[i], optionNames[i]))
						.setElementTypeGetter((i, element) -> INCLUSION_OPTION_LINE_TYPE)
						.setFocusedGetter(l -> getFocused() == l)
						.setAutoSelect(true)
						.setMaxSelections(maxSelections)
						.setChangeCallback(this::onMenuChange)
						.build();
			} else {
				selectionMenu.x = selectionMenuX;
				selectionMenu.y = selectionMenuY;
			}
			addScrollableLineList(selectionMenu);
		}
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
		updateButtons();
	}

	private void updateButtons(){
		needsButtonUpdate = false;
		confirmButton.active = confirmButtonIsActive();
	}

	private void onManualInputBox(String s) {
		updateButtons();
	}

	private void onConfirm(Button button) {
		if(!confirmButtonIsActive())
			return;
		onConfirmInput(getValueForManualInput(getManualInput()));
		if (selectionMenu != null) {
			selectionMenu.copySelectedElements().forEach(o -> {
				@SuppressWarnings("unchecked")
				Pair<O, String> selectedOption = (Pair<O, String>) o;
				onConfirmInput(selectedOption.getLeft());
			});
		}
		goBack();
	}

	private void onConfirmInput(O input) {
		if(input == null)
			return;
		if(!onInclusion(input))
			return;
		syncInclusion(input);
		if(listener != null)
			listener.accept(input);
	}

	private void syncInclusion(O input){
		OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(createPacket(input));
	}

	private String getManualInput(){
		if(manualInputBox == null)
			return null;
		return manualInputBox.getValue();
	}

	private boolean confirmButtonIsActive(){
		String manualInput = getManualInput();
		if(manualInput == null || manualInput.isEmpty())
			return selectionMenu != null && selectionMenu.hasSomethingSelected();
		if(stringInputIsValid(manualInput) && !isAlreadyIncluded(getValueForManualInput(manualInput)))
			return selectionMenu == null || selectionMenu.getSelectionCount() < maxSelections;
		return false;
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
		if(manualInputBox != null)
			manualInputBox.setEditable(true);//restoring after preventing space being typed
		if(needsButtonUpdate)
			updateButtons();
		renderBackground(poseStack);
		super.render(poseStack, mouseX, mouseY, partial);
	}

	@Override
	protected void renderPreDropdown(PoseStack poseStack, int mouseX, int mouseY, float partial) {
		super.renderPreDropdown(poseStack, mouseX, mouseY, partial);
		drawCenteredString(poseStack, font, title, width / 2, height / 7 - 17, -1);
		if(selectionMenu == null)
			drawCenteredString(poseStack, font, allIncludedErrorMessage, width / 2, selectionMenuY, -1);
		else
			drawCenteredString(poseStack, font, selectionMenuHint, selectionMenuX + 75, selectionMenuY - 15, -1);
		if(allowManualInput)
			drawCenteredString(poseStack, font, manualInputHint, manualInputX + 75, height / 7 + 45, -1);
	}

	public void onMenuChange(ScrollableLineList scrollableLineList) {
		needsButtonUpdate = true;
	}

	@Override
	public void tick() {
		super.tick();
		if(manualInputBox != null)
			manualInputBox.tick();
	}

	protected abstract O getValueForManualInput(String manualInput);

	protected abstract boolean onInclusion(O input);

	protected abstract boolean isAlreadyIncluded(O input);

	protected abstract Object createPacket(O input);

	protected abstract boolean stringInputIsValid(String input);

	public static abstract class Builder<O, B extends Builder<O, B>> {

		protected Screen parent;
		protected Consumer<O> listener;
		protected boolean allowManualInput;
		protected int manualInputMaxLength;
		protected int maxSelections;

		protected final B self;

		@SuppressWarnings("unchecked")
		protected Builder(){
			self = (B)this;
		}

		public B setDefault(){
			setParent(null);
			setListener(null);
			setManualInputMaxLength(0);
			setMaxSelections(0);
			return self;
		}

		public B setParent(Screen parent) {
			this.parent = parent;
			return self;
		}

		public B setListener(Consumer<O> listener) {
			this.listener = listener;
			return self;
		}

		public B setAllowManualInput(boolean allowManualInput) {
			this.allowManualInput = allowManualInput;
			return self;
		}

		public B setManualInputMaxLength(int manualInputMaxLength) {
			this.manualInputMaxLength = manualInputMaxLength;
			return self;
		}

		public B setMaxSelections(int maxSelections) {
			this.maxSelections = maxSelections;
			return self;
		}

		public IncludeElementScreen build(){
			if(maxSelections == 0)
				throw new IllegalStateException();
			if(allowManualInput && manualInputMaxLength <= 0)
				throw new IllegalStateException();
			Screen escape = null;
			if(parent instanceof XPACScreen xpacScreen)
				escape = xpacScreen.getEscape();
			return buildInternally(escape);
		}

		protected abstract IncludeElementScreen buildInternally(Screen escape);

	}


}
