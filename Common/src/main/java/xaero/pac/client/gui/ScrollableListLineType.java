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

import net.minecraft.client.gui.narration.NarrationElementOutput;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

public class ScrollableListLineType<E, D> {

	private final ScrollableLineList.LineRenderer<D> renderer;
	private final BiFunction<E, Runnable, D> initialDataGetter;
	private final ScrollableLineList.WidgetInit<D> widgetInit;
	private final BiConsumer<D, NarrationElementOutput> narrationUpdater;
	
	private ScrollableListLineType(
			ScrollableLineList.LineRenderer<D> renderer,
			BiFunction<E, Runnable, D> initialDataGetter,
			ScrollableLineList.WidgetInit<D> widgetInit,
			BiConsumer<D, NarrationElementOutput> narrationUpdater
	) {
		this.renderer = renderer;
		this.initialDataGetter = initialDataGetter;
		this.widgetInit = widgetInit;
		this.narrationUpdater = narrationUpdater;
	}

	public ScrollableLineList.LineRenderer<D> getRenderer() {
		return renderer;
	}

	public BiFunction<E, Runnable, D> getInitialDataGetter() {
		return initialDataGetter;
	}

	public ScrollableLineList.WidgetInit<D> getWidgetInit() {
		return widgetInit;
	}

	public BiConsumer<D, NarrationElementOutput> getNarrationUpdater() {
		return narrationUpdater;
	}

	public static final class Builder<E, D> {
		
		private ScrollableLineList.LineRenderer<D> renderer;
		private BiFunction<E, Runnable, D> initialDataGetter;
		private ScrollableLineList.WidgetInit<D> widgetInit;
		private BiConsumer<D, NarrationElementOutput> narrationUpdater;

		private Builder(){}
	    
		public Builder<E, D> setDefault(){
			setRenderer(null);
			setInitialDataGetter(null);
			setWidgetInit(null);
			setNarrationUpdater(null);
			return this;
		}
		
		public Builder<E, D> setRenderer(ScrollableLineList.LineRenderer<D> renderer){
			this.renderer = renderer;
			return this;
		}

		public Builder<E, D> setInitialDataGetter(BiFunction<E, Runnable, D> initialDataGetter) {
			this.initialDataGetter = initialDataGetter;
			return this;
		}

		public Builder<E, D> setWidgetInit(ScrollableLineList.WidgetInit<D> widgetInit) {
			this.widgetInit = widgetInit;
			return this;
		}

		public Builder<E, D> setNarrationUpdater(BiConsumer<D, NarrationElementOutput> narrationUpdater) {
			this.narrationUpdater = narrationUpdater;
			return this;
		}

		public ScrollableListLineType<E, D> build(){
			if(renderer == null || initialDataGetter == null || narrationUpdater == null)
				throw new IllegalStateException();
			return new ScrollableListLineType<>(renderer, initialDataGetter, widgetInit, narrationUpdater);
		}
	    
		public static <E, D> Builder<E, D> begin(){
			return new Builder<E, D>().setDefault();
		}
	
	}
}
