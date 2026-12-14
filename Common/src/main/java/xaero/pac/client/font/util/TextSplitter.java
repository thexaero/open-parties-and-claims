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

package xaero.pac.client.font.util;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.FormattedText.StyledContentConsumer;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class TextSplitter {

	public static int splitTextIntoLines(
			List<Component> dest,
			int minWidth,
			int widthLimit,
			FormattedText formattedText,
			StringBuilder plainTextBuilder,
			Font font,
			boolean splitWordsIfNecessary,
			String indent
	) {
		return splitTextIntoLines(
				dest, minWidth, widthLimit, formattedText,
				plainTextBuilder, 0, font, splitWordsIfNecessary,
				indent
		);
	}
	
	public static int splitTextIntoLines(
			List<Component> dest,
			int minWidth,
			int widthLimit,
			FormattedText formattedText,
			StringBuilder plainTextBuilder,
			int maxLines,
			Font font,
			boolean splitWordsIfNecessary,
			String indent
	) {
		SplitProgress progress = new SplitProgress();
		int spaceWidth = font.width(" ");
		progress.resultWidth = minWidth;
		int indentWidth = indent == null ? 0 : font.width(indent);
		StyledContentConsumer<Object> consumer = (style, text) -> {
			if(maxLines > 0 && dest.size() == maxLines)
				return Optional.empty();
			boolean isEnd = style == null;
			if(!isEnd && plainTextBuilder != null)
				plainTextBuilder.append(text);
			boolean endsWithSpace = text.endsWith(" ");
			if(endsWithSpace)
				text = text + ".";//adding a dot so that the spaces at the end are not ignored
			String[] parts = text.split(" ");
			for(int i = 0; i < parts.length; i++) {
				boolean canAddMultiword = isEnd || i < parts.length - 1;
				String part = isEnd || endsWithSpace && i == parts.length - 1 ? "" : parts[i];
				if(indent != null && !progress.firstLine && progress.firstWord && !progress.indented)
					progress.buildIndent(indent, indentWidth);
				int partWidth = font.width(part);
				int wordWidthSoFar = partWidth + progress.multiwordWidth;
				int wordTakesWidth = wordWidthSoFar + (!progress.firstWord ? spaceWidth : 0);
				progress.resultWidth = Math.max(progress.resultWidth, Math.min(widthLimit, progress.lineWidth + wordTakesWidth));
				if(!isEnd && progress.lineWidth + wordTakesWidth > progress.resultWidth) {
					if(splitWordsIfNecessary){
						int wordWidthOnNextLine = wordWidthSoFar;
						if(indent != null && !progress.indented)
							wordWidthOnNextLine += indentWidth;
						if(wordWidthOnNextLine > progress.resultWidth) {//won't fit on the next line either
							int fittingWordWidth = progress.resultWidth - progress.lineWidth - (progress.firstWord ? 0 : spaceWidth);
							int fittingWordPartWidth = fittingWordWidth - progress.multiwordWidth;
							int fittingWordPartLength = FontUtils.limitWordLengthByWidth(part, style, font, fittingWordPartWidth);
							if (fittingWordPartLength > 0) {//at least 1 character still fits into the line
								String fittingPart = part.substring(0, fittingWordPartLength);
								int actualFittingPartWidth = font.width(fittingPart);
								progress.confirmWord(fittingPart, style, actualFittingPartWidth);
								parts[i] = part.substring(fittingWordPartLength);//will look at the rest of it again
								i--;
								continue;
							} else
								canAddMultiword = true;
						} else
							canAddMultiword = true;
					} else if(progress.firstWord)
						progress.resultWidth = progress.lineWidth + wordTakesWidth;
				}
				if(!canAddMultiword) {
					progress.buildMultiword(part, partWidth, style);
					continue;
				}
				
				boolean isNewLine = progress.multiword == null && part.equals("\n");
				if(!isNewLine && progress.lineWidth + wordTakesWidth <= progress.resultWidth) {
					progress.confirmWord(part, style, wordTakesWidth);
				} else {
					progress.confirmComponent();
					dest.add(progress.line);
					progress.nextLine();
					if (!isNewLine)
						i--;
				}
			}
			return Optional.empty();
		};
		formattedText.visitUnbounded(consumer, Style.EMPTY.withColor(ChatFormatting.WHITE));

		if(maxLines > 0 && dest.size() == maxLines)
			return progress.resultWidth;
		
		if(progress.multiword != null)
			consumer.accept(null, "end"/*so that the split isn't empty*/);
		else if(progress.stringBuilder.length() > 0)
			progress.confirmComponent();
		if(progress.line != null)
			dest.add(progress.line);
		if(progress.resultWidth > minWidth)
			progress.resultWidth--;//text width is always 1 pixel too long because of the shadow
		return progress.resultWidth;
	}
	
	public static class SplitProgress {
		boolean firstLine = true;
		int multiwordWidth;
		List<MutableComponent> multiword = null;//effectively a "word" that can consist of multiple styles
		boolean firstWord = true;
		Component line = null;
		StringBuilder stringBuilder = new StringBuilder();
		int lineWidth;
		Style lastStyle;
		int resultWidth;
		boolean indented;
		
		public void buildMultiword(String wordPart, int width, Style style) {
			MutableComponent wordPartComponent = Component.literal(wordPart).withStyle(style);
			if(multiword == null)
				multiword = new ArrayList<MutableComponent>();
			multiword.add(wordPartComponent);
			multiwordWidth += width;
		}

		public void buildIndent(String indent, int width){
			indented = true;
			if(multiword == null) {
				buildMultiword(indent, width, Style.EMPTY);
				return;
			}
			multiword.add(0, Component.literal(indent));
			multiwordWidth += width;
		}
		
		private void confirmWordPart(String part, Style style) {
			if(lastStyle != null && !Objects.equals(style, lastStyle))
				confirmComponent();
			stringBuilder.append(part);
			lastStyle = style;
		}
		
		public void confirmWord(String lastPart, Style lastPartStyle, int width) {
			if(!firstWord)
				stringBuilder.append(" ");
			if(multiword != null) {
				for (Component component : multiword) {
					String text = ((PlainTextContents)component.getContents()).text();
					Style style = component.getStyle();
					confirmWordPart(text, style);
				}
				multiword = null;
				multiwordWidth = 0;
			}
			confirmWordPart(lastPart, lastPartStyle);
			lineWidth += width;
			firstWord = false;
			indented = false;
		}
		
		public void confirmComponent() {
			Component comp = Component.literal(stringBuilder.toString()).withStyle(lastStyle == null ? Style.EMPTY : lastStyle);
			if(line != null) {
				if(stringBuilder.length() > 0)
					line.getSiblings().add(comp);
			} else
				line = comp;
			stringBuilder.delete(0, stringBuilder.length());
		}
		
		public void nextLine() {
			firstWord = true;
			line = null;
			lastStyle = null;
			lineWidth = 0;
			firstLine = false;
		}
	}
	
}
