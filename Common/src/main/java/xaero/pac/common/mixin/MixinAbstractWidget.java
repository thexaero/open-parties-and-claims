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

package xaero.pac.common.mixin;

import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import xaero.pac.client.core.accessor.IAbstractWidget;

@Mixin(AbstractWidget.class)
public class MixinAbstractWidget implements IAbstractWidget {

	private int xaero_OPAC_relativeX;
	private int xaero_OPAC_relativeY;

	@Override
	public int getXaero_OPAC_relativeX() {
		return xaero_OPAC_relativeX;
	}

	@Override
	public void setXaero_OPAC_relativeX(int xaero_OPAC_relativeX) {
		this.xaero_OPAC_relativeX = xaero_OPAC_relativeX;
	}

	@Override
	public int getXaero_OPAC_relativeY() {
		return xaero_OPAC_relativeY;
	}

	@Override
	public void setXaero_OPAC_relativeY(int xaero_OPAC_relativeY) {
		this.xaero_OPAC_relativeY = xaero_OPAC_relativeY;
	}

}
