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

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import xaero.pac.client.gui.util.GuiConstants;

public class ScrollableListCommonLineTypes {

	public static final ScrollableListLineType<Component, Component> LEFT_TEXT = ScrollableListLineType.Builder
			.<Component, Component>begin()
			.setInitialDataGetter((c, m) -> c)
			.setNarrationUpdater((c, n) -> n.add(NarratedElementType.POSITION, c))
			.setRenderer((ps, c, w, h, mx, my, d, selected, canSelectMore, tc) -> {
				if(c == null)
					return;
				Component componentToRender = c;
				if(selected){
					componentToRender = new TextComponent("");
					componentToRender.getSiblings().add(GuiConstants.CHECK_SYMBOL);
					componentToRender.getSiblings().add(new TextComponent(" "));
					componentToRender.getSiblings().add(c);
				}
				int color = -1;
				if(!selected && !canSelectMore)
					color = 0xFF777777;
				GuiComponent.drawString(ps, Minecraft.getInstance().font, componentToRender, 5, (h - 7) / 2, color);
			})
			.build();

	public static final ScrollableListLineType<Component, Component> CENTERED_TEXT = ScrollableListLineType.Builder
			.<Component, Component>begin()
			.setInitialDataGetter((c, m) -> c)
			.setNarrationUpdater((c, n) -> n.add(NarratedElementType.POSITION, c))
			.setRenderer((ps, c, w, h, mx, my, d, selected, canSelectMore, tc) -> {
				if(c == null)
					return;
				Component componentToRender = c;
				if(selected){
					componentToRender = new TextComponent("");
					componentToRender.getSiblings().add(GuiConstants.CHECK_SYMBOL);
					componentToRender.getSiblings().add(new TextComponent(" "));
					componentToRender.getSiblings().add(c);
				}
				int color = -1;
				if(!selected && !canSelectMore)
					color = 0xFF777777;
				GuiComponent.drawCenteredString(ps, Minecraft.getInstance().font, componentToRender, w / 2, (h - 7) / 2, color);
			})
			.build();

	public static final ScrollableListLineType<Component, Component> RIGHT_TEXT = ScrollableListLineType.Builder
			.<Component, Component>begin()
			.setInitialDataGetter((c, m) -> c)
			.setNarrationUpdater((c, n) -> n.add(NarratedElementType.POSITION, c))
			.setRenderer((ps, c, w, h, mx, my, d, selected, canSelectMore, tc) -> {
				if(c == null)
					return;
				Component componentToRender = c;
				if(selected){
					componentToRender = new TextComponent("");
					componentToRender.getSiblings().add(GuiConstants.CHECK_SYMBOL);
					componentToRender.getSiblings().add(new TextComponent(" "));
					componentToRender.getSiblings().add(c);
				}
				int color = -1;
				if(!selected && !canSelectMore)
					color = 0xFF777777;
				GuiComponent.drawString(ps, Minecraft.getInstance().font, componentToRender, w - 5 - Minecraft.getInstance().font.width(componentToRender), (h - 7) / 2, color);
			})
			.build();

	public static final ScrollableListLineType<ScrollableListActionOption, ScrollableListActionOption> ACTION_OPTION = ScrollableListLineType.Builder
			.<ScrollableListActionOption, ScrollableListActionOption>begin()
			.setInitialDataGetter((o, m) -> o)
			.setNarrationUpdater((o, n) -> n.add(NarratedElementType.POSITION, o.getLabel()))
			.setRenderer((ps, o, w, h, mx, my, d, selected, canSelectMore, tc) ->
				LEFT_TEXT.getRenderer().render(ps, o.getLabel(), w, h, mx, my, d, selected, canSelectMore, tc)
			)
			.build();

}
