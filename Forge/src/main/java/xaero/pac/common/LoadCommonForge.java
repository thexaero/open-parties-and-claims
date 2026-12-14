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

package xaero.pac.common;

import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;
import xaero.pac.OpenPartiesAndClaimsForge;
import xaero.pac.common.event.CommonEventsForge;

import java.lang.invoke.MethodHandles;

public abstract class LoadCommonForge<L extends LoadCommon> {
	
	protected final OpenPartiesAndClaimsForge modMain;
	protected final FMLJavaModLoadingContext context;
	protected final L loader;

	public LoadCommonForge(OpenPartiesAndClaimsForge modMain, FMLJavaModLoadingContext context, L loader) {
		this.modMain = modMain;
		this.context = context;
		this.loader = loader;
		CommonEventsForge commonEventsForge = new CommonEventsForge(modMain);
		modMain.setCommonEventsForge(commonEventsForge);
	}

	public void loadCommon(final FMLCommonSetupEvent event) {
		loader.loadCommon();

		context.registerExtensionPoint(IExtensionPoint.DisplayTest.class,
				() -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY,
						(remoteVersion, isFromServer) -> isFromServer));
		BusGroup.DEFAULT.register(MethodHandles.lookup(), modMain.getCommonEvents());
	}

	public void onRegisterEvent(RegisterEvent event){
	}

	public void registerEvents(){
		FMLCommonSetupEvent.getBus(context.getModBusGroup()).addListener(this::loadCommon);
		RegisterEvent.getBus(context.getModBusGroup()).addListener(this::onRegisterEvent);
	}

}
