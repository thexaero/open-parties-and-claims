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

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.resources.ResourceLocation;

public class TexturedButton extends Button {
	
	protected int textureX;
	protected int textureY;
	protected int textureW;
	protected int textureH;
	protected ResourceLocation texture;
	private Component tooltipText;

	public TexturedButton(int x, int y, int w, int h, int textureX, int textureY, int textureW, int textureH, ResourceLocation texture, Button.OnPress onPress) {
		this(x, y, w, h, textureX, textureY, textureW, textureH, texture, onPress, NO_TOOLTIP);
	}

	public TexturedButton(int x, int y, int w, int h, int textureX, int textureY, int textureW, int textureH, ResourceLocation texture, Button.OnPress onPress, OnTooltip onTooltip) {
		super(x, y, w, h, new TextComponent(""), onPress, onTooltip);
		this.textureX = textureX;
		this.textureY = textureY;
		this.textureW = textureW;
		this.textureH = textureH;
		this.texture = texture;
	}
	
	@Override
	public Component getMessage() {
		if(tooltipText != null)
			return tooltipText;
		return super.getMessage();
	}
	
	@Override
	public void renderButton(PoseStack matrixStack, int mouseX, int mouseY, float delta) {
		onTooltip.narrateTooltip(tt -> tooltipText = tt);
		RenderSystem.setShaderTexture(0, texture);
		int iconX = x + width / 2 - textureW / 2;
		int iconY = y + height / 2 - textureH / 2;
		if(active) {
			if(isHovered) {
				iconY -= 1;
				RenderSystem.setShaderColor(0.9f, 0.9f, 0.9f, 1f);
			} else
				RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		} else
			RenderSystem.setShaderColor(0.25f, 0.25f, 0.25f, 1f);
		if(isFocused())
			fill(matrixStack, iconX, iconY, iconX + textureW, iconY + textureH, 0x55FFFFFF);
		blit(matrixStack, iconX, iconY, textureX, textureY, textureW, textureH);
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		if (this.isHoveredOrFocused())
			this.renderToolTip(matrixStack, mouseX, mouseY);
	}

}
