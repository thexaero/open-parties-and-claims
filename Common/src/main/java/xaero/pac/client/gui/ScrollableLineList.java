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

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarrationSupplier;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenAxis;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import xaero.pac.client.core.accessor.IAbstractWidget;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.*;

public class ScrollableLineList extends AbstractContainerEventHandler implements Renderable, NarratableEntry {

	public static final int SCROLL_BAR_WIDTH = 10;
	private static final Component USAGE_NARRATION = Component.translatable("gui.xaero_pac_line_list_usage_narration");
	private final XPACScreen screen;
	private final Component title;
	private final IntFunction<Object> elementGetter;
	private final BiFunction<Integer, Object, ScrollableListLineType<?, ?>> elementTypeGetter;
	private final BiPredicate<Object, ScrollableListLineType<?, ?>> selectableFilter;
	private final IntSupplier lineCountGetter;
	private final List<Line<?, ?>> lines;
	private final Map<Object, Line<?, ?>> modifiedLines;
	private final int outlineColor;
	private final int backgroundColor;
	public int x;
	public int y;
	public int w;
	private Line<?, ?> focusedLine;
	private Line<?, ?> hoveredLine;
	private Line<?, ?> lineToNarrate;
	private boolean hovered;
	private final Map<Object, Line<?, ?>> selectedElements;
	private final int visibleNumberOfLines;
	private final int lineHeight;
	private final int totalHeight;
	private int scrollPos;
	private Integer scrollSliderGrabOffset;
	private final boolean autoSelect;
	private final int maxSelections;
	private final Consumer<ScrollableLineList> changeCallback;
	private final BiPredicate<Integer, Object> selectionCallback;
	private final boolean alwaysRenderScrollbar;
	private boolean scrolledToBottom;
	private int lastTotalLineCount;
	private boolean shouldRefreshOnRender;
	private boolean shouldRecreateLines;
	private boolean focused;

	private ScrollableLineList(
			XPACScreen screen,
			Component title,
			int x,
			int y,
			int w,
			IntFunction<Object> elementGetter,
			BiFunction<Integer, Object, ScrollableListLineType<?, ?>> elementTypeGetter,
			BiPredicate<Object, ScrollableListLineType<?, ?>> selectableFilter,
			IntSupplier lineCountGetter,
			List<Line<?, ?>> lines,
			Map<Object, Line<?, ?>> modifiedLines,
			int outlineColor,
			int backgroundColor,
			Map<Object, Line<?, ?>> selectedElements,
			int visibleNumberOfLines,
			int lineHeight,
			boolean autoSelect,
			int maxSelections,
			Consumer<ScrollableLineList> changeCallback,
			BiPredicate<Integer, Object> selectionCallback,
			boolean alwaysRenderScrollbar,
			boolean scrolledToBottom
	) {
		this.screen = screen;
		this.title = title;
		this.x = x;
		this.y = y;
		this.w = w;
		this.elementGetter = elementGetter;
		this.elementTypeGetter = elementTypeGetter;
		this.selectableFilter = selectableFilter;
		this.lineCountGetter = lineCountGetter;
		this.lines = lines;
		this.modifiedLines = modifiedLines;
		this.outlineColor = outlineColor;
		this.backgroundColor = backgroundColor;
		this.selectedElements = selectedElements;
		this.visibleNumberOfLines = visibleNumberOfLines;
		this.lineHeight = lineHeight;
		this.autoSelect = autoSelect;
		this.maxSelections = maxSelections;
		this.changeCallback = changeCallback;
		this.selectionCallback = selectionCallback;
		this.alwaysRenderScrollbar = alwaysRenderScrollbar;
		this.totalHeight = visibleNumberOfLines * lineHeight;
		this.scrolledToBottom = scrolledToBottom;
		createLines();
	}

	private void createLines(){
		shouldRecreateLines = false;
		hoveredLine = null;
		lineToNarrate = null;
		lines.clear();
		int totalLines = lineCountGetter.getAsInt();
		for (int i = 0; i < visibleNumberOfLines; i++) {
			int fullLineIndex = scrollPos + i;
			if(fullLineIndex >= totalLines)
				break;
			Object element = elementGetter.apply(fullLineIndex);
			Line<?, ?> line = modifiedLines.get(element);
			if(line == null)
				line = selectedElements.get(element);
			if(line == null && focusedLine != null && focusedLine.element == element)
				line = focusedLine;
			if(line == null) {
				ScrollableListLineType<?, ?> elementType = elementTypeGetter.apply(fullLineIndex, element);
				line = createLine(elementType, element);
			}
			line.fullIndex = fullLineIndex;
			line.visibleIndex = i;
			lines.add(line);
		}
	}

	@SuppressWarnings("unchecked")
	private <E, D> Line<E, D> createLine(ScrollableListLineType<E, D> elementType, Object element){
		return new Line<>(elementType, (E)element);
	}

	private void onLineModified(Line<?,?> line){
		modifiedLines.put(line.element, line);
		if(changeCallback != null)
			changeCallback.accept(this);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float delta) {
		hovered = isActive() && isMouseOver(mouseX, mouseY);
		if(!hovered)
			lineToNarrate = focusedLine;
		if(shouldRefreshOnRender) {
			shouldRecreateLines = true;
			shouldRefreshOnRender = false;
		}
		updateSliderGrabScrolling(mouseY);
		if(scrolledToBottom) {
			int maxScrollPos = getMaxScrollPos();
			if(scrollPos != maxScrollPos) {
				scrollPos = maxScrollPos;
				createLines();
			}
		}
		checkScrollBounds(true);
		if(shouldRecreateLines)
			createLines();
		int totalLines = lineCountGetter.getAsInt();
		boolean renderingScrollbar = alwaysRenderScrollbar || totalLines > visibleNumberOfLines;
		if(backgroundColor != 0)
			guiGraphics.fill(x + 1, y + 1, x + w, y + totalHeight - 1, backgroundColor);
		int effectiveWidth = w;
		if(renderingScrollbar)
			effectiveWidth += SCROLL_BAR_WIDTH;
		int effectiveOutlineColor = outlineColor;
		if(isFocused())
			effectiveOutlineColor = -1;
		if(effectiveOutlineColor != 0){
			int rightPos = x + effectiveWidth;
			guiGraphics.horizontalLine(x, rightPos - 1, y, effectiveOutlineColor);
			guiGraphics.horizontalLine(x, rightPos - 1, y + totalHeight - 1, effectiveOutlineColor);
			guiGraphics.verticalLine(x, y, y + totalHeight - 1, effectiveOutlineColor);
			guiGraphics.verticalLine(rightPos - 1, y, y + totalHeight - 1, effectiveOutlineColor);
		}
		for(int i = 0; i < lines.size(); i++){
			int lineY = y + i * lineHeight;
			Line<?, ?> line = lines.get(i);
			line.extractRenderState(guiGraphics, x, lineY, mouseX, mouseY, delta);
		}
		if(renderingScrollbar){
			guiGraphics.fill(x + w, y + 1, x + effectiveWidth - 1, y + totalHeight - 1, backgroundColor);
			boolean scrollSliderHovered = scrollSliderGrabOffset != null || isScrollSliderHovered(mouseX) && isMouseOver(mouseX, mouseY);
			int scrollSliderTopPos = getScrollSliderTop();
			int scrollSliderBottomPos = scrollSliderTopPos + getScrollSliderSize();
			int sliderColor = scrollSliderHovered ? 0xAAFFFFFF : 0x55FFFFFF;
			guiGraphics.fill(
					x + effectiveWidth - 4,
					y + 2 + scrollSliderTopPos,
					x + effectiveWidth - 2,
					y + 2 + scrollSliderBottomPos,
					sliderColor
			);
		}
	}

	private void updateSliderGrabScrolling(int mouseY) {
		if(scrollSliderGrabOffset == null)
			return;
		int targetSliderPos = (mouseY - scrollSliderGrabOffset) - y - 2;
		if(targetSliderPos < 0)
			targetSliderPos = 0;
		int scrollBarHeight = getScrollBarHeight();
		int sliderSize = getScrollSliderSize();
		int maxSliderPosition = scrollBarHeight - sliderSize;
		int maxScrollPos = getMaxScrollPos();
		int scrollPosBefore = scrollPos;
		scrollPos = (int) Math.min(maxScrollPos, Math.round((double) targetSliderPos / maxSliderPosition * maxScrollPos));
		if(scrollPosBefore != scrollPos)
			scrolledToBottom = scrollPos >= maxScrollPos;
		createLines();
	}

	private int getScrollBarHeight(){
		return totalHeight - 4;
	}

	private int getScrollSliderSize(){
		int scrollBarHeight = getScrollBarHeight();
		int totalScrollableRange = Math.max(lineCountGetter.getAsInt(), visibleNumberOfLines);
		return (int) Math.max(1, Math.ceil((double)visibleNumberOfLines * scrollBarHeight / totalScrollableRange));
	}

	private int getScrollSliderTop(){
		int maxScrollPos = getMaxScrollPos();
		int scrollBarHeight = getScrollBarHeight();
		int sliderSize = getScrollSliderSize();
		int maxSliderPosition = scrollBarHeight - sliderSize;
		return (int)Math.round((double)scrollPos * maxSliderPosition / maxScrollPos);
	}

	private int getMaxScrollPos(){
		int maxScrollPos = lineCountGetter.getAsInt() - visibleNumberOfLines;
		if(maxScrollPos <= 0)
			return 0;
		return maxScrollPos;
	}

	@Override
	public List<? extends GuiEventListener> children() {
		return lines;
	}

	@Override
	public void setFocused(@Nullable GuiEventListener line) {
		focusedLine = (Line<?, ?>) line;
		lineToNarrate = focusedLine;
		super.setFocused(line);
	}

	public boolean isFocused() {
		return focused;
	}

	@Override
	public void setFocused(boolean focused) {
		this.focused = focused;
	}

	@Override
	public NarrationPriority narrationPriority() {
		if(isFocused())
			return NarrationPriority.FOCUSED;
		if(hovered)
			return NarrationPriority.HOVERED;
		return NarrationPriority.NONE;
	}

	@Override
	public void updateNarration(NarrationElementOutput narrationElementOutput) {
		narrationElementOutput.add(NarratedElementType.POSITION, title);
		if(lineToNarrate != null && lines.contains(lineToNarrate)) {
			int lineNumber = scrollPos + lines.indexOf(lineToNarrate) + 1;
			narrationElementOutput.add(NarratedElementType.POSITION,
					Component.translatable("gui.xaero_pac_line_list_focus_narration", lineNumber, lineCountGetter.getAsInt()));
			lineToNarrate.updateNarration(narrationElementOutput.nest());
		}
		if(isFocused())
			narrationElementOutput.add(NarratedElementType.USAGE, USAGE_NARRATION);
	}

	private boolean isScrollSliderHovered(double mouseX){
		return mouseX >= x + w && mouseX < x + w + SCROLL_BAR_WIDTH;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mouseX = event.x();
		double mouseY = event.y();
		if(isMouseOver(mouseX, mouseY)) {
			int totalLines = lineCountGetter.getAsInt();
			boolean canScroll = totalLines > visibleNumberOfLines;
			if(canScroll && isScrollSliderHovered(mouseX)){
				int scrollSliderTop = getScrollSliderTop();
				int scrollSliderSize = getScrollSliderSize();
				int scrollSliderBottom = scrollSliderTop + scrollSliderSize;
				double mouseYWithinBar = mouseY - y - 2;
				if(mouseYWithinBar >= scrollSliderTop && mouseYWithinBar < scrollSliderBottom)
					scrollSliderGrabOffset = (int) mouseYWithinBar - scrollSliderTop;
				else
					scrollSliderGrabOffset = scrollSliderSize / 2;
				return true;
			}
		}
		return super.mouseClicked(new MouseButtonEvent(mouseX - x, mouseY - y, event.buttonInfo()), doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		double mouseX = event.x();
		double mouseY = event.y();
		scrollSliderGrabOffset = null;
		return super.mouseReleased(new MouseButtonEvent(mouseX - x, mouseY - y, event.buttonInfo()));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		double mouseX = event.x();
		double mouseY = event.y();
		return super.mouseDragged(new MouseButtonEvent(mouseX - x, mouseY - y, event.buttonInfo()), dragX, dragY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double hAmount, double amount) {
		if(super.mouseScrolled(mouseX - x, mouseY - y, hAmount, amount))
			return true;
		int intAmount = (int)amount;
		if(intAmount == 0)
			return true;
		scrollPos -= (int)amount;
		checkScrollBounds(false);
		int maxScroll = getMaxScrollPos();
		scrolledToBottom = scrollPos >= maxScroll;
		createLines();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int code = event.key();
		if(code == InputConstants.KEY_DOWN || code == InputConstants.KEY_UP){
			if(lines.isEmpty())
				return true;
			int currentFocusedLineIndex = focusedLine == null ? -1 : lines.indexOf(focusedLine);
			int direction = code == InputConstants.KEY_DOWN ? 1 : -1;
			int newFocusedLineIndex = currentFocusedLineIndex == -1 ? 0 : currentFocusedLineIndex + direction;
			if(newFocusedLineIndex < 0){
				scrollPos--;
				newFocusedLineIndex = 0;
				checkScrollBounds(false);
				int maxScroll = getMaxScrollPos();
				if(scrollPos < maxScroll)
					scrolledToBottom = false;
				createLines();
			} else if(newFocusedLineIndex >= lines.size()){
				scrollPos++;
				newFocusedLineIndex = lines.size() - 1;
				checkScrollBounds(false);
				int maxScroll = getMaxScrollPos();
				if(scrollPos >= maxScroll)
					scrolledToBottom = true;
				createLines();
			}
			Line<?, ?> lineToFocus = lines.get(newFocusedLineIndex);
			if(focusedLine != null && lineToFocus != focusedLine)
				focusedLine.unfocusWidgets();
			setFocused(lineToFocus);
			return true;
		}
		boolean result = super.keyPressed(event);
		if(!result && (code == InputConstants.KEY_SPACE || code == InputConstants.KEY_RETURN || code == InputConstants.KEY_NUMPADENTER)){
			if(focusedLine != null && selectableFilter.test(focusedLine.element, focusedLine.type))
				toggleSelection(focusedLine);
			return true;
		}
		return result;
	}

	private void toggleSelection(Line<?, ?> line){
		if(selectedElements.containsKey(line.element)) {
			selectedElements.remove(line.element);
			if(changeCallback != null)
				changeCallback.accept(this);
			return;
		}
		if(selectionCallback != null && !selectionCallback.test(line.fullIndex, line.data)) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			return;
		}
		if(maxSelections == 1)
			selectedElements.clear();
		if(selectedElements.size() >= maxSelections)
			return;
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
		selectedElements.put(line.element, line);
		if(changeCallback != null)
			changeCallback.accept(this);
	}

	private void checkScrollBounds(boolean shouldCreateLines){
		if(scrollPos < 0) {
			scrollPos = 0;
			if(shouldCreateLines)
				createLines();
			return;
		}
		int maxScroll = getMaxScrollPos();
		if (scrollPos > maxScroll){
			scrollPos = maxScroll;
			if(shouldCreateLines)
				createLines();
		}
	}

	@Override
	public boolean isMouseOver(double mouseX, double mouseY) {
		int effectiveWidth = w;
		boolean renderingScrollbar = alwaysRenderScrollbar || lineCountGetter.getAsInt() > visibleNumberOfLines;
		if(renderingScrollbar)
			effectiveWidth += SCROLL_BAR_WIDTH;
		return mouseX >= x && mouseX < x + effectiveWidth && mouseY >= y && mouseY < y + totalHeight;
	}

	public Set<Object> copySelectedElements(){
		return new HashSet<>(selectedElements.keySet());
	}

	public boolean hasSomethingSelected(){
		return !selectedElements.isEmpty();
	}

	public int getSelectionCount(){
		return selectedElements.size();
	}

	public void clearSelection(){
		selectedElements.clear();
	}

	public void refresh(){
		createLines();
	}

	public void refreshOnRender(){
		shouldRefreshOnRender = true;
	}

	public void setScrollPos(int scrollPos){
		this.scrollPos = scrollPos;
		scrolledToBottom = false;
		checkScrollBounds(false);
		createLines();
	}

	public int getScrollPos() {
		return scrollPos;
	}

	public int getTotalHeight() {
		return totalHeight;
	}

	public int getW() {
		return w;
	}

	public boolean isScrolledToBottom() {
		return scrolledToBottom;
	}

	@Nullable
	@Override
	public ComponentPath nextFocusPath(FocusNavigationEvent event) {
		if(!isFocused())
			return ComponentPath.leaf(this);
		if(event instanceof FocusNavigationEvent.TabNavigation)
			return null;
		return super.nextFocusPath(event);
	}

	@Nullable
	@Override
	public ComponentPath getCurrentFocusPath() {
		ComponentPath subPath = super.getCurrentFocusPath();
		if(subPath == null && isFocused())
			return ComponentPath.leaf(this);
		return subPath;
	}

	public static final class Builder {

		private XPACScreen screen;
		private Component title;
		private int x;
		private int y;
		private int w;
		private IntFunction<Object> elementGetter;
		private BiFunction<Integer, Object, ScrollableListLineType<?, ?>> elementTypeGetter;
		private BiPredicate<Object, ScrollableListLineType<?, ?>> selectableFilter;
		private IntSupplier lineCountGetter;
		private int visibleNumberOfLines;
		private int lineHeight;
		private int outlineColor;
		private int backgroundColor;
		private boolean autoSelect;
		private int maxSelections;
		private Consumer<ScrollableLineList> changeCallback;
		private BiPredicate<Integer, Object> selectionCallback;
		private boolean alwaysRenderScrollbar;
		private boolean scrolledToBottom;

		private Builder(){}

		public Builder setDefault(){
			setScreen(null);
			setTitle(null);
			setX(0);
			setY(0);
			setW(0);
			setElementGetter(null);
			setElementTypeGetter(null);
			setSelectableFilter((e, t) -> true);
			setLineCountGetter(null);
			setVisibleNumberOfLines(10);
			setLineHeight(15);
			setOutlineColor(0xFFA0A0A0);
			setBackgroundColor(0);
			setAutoSelect(false);
			setMaxSelections(1);
			setChangeCallback(null);
			setSelectionCallback(null);
			setAlwaysRenderScrollbar(false);
			setScrolledToBottom(false);
			return this;
		}

		public Builder setScreen(XPACScreen screen) {
			this.screen = screen;
			return this;
		}

		public Builder setTitle(Component title) {
			this.title = title;
			return this;
		}

		public Builder setX(int x) {
			this.x = x;
			return this;
		}

		public Builder setY(int y) {
			this.y = y;
			return this;
		}

		public Builder setW(int w) {
			this.w = w;
			return this;
		}

		public Builder setElementGetter(IntFunction<Object> elementGetter){
			this.elementGetter = elementGetter;
			return this;
		}

		public Builder setElementTypeGetter(BiFunction<Integer, Object, ScrollableListLineType<?, ?>> elementTypeGetter) {
			this.elementTypeGetter = elementTypeGetter;
			return this;
		}

		public Builder setLineCountGetter(IntSupplier lineCountGetter) {
			this.lineCountGetter = lineCountGetter;
			return this;
		}

		public Builder setVisibleNumberOfLines(int visibleNumberOfLines) {
			this.visibleNumberOfLines = visibleNumberOfLines;
			return this;
		}

		public Builder setLineHeight(int lineHeight) {
			this.lineHeight = lineHeight;
			return this;
		}

		public Builder setOutlineColor(int outlineColor) {
			this.outlineColor = outlineColor;
			return this;
		}

		public Builder setBackgroundColor(int backgroundColor) {
			this.backgroundColor = backgroundColor;
			return this;
		}

		public Builder setSelectableFilter(BiPredicate<Object, ScrollableListLineType<?, ?>> selectableFilter) {
			this.selectableFilter = selectableFilter;
			return this;
		}

		public Builder setAutoSelect(boolean autoSelect) {
			this.autoSelect = autoSelect;
			return this;
		}

		public Builder setMaxSelections(int maxSelections) {
			this.maxSelections = maxSelections;
			return this;
		}

		public Builder setChangeCallback(Consumer<ScrollableLineList> changeCallback) {
			this.changeCallback = changeCallback;
			return this;
		}

		public Builder setSelectionCallback(BiPredicate<Integer, Object> selectionCallback) {
			this.selectionCallback = selectionCallback;
			return this;
		}

		public Builder setAlwaysRenderScrollbar(boolean alwaysRenderScrollbar) {
			this.alwaysRenderScrollbar = alwaysRenderScrollbar;
			return this;
		}

		public Builder setScrolledToBottom(boolean scrolledToBottom) {
			this.scrolledToBottom = scrolledToBottom;
			return this;
		}

		public ScrollableLineList build(){
			if(screen == null || title == null || elementGetter == null || elementTypeGetter == null ||
					selectableFilter == null || lineCountGetter == null || w == 0)
				throw new IllegalStateException();
			return new ScrollableLineList(
					screen, title, x, y,
					w, elementGetter, elementTypeGetter,
					selectableFilter, lineCountGetter,
					new ArrayList<>(), new HashMap<>(), outlineColor,
					backgroundColor, new HashMap<>(),
					visibleNumberOfLines, lineHeight, autoSelect, maxSelections,
					changeCallback, selectionCallback, alwaysRenderScrollbar,
					scrolledToBottom
			);
		}

		public static Builder begin(){
			return new Builder().setDefault();
		}

	}

	public class Line<E, D> extends AbstractContainerEventHandler implements NarrationSupplier {

		private int fullIndex;
		private int visibleIndex;
		private final ScrollableListLineType<E, D> type;
		private final E element;
		private final D data;
		private final List<AbstractWidget> widgets;
		private boolean focused;
		private List<FormattedCharSequence> nonWidgetTooltip;

		public Line(ScrollableListLineType<E, D> type, E element) {
			this.type = type;
			this.element = element;
			this.widgets = new ArrayList<>();
			this.data = element == null ? null : type.getInitialDataGetter().apply(element, () -> onLineModified(this));
			if(element == null)
				return;
			ScrollableLineList.WidgetInit<D> widgetInit = type.getWidgetInit();
			if(widgetInit != null) {
				widgetInit.init(data, w, lineHeight, widgets, screen);
				for (AbstractWidget widget : widgets) {
					((IAbstractWidget)widget).setXaero_OPAC_relativeX(widget.getX());
					((IAbstractWidget)widget).setXaero_OPAC_relativeY(widget.getY());
				}
			}
		}

		@Override
		public void setFocused(boolean focused) {
			this.focused = focused;
		}

		@Override
		public boolean isFocused() {
			return focused;
		}

		public void extractRenderState(GuiGraphicsExtractor guiGraphics, int x, int y, int mouseX, int mouseY, float delta) {
			int relativeMouseX = mouseX - x;
			int relativeMouseY = mouseY - y;
			boolean hovered = isMouseOver(relativeMouseX, mouseY - ScrollableLineList.this.y);
			if(hovered && hoveredLine != this) {
				hoveredLine = this;
				lineToNarrate = this;
			}
			boolean selected = selectedElements.containsKey(element);
			guiGraphics.pose().pushMatrix();
			guiGraphics.pose().translate(x, y);
			int effectiveRight = w;
			if(alwaysRenderScrollbar || lineCountGetter.getAsInt() > lines.size())
				effectiveRight += SCROLL_BAR_WIDTH;
			if(focusedLine == this){
				int focusColor = outlineColor;
				if(ScrollableLineList.this.isFocused())
					focusColor = -1;
				guiGraphics.horizontalLine(1, effectiveRight - 2, 0, focusColor);
				guiGraphics.horizontalLine(1, effectiveRight - 2, lineHeight - 1, focusColor);
			}
			if(hovered || focusedLine == this)
				guiGraphics.fill(1, 1, effectiveRight - 1, lineHeight - 1, 0x11FFFFFF);
			boolean canSelectMore = maxSelections <= 1 || selectedElements.size() < maxSelections;
			nonWidgetTooltip = null;
			type.getRenderer().render(
					guiGraphics, data, w, lineHeight, relativeMouseX, relativeMouseY,
					delta, selected, canSelectMore,
					tt -> nonWidgetTooltip = tt
			);
			guiGraphics.pose().popMatrix();
			for (AbstractWidget widget : widgets) {
				IAbstractWidget widgetAccessor = (IAbstractWidget) widget;
				widget.setX(widgetAccessor.getXaero_OPAC_relativeX() + x);
				widget.setY(widgetAccessor.getXaero_OPAC_relativeY() + y);
				widget.extractRenderState(guiGraphics, mouseX, mouseY, delta);
			}
			if(nonWidgetTooltip != null)//prioritizing widget tooltips
				guiGraphics.setTooltipForNextFrame(screen.getFont(), nonWidgetTooltip, OPACTooltipPositioner.INSTANCE, mouseX, mouseY, false);
		}

		@Override
		public void updateNarration(NarrationElementOutput narrationElementOutput) {
			if(element == null)
				return;
			type.getNarrationUpdater().accept(data, narrationElementOutput);
			GuiEventListener focused = getFocused();
			if(focused != null && widgets.contains(focused)) {
				int widgetNumber = widgets.indexOf(focused) + 1;
				narrationElementOutput.add(
						NarratedElementType.POSITION,
						Component.translatable("gui.xaero_pac_line_list_widget_focus_narration", widgetNumber, widgets.size())
				);
				AbstractWidget focusedWidget = (AbstractWidget) focused;
				focusedWidget.updateNarration(narrationElementOutput.nest());
			}
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return widgets;
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			double mouseX = event.x();
			double mouseY = event.y();
			int lineY = visibleIndex * lineHeight;
			double relativeMouseY = mouseY - lineY;
			if(!super.mouseClicked(new MouseButtonEvent(mouseX, relativeMouseY, event.buttonInfo()), doubleClick)){
				if(isMouseOver(mouseX, mouseY)) {
					ScrollableLineList.this.setFocused(ScrollableLineList.this.getFocused() == this ? null : this);
					if(autoSelect)
						toggleSelection(this);
					return true;
				}
				return false;
			}
			return true;
		}

		@Override
		public boolean mouseReleased(MouseButtonEvent event) {
			double mouseX = event.x();
			double mouseY = event.y();
			int lineY = visibleIndex * lineHeight;
			double relativeMouseY = mouseY - lineY;
			return super.mouseReleased(new MouseButtonEvent(mouseX, relativeMouseY, event.buttonInfo()));
		}

		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
			double mouseX = event.x();
			double mouseY = event.y();
			int lineY = visibleIndex * lineHeight;
			double relativeMouseY = mouseY - lineY;
			return super.mouseDragged(new MouseButtonEvent(mouseX, relativeMouseY, event.buttonInfo()), dragX, dragY);
		}

		@Override
		public boolean mouseScrolled(double mouseX, double mouseY, double hAmount, double amount) {
			int lineY = visibleIndex * lineHeight;
			double relativeMouseY = mouseY - lineY;
			return super.mouseScrolled(mouseX, relativeMouseY, hAmount, amount);
		}

		@Override
		public boolean isMouseOver(double mouseX, double mouseY) {
			int lineY = lineHeight * visibleIndex;
			return mouseX >= 0 && mouseX < w && mouseY >= lineY && mouseY < lineY + lineHeight;
		}

		public void unfocusWidgets(){
			setFocused(null);
		}

		@Nullable
		@Override
		public ComponentPath nextFocusPath(FocusNavigationEvent event) {
			if(!isFocused())
				return ComponentPath.leaf(this);
			ComponentPath subPath = super.nextFocusPath(event);
			if(subPath == null && event instanceof FocusNavigationEvent.ArrowNavigation arrowNavigation &&
					arrowNavigation.direction().getAxis() == ScreenAxis.HORIZONTAL)
				return ComponentPath.leaf(this);
			return subPath;
		}

	}

	public interface LineRenderer<D> {

		void render(
				GuiGraphicsExtractor guiGraphics,
				D data,
				int w, int h,
				int mouseX, int mouseY,
				float delta,
				boolean selected, boolean canSelectMore,
				Consumer<List<FormattedCharSequence>> tooltipConsumer
		);

	}

	public interface WidgetInit<D> {

		void init(D data, int w, int h, List<AbstractWidget> widgets, XPACScreen screen);

	}

}
