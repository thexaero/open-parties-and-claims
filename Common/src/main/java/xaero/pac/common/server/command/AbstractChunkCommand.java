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

package xaero.pac.common.server.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.neoforged.neoforge.common.ModConfigSpec;
import xaero.pac.common.server.command.requirement.api.RequirementTestResult;
import xaero.pac.common.server.command.util.CommandUtils;

import java.util.function.Function;
import java.util.function.Predicate;

public abstract class AbstractChunkCommand {

	private final String featureLiteral;
	private final boolean apply;
	private final boolean canBeImpersonated;
	private final String prefix;
	private final String applyLiteral;
	private final String unapplyLiteral;
	private final String subArgumentLiteral;
	private final String subArgumentName;
	private final boolean areaSelection;
	private final boolean withConfirmation;

	protected AbstractChunkCommand(
			String featureLiteral,
			boolean apply,
			boolean canBeImpersonated,
			String prefix,
			String applyLiteral,
			String unapplyLiteral,
			String subArgumentLiteral,
			String subArgumentName,
			boolean areaSelection,
			boolean withConfirmation
	) {
		this.featureLiteral = featureLiteral;
		this.apply = apply;
		this.canBeImpersonated = canBeImpersonated;
		this.prefix = prefix;
		this.applyLiteral = applyLiteral;
		this.unapplyLiteral = unapplyLiteral;
		this.subArgumentLiteral = subArgumentLiteral;
		this.subArgumentName = subArgumentName;
		this.areaSelection = areaSelection;
		this.withConfirmation = withConfirmation;
	}

	public void register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment) {
		Function<CommandSourceStack, RequirementTestResult> requirement = getRequirement();
		@SuppressWarnings("unchecked")
		Predicate<CommandSourceStack> vanillaRequirement = (Predicate<CommandSourceStack>)(Object)getVanillaRequirement();
		registerCommands(false, false, requirement, vanillaRequirement, dispatcher, environment);
		if(subArgumentLiteral != null)
			registerCommands(false, true, requirement, vanillaRequirement, dispatcher, environment);
		if(canBeImpersonated) {
			registerCommands(true, false, requirement, vanillaRequirement, dispatcher, environment);
			if(subArgumentLiteral != null)
				registerCommands(true, true, requirement, vanillaRequirement, dispatcher, environment);
		}
	}

	private void registerCommands(boolean another, boolean subArgument, Function<CommandSourceStack, RequirementTestResult> requirement, Predicate<CommandSourceStack> vanillaRequirement, CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection environment){
		if(another){
			Function<CommandSourceStack, RequirementTestResult> baseRequirement = requirement;
			Function<CommandSourceStack, RequirementTestResult> impersonationRequirement = getImpersonationRequirement();
			requirement = source -> {
				RequirementTestResult result = baseRequirement.apply(source);
				if(result.passed())
					return impersonationRequirement.apply(source);
				return result;
			};
		}
		Function<CommandSourceStack, RequirementTestResult> requirementWithoutFeatureConfigOption = requirement;
		ModConfigSpec.BooleanValue featureConfigOption = getFeatureConfigOption();
		requirement = source -> {
			RequirementTestResult result = requirementWithoutFeatureConfigOption.apply(source);
			if(result.passed() && !featureConfigOption.getAsBoolean())
				return getFeatureConfigOptionDisabledResult();
			return result;
		};
		String actionLiteral = apply ? applyLiteral : unapplyLiteral;

		Command<CommandSourceStack> defaultExecutor = createChunkCommand(
				apply, another,
				false, false, requirement
		);
		registerCommand(dispatcher, actionLiteral, null, defaultExecutor, vanillaRequirement, another, subArgument);
		if(withConfirmation){
			ArgumentBuilder<CommandSourceStack, ?> mainPart = Commands.literal("confirm")
					.executes(createChunkCommand(
							apply, another,
							false, true, requirement
					));
			registerCommand(dispatcher, actionLiteral, mainPart, null, vanillaRequirement, another, subArgument);
		}

		ArgumentBuilder<CommandSourceStack, ?> mainPart = Commands.argument(areaSelection ? "to-block-pos" : "block-pos", ColumnPosArgument.columnPos())
				.executes(createChunkCommand(
						apply, another,
						false, false, requirement
				));
		if(withConfirmation){
			mainPart.then(Commands.literal("confirm")
					.executes(createChunkCommand(
							apply, another,
							false, true, requirement
					)));
		}
		if(areaSelection)
			mainPart = Commands.argument("from-block-pos", ColumnPosArgument.columnPos()).then(mainPart);
		registerCommand(dispatcher, actionLiteral, mainPart, null, vanillaRequirement, another, subArgument);

		mainPart = Commands.literal("anyway").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.executes(createChunkCommand(
						apply, another,
						true, true, requirement
				));
		registerCommand(dispatcher, actionLiteral, mainPart, null, vanillaRequirement, another, subArgument);

		mainPart = Commands.argument(areaSelection ? "to-block-pos" : "block-pos", ColumnPosArgument.columnPos())
				.then(Commands.literal("anyway").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.executes(createChunkCommand(
						apply, another,
						true, true, requirement
				))
		);
		if(areaSelection)
			mainPart = Commands.argument("from-block-pos", ColumnPosArgument.columnPos()).then(mainPart);
		registerCommand(dispatcher, actionLiteral, mainPart, null, vanillaRequirement, another, subArgument);

		ArgumentBuilder<CommandSourceStack, ?> blockPosPart = Commands.argument(areaSelection ? "to-block-pos" : "block-pos", ColumnPosArgument.columnPos())
				.executes(createChunkCommand(
						apply, another,
						false, false, requirement
				));
		if(withConfirmation){
			blockPosPart.then(Commands.literal("confirm")
					.executes(createChunkCommand(
							apply, another,
							false, true, requirement
					)));
		}
		if(areaSelection)
			blockPosPart = Commands.argument("from-block-pos", ColumnPosArgument.columnPos()).then(blockPosPart);
		mainPart = Commands.literal("in")
				.then(Commands.argument("dimension", DimensionArgument.dimension())
				.then(blockPosPart)
		);
		registerCommand(dispatcher, actionLiteral, mainPart, null, vanillaRequirement, another, subArgument);

		blockPosPart = Commands.argument(areaSelection ? "to-block-pos" : "block-pos", ColumnPosArgument.columnPos())
				.then(Commands.literal("anyway").requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.executes(createChunkCommand(
						apply, another,
						true, true, requirement
				)));
		if(areaSelection)
			blockPosPart = Commands.argument("from-block-pos", ColumnPosArgument.columnPos()).then(blockPosPart);
		mainPart = Commands.literal("in")
				.then(Commands.argument("dimension", DimensionArgument.dimension())
				.then(blockPosPart)
		);
		registerCommand(dispatcher, actionLiteral, mainPart, null, vanillaRequirement, another, subArgument);
	}

	private void registerCommand(
			CommandDispatcher<CommandSourceStack> dispatcher,
			String actionLiteral,
			ArgumentBuilder<CommandSourceStack, ?> mainPart,
			Command<CommandSourceStack> directExecutor,
			Predicate<CommandSourceStack> vanillaRequirement,
			boolean another,
			boolean subArgument
	){
		ArgumentBuilder<CommandSourceStack, ?> command = Commands.literal(actionLiteral).requires(vanillaRequirement);//the post-prefix command should also have the requirement because another command might allow the prefix
		ArgumentBuilder<CommandSourceStack, ?> mainPartParent = command;
		ArgumentBuilder<CommandSourceStack, ?> playerArgument = null;

		if(another)
			mainPartParent = playerArgument = Commands.argument("player", StringArgument.word())
					.suggests(CommandUtils.getPlayerNameSuggestionProvider());
		if(subArgument) {
			RequiredArgumentBuilder<CommandSourceStack, ?> subArgumentNode = Commands.argument(subArgumentName, StringArgument.word());
			SuggestionProvider<CommandSourceStack> subArgumentSuggestions = getSubArgumentSuggestions(another);
			if(subArgumentSuggestions != null)
				subArgumentNode.suggests(subArgumentSuggestions);
			mainPartParent = subArgumentNode;
		}

		if(mainPart != null)
			mainPartParent.then(mainPart);
		else if(directExecutor != null)
			mainPartParent.executes(directExecutor);

		ArgumentBuilder<CommandSourceStack, ?> withPlayerAndSubArgumentsBuilder = mainPartParent;
		if(subArgument) {
			withPlayerAndSubArgumentsBuilder = Commands.literal(subArgumentLiteral).then(withPlayerAndSubArgumentsBuilder);
			if(another)
				withPlayerAndSubArgumentsBuilder = playerArgument.then(withPlayerAndSubArgumentsBuilder);
		}
		if(another)
			withPlayerAndSubArgumentsBuilder = Commands.literal("as")
					.then(withPlayerAndSubArgumentsBuilder);

		if(withPlayerAndSubArgumentsBuilder != command)
			command = command.then(withPlayerAndSubArgumentsBuilder);
		ArgumentBuilder<CommandSourceStack, ?> prefixedCommand = prefix == null ? command :
				Commands.literal(prefix).then(command);
		LiteralArgumentBuilder<CommandSourceStack> fullCommand = Commands.literal(featureLiteral)
				.then(prefixedCommand.requires(vanillaRequirement));
		dispatcher.register(fullCommand);
	}

	protected abstract ModConfigSpec.BooleanValue getFeatureConfigOption();
	protected abstract RequirementTestResult getFeatureConfigOptionDisabledResult();
	protected abstract Function<CommandSourceStack, RequirementTestResult> getImpersonationRequirement();
	protected abstract PermissionProviderCheck<PermissionSetSupplier> getVanillaRequirement();
	protected abstract Function<CommandSourceStack, RequirementTestResult> getRequirement();
	protected SuggestionProvider<CommandSourceStack> getSubArgumentSuggestions(boolean another){
		return null;
	}
	protected abstract Command<CommandSourceStack> createChunkCommand(
			boolean shouldApply,
			boolean another,
			boolean opForce,
			boolean confirmed,
			Function<CommandSourceStack, RequirementTestResult> requirement
	);

}
