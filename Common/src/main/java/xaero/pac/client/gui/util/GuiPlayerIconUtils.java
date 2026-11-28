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

package xaero.pac.client.gui.util;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;

public class GuiPlayerIconUtils {

	public static boolean isPlayerUpsideDown(Player player) {
		Component playerCustomName = player.getCustomName();
		return playerCustomName != null && isUpsideDownName(playerCustomName.getString());
	}

	protected static boolean isUpsideDownName(String playerName) {
		return "Dinnerbone".equals(playerName) || "Grumm".equals(playerName);
	}

	public static void renderIcon(GuiGraphics guiGraphics, int x, int y, Player player, ResourceLocation skinTextureLocation) {
		boolean upsideDown = player != null && isPlayerUpsideDown(player);

		int textureY = 8 + (upsideDown ? 8 : 0);
		int textureH = 8 * (upsideDown ? -1 : 1);

		guiGraphics.blit(RenderPipelines.GUI_TEXTURED, skinTextureLocation, x, y, 8, textureY, 8, 8, 8, textureH, 64, 64);
		if (player != null && player.isModelPartShown(PlayerModelPart.HAT))
			guiGraphics.blit(RenderPipelines.GUI_TEXTURED, skinTextureLocation, x, y, 40, textureY, 8, 8, 8, textureH, 64, 64);
	}

}
