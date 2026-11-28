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

package xaero.pac.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import xaero.pac.client.gui.widget.dropdown.DropDownWidget;
import xaero.pac.client.gui.widget.dropdown.IDropDownContainer;

import java.util.ArrayList;
import java.util.List;

public class XPACScreen extends Screen implements IDropDownContainer {

	public static boolean hasShiftDown(){
		return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_LSHIFT) ||
				InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_RSHIFT);
	}

	public static boolean hasControlDown() {
		return InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_LCONTROL) ||
				InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), InputConstants.KEY_RCONTROL);
	}

	private static final Component XPAC_TITLE = Component.translatable("gui.xaero_pac_ui_parties_and_claims");
	protected final Screen escape;
	protected final Screen parent;
	protected DropDownWidget openDropdown;
	protected List<ScrollableLineList> scrollableLineLists;

	protected XPACScreen(Screen escape, Screen parent, Component p_96550_) {
		super(p_96550_);
		this.escape = escape;
		this.parent = parent;
		this.scrollableLineLists = new ArrayList<>();
	}

	@Override
	protected void init() {
		super.init();
		scrollableLineLists.clear();
		openDropdown = null;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(escape);
	}
	
	public void goBack() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if(openDropdown != null){
			if(!openDropdown.onDropDown((int) event.x(), (int) event.y(), height)) {
				openDropdown.setClosed(true);
				openDropdown = null;
			} else
				openDropdown.mouseClicked(event, doubleClick);
			return true;
		}
		if(!super.mouseClicked(event, doubleClick)){
			if(getFocused() instanceof EditBox)
				setFocused(null);
			return false;
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double hWheel, double wheel) {
		if(openDropdown != null) {
			if(openDropdown.onDropDown((int) mouseX, (int) mouseY, height))
				return openDropdown.mouseScrolled(mouseX, mouseY, hWheel, wheel);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, hWheel, wheel);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		scrollableLineLists.forEach(l -> l.mouseReleased(event));
		if(openDropdown != null)
			if(openDropdown.mouseReleased(event))
				return true;
		return super.mouseReleased(event);
	}

	protected int getOPACTitleY(){
		return height / 7 - 27;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partial) {
		super.extractRenderState(guiGraphics, mouseX, mouseY, partial);
		guiGraphics.centeredText(font, XPAC_TITLE, width / 2, getOPACTitleY(), -1);
		renderPreDropdown(guiGraphics, mouseX, mouseY, partial);
		if(openDropdown != null) {
			openDropdown.render(guiGraphics, mouseX, mouseY, height, false);
		}
	}

	protected void renderPreDropdown(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partial){
		if(openDropdown != null && openDropdown.onDropDown(mouseX, mouseY, height))
			return;
		for (GuiEventListener child : children()) {
			if(!(child instanceof DropDownWidget dropDownWidget))
				continue;
			if(!dropDownWidget.isClosed())
				continue;
			if(dropDownWidget.getDDTooltip() == null)
				continue;
			boolean needsTooltip = dropDownWidget.isHovered() ||
					dropDownWidget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
			if(!needsTooltip)
				continue;
			guiGraphics.setTooltipForNextFrame(font, dropDownWidget.getDDTooltip(), dropDownWidget.createTooltipPositioner(), mouseX, mouseY, true);
			return;
		}
	}

	@Override
	public void onDropdownOpen(DropDownWidget menu) {
		if(this.openDropdown != null && this.openDropdown != menu)
			openDropdown.setClosed(true);
		this.openDropdown = menu;
	}

	@Override
	public void onDropdownClosed(DropDownWidget menu) {
		if(menu != this.openDropdown && this.openDropdown != null)
			this.openDropdown.setClosed(true);
		this.openDropdown = null;
	}

	private <T extends GuiEventListener & NarratableEntry, T2 extends GuiEventListener & Renderable & NarratableEntry>
	void replaceWidget(T current, T replacement, T2 replaceRenderable) {
		if(current == null)
			return;
		int childIndex = children().indexOf(current);
		if(childIndex == -1)
			return;
		if(current == openDropdown)
			openDropdown = null;
		super.removeWidget(current);
		if(replaceRenderable != null)
			super.addRenderableWidget(replaceRenderable);
		else
			super.addWidget(replacement);
		children().remove(replacement);
		((List<GuiEventListener>)children()).add(childIndex, replacement);
		if(getFocused() == current)
			setFocused(replacement);
	}

	protected <T extends GuiEventListener & NarratableEntry> void replaceWidget(T current, T replacement) {
		replaceWidget(current, replacement, null);
	}

	protected <T extends GuiEventListener & Renderable & NarratableEntry> void replaceRenderableWidget(T current, T replacement) {
		replaceWidget(current, replacement, replacement);
	}

	public Screen getEscape() {
		return escape;
	}

	public Screen getParent() {
		return parent;
	}

	public void addScrollableLineList(ScrollableLineList scrollableLineList){
		scrollableLineLists.add(scrollableLineList);
		addRenderableWidget(scrollableLineList);
	}

}
