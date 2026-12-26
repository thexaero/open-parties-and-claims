/*
 * Open Parties and Claims - adds chunk claims and player parties to Minecraft
 * Copyright (C) 2024-2026, Xaero <xaero1996@gmail.com> and contributors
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

package xaero.pac.common.server.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import xaero.pac.common.server.command.requirement.api.RequirementTestResult;

import java.util.function.Function;

public class CommandRequirementHelper {

	public static Function<CommandSourceStack, RequirementTestResult> onServerThread(Function<CommandSourceStack, RequirementTestResult> requirement){
		return c -> {
			MinecraftServer server = c.getServer();
			if(server == null)
				return RequirementTestResult.NOT_ON_SERVER;
			if(server.isSameThread())
				return requirement.apply(c);
			if(!server.scheduleExecutables())//for example, after the server is stopped
				return RequirementTestResult.NOT_ON_SERVER;
			return server.submit(() -> requirement.apply(c)).join();
		};
	}

}
