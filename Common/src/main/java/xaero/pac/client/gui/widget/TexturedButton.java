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

package xaero.pac.client.gui.widget;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public class TexturedButton extends Button {
	
	protected int textureX;
	protected int textureY;
	protected int textureW;
	protected int textureH;
	protected final int factorW;
	protected final int factorH;
	protected ResourceLocation texture;

	public TexturedButton(int x, int y, int w, int h, int textureX, int textureY, int textureW, int textureH, ResourceLocation texture, Button.OnPress onPress, int factorW, int factorH) {
		super(x, y, w, h, Component.literal(""), onPress, DEFAULT_NARRATION);
		this.textureX = textureX;
		this.textureY = textureY;
		this.textureW = textureW;
		this.textureH = textureH;
		this.texture = texture;
		this.factorW = factorW;
		this.factorH = factorH;
	}

	public TexturedButton(int x, int y, int w, int h, int textureX, int textureY, int textureW, int textureH, ResourceLocation texture, Button.OnPress onPress) {
		this(x, y, w, h, textureX, textureY, textureW, textureH, texture, onPress, 256, 256);
	}
	
	@Override
	public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		int iconX = getX() + width / 2 - textureW / 2;
		int iconY = getY() + height / 2 - textureH / 2;
		int color = 0xFF404040;
		if(active) {
			if(isHovered) {
				iconY -= 1;
				color = 0xFFE6E6E6;
			} else
				color = 0xFFFFFFFF;
		}
		if(isFocused())
			guiGraphics.fill(iconX, iconY, iconX + textureW, iconY + textureH, 0x55FFFFFF);
		guiGraphics.blit(RenderPipelines.GUI_TEXTURED, texture, iconX, iconY, textureX, textureY, textureW, textureH, factorW, factorH, color);
	}

	@Override
	public void updateWidgetNarration(NarrationElementOutput output) {
	}

}
