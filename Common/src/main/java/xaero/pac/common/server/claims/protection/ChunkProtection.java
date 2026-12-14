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

package xaero.pac.common.server.claims.protection;

import com.google.common.collect.Iterators;
import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.function.TriFunction;
import xaero.pac.common.claims.player.IPlayerChunkClaim;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;
import xaero.pac.common.claims.player.mode.api.ClaimingModes;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.server.IServerData;
import xaero.pac.common.server.claims.IServerClaimsManager;
import xaero.pac.common.server.claims.player.IServerPlayerClaimInfo;
import xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI;
import xaero.pac.common.server.claims.protection.group.ChunkProtectionExceptionGroup;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverride;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverrideType;
import xaero.pac.common.server.config.ServerConfig;
import xaero.pac.common.server.core.ServerCore;
import xaero.pac.common.server.parties.party.IServerParty;
import xaero.pac.common.server.parties.system.IPlayerPartySystemManager;
import xaero.pac.common.server.player.config.IPlayerConfig;
import xaero.pac.common.server.player.config.IPlayerConfigManager;
import xaero.pac.common.server.player.config.api.PlayerConfigType;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigOptionSpecAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;
import xaero.pac.common.server.player.config.group.IPlayerConfigGroup;
import xaero.pac.common.server.player.config.util.ServerPlayerConfigUtils;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.data.api.ServerPlayerDataAPI;
import xaero.pac.common.server.player.util.ServerPlayerUtils;
import xaero.pac.common.server.world.ServerLevelHelper;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

import static xaero.pac.common.player.config.PlayerConfigConstants.*;

public class ChunkProtection
<
	CM extends IServerClaimsManager<?, ?, ?>
> implements IChunkProtectionAPI {

	public static final UUID CREATE_DEPLOYER_UUID = UUID.fromString("9e2faded-cafe-4ec2-c314-dad129ae971d");
	public static final UUID CREATE_PLOUGH_UUID = UUID.fromString("9e2faded-eeee-4ec2-c314-dad129ae971d");
	public static final String CREATE_DEPLOYER_CLASS_NAME = "com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer";
	public static final String TAG_PREFIX = "#";
	public static final String BREAK_PREFIX = "break$";
	public static final String HAND_PREFIX = "hand$";
	public static final String ANYTHING_PREFIX = "anything$";
	public static final String INTERACT_PREFIX = "interact$";
	public static final String FULL_PREFIX = "full$";
	private Class<?> createDeployerClass;
	private final TriFunction<IPlayerConfig, Entity, Entity, IPlayerConfigOptionSpecAPI<String>> usedDroppedItemExceptionOptionGetter = this::getUsedDroppedItemProtectionOption;
	private final TriFunction<IPlayerConfig, Entity, Entity, IPlayerConfigOptionSpecAPI<String>> usedExperienceOrbExceptionOptionGetter = (c, e, a) -> PlayerConfigOptions.CLAIM_EXCEPTION_XP_PICKUP;

	private final Component MAIN_HAND = Component.translatable("gui.xaero_claims_protection_main_hand");
	private final Component OFF_HAND = Component.translatable("gui.xaero_claims_protection_off_hand");
	private final Component BLOCK_TRY_EMPTY_MAIN = Component.translatable("gui.xaero_claims_protection_interact_block_try_empty", MAIN_HAND).withStyle(s -> s.withColor(ChatFormatting.RED));
	private final Component ENTITY_TRY_EMPTY_MAIN = Component.translatable("gui.xaero_claims_protection_interact_entity_try_empty", MAIN_HAND).withStyle(s -> s.withColor(ChatFormatting.RED));

	private final Component BLOCK_TRY_EMPTY_OFF = Component.translatable("gui.xaero_claims_protection_interact_block_try_empty", OFF_HAND).withStyle(s -> s.withColor(ChatFormatting.RED));
	private final Component ENTITY_TRY_EMPTY_OFF = Component.translatable("gui.xaero_claims_protection_interact_entity_try_empty", OFF_HAND).withStyle(s -> s.withColor(ChatFormatting.RED));

	private final Component CANT_CHORUS = Component.translatable("gui.xaero_claims_protection_chorus").withStyle(s -> s.withColor(ChatFormatting.RED));

	private final Component CANT_USE_SUPER_GLUE = Component.translatable("gui.xaero_claims_protection_create_cant_use_glue").withStyle(s -> s.withColor(ChatFormatting.RED));
	private final Component CANT_REMOVE_SUPER_GLUE = Component.translatable("gui.xaero_claims_protection_create_cant_remove_glue").withStyle(s -> s.withColor(ChatFormatting.RED));

	private final ChunkProtectionEntityHelper entityHelper;
	private IServerData<CM,?> serverData;
	private final CM claimsManager;
	private final IPlayerPartySystemManager playerPartySystemManager;
	private final ChunkProtectionExceptionSet<EntityType<?>> friendlyEntityList;
	private final ChunkProtectionExceptionSet<EntityType<?>> hostileEntityList;
	private final ChunkProtectionExceptionSet<Block> forcedInteractionExceptionBlocks;
	private final ChunkProtectionExceptionSet<Block> forcedBreakExceptionBlocks;
	private final ChunkProtectionExceptionSet<Block> requiresEmptyHandBlocks;
	private final ChunkProtectionExceptionSet<Block> forcedAllowAnyItemBlocks;
	private final ChunkProtectionExceptionSet<EntityType<?>> forcedInteractionExceptionEntities;
	private final ChunkProtectionExceptionSet<EntityType<?>> forcedKillExceptionEntities;
	private final ChunkProtectionExceptionSet<EntityType<?>> requiresEmptyHandEntities;
	private final ChunkProtectionExceptionSet<EntityType<?>> forcedAllowAnyItemEntities;
	private final ChunkProtectionExceptionSet<EntityType<?>> forcedEntityClaimBarrierList;
	private final ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToBreakBlocks;
	private final ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToInteractWithBlocks;
	private final ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToKillEntities;
	private final ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToInteractWithEntities;
	private final ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToKillPlayers;
	private final ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToInteractWithPlayers;
	private final ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToGriefDroppedItems;
	private final ChunkProtectionExceptionSet<EntityType<?>> nonBlockGriefingMobs;
	private final ChunkProtectionExceptionSet<EntityType<?>> entityGriefingMobs;
	private final ChunkProtectionExceptionSet<EntityType<?>> playerGriefingMobs;
	private final ChunkProtectionExceptionSet<EntityType<?>> droppedItemGriefingMobs;
	private final Set<String> staticFakePlayerUsernames;
	private final Set<UUID> staticFakePlayerIds;
	private final Set<Class<?>> staticFakePlayerClassExceptions;
	private final ChunkProtectionExceptionSet<Item> additionalBannedItems;
	private final ChunkProtectionExceptionSet<Item> itemUseProtectionExceptions;
	private final ChunkProtectionExceptionSet<Item> completelyDisabledItems;
	private final ChunkProtectionExceptionSet<Block> completelyDisabledBlocks;
	private final ChunkProtectionExceptionSet<EntityType<?>> completelyDisabledEntities;
	private final Map<String, ChunkProtectionExceptionGroup<Block>> blockExceptionGroups;
	private final Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityExceptionGroups;
	private final Map<String, ChunkProtectionExceptionGroup<Item>> itemExceptionGroups;
	private final Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityBarrierGroups;
	private final Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> blockAccessEntityGroups;
	private final Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityAccessEntityGroups;
	private final Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> playerAccessEntityGroups;
	private final Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> droppedItemAccessEntityGroups;
	private final BlockPos.MutableBlockPos reusableBlockPos;
	private final Function<Identifier, String> id2String = Util.memoize(Identifier::toString);//reduces object creation, mostly for wilderness protection

	private boolean ignoreChunkEnter = false;
	private final Map<Entity, Set<ChunkPos>> cantPickupItemsInTickCache;
	private final Map<Entity, Set<ChunkPos>> cantPickupXPInTickCache;
	private final Set<UUID> fullPasses;
	private boolean fullPassesPaused;
	
	private ChunkProtection(CM claimsManager,
	                        IPlayerPartySystemManager playerPartySystemManager,
	                        ChunkProtectionEntityHelper entityHelper,
	                        ChunkProtectionExceptionSet<EntityType<?>> friendlyEntityList,
	                        ChunkProtectionExceptionSet<EntityType<?>> hostileEntityList,
	                        ChunkProtectionExceptionSet<Block> forcedInteractionExceptionBlocks,
	                        ChunkProtectionExceptionSet<Block> forcedBreakExceptionBlocks,
	                        ChunkProtectionExceptionSet<Block> requiresEmptyHandBlocks,
	                        ChunkProtectionExceptionSet<Block> forcedAllowAnyItemBlocks,
	                        ChunkProtectionExceptionSet<Block> completelyDisabledBlocks,
	                        ChunkProtectionExceptionSet<EntityType<?>> forcedInteractionExceptionEntities,
	                        ChunkProtectionExceptionSet<EntityType<?>> forcedKillExceptionEntities,
	                        ChunkProtectionExceptionSet<EntityType<?>> requiresEmptyHandEntities,
	                        ChunkProtectionExceptionSet<EntityType<?>> forcedAllowAnyItemEntities,
	                        ChunkProtectionExceptionSet<EntityType<?>> forcedEntityClaimBarrierList,
	                        ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToBreakBlocks,
	                        ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToInteractWithBlocks,
	                        ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToKillEntities,
	                        ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToInteractWithEntities,
	                        ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToKillPlayers,
	                        ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToInteractWithPlayers,
	                        ChunkProtectionExceptionSet<EntityType<?>> entitiesAllowedToGriefDroppedItems,
	                        ChunkProtectionExceptionSet<EntityType<?>> nonBlockGriefingMobs,
	                        ChunkProtectionExceptionSet<EntityType<?>> entityGriefingMobs,
	                        ChunkProtectionExceptionSet<EntityType<?>> playerGriefingMobs,
	                        ChunkProtectionExceptionSet<EntityType<?>> droppedItemGriefingMobs,
	                        Set<String> staticFakePlayerUsernames,
	                        Set<UUID> staticFakePlayerIds,
	                        Set<Class<?>> staticFakePlayerClassExceptions,
	                        ChunkProtectionExceptionSet<Item> additionalBannedItems,
	                        ChunkProtectionExceptionSet<Item> completelyBannedItems,
	                        ChunkProtectionExceptionSet<Item> itemUseProtectionExceptions,
	                        ChunkProtectionExceptionSet<EntityType<?>> completelyDisabledEntities,
	                        Map<String, ChunkProtectionExceptionGroup<Block>> blockExceptionGroups,
	                        Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityExceptionGroups,
	                        Map<String, ChunkProtectionExceptionGroup<Item>> itemExceptionGroups,
	                        Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityBarrierGroups,
	                        Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> blockAccessEntityGroups,
	                        Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityAccessEntityGroups,
							Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> playerAccessEntityGroups,
	                        Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> droppedItemAccessEntityGroups,
	                        Map<Entity, Set<ChunkPos>> cantPickItemsCache,
	                        Map<Entity, Set<ChunkPos>> cantPickupXPInTickCache,
	                        Set<UUID> fullPasses,
							BlockPos.MutableBlockPos reusableBlockPos) {
		this.claimsManager = claimsManager;
		this.playerPartySystemManager = playerPartySystemManager;
		this.entityHelper = entityHelper;
		this.friendlyEntityList = friendlyEntityList;
		this.hostileEntityList = hostileEntityList;
		this.forcedInteractionExceptionBlocks = forcedInteractionExceptionBlocks;
		this.forcedBreakExceptionBlocks = forcedBreakExceptionBlocks;
		this.requiresEmptyHandBlocks = requiresEmptyHandBlocks;
		this.forcedAllowAnyItemBlocks = forcedAllowAnyItemBlocks;
		this.completelyDisabledBlocks = completelyDisabledBlocks;
		this.forcedInteractionExceptionEntities = forcedInteractionExceptionEntities;
		this.forcedKillExceptionEntities = forcedKillExceptionEntities;
		this.requiresEmptyHandEntities = requiresEmptyHandEntities;
		this.forcedAllowAnyItemEntities = forcedAllowAnyItemEntities;
		this.forcedEntityClaimBarrierList = forcedEntityClaimBarrierList;
		this.entitiesAllowedToBreakBlocks = entitiesAllowedToBreakBlocks;
		this.entitiesAllowedToInteractWithBlocks = entitiesAllowedToInteractWithBlocks;
		this.entitiesAllowedToKillEntities = entitiesAllowedToKillEntities;
		this.entitiesAllowedToInteractWithEntities = entitiesAllowedToInteractWithEntities;
		this.entitiesAllowedToKillPlayers = entitiesAllowedToKillPlayers;
		this.entitiesAllowedToInteractWithPlayers = entitiesAllowedToInteractWithPlayers;
		this.entitiesAllowedToGriefDroppedItems = entitiesAllowedToGriefDroppedItems;
		this.nonBlockGriefingMobs = nonBlockGriefingMobs;
		this.entityGriefingMobs = entityGriefingMobs;
		this.playerGriefingMobs = playerGriefingMobs;
		this.droppedItemGriefingMobs = droppedItemGriefingMobs;
		this.staticFakePlayerUsernames = staticFakePlayerUsernames;
		this.staticFakePlayerIds = staticFakePlayerIds;
		this.staticFakePlayerClassExceptions = staticFakePlayerClassExceptions;
		this.additionalBannedItems = additionalBannedItems;
		this.completelyDisabledItems = completelyBannedItems;
		this.itemUseProtectionExceptions = itemUseProtectionExceptions;
		this.completelyDisabledEntities = completelyDisabledEntities;
		this.blockExceptionGroups = blockExceptionGroups;
		this.entityExceptionGroups = entityExceptionGroups;
		this.itemExceptionGroups = itemExceptionGroups;
		this.entityBarrierGroups = entityBarrierGroups;
		this.blockAccessEntityGroups = blockAccessEntityGroups;
		this.entityAccessEntityGroups = entityAccessEntityGroups;
		this.playerAccessEntityGroups = playerAccessEntityGroups;
		this.droppedItemAccessEntityGroups = droppedItemAccessEntityGroups;
		this.reusableBlockPos = reusableBlockPos;
		this.cantPickupItemsInTickCache = cantPickItemsCache;
		this.cantPickupXPInTickCache = cantPickupXPInTickCache;
		this.fullPasses = fullPasses;
		try {
			createDeployerClass = Class.forName(CREATE_DEPLOYER_CLASS_NAME);
		} catch (ClassNotFoundException e) {
			createDeployerClass = null;
		}
	}

	public void setServerData(IServerData<CM, ?> serverData) {
		this.serverData = serverData;
	}

	public void giveFullPass(@Nonnull UUID entityId){
		fullPasses.add(entityId);
	}

	public void removeFullPass(@Nonnull UUID entityId){
		fullPasses.remove(entityId);
	}

	private boolean hasActiveFullPass(Entity entity){
		if(fullPassesPaused)
			return false;
		if(entity instanceof Player){
			if(
				(
					CREATE_DEPLOYER_UUID.equals(entity.getUUID()) || entity.getClass() == createDeployerClass ||
					CREATE_PLOUGH_UUID.equals(entity.getUUID())
				) && !isStaticFakePlayerExceptionClass(entity)
			)
				return true;
		}
		return fullPasses.contains(entity.getUUID());
	}

	private boolean isStaticFakePlayerExceptionClass(Entity entity){
		for (Class<?> fakePlayerExceptionClass : staticFakePlayerClassExceptions)
			if (fakePlayerExceptionClass.isAssignableFrom(entity.getClass()))
				return true;
		return false;
	}

	private InteractionTargetResult entityAccessCheck(IPlayerConfigManager playerConfigs, IPlayerConfig claimConfig, Entity e, Entity from, Entity accessor, UUID accessorId, boolean attack, boolean emptyHand, boolean exceptions) {
		InteractionTargetResult result = entityAccessCheck(claimConfig, e, from, accessor, accessorId, attack, emptyHand, exceptions);
		if(result != InteractionTargetResult.PROTECT && e != accessor && e instanceof Player && accessor instanceof Player) {
			Identifier dim = accessor.level().dimension().identifier();
			InteractionTargetResult resultTheOtherWay = entityAccessCheck(getClaimConfig(playerConfigs, claimsManager.get(dim, accessor.chunkPosition()), dim), accessor, accessor == from ? e : from, e, null, attack, emptyHand, exceptions);
			if(resultTheOtherWay != InteractionTargetResult.ALLOW)
				return resultTheOtherWay;//returning the strongest protection out of the 2, so ALLOW can only happen when both are ALLOW
		}
		return result;
	}

	private InteractionTargetResult entityAccessCheck(IPlayerConfig claimConfig, Entity e, Entity from, Entity accessor, UUID accessorId, boolean attack, boolean emptyHand, boolean exceptions) {
		boolean targetIsPlayer = e instanceof Player;
		boolean accessorIsPlayer = accessor instanceof Player;
		if((!targetIsPlayer || !accessorIsPlayer || !attack) && hasChunkAccess(claimConfig, accessor, accessorId, e.level().dimension(), e.chunkPosition().x(), e.chunkPosition().z()))
			return InteractionTargetResult.ALLOW;
		boolean isProtectable = !exceptions || targetIsPlayer || isProtectable(e);
		if(isProtectable){
			if(!targetIsPlayer && accessor instanceof Raider raider && raider.canJoinRaid() &&
					!claimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_RAIDS))//based on the accessor on purpose;
				return InteractionTargetResult.PROTECT;
		} else if(attack || emptyHand)
			return InteractionTargetResult.ALLOW;
		boolean optionProtects;
		if(targetIsPlayer){
			IPlayerConfigOptionSpecAPI<Boolean> option = getUsedPlayerExceptionOption(claimConfig, from, accessor);
			optionProtects = !claimConfig.getEffective(option);
		} else {
			IPlayerConfigOptionSpecAPI<String> option = getUsedEntityExceptionOption(claimConfig, from, accessor);
			optionProtects = !checkPlayerGroupExceptionOption(option, claimConfig, accessor, accessorId);
		}
		if(!optionProtects && (attack || emptyHand || checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_USE, claimConfig, accessor, accessorId)))
			return InteractionTargetResult.ALLOW;
		if(!exceptions)
			return optionProtects ? InteractionTargetResult.PROTECT : InteractionTargetResult.PASS;
		EntityType<?> entityType = e.getType();
		if(attack && forcedKillExceptionEntities.contains(entityType))
			return InteractionTargetResult.ALLOW;
		if(!attack && forcedAllowAnyItemEntities.contains(entityType))
			return InteractionTargetResult.ALLOW;
		boolean groupsAllowPass = false;
		for (ChunkProtectionExceptionGroup<EntityType<?>> group : entityExceptionGroups.values()) {
			if ((group.getType() == ChunkProtectionExceptionType.BREAK) != attack)
				continue;
			if(!emptyHand && group.getType() == ChunkProtectionExceptionType.EMPTY_HAND_INTERACTION)
				continue;
			if(!isProtectable && group.getType() != ChunkProtectionExceptionType.ANY_ITEM_INTERACTION)//only ALLOW groups matter if the entity isn't protectable
				continue;
			if (group.contains(entityType) && checkPlayerGroupExceptionOption(group.getPlayerConfigOption(), claimConfig, accessor, accessorId)) {
				if (attack || emptyHand || group.getType() == ChunkProtectionExceptionType.ANY_ITEM_INTERACTION)
					return InteractionTargetResult.ALLOW;
				groupsAllowPass = true;
			}
		}
		if(groupsAllowPass || !optionProtects || !isProtectable)
			return InteractionTargetResult.PASS;
		if (entityHelper.isOwned(e, accessorId))
			return InteractionTargetResult.PASS;
		if(!attack && forcedInteractionExceptionEntities.contains(entityType) && (emptyHand || !requiresEmptyHandEntities.contains(entityType)))
			return InteractionTargetResult.PASS;
		return InteractionTargetResult.PROTECT;
	}

	private IPlayerConfigOptionSpecAPI<Boolean> getUsedPlayerExceptionOption(IPlayerConfig claimConfig, Entity entity, Entity accessor){
		Entity usedOptionBase = !(entity instanceof Player) && claimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_PLAYERS_REDIRECT) ? accessor : entity;
		if(usedOptionBase == null)
			return getToughestExceptionOption(claimConfig, PlayerConfigOptions.CLAIM_EXCEPTION_PLAYERS_BY_PLAYERS, PlayerConfigOptions.CLAIM_EXCEPTION_PLAYERS_BY_MOBS, PlayerConfigOptions.CLAIM_EXCEPTION_PLAYERS_BY_OTHER);
		return usedOptionBase instanceof Player ?
				PlayerConfigOptions.CLAIM_EXCEPTION_PLAYERS_BY_PLAYERS :
				usedOptionBase instanceof LivingEntity ?
				PlayerConfigOptions.CLAIM_EXCEPTION_PLAYERS_BY_MOBS :
				PlayerConfigOptions.CLAIM_EXCEPTION_PLAYERS_BY_OTHER;
	}

	private IPlayerConfigOptionSpecAPI<String> getUsedEntityExceptionOption(IPlayerConfig claimConfig, Entity entity, Entity accessor){
		Entity usedOptionBase = !(entity instanceof Player) && claimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_REDIRECT) ? accessor : entity;
		if(usedOptionBase == null)
			return getToughestPlayerGroupExceptionOption(claimConfig, PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_PLAYERS, PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_MOBS, PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_OTHER);
		return usedOptionBase instanceof Player ?
				PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_PLAYERS :
				usedOptionBase instanceof LivingEntity ?
				PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_MOBS :
				PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_OTHER;
	}

	private IPlayerConfigOptionSpecAPI<String> getUsedBlockExceptionOption(IPlayerConfig claimConfig, Entity entity, Entity accessor){
		Entity usedOptionBase = !(entity instanceof Player) && claimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_REDIRECT) ? accessor : entity;
		if(usedOptionBase == null)
			return getToughestPlayerGroupExceptionOption(claimConfig, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_PLAYERS, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_MOBS, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_OTHER);
		return usedOptionBase instanceof Player ?
				PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_PLAYERS :
				usedOptionBase instanceof LivingEntity ?
				PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_MOBS :
				PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_OTHER;
	}

	private boolean checkProtectionLeveledOption(IPlayerConfigOptionSpecAPI<Integer> option, IPlayerConfig claimConfig, Entity accessor, UUID accessorId){
		//nobody -> everyone -> not party -> not allies
		int optionValue = claimConfig.getEffective(option);
		if(optionValue <= 0)
			return false;
		if(optionValue == 1)
			return true;
		int exceptionLevel = getExceptionAccessLevel(claimConfig, accessor, accessorId);
		return exceptionLevel >= optionValue;
	}

	private boolean checkExceptionLeveledOption(IPlayerConfigOptionSpecAPI<Integer> option, IPlayerConfig claimConfig, Entity accessor, UUID accessorId){
		//nobody -> party -> allies -> everyone
		int optionValue = claimConfig.getEffective(option);
		if(optionValue >= 3)
			return true;
		if(optionValue == 0)
			return false;
		int exceptionLevel = getExceptionAccessLevel(claimConfig, accessor, accessorId);
		return exceptionLevel <= optionValue;
	}

	private boolean checkPlayerGroupExceptionOption(
			IPlayerConfigOptionSpecAPI<String> option,
			IPlayerConfig claimConfig,
			Entity accessor,
			UUID accessorId
	){
		return checkPlayerGroupExceptionOption(claimConfig.getEffective(option), option, claimConfig, accessor, accessorId);
	}

	private boolean checkPlayerGroupExceptionOption(
			String groupId,
			IPlayerConfigOptionSpecAPI<String> option,
			IPlayerConfig claimConfig,
			Entity accessor,
			UUID accessorId
	){
		if(EVERYONE_EXCEPTION_ID.equals(groupId))
			return true;
		if(NO_EXCEPTION_ID.equals(groupId))
			return false;
		ServerPlayer accessorPlayer = accessor instanceof ServerPlayer player ? player : null;
		if(accessorPlayer != null){
			ServerPlayerData playerData = (ServerPlayerData) ServerPlayerData.from(accessorPlayer);
			if(playerData.isClaimsNonallyMode())
				return false;
			if(shouldBlockClaimAccessForGoingOverLimit(claimConfig.getPlayerId(), accessorPlayer))
				return false;
			//not calling ensureImpersonationPermission here because having it in hasChunkAccess should be enough
			UUID impersonatedId = playerData.getClaimsImpersonationInfo().getPlayerId();
			if(impersonatedId != null){
				accessorId = impersonatedId;
				accessor = serverData.getServer().getPlayerList().getPlayer(accessorId);
				accessorPlayer = (ServerPlayer) accessor;
			}
		}
		if(accessorId == null){
			if(accessorPlayer == null)
				return false;
			accessorId = accessorPlayer.getUUID();
		}
		if(accessorId.equals(claimConfig.getPlayerId()))
			return true;//owner
		//when the claim owner has a group with the same id as one in the default config, then the claim
		//owner's group is treated as an extension to the default one, unless the exception option
		//is defaulted
		IPlayerConfig defaultConfig = serverData.getPlayerConfigManager().getDefaultConfig();
		IPlayerConfigGroup defaultConfigGroup = defaultConfig.getPlayerGroups().get(groupId);
		if(defaultConfigGroup != null && defaultConfigGroup.isInGroup(claimConfig, accessorPlayer, accessorId))
			return true;
		boolean isDefaulted = claimConfig.isOptionDefaulted(option);
		if(isDefaulted)
			return false;
		IPlayerConfigGroup group = claimConfig.getMain().getPlayerGroups().get(groupId);
		if(group == null)
			return false;
		//if the default group includes other default groups that the claim owner extends, then only this
		//check takes that into account
		return group.isInGroup(claimConfig, accessorPlayer, accessorId);
	}

	@Override
	public boolean checkPlayerGroupExceptionOption(
			IPlayerConfigOptionSpecAPI<String> option,
			IPlayerConfigAPI claimConfig,
			Entity accessor
	){
		return checkPlayerGroupExceptionOption(option, (IPlayerConfig)claimConfig, accessor, null);
	}

	@Override
	public boolean checkPlayerGroupExceptionOption(
			@Nonnull IPlayerConfigOptionSpecAPI<String> option,
			@Nonnull IPlayerConfigAPI claimConfig,
			@Nonnull UUID accessorId
	){
		return checkPlayerGroupExceptionOption(option, (IPlayerConfig)claimConfig, null, accessorId);
	}
	
	private boolean isIncludedByProtectedEntityLists(Entity e) {
		if(entityHelper.isHostile(e))
			return ServerConfig.CONFIG.hostileChunkProtectedEntityListType.get() == ServerConfig.ConfigListType.ALL_BUT && !hostileEntityList.contains(e.getType()) ||
					ServerConfig.CONFIG.hostileChunkProtectedEntityListType.get() == ServerConfig.ConfigListType.ONLY && hostileEntityList.contains(e.getType());
		return ServerConfig.CONFIG.friendlyChunkProtectedEntityListType.get() == ServerConfig.ConfigListType.ALL_BUT && !friendlyEntityList.contains(e.getType()) ||
				ServerConfig.CONFIG.friendlyChunkProtectedEntityListType.get() == ServerConfig.ConfigListType.ONLY && friendlyEntityList.contains(e.getType());
	}
	
	private boolean isProtectable(Entity e) {
		return !(e instanceof Player) && isIncludedByProtectedEntityLists(e);
	}

	private boolean canGrief(Entity e, IPlayerConfig config, Entity accessor, UUID accessorId, boolean blocks, boolean entities, boolean players, boolean items){
		if(e == null)
			return false;
		IPlayerConfigOptionSpecAPI<String> option;
		if(blocks && !isAllowedToGrief(e, accessor, accessorId, config, true, entitiesAllowedToBreakBlocks, null, blockAccessEntityGroups)) {
			option = getUsedBlockExceptionOption(config, e, accessor);
			if(!checkPlayerGroupExceptionOption(option, config, accessor, accessorId))
				return false;
		}
		if(entities && !isAllowedToGrief(e, accessor, accessorId, config, true, entitiesAllowedToKillEntities, null, entityAccessEntityGroups)) {
			option = getUsedEntityExceptionOption(config, e, accessor);
			if(!checkPlayerGroupExceptionOption(option, config, accessor, accessorId))
				return false;
		}
		if(players && !isAllowedToGrief(e, accessor, accessorId, config, true, entitiesAllowedToKillPlayers, null, playerAccessEntityGroups)) {
			IPlayerConfigOptionSpecAPI<Boolean> playerOption = getUsedPlayerExceptionOption(config, e, accessor);
			if(!config.getEffective(playerOption))
				return false;
		}
		if(items && !isAllowedToGrief(e, accessor, accessorId, config, true, entitiesAllowedToGriefDroppedItems, null, droppedItemAccessEntityGroups)) {
			option = getUsedDroppedItemProtectionOption(config, e, accessor);
			if(!checkPlayerGroupExceptionOption(option, config, accessor, accessorId))
				return false;
		}
		return true;
	}

	private boolean isAllowedToGrief(Entity e, Entity accessor, UUID accessorId, IPlayerConfig config, boolean breaking, ChunkProtectionExceptionSet<EntityType<?>> breakingForcedSet, ChunkProtectionExceptionSet<EntityType<?>> interactForcedSet, Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> groups){
		if(e == null)
			return false;
		EntityType<?> entityType = e.getType();
		if(breaking && breakingForcedSet.contains(entityType))
			return true;
		if(!breaking && interactForcedSet.contains(entityType))
			return true;
		for(ChunkProtectionExceptionGroup<EntityType<?>> group : groups.values()){
			if(group.getType() != ChunkProtectionExceptionType.FULL &&
					breaking != (group.getType() == ChunkProtectionExceptionType.BREAK))
				continue;
			if(group.contains(entityType) && checkPlayerGroupExceptionOption(group.getPlayerConfigOption(), config, accessor, accessorId))
				return true;
		}
		return false;
	}

	public boolean hasChunkAccess(IPlayerConfigAPI claimConfig, Entity accessor, UUID accessorId, ResourceKey<Level> dim, int chunkX, int chunkZ) {
		return hasChunkAccess(claimConfig, accessor, accessorId, dim.identifier(), chunkX, chunkZ);
	}
	
	public boolean hasChunkAccess(IPlayerConfigAPI claimConfig, Entity accessor, UUID accessorId, Identifier dim, int chunkX, int chunkZ) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return true;
		if (claimConfig == null)
			return true;
		if(accessor != null && accessorId == null)
			accessorId = accessor.getUUID();
		if(accessorId != null) {
			ChunkAccessOverride chunkAccessOverride = claimsManager.getChunkAccessOverriderManager().overrideChunkAccess(
					dim, chunkX, chunkZ, claimConfig, accessor, accessorId, serverData.getServer()
			);
			if (chunkAccessOverride.getType() != ChunkAccessOverrideType.PASS)
				return chunkAccessOverride.getType() == ChunkAccessOverrideType.ALLOW;
		}
		if (!claimConfig.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
			return true;
		String fullAccessValue = claimConfig.getEffective(PlayerConfigOptions.FULL_ACCESS);
		if(fullAccessValue.equals(EVERYONE_EXCEPTION_ID))
			return true;
		if(accessor != null) {
			boolean isAServerPlayer = accessor instanceof ServerPlayer;
			if(isAServerPlayer && ServerPlayerDataAPI.from((ServerPlayer) accessor).isClaimsNonallyMode())
				return false;
			if(isAServerPlayer && shouldBlockClaimAccessForGoingOverLimit(claimConfig.getPlayerId(), accessor))
				return false;
			if(accessorId.equals(claimConfig.getPlayerId()))
				return true;
			if(isAServerPlayer){
				ServerPlayerDataAPI playerData = ServerPlayerDataAPI.from((ServerPlayer) accessor);
				claimsManager.getPermissionHandler().ensureImpersonationPermission((ServerPlayer) accessor, playerData);
				if(claimConfig.getPlayerId() != null &&
						claimConfig.getPlayerId().equals(playerData.getClaimsImpersonationInfo().getPlayerId()))
					return true;
				claimsManager.getPermissionHandler().ensureAdminModeStatusPermission((ServerPlayer) accessor, playerData);
				if (
						playerData.isClaimsAdminMode() ||
						playerData.getClaimingMode() == ClaimingModes.SERVER &&
								claimsManager.getPermissionHandler().playerHasServerClaimPermission((ServerPlayer) accessor) &&
								claimConfig.getType() == PlayerConfigType.SERVER
				)
					return true;
			} else
				return false;
		} else {
			if (accessorId == null)
				return false;
			if (accessorId.equals(claimConfig.getPlayerId()))
				return true;
		}
		if (claimConfig.getPlayerId() == null)
			return false;
		return checkPlayerGroupExceptionOption(fullAccessValue, PlayerConfigOptions.FULL_ACCESS, (IPlayerConfig) claimConfig, accessor, accessorId);
	}

	@Override
	public boolean hasChunkAccess(@Nonnull IPlayerConfigAPI claimConfig, @Nonnull UUID accessorId) {
		return hasChunkAccess(claimConfig, null, accessorId, (Identifier) null, Integer.MIN_VALUE, Integer.MIN_VALUE);
	}

	@Override
	public boolean hasChunkAccess(@Nonnull IPlayerConfigAPI claimConfig, @Nonnull Entity accessor) {
		return hasChunkAccess(claimConfig, accessor, accessor.getUUID(), (Identifier) null, Integer.MIN_VALUE, Integer.MIN_VALUE);
	}

	@Override
	public boolean hasChunkAccess(@Nonnull IPlayerConfigAPI claimConfig, @Nonnull UUID accessorId, @Nonnull Identifier dim, int chunkX, int chunkZ) {
		return hasChunkAccess(claimConfig, null, accessorId, dim, chunkX, chunkZ);
	}

	@Override
	public boolean hasChunkAccess(@Nonnull IPlayerConfigAPI claimConfig, @Nonnull Entity accessor, @Nonnull Identifier dim, int chunkX, int chunkZ) {
		return hasChunkAccess(claimConfig, accessor, null, dim, chunkX, chunkZ);
	}

	@Override
	public boolean hasChunkAccess(@Nonnull Entity accessor, @Nonnull Identifier dim, int chunkX, int chunkZ) {
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkX, chunkZ);
		IPlayerConfig claimConfig = getClaimConfig(serverData.getPlayerConfigManager(), claim, dim);
		return hasChunkAccess(claimConfig, accessor, null, dim, chunkX, chunkZ);
	}

	@Override
	public boolean hasChunkAccess(@Nonnull UUID accessorId, @Nonnull Identifier dim, int chunkX, int chunkZ) {
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkX, chunkZ);
		IPlayerConfig claimConfig = getClaimConfig(serverData.getPlayerConfigManager(), claim, dim);
		return hasChunkAccess(claimConfig, null, accessorId, dim, chunkX, chunkZ);
	}

	private int getExceptionAccessLevel(IPlayerConfig claimConfig, Entity accessor, UUID accessorId){//lower is usually higher access
		if(accessor instanceof ServerPlayer player && ServerPlayerData.from(player).isClaimsNonallyMode())
			return 3;
		if(accessorId == null) {
			if(accessor == null)
				return 3;
			accessorId = accessor.getUUID();
		}
		if(accessorId.equals(claimConfig.getPlayerId()))
			return 0;//owner
		if(!playerPartySystemManager.isInAParty(claimConfig.getPlayerId()))
			return 3;//everyone
		if(playerPartySystemManager.areInSameParty(claimConfig.getPlayerId(), accessorId))
			return 1;//party
		if(playerPartySystemManager.isPlayerAllying(claimConfig.getPlayerId(), accessorId))
			return 2;//allies
		return 3;//everyone
	}

	private BlockPos getFakePlayerPos(Player player){
		BlockPos playerPos = player.blockPosition();
		if(!BlockPos.ZERO.equals(playerPos))
			return playerPos;
		Vec3 position1 = player.getPosition(1);
		if(!Vec3.ZERO.equals(position1))
			return BlockPos.containing(position1);
		double specificallyX = player.getX();
		double specificallyY = player.getY();
		double specificallyZ = player.getZ();
		if(specificallyX == 0 && specificallyY == 0 && specificallyZ == 0)
			return BlockPos.containing(player.getPosition(0));
		return BlockPos.containing(specificallyX, specificallyY, specificallyZ);
	}

	private boolean isAllowedStaticFakePlayerAction(IServerData<CM, ?> serverData, Player player, BlockPos targetPos, BlockPos targetPos2){
		if(player == null || !staticFakePlayerIds.contains(player.getUUID()) && !staticFakePlayerUsernames.contains(player.getGameProfile().name()))
			return false;
		if(isStaticFakePlayerExceptionClass(player))
			return false;
		BlockPos playerPos = getFakePlayerPos(player);
		//gotta check all sides, player rotation doesn't give us anything in the case of Integrated Tunnels
		//works with either fake player or the target being positioned next to or at the origin block
		BlockPos checkedPos = targetPos;
		BlockPos.MutableBlockPos possibleFakePlayerOrigin = new BlockPos.MutableBlockPos();
		boolean shouldCheckTargetPos2 = targetPos2 != null && ((targetPos.getX() >> 4) != (targetPos2.getX() >> 4) || (targetPos.getZ() >> 4) != (targetPos2.getZ() >> 4));
		while(true) {
			int minX = 0;
			int maxX = 0;
			int minZ = 0;
			int maxZ = 0;
			int localX = checkedPos.getX() & 15;
			int localZ = checkedPos.getZ() & 15;
			if (localX == 0)
				minX = -1;
			else if (localX == 15)
				maxX = 1;
			if (localZ == 0)
				minZ = -1;
			else if (localZ == 15)
				maxZ = 1;
			if (checkedPos == playerPos || minX != maxX || minZ != maxZ) {//on chunk edge or any fake player pos
				for (int i = minX; i <= maxX; i++)
					for (int j = minZ; j <= maxZ; j++) {
						if (i == 0 && j == 0)
							possibleFakePlayerOrigin.set(checkedPos);
						else
							possibleFakePlayerOrigin.set(checkedPos.getX() + i, checkedPos.getY(), checkedPos.getZ() + j);
						if (possibleFakePlayerOrigin.equals(targetPos))
							continue;
						if (checkedPos == playerPos) {//actually the second check
							int diffX = possibleFakePlayerOrigin.getX() - targetPos.getX();
							int diffZ = possibleFakePlayerOrigin.getZ() - targetPos.getZ();
							if (diffX * diffX <= 1 && diffZ * diffZ <= 1)//already checked
								continue;
						}
						if (hitsAnotherClaim(serverData, player.level(), possibleFakePlayerOrigin, targetPos, null, true))
							return false;
						if (shouldCheckTargetPos2 && hitsAnotherClaim(serverData, player.level(), possibleFakePlayerOrigin, targetPos2, null, true))
							return false;
					}
			}
			if(checkedPos.equals(playerPos))//can be true on the targetPos check too!
				break;
			checkedPos = playerPos;
		}
		return true;
	}

	private boolean isAllowedStaticFakePlayerAction(IServerData<CM, ?> serverData, Player player, BlockPos targetPos){
		return isAllowedStaticFakePlayerAction(serverData, player, targetPos, null);
	}

	public boolean onEntityDestroyBlock(IServerData<CM, ?> serverData, BlockState blockState, Entity entity, ServerLevel world, BlockPos pos, boolean messages) {
		return onBlockInteraction(serverData, blockState, entity, InteractionHand.MAIN_HAND, null, world, pos, Direction.UP, true, messages);
	}
	
	public IPlayerConfig getClaimConfig(IPlayerConfigManager playerConfigs, IPlayerChunkClaim claim, Identifier dim) {
		IPlayerConfig mainConfig = playerConfigs.getLoadedConfig(claim == null ? null : claim.getPlayerId());
		if(mainConfig.getType().hasDimensionSubConfigs()) {
			if(dim == null)
				return mainConfig;
			return mainConfig.getEffectiveSubConfig(id2String.apply(dim));
		}
		return mainConfig.getEffectiveSubConfig(claim.getSubConfigIndex());
	}

	@Nonnull
	public IPlayerConfigAPI getConfig(@Nullable IPlayerChunkClaimAPI claim){
		return getConfig(claim, null);
	}

	@Nonnull
	@Override
	public IPlayerConfigAPI getConfig(@Nullable IPlayerChunkClaimAPI claim, @Nullable Identifier dimension) {
		return getClaimConfig(serverData.getPlayerConfigManager(), (IPlayerChunkClaim) claim, dimension);
	}

	private InteractionTargetResult blockAccessCheck(Block block, Identifier blockDim, BlockPos blockPos, IPlayerConfig config, Entity entity, Entity accessor, UUID accessorId, boolean emptyHand, boolean breaking, boolean explosion) {
		boolean chunkAccess = (!explosion || !breaking) && hasChunkAccess(config, accessor, accessorId, blockDim, blockPos.getX() >> 4, blockPos.getZ() >> 4);//for explosions only non-breaking interaction checks chunk access
		if(chunkAccess)
			return InteractionTargetResult.ALLOW;
		else {
			boolean optionProtects;
			if(explosion)
				optionProtects = !config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_EXPLOSIONS);
			else
				optionProtects = !checkPlayerGroupExceptionOption(getUsedBlockExceptionOption(config, entity, accessor), config, accessor, accessorId);
			if(optionProtects)
				optionProtects = entity instanceof Player ||
						!isAllowedToGrief(entity, accessor, accessorId, config, breaking, entitiesAllowedToBreakBlocks, entitiesAllowedToInteractWithBlocks, blockAccessEntityGroups);
			if(!optionProtects && (breaking || emptyHand || checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_USE, config, accessor, accessorId)))
				return InteractionTargetResult.ALLOW;
			if(block == null)
				return optionProtects ? InteractionTargetResult.PROTECT : InteractionTargetResult.PASS;
			if(breaking && forcedBreakExceptionBlocks.contains(block))
				return InteractionTargetResult.ALLOW;
			if(!breaking && forcedAllowAnyItemBlocks.contains(block))
				return InteractionTargetResult.ALLOW;
			boolean groupsAllowPass = false;
			for (ChunkProtectionExceptionGroup<Block> group : blockExceptionGroups.values()) {
				if ((group.getType() == ChunkProtectionExceptionType.BREAK) != breaking)
					continue;
				if(!emptyHand && group.getType() == ChunkProtectionExceptionType.EMPTY_HAND_INTERACTION)
					continue;
				if (group.contains(block) && checkPlayerGroupExceptionOption(group.getPlayerConfigOption(), config, accessor, accessorId)) {
					if(breaking || emptyHand || group.getType() == ChunkProtectionExceptionType.ANY_ITEM_INTERACTION)
						return InteractionTargetResult.ALLOW;
					groupsAllowPass = true;
				}
			}
			if(!optionProtects)
				return InteractionTargetResult.PASS;//after other checks so that this doesn't override potential ALLOW
			if(groupsAllowPass)
				return InteractionTargetResult.PASS;
			if(!breaking && forcedInteractionExceptionBlocks.contains(block) && (emptyHand || !requiresEmptyHandBlocks.contains(block)))
				return InteractionTargetResult.PASS;
			return InteractionTargetResult.PROTECT;
		}
	}
	
	private InteractionTargetResult onBlockAccess(IServerData<CM, ?> serverData, Block block, Identifier blockDim, BlockPos blockPos, IPlayerConfig config, Entity entity, Entity accessor, UUID accessorId, InteractionHand hand, boolean emptyHand, boolean leftClick, Component message, Entity messageReceiver) {
		InteractionTargetResult result = blockAccessCheck(block, blockDim, blockPos, config, entity, accessor, accessorId, emptyHand, leftClick, false);
		if(result == InteractionTargetResult.PROTECT) {
			if(messageReceiver instanceof ServerPlayer player) {
				player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getInteractBlockMessage(hand, block)));
				if (message != null)
					player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, message));
			}
		}
		return result;
	}

	public boolean onBlockInteraction(IServerData<CM, ?> serverData, BlockState blockState, Entity entity, InteractionHand hand, ItemStack heldItem, ServerLevel world, BlockPos pos, Direction direction, boolean breaking, boolean messages) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		//entity can be null!
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(world, accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor == null ? null : accessor.getUUID();
		}
		Block block = blockState == null ? null : blockState.getBlock();
		Entity messageReceiver = !messages ? null : accessor == null ? entity : accessor;
		if(completelyDisabledBlocks.contains(block)){
			if(messageReceiver instanceof ServerPlayer player)
				player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getDisabledBlockMessage(block)));
			return true;
		}
		if(entity != null && hasActiveFullPass(entity))//uses custom protection
			return false;
		if(heldItem == null)
			heldItem = hand != null && entity instanceof LivingEntity livingEntity ? livingEntity.getItemInHand(hand) : ItemStack.EMPTY;
		boolean emptyHand = heldItem.isEmpty();
		boolean itemMatters = !emptyHand && !breaking;
		Component message = !itemMatters ? null : hand == InteractionHand.MAIN_HAND ? BLOCK_TRY_EMPTY_MAIN : BLOCK_TRY_EMPTY_OFF;
		boolean itemUseAtTargetAllowed = false;
		boolean isPlayer = entity instanceof Player;
		ChunkPos chunkPos = ChunkPos.containing(pos);
		Identifier chunkDim = world.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(chunkDim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		if(!(accessor instanceof Player) || !isAllowedStaticFakePlayerAction(serverData, (Player)accessor, pos)){
			IPlayerConfig config = getClaimConfig(playerConfigs, claim, chunkDim);
			InteractionTargetResult targetResult = onBlockAccess(serverData, block, chunkDim, pos, config, entity, accessor, accessorId, hand, emptyHand, breaking, message, messageReceiver);
			if(targetResult == InteractionTargetResult.PROTECT)
				return true;
			else if(isPlayer && !emptyHand && targetResult == InteractionTargetResult.ALLOW && !((Player)entity).isSecondaryUseActive())
				itemUseAtTargetAllowed = true;
		}
		if(!itemMatters)
			return false;
		boolean itemUseAtOffsetAllowed = false;
		if(itemUseAtTargetAllowed){
			//testing if the pos in the block hit direction also allows any item interaction with the same block
			if(isOnChunkEdge(pos)) {
				BlockPos offsetPos = pos.offset(direction.getUnitVec3i());
				ChunkPos offsetChunkPos = ChunkPos.containing(offsetPos);
				if(!chunkPos.equals(offsetChunkPos)) {
					IPlayerChunkClaim offsetClaim = claimsManager.get(chunkDim, offsetChunkPos);
					if(offsetClaim != null /*not worried about wilderness*/ && claim != offsetClaim) {
						UUID claimOwnerId = claim == null ? null : claim.getPlayerId();
						UUID offsetClaimOwnerId = offsetClaim.getPlayerId();
						if(Objects.equals(claimOwnerId, offsetClaimOwnerId)) {//should only work between claims of the same owner
							IPlayerConfig config = getClaimConfig(playerConfigs, offsetClaim, chunkDim);
							InteractionTargetResult offsetResult = onBlockAccess(serverData, block/*same block on purpose*/, chunkDim, offsetPos, config, entity, accessor, accessorId, hand, emptyHand, breaking, message, messageReceiver);
							itemUseAtOffsetAllowed = offsetResult == InteractionTargetResult.ALLOW;
						}
					} else
						itemUseAtOffsetAllowed = true;
				} else
					itemUseAtOffsetAllowed = true;
			} else
				itemUseAtOffsetAllowed = true;
		}
		return onUseItemAt(serverData, entity, world, pos, direction, heldItem, hand, itemUseAtTargetAllowed, itemUseAtOffsetAllowed, messages);
	}

	@Override
	public boolean onBlockInteraction(@Nullable Entity entity, @Nullable InteractionHand hand, @Nullable ItemStack heldItem, @Nonnull ServerLevel world, @Nonnull BlockPos pos, @Nonnull Direction direction, boolean breaking, boolean messages) {
		return onBlockInteraction(entity, hand, heldItem, world, pos, direction, breaking, messages, true);
	}

	@Override
	public boolean onBlockInteraction(@Nullable Entity entity, @Nullable InteractionHand hand, @Nullable ItemStack heldItem, @Nonnull ServerLevel world, @Nonnull BlockPos pos, @Nonnull Direction direction, boolean breaking, boolean messages, boolean targetExceptions) {
		try {
			fullPassesPaused = true;
			return onBlockInteraction(serverData, targetExceptions ? world.getBlockState(pos) : null, entity, hand, heldItem, world, pos, direction, breaking, messages);
		} finally {
			fullPassesPaused = false;
		}
	}

	public boolean onBlockSpecialInteraction(IServerData<CM, ?> serverData, Player player, ServerLevel world, BlockPos pos) {//not left or right click, e.g. scrolling with Create wrench
		return onBlockInteraction(serverData, world.getBlockState(pos), player, null, null, world, pos, Direction.UP, false, true);
	}

	public boolean onEntityPlaceBlock(IServerData<CM, ?> serverData, BlockState blockState, Entity entity, ServerLevel world, BlockPos pos, IPlayerConfigOptionSpecAPI<String> option) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		//entity can be null!
		if(entity != null && hasActiveFullPass(entity))//uses custom protection
			return false;
		Identifier dim = world.dimension().identifier();
		ChunkPos chunkPos = ChunkPos.containing(pos);
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(world, accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor == null ? null : accessor.getUUID();
		}
		if(accessor instanceof Player && isAllowedStaticFakePlayerAction(serverData, (Player) accessor, pos))
			return false;
		if(blockState != null){
			Block block = blockState.getBlock();
			Item blockAsItem = block.asItem();
			//if the item corresponding to the block being placed is allowed to be used at the position,
			// then it has to mean that the user wants the block to be placeable
			if(blockAsItem != null && blockAsItem != Items.AIR &&
					!onUseItemAt(serverData, entity, world, pos, null, new ItemStack(blockAsItem), null, false, false, false))
				return false;
		}
		return (option == null || !checkPlayerGroupExceptionOption(option, config, accessor, accessorId)) && (entity instanceof Player || !canGrief(entity, config, accessor, accessorId, true, false, false, false))
				&& blockAccessCheck(null, dim, pos, config, entity, accessor, accessorId, false, false, false) == InteractionTargetResult.PROTECT;
	}

	@Override
	public boolean onEntityPlaceBlock(@Nullable Entity entity, @Nonnull ServerLevel world, @Nonnull BlockPos pos) {
		return onEntityPlaceBlock(null, entity, world, pos);
	}

	@Override
	public boolean onEntityPlaceBlock(@Nullable BlockState blockState, @Nullable Entity entity, @Nonnull ServerLevel world, @Nonnull BlockPos pos){
		try {
			fullPassesPaused = true;
			return onEntityPlaceBlock(serverData, blockState, entity, world, pos, null);
		} finally {
			fullPassesPaused = false;
		}
	}

	public boolean onEnchantmentEffectOnBlock(IServerData<CM, ?> serverData, Entity entity, ServerLevel world, BlockPos pos) {
		return onEntityPlaceBlock(serverData, null, entity, world, pos, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_ENCHANTMENTS);
	}

	public boolean onEnchantmentEffectOnBlockDisk(IServerData<CM, ?> serverData, Entity entity, ServerLevel world, BlockPos pos, int radius) {
		int minBlockX = pos.getX() - radius;
		int minBlockZ = pos.getZ() - radius;
		int maxBlockX = pos.getX() + radius;
		int maxBlockZ = pos.getZ() + radius;
		int minChunkX = minBlockX >> 4;
		int minChunkZ = minBlockZ >> 4;
		int maxChunkX = maxBlockX >> 4;
		int maxChunkZ = maxBlockZ >> 4;
		for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++)
			for(int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++){
				reusableBlockPos.set(chunkX << 4, pos.getY(), chunkZ << 4);
				if(onEntityPlaceBlock(serverData, null, entity, world, reusableBlockPos, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_ENCHANTMENTS))
					return true;
			}
		return false;
	}

	private boolean isItemUseRestricted(ItemStack itemStack){
		Item item = itemStack.getItem();
		if(itemUseProtectionExceptions.contains(item))
			return false;
		return item instanceof BlockItem ||//some items with "EQUIPPABLE" data component are blocks
				!itemStack.has(DataComponents.FOOD) &&
				!(item instanceof PotionItem) &&
				!(item instanceof ProjectileWeaponItem) &&
				!(item instanceof TridentItem) &&
				!(item instanceof ShieldItem) &&
				!itemStack.has(DataComponents.WEAPON) &&
				!itemStack.is(ItemTags.AXES) &&
				!itemStack.is(ItemTags.HOES) &&
				!(item instanceof BoatItem) &&
				!itemStack.is(ItemTags.BOATS) &&
				!(itemStack.has(DataComponents.CONSUMABLE)) &&
				!itemStack.has(DataComponents.EQUIPPABLE) &&
				!itemStack.has(DataComponents.JUKEBOX_PLAYABLE)
				||
				additionalBannedItems.contains(item);
	}
	
	public boolean onItemRightClick(IServerData<CM, ?> serverData, InteractionHand hand, ItemStack itemStack, BlockPos pos, LivingEntity entity, boolean messages) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		boolean shouldProtect = false;
		Item item = itemStack.getItem();
		if(completelyDisabledItems.contains(item)) {
			if(messages && entity instanceof ServerPlayer serverPlayer)
				serverPlayer.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(serverPlayer, getDisabledItemMessage(hand, item)));
			return true;
		}
		if(hasActiveFullPass(entity))
			return false;
		if(isItemUseRestricted(itemStack) && !(item instanceof BucketItem) && !(item instanceof SolidBucketItem)) {
			IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
			ChunkPos chunkPos = ChunkPos.containing(pos);
			boolean shouldCheckGroups = false;
			for (ChunkProtectionExceptionGroup<Item> group : itemExceptionGroups.values()) {
				if (group.contains(itemStack.getItem())){
					shouldCheckGroups = true;
					break;
				}
			}
			Identifier dim = entity.level().dimension().identifier();
			for(int i = -1; i < 2; i++)
				j_loop: for(int j = -1; j < 2; j++) {//checking neighboring chunks too because of items that affect a high range
					ChunkPos offsetChunkPos = new ChunkPos(chunkPos.x() + i, chunkPos.z() + j);
					IPlayerChunkClaim claim = claimsManager.get(dim, offsetChunkPos);
					boolean isCurrentChunk = i == 0 && j == 0;
					if (isCurrentChunk || claim != null){//wilderness neighbors don't have to be protected this much
						IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
						if(!checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_USE, config, entity, null) &&
								(isCurrentChunk || config.getEffective(PlayerConfigOptions.CLAIM_PROTECTION_NEIGHBOR_CHUNKS_ITEM_USE))
								&& !hasChunkAccess(config, entity, null, dim, offsetChunkPos.x(), offsetChunkPos.z()) &&
								(!(entity instanceof Player player) || !isAllowedStaticFakePlayerAction(serverData, player, offsetChunkPos.getMiddleBlockPosition(0)))) {
							if(shouldCheckGroups) {
								for (ChunkProtectionExceptionGroup<Item> group : itemExceptionGroups.values()) {
									if (group.contains(itemStack.getItem()) && checkPlayerGroupExceptionOption(group.getPlayerConfigOption(), config, entity, null))
										continue j_loop;
								}
							}
							shouldProtect = true;
							break;
						}
					}
				}
		}
		if(messages && shouldProtect && entity instanceof ServerPlayer serverPlayer)
			serverPlayer.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(serverPlayer, getUseItemMessage(hand, item)));
		return shouldProtect;
	}

	public boolean onMobGrief(IServerData<CM, ?> serverData, Entity entity, boolean items){
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		boolean blocks = !items && !(entity instanceof Evoker || nonBlockGriefingMobs.contains(entity.getType()));
		boolean entities = !items && (entity instanceof Evoker || entityGriefingMobs.contains(entity.getType()));
		boolean players = !items && playerGriefingMobs.contains(entity.getType());
		items = items || droppedItemGriefingMobs.contains(entity.getType());
		return onMobGrief(serverData, entity, blocks, entities, players, items);
	}

	private boolean onMobGrief(IServerData<CM, ?> serverData, Entity entity, boolean blocks, boolean entities, boolean players, boolean items) {
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(ServerLevelHelper.getServerLevel(entity.level()), accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		Identifier dim = entity.level().dimension().identifier();
		for(int i = -1; i < 2; i++)
			for(int j = -1; j < 2; j++) {
				ChunkPos chunkPos = new ChunkPos(entity.chunkPosition().x() + i, entity.chunkPosition().z() + j);
				IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
				if(i == 0 && j == 0 || claim != null) {//wilderness neighbors don't have to be protected this much
					IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
					if (config.getEffective(PlayerConfigOptions.CLAIM_MOB_GRIEFING_OVERRIDE) &&
							!canGrief(entity, config, accessor, accessorId, blocks, entities, players, items) &&
							!hasChunkAccess(config, accessor, accessorId, dim, chunkPos.x(), chunkPos.z()))
						return true;
				}
			}
		return false;
	}

	public boolean onEntityInteraction(IServerData<CM, ?> serverData, Entity interactingEntityIndirect, Entity interactingEntity, Entity target, ItemStack heldItem, InteractionHand hand, boolean attack, boolean messages, boolean targetExceptions) {
		if (!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		Entity messageReceiver = !messages ? null : (interactingEntityIndirect == null ? interactingEntity : interactingEntityIndirect);
		if (targetExceptions && !attack && completelyDisabledEntities.contains(target.getType())) {
			if (hand != InteractionHand.OFF_HAND && messageReceiver instanceof ServerPlayer player)
				player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getDisabledEntityMessage(target.getType())));
			return true;
		}
		if (interactingEntity != null && hasActiveFullPass(interactingEntity))//uses custom protection
			return false;
		Level targetLevel = target.level();
		ServerLevel targetServerLevel = ServerLevelHelper.getServerLevel(targetLevel);
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(interactingEntityIndirect == null ? interactingEntity : interactingEntityIndirect);//in case the indirect entity has an owner too
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(targetServerLevel, accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor == null ? null : accessor.getUUID();
		}
		if (accessor instanceof Player && isAllowedStaticFakePlayerAction(serverData, (Player)accessor, target.blockPosition()))
			return false;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		Identifier dim = target.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, target.chunkPosition());
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		if(heldItem == null)
			heldItem = hand != null && interactingEntity instanceof LivingEntity living ? living.getItemInHand(hand) : ItemStack.EMPTY;
		boolean emptyHand = heldItem.isEmpty();
		boolean needsItemCheck = !attack && !emptyHand;
		boolean itemUseAtTargetAllowed = false;
		ChunkProtectionExceptionSet<EntityType<?>> forcedAllowedToKillSet = entitiesAllowedToKillEntities;
		ChunkProtectionExceptionSet<EntityType<?>> forcedAllowedToInteractSet = entitiesAllowedToInteractWithEntities;
		Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> accessGroups = entityAccessEntityGroups;
		if(target instanceof Player){
			forcedAllowedToKillSet = entitiesAllowedToKillPlayers;
			forcedAllowedToInteractSet = entitiesAllowedToInteractWithPlayers;
			accessGroups = playerAccessEntityGroups;
		}
		if(
			(!targetExceptions || target != accessor)
			&& (!isAllowedToGrief(interactingEntity, accessor, accessorId, config, attack, forcedAllowedToKillSet, forcedAllowedToInteractSet, accessGroups))
		) {
			InteractionTargetResult targetResult = entityAccessCheck(playerConfigs, config, target, interactingEntity, accessor, accessorId, attack, emptyHand, targetExceptions);
			//checking checkEntityExceptions before shouldProtectEntity so that ALLOW isn't overridden with PASS
			if (targetResult == InteractionTargetResult.PROTECT) {
				if (messageReceiver instanceof ServerPlayer player) {
					player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getInteractEntityMessage(hand, target.getType())));
					if (needsItemCheck) {
						Component message = hand == InteractionHand.MAIN_HAND ? ENTITY_TRY_EMPTY_MAIN : ENTITY_TRY_EMPTY_OFF;
						player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, message));
					}
				}
				//OpenPartiesAndClaims.LOGGER.info("stopped {} interacting with {}", entity, target);
				return true;
			} else if (needsItemCheck && targetResult == InteractionTargetResult.ALLOW && (interactingEntity instanceof Player player && !player.isSecondaryUseActive()))
				itemUseAtTargetAllowed = true;
		}
		if(!needsItemCheck)
			return false;
		return onUseItemAt(serverData, interactingEntity, targetServerLevel, target.blockPosition(), null, heldItem, hand, itemUseAtTargetAllowed, false, messages);
	}

	@Override
	public boolean onEntityInteraction(@Nullable Entity interactingEntityIndirect, @Nullable Entity interactingEntity, @Nonnull Entity target, @Nullable ItemStack heldItem, @Nullable InteractionHand hand, boolean attack, boolean messages) {
		return onEntityInteraction(interactingEntityIndirect, interactingEntity, target, heldItem, hand, attack, messages, true);
	}

	@Override
	public boolean onEntityInteraction(@Nullable Entity interactingEntityIndirect, @Nullable Entity interactingEntity, @Nonnull Entity target, @Nullable ItemStack heldItem, @Nullable InteractionHand hand, boolean attack, boolean messages, boolean targetExceptions) {
		try {
			fullPassesPaused = true;
			return onEntityInteraction(serverData, interactingEntityIndirect, interactingEntity, target, heldItem, hand, attack, messages, targetExceptions);
		} finally {
			fullPassesPaused = false;
		}
	}

	public boolean onFishingHookedEntity(IServerData<CM, ?> serverData, FishingHook hook, Entity entity) {
		return onEntityInteraction(serverData, hook.getOwner(), hook, entity, ItemStack.EMPTY, InteractionHand.MAIN_HAND, true, false, true);
	}

	public boolean onEntityFire(IServerData<CM, ?> serverData, Entity target) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		Identifier dim = target.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, target.chunkPosition());
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		return config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS) &&
				!config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_FIRE) &&
				isProtectable(target);
	}

	private boolean blockedByBarrierGroups(IPlayerConfig config, Entity entity, Entity accessor, UUID accessorId){
		for (ChunkProtectionExceptionGroup<EntityType<?>> group : entityBarrierGroups.values()) {
			IPlayerConfigOptionSpecAPI<String> option = group.getPlayerConfigOption();
			String configValue = config.getEffective(option);
			if (
					!configValue.equals(EVERYONE_EXCEPTION_ID) && group.contains(entity.getType()) &&
					!checkPlayerGroupExceptionOption(configValue, option, config, accessor, accessorId)
			)
				return true;
		}
		return false;
	}

	private boolean shouldPreventEntityChunkEntry(IServerData<CM, ?> serverData, IPlayerConfigManager playerConfigs, IPlayerChunkClaim toClaim, IPlayerChunkClaim fromClaim, IPlayerConfig config, IPlayerConfig fromConfig, Entity entity, ChunkPos newChunk, ChunkPos oldChunk){
		Identifier dim = entity.level().dimension().identifier();
		if(toClaim == null)
			toClaim = claimsManager.get(dim, newChunk.x(), newChunk.z());
		if(config == null)
			config = getClaimConfig(playerConfigs, toClaim, dim);
		ServerLevel entityServerLevel = ServerLevelHelper.getServerLevel(entity.level());
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(entityServerLevel, accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}

		if(fromClaim == null)
			fromClaim = claimsManager.get(dim, oldChunk.x(), oldChunk.z());

		boolean enteringProtectedChunk = toClaim != null && !hasChunkAccess(config, accessor, accessorId, entity.level().dimension(), newChunk.x(), newChunk.z());//wilderness is fine
		boolean isBlockedEntity = enteringProtectedChunk && forcedEntityClaimBarrierList.contains(entity.getType());
		boolean madeAnException = false;
		if(enteringProtectedChunk) {
			if (!isBlockedEntity) {
				isBlockedEntity = blockedByBarrierGroups(config, entity, accessor, accessorId);
				if (isBlockedEntity && !hitsAnotherClaim(serverData, fromClaim, toClaim, null, false, dim, dim)) {
					//the "from" claim might be blocking the same entity with a different option, so we don't just check the same one
					fromConfig = getClaimConfig(playerConfigs, fromClaim, dim);
					isBlockedEntity = !blockedByBarrierGroups(fromConfig, entity, accessor, accessorId);
					madeAnException = true;
				}
			} else {
				isBlockedEntity = hitsAnotherClaim(serverData, fromClaim, toClaim, null, false, dim, dim);
				madeAnException = true;
			}
			if (!isBlockedEntity)
				isBlockedEntity = accessor instanceof Raider raider && raider.canJoinRaid() && !config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_RAIDS);
			if (!isBlockedEntity && entity instanceof ItemEntity itemEntity) {
				UUID throwerId = ServerCore.getItemEntityThrower(itemEntity);
				if (throwerId != null) {
					if (fromConfig == null)
						fromConfig = getClaimConfig(playerConfigs, fromClaim, dim);
					Entity thrower = getEntityById(entityServerLevel, throwerId);
					isBlockedEntity = fromConfig != config && shouldPreventToss(config, newChunk, itemEntity, thrower, throwerId, ServerCore.getThrowerAccessor(itemEntity)) != itemEntity;
				}
			}
		}
		if(!isBlockedEntity) {
			UUID lootOwnerId = ServerCore.getLootOwner(entity);
			if (lootOwnerId != null) {
				if (fromConfig == null)
					fromConfig = getClaimConfig(playerConfigs, fromClaim, dim);
				if(fromConfig != config) {
					UUID deadPlayerId = ServerCore.getDeadPlayer(entity);
					if(deadPlayerId != null) {
						Entity deadPlayer = getEntityById(entityServerLevel, deadPlayerId);
						isBlockedEntity = checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_PROTECTION_PLAYER_DEATH_LOOT, fromConfig, deadPlayer, deadPlayerId);
					} else if(enteringProtectedChunk)
						isBlockedEntity = shouldStopMobLoot(config, entity.level().dimension(), newChunk, getEntityById(entityServerLevel, lootOwnerId), lootOwnerId);
				}
			}
		}
		if(enteringProtectedChunk) {
			if (!isBlockedEntity && madeAnException && accessor != entity) {//(!isBlockedEntity && madeAnException) means that there is a barrier for this entity but it was so in the old chunk too
				//testing if the barrier protection affects the entity's owner
				//this is for cases where a player enters a claim with no player barrier and sends an entity to another claimed chunk
				//of the same owner and barrier protection for the sent entity, but with a player barrier
				//kinda similar to how the main protection option is checked for piston barriers, but a player is the piston here
				isBlockedEntity = blockedByBarrierGroups(config, accessor, accessor, accessorId);
				if (isBlockedEntity) {
					if (fromConfig == null)
						fromConfig = getClaimConfig(playerConfigs, fromClaim, dim);
					isBlockedEntity = !blockedByBarrierGroups(fromConfig, accessor, accessor, accessorId);
				}
			}
		}
		return isBlockedEntity;
	}

	public void onEntityEnterChunk(IServerData<CM, ?> serverData, Entity entity, double goodX, double goodZ, ChunkPos newChunk, ChunkPos oldChunk) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return;
		if(ignoreChunkEnter)
			return;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		boolean isBlockedEntity = shouldPreventEntityChunkEntry(serverData, playerConfigs, null, null, null, null, entity, newChunk, oldChunk);
		if(isBlockedEntity){
			ignoreChunkEnter = true;
			int goodXInt = (int)Math.floor(goodX);
			int goodZInt = (int)Math.floor(goodZ);
			//not using goodX/Z directly because it's not good enough for some things like the Supplementaries slingshot
			double fixedX = goodXInt + 0.5;
			double fixedZ = goodZInt + 0.5;
			if(entity instanceof ServerPlayer player) {
				ServerPlayerUtils.teleport(player, fixedX, entity.getY(), fixedZ, entity.getYRot(), entity.getXRot());
			} else {
				entity.stopRiding();
				entity.snapTo(fixedX, entity.getY(), fixedZ, entity.getYRot(), entity.getXRot());//including the rotation is necessary to prevent errors when teleporting players
			}
			ignoreChunkEnter = false;
		}
	}

	public void onExplosionDetonate(
			IServerData<CM, ?> serverData,
			ServerLevel world,
			ServerExplosion explosion,
			List<Entity> affectedEntities,
			List<BlockPos> affectedBlocks
	) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		Entity directDamager = explosion.getDirectSourceEntity();
		Entity damager = explosion.getIndirectSourceEntity();
		if(damager != null && hasActiveFullPass(damager))
			return;
		if(directDamager != null && hasActiveFullPass(directDamager))
			return;
		Iterator<Entity> entities = affectedEntities.iterator();
		Identifier dim = world.dimension().identifier();
		while(entities.hasNext()) {
			Entity entity = entities.next();
			IPlayerChunkClaim claim = claimsManager.get(dim, entity.chunkPosition());
			IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
			if(config != null && !config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
				config = null;
			if(config != null && !config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_EXPLOSIONS) &&
					(!(damager instanceof Player) && isProtectable(entity) ||
							entityAccessCheck(playerConfigs, config, entity, directDamager, damager, null, true, true, true) == InteractionTargetResult.PROTECT)
			)
				entities.remove();
		}
//		if(explosion.getBlockInteraction() == Explosion.BlockInteraction.KEEP)
//			return;
		Entity accessor = null;
		UUID accessorId = null;
		Object accessorInfo = getAccessorInfo(damager == null ? directDamager : damager);//can be null if both damager and directDamager are
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(world, accessorId);
		} else if(accessorInfo != null){
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		boolean breaking = explosion.getBlockInteraction() != Explosion.BlockInteraction.TRIGGER_BLOCK;
		Iterator<BlockPos> positions = affectedBlocks.iterator();
		Object2BooleanMap<IPlayerChunkClaim> blockProtectionCache = new Object2BooleanOpenHashMap<>();
		while (positions.hasNext()) {
			BlockPos blockPos = positions.next();
			ChunkPos chunkPos = ChunkPos.containing(blockPos);
			IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
			IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
			if (config == null)
				continue;
			if (!config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
				continue;
			boolean blockProtected;
			if(blockProtectionCache.containsKey(claim))
				blockProtected = blockProtectionCache.getBoolean(claim);
			else {
				blockProtected =
						blockAccessCheck(
								null, dim, blockPos, config, directDamager,
								accessor, accessorId, true, breaking,
								true) == InteractionTargetResult.PROTECT;
				blockProtectionCache.put(claim, blockProtected);
			}
			if(!blockProtected)
				continue;
			positions.remove();
		}
	}
	
	public boolean onChorusFruitTeleport(IServerData<CM, ?> serverData, Vec3 pos, Entity entity) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		ChunkPos chunkPos = ChunkPos.containing(BlockPos.containing(pos));
		Identifier dim = entity.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig claimConfig = getClaimConfig(playerConfigs, claim, dim);
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(ServerLevelHelper.getServerLevel(entity.level()), accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		if(!checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_EXCEPTION_CHORUS_FRUIT, claimConfig, accessor, accessorId) && !hasChunkAccess(claimConfig, accessor, accessorId, dim, chunkPos.x(), chunkPos.z())) {
			if(entity instanceof ServerPlayer player)
				player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, CANT_CHORUS));
			//OpenPartiesAndClaims.LOGGER.info("stopped {} from teleporting to {}", entity, pos);
			return true;
		}
		return false;
	}

	public void onLightningBolt(IServerData<CM, ?> serverData, LightningBolt bolt) {
		if(!ServerConfig.CONFIG.claimsEnabled.get() || bolt.getCause() == null)
			return;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		Identifier dim = bolt.level().dimension().identifier();
		for(int i = -1; i < 2; i++)
			for(int j = -1; j < 2; j++) {
				ChunkPos chunkPos = new ChunkPos(bolt.chunkPosition().x() + i, bolt.chunkPosition().z() + j);
				IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
				if(i == 0 && j == 0 || claim != null) {//wilderness neighbors don't have to be protected this much
					IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
					if (!checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_EXCEPTION_PLAYER_LIGHTNING, config, bolt.getCause(), null) &&
							!hasChunkAccess(config, bolt.getCause(), null, dim, chunkPos.x(), chunkPos.z()) && !isAllowedStaticFakePlayerAction(serverData, bolt.getCause(), chunkPos.getMiddleBlockPosition(0))) {
						bolt.setVisualOnly(true);
						break;
					}
				}
			}
	}

	public boolean onFireSpread(IServerData<CM, ?> serverData, ServerLevel world, BlockPos pos){
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, ChunkPos.containing(pos));
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig claimConfig = getClaimConfig(playerConfigs, claim, dim);
		return claimConfig.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS) && !claimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_FIRE_SPREAD);
	}

	public boolean onCropTrample(IServerData<CM, ?> serverData, Entity entity, BlockPos pos) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		ChunkPos chunkPos = ChunkPos.containing(pos);
		Identifier dim = entity.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig claimConfig = getClaimConfig(playerConfigs, claim, dim);
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(ServerLevelHelper.getServerLevel(entity.level()), accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor == null ? null : accessor.getUUID();
		}
		return !claimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_CROP_TRAMPLE)
				&& !hasChunkAccess(claimConfig, accessor, accessorId, dim, chunkPos.x(), chunkPos.z());
	}

	public boolean onBucketUse(IServerData<CM, ?> serverData, Entity entity, ServerLevel world, HitResult hitResult, ItemStack itemStack) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		if(entity != null && hasActiveFullPass(entity))//uses custom protection
			return false;
		//just onUseItemAt would work for buckets in "vanilla" as well, but it's better to use the proper bucket event too
		BlockPos pos;
		Direction direction = null;
		if(hitResult instanceof BlockHitResult blockHitResult) {
			pos = blockHitResult.getBlockPos();
			direction = blockHitResult.getDirection();
		} else
			pos = BlockPos.containing(hitResult.getLocation());
		return onUseItemAt(serverData, entity, world, pos, direction, itemStack, null, false, false, true);
	}

	public boolean onUseItemAt(IServerData<CM, ?> serverData, Entity entity, ServerLevel world, BlockPos pos, Direction direction, ItemStack itemStack, InteractionHand hand, boolean itemUseAtTargetAllowed, boolean itemUseAtOffsetAllowed, boolean messages) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		if(completelyDisabledItems.contains(itemStack.getItem())) {
			if(messages && entity instanceof ServerPlayer player)
				player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getDisabledItemMessage(hand, itemStack.getItem())));
			return true;
		}
		if(entity != null && hasActiveFullPass(entity))//uses custom protection
			return false;
		if(!isItemUseRestricted(itemStack))
			return false;
		if(entity instanceof LivingEntity living) {
			if (hand == null)
				hand = living.getItemInHand(InteractionHand.MAIN_HAND) == itemStack ? InteractionHand.MAIN_HAND :
						living.getItemInHand(InteractionHand.OFF_HAND) == itemStack ? InteractionHand.OFF_HAND : null;
			if (additionalBannedItems.contains(itemStack.getItem()) &&
					onItemRightClick(serverData, hand, itemStack, pos, living, false)) {//only configured items on purpose
				if(messages && living instanceof ServerPlayer player)
					player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getApplyItemCloseMessage(hand, itemStack.getItem())));
				return true;
			}
		}
		BlockPos pos2 = null;
		if(direction != null)
			pos2 = pos.offset(direction.getUnitVec3i());
		if(itemUseAtTargetAllowed && pos2 == null)
			return false;
		if(entity instanceof Player && isAllowedStaticFakePlayerAction(serverData, (Player)entity, pos, pos2))
			return false;
		ChunkPos chunkPos = ChunkPos.containing(pos);
		ChunkPos chunkPos2;
		if(!itemUseAtTargetAllowed && applyItemAccessCheck(serverData, chunkPos, entity, world, itemStack)
			|| !itemUseAtOffsetAllowed && pos2 != null && !(chunkPos2 = ChunkPos.containing(pos2)).equals(chunkPos) && applyItemAccessCheck(serverData, chunkPos2, entity, world, itemStack)
				){
			if(messages && entity instanceof ServerPlayer player)
				player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getApplyItemMessage(hand, itemStack.getItem())));
			return true;
		}
		return false;
	}

	private boolean applyItemAccessCheck(IServerData<CM, ?> serverData, ChunkPos chunkPos, Entity entity, ServerLevel world, ItemStack itemStack) {
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(world, accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		return !checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_USE, config, accessor, accessorId) && !hasChunkAccess(config, accessor, accessorId, dim, chunkPos.x(), chunkPos.z())
				&& !isOptionalItemException(serverData, accessor, accessorId, itemStack, world, chunkPos);
	}

	private boolean isOptionalItemException(IServerData<CM, ?> serverData, Entity accessor, UUID accessorId, ItemStack itemStack, ServerLevel world, ChunkPos chunkPos){
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		for (ChunkProtectionExceptionGroup<Item> group : itemExceptionGroups.values()) {
			if (group.contains(itemStack.getItem()) && checkPlayerGroupExceptionOption(group.getPlayerConfigOption(), config, accessor, accessorId))
				return true;
		}
		return false;
	}

	private boolean isOnChunkEdge(BlockPos pos){
		int chunkRelativeX = pos.getX() & 15;
		int chunkRelativeZ = pos.getZ() & 15;
		return isOnChunkEdge(chunkRelativeX, chunkRelativeZ);
	}

	private boolean isOnChunkEdge(int chunkRelativeX, int chunkRelativeZ){
		return chunkRelativeX == 0 || chunkRelativeX == 15 || chunkRelativeZ == 0 || chunkRelativeZ == 15;
	}

	private boolean isProtectionEnabled(IPlayerConfig config, IPlayerConfigOptionSpecAPI<?> option){
		Object value = config.getEffective(option);
		return value instanceof Boolean bool && bool || value instanceof Integer integ && integ > 0;
	}

	private int compareProtectionLevels(IPlayerConfig config1, IPlayerConfig config2, IPlayerConfigOptionSpecAPI<? extends Comparable<?>> option, boolean isExceptionOption){
		Comparable<?> value1 = config1.getEffective(option);
		Comparable<?> value2 = config2.getEffective(option);
		if(value1 instanceof Boolean bool1) {
			int result = bool1.compareTo((Boolean) value2);
			return isExceptionOption ? -result : result;
		}
		Integer int1 = (Integer) value1;
		Integer int2 = (Integer) value2;
		if(int1.equals(int2))
			return 0;
		if(!isExceptionOption) {
			if (int1 > 0 && int2 <= 0)
				return 1;
			if (int2 > 0 && int1 <= 0)
				return -1;
		}
		return int2.compareTo(int1);//purposely reversed because when protection is > 0, lesser value means more protection
	}

	private int comparePlayerGroupExceptions(IPlayerConfig config1, IPlayerConfig config2, IPlayerConfigOptionSpecAPI<String> option){
		String value1 = config1.getEffective(option);
		String value2 = config2.getEffective(option);
		if(value1.equals(value2))
			return 0;
		if(value1.equals(NO_EXCEPTION_ID) || value2.equals(EVERYONE_EXCEPTION_ID))
			return -1;
		if(value1.equals(EVERYONE_EXCEPTION_ID) || value2.equals(NO_EXCEPTION_ID))
			return 1;
		if(value1.equals(PARTY_EXCEPTION_ID) && value2.equals(ALLIES_EXCEPTION_ID))
			return -1;
		//if one of the values is a custom group, then always consider the first one to be of higher exception
		//they can't actually be compared but that is the safer option for how this method is used when checking if something
		//goes from a less protected chunk to a more protected one
		return 1;
	}

	private boolean hitsAnotherClaim(IServerData<CM, ?> serverData, IPlayerChunkClaim fromClaim, IPlayerChunkClaim toClaim,
	                                 IPlayerConfigOptionSpecAPI<Boolean> optionSpec, boolean withBuildCheck,
									 Identifier fromDim, Identifier toDim){
		if(toClaim == null || fromClaim == toClaim || fromClaim != null && fromClaim.isSameClaimType(toClaim))
			return false;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig toClaimConfig = getClaimConfig(playerConfigs, toClaim, toDim);
		if(!toClaimConfig.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS) || optionSpec != null && !isProtectionEnabled(toClaimConfig, optionSpec))
			return false;
		if(fromClaim != null && fromClaim.getPlayerId().equals(toClaim.getPlayerId())){
			IPlayerConfig fromClaimConfig = getClaimConfig(playerConfigs, fromClaim, fromDim);
			if(!fromClaimConfig.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS)
					|| optionSpec != null && compareProtectionLevels(fromClaimConfig, toClaimConfig, optionSpec, false) < 0)
				return true;
			if(withBuildCheck){
				String toClaimItemUseExc = toClaimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_USE);
				if(toClaimItemUseExc.equals(EVERYONE_EXCEPTION_ID) && toClaimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_PLAYERS).equals(EVERYONE_EXCEPTION_ID))
					return false;//basically no building protection, so no point in checking other options

				//options that are likely to affect a player's ability to build in a chunk
				if(comparePlayerGroupExceptions(fromClaimConfig, toClaimConfig, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_PLAYERS) > 0)
					return true;
				if(!toClaimItemUseExc.equals(EVERYONE_EXCEPTION_ID)) {
					if (comparePlayerGroupExceptions(fromClaimConfig, toClaimConfig, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_USE) > 0)
						return true;
					if (compareProtectionLevels(fromClaimConfig, toClaimConfig, PlayerConfigOptions.CLAIM_PROTECTION_NEIGHBOR_CHUNKS_ITEM_USE, false) < 0)
						return true;
				}
				if(comparePlayerGroupExceptions(fromClaimConfig, toClaimConfig, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_MOBS) > 0)
					return true;
				if(comparePlayerGroupExceptions(fromClaimConfig, toClaimConfig, PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_OTHER) > 0)
					return true;
				if(compareProtectionLevels(fromClaimConfig, toClaimConfig, PlayerConfigOptions.CLAIM_PISTON_BARRIER, false) < 0)
					return true;
				for(ChunkProtectionExceptionGroup<Item> itemExceptionGroup : itemExceptionGroups.values()){
					if(comparePlayerGroupExceptions(fromClaimConfig, toClaimConfig, itemExceptionGroup.getPlayerConfigOption()) > 0)
						return true;
				}
				for(ChunkProtectionExceptionGroup<EntityType<?>> entityBarrierGroup : entityBarrierGroups.values()){
					if(comparePlayerGroupExceptions(fromClaimConfig, toClaimConfig, entityBarrierGroup.getPlayerConfigOption()) > 0)
						return true;
				}
				for(ChunkProtectionExceptionGroup<Block> blockExceptionGroup : blockExceptionGroups.values()){
					if((blockExceptionGroup.getType() == ChunkProtectionExceptionType.INTERACTION || blockExceptionGroup.getType() == ChunkProtectionExceptionType.ANY_ITEM_INTERACTION) && comparePlayerGroupExceptions(fromClaimConfig, toClaimConfig, blockExceptionGroup.getPlayerConfigOption()) > 0)
						return true;
				}
			}
			return false;
		}
		return true;
	}

	private boolean hitsAnotherClaim(IServerData<CM, ?> serverData, Level world, BlockPos from, BlockPos to, IPlayerConfigOptionSpecAPI<Boolean> optionSpec, boolean withBuildCheck){
		int fromChunkX = from.getX() >> 4;
		int fromChunkZ = from.getZ() >> 4;
		int toChunkX = to.getX() >> 4;
		int toChunkZ = to.getZ() >> 4;
		if(fromChunkX == toChunkX && fromChunkZ == toChunkZ)
			return false;
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim toClaim = claimsManager.get(dim, toChunkX, toChunkZ);
		IPlayerChunkClaim fromClaim = claimsManager.get(dim, fromChunkX, fromChunkZ);
		return hitsAnotherClaim(serverData, fromClaim, toClaim, optionSpec, withBuildCheck, dim, dim);
	}

	public boolean onFluidSpread(IServerData<CM, ?> serverData, ServerLevel world, BlockPos from, BlockPos to) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		return isOnChunkEdge(from) && hitsAnotherClaim(serverData, world, from, to, PlayerConfigOptions.CLAIM_FLUID_BARRIER, true);
	}

	public boolean onDispenseFrom(IServerData<CM, ?> serverData, ServerLevel serverLevel, BlockPos from) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		if(!isOnChunkEdge(from))
			return false;
		BlockState blockState = serverLevel.getBlockState(from);
		Direction direction = blockState.getValue(DirectionalBlock.FACING);
		BlockPos to = from.relative(direction);
		return isOnChunkEdge(from) && hitsAnotherClaim(serverData, serverLevel, from, to, PlayerConfigOptions.CLAIM_DISPENSER_BARRIER, true);
	}

	private boolean shouldStopPistonPush(IServerData<CM, ?> serverData, ServerLevel world, BlockPos pushPos, int pistonChunkX, int pistonChunkZ, IPlayerChunkClaim pistonClaim){
		int pushChunkX = pushPos.getX() >> 4;
		int pushChunkZ = pushPos.getZ() >> 4;
		if(pushChunkX == pistonChunkX && pushChunkZ == pistonChunkZ)
			return false;
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim pushClaim = claimsManager.get(dim, pushChunkX, pushChunkZ);
		return hitsAnotherClaim(serverData, pistonClaim, pushClaim, PlayerConfigOptions.CLAIM_PISTON_BARRIER, true, dim, dim);
	}

	public boolean onPistonPush(IServerData<CM, ?> serverData, ServerLevel world, List<BlockPos> toPush, List<BlockPos> toDestroy, BlockPos pistonPos, Direction direction, boolean extending) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		IPlayerChunkClaim pistonClaim = claimsManager.get(world.dimension().identifier(), pistonPos);
		int pistonChunkX = pistonPos.getX() >> 4;
		int pistonChunkZ = pistonPos.getZ() >> 4;
		Direction actualDirection = extending ? direction : direction.getOpposite();
		if(toPush.isEmpty() && toDestroy.isEmpty()) {
			BlockPos pushPos = pistonPos.relative(direction);
			if(shouldStopPistonPush(serverData, world, pushPos, pistonChunkX, pistonChunkZ, pistonClaim))
				return true;
			return shouldStopPistonPush(serverData, world, pushPos.relative(actualDirection), pistonChunkX, pistonChunkZ, pistonClaim);
		}
		Iterator<BlockPos> posIterator = Iterators.concat(toPush.iterator(), toDestroy.iterator());
		while(posIterator.hasNext()){
			BlockPos pushPos = posIterator.next();
			if (shouldStopPistonPush(serverData, world, pushPos, pistonChunkX, pistonChunkZ, pistonClaim))
				return true;
			BlockPos pushedToPos = pushPos.relative(actualDirection);
			if (shouldStopPistonPush(serverData, world, pushedToPos, pistonChunkX, pistonChunkZ, pistonClaim))
				return true;
		}
		return false;
	}

	private Object getAccessorInfo(Entity entity){
		Object result;
		if(entity instanceof Projectile){
			result = ((Projectile) entity).getOwner();
		} else if(entity instanceof Vex){
			result = ((Vex) entity).getOwner();
		} else if(entity instanceof EvokerFangs){
			result = ((EvokerFangs) entity).getOwner();
		} else if(entity instanceof AbstractBoat){
			result = entity.getControllingPassenger();
		} else
			result = entityHelper.getOwnerId(entity);
		return result == null ? entity : result;
	}

	public void onEntitiesPushBlock(IServerData<CM, ?> serverData, ServerLevel world, BlockPos pos, Block block, List<? extends Entity> entities) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return;
		Iterator<? extends Entity> iterator = entities.iterator();
		ChunkPos chunkPos = ChunkPos.containing(pos);
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		if(!config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
			return;
		IPlayerConfigOptionSpecAPI<String> blockSpecificOption =
				block instanceof ButtonBlock ?
					PlayerConfigOptions.CLAIM_EXCEPTION_BUTTONS_BY_PROJECTILES :
				block instanceof TargetBlock ?
					PlayerConfigOptions.CLAIM_EXCEPTION_TARGETS_BY_PROJECTILES :
				null;
		if(
				blockSpecificOption != null &&
						EVERYONE_EXCEPTION_ID.equals(config.getEffective(blockSpecificOption))
		)
			return;
		boolean everyoneExceptAccessHavers =
				blockSpecificOption != null &&
						NO_EXCEPTION_ID.equals(config.getEffective(blockSpecificOption));
		Map<UUID, Map<IPlayerConfigOptionSpecAPI<?>, Boolean>> cachedAccessorOptionResults = null;
		boolean isWeighted = block instanceof WeightedPressurePlateBlock;
		boolean isTripwire = block instanceof TripWireBlock;
		while(iterator.hasNext()){
			Entity e = iterator.next();
			if(blockSpecificOption == null && !isWeighted && e.isIgnoringBlockTriggers())//already ignored in vanilla
				continue;
			Entity accessor;
			UUID accessorId;
			Object accessorInfo = getAccessorInfo(e);
			if (accessorInfo instanceof UUID) {
				accessorId = (UUID) accessorInfo;
				accessor = getEntityById(world, accessorId);
			} else {
				accessor = (Entity) accessorInfo;
				accessorId = accessor.getUUID();
			}
			IPlayerConfigOptionSpecAPI<String> entitySpecificOption = blockSpecificOption;
			if(entitySpecificOption == null) {
				if(isTripwire){
					entitySpecificOption =
							e instanceof Player ?
								PlayerConfigOptions.CLAIM_EXCEPTION_TRIPWIRE_BY_PLAYERS :
							e instanceof LivingEntity ?
								PlayerConfigOptions.CLAIM_EXCEPTION_TRIPWIRE_BY_MOBS :
								PlayerConfigOptions.CLAIM_EXCEPTION_TRIPWIRE_BY_OTHER;
				} else {
					entitySpecificOption =
							e instanceof Player ?
								PlayerConfigOptions.CLAIM_EXCEPTION_PLATES_BY_PLAYERS :
							e instanceof LivingEntity ?
								PlayerConfigOptions.CLAIM_EXCEPTION_PLATES_BY_MOBS :
								PlayerConfigOptions.CLAIM_EXCEPTION_PLATES_BY_OTHER;
				}
			}
			Map<IPlayerConfigOptionSpecAPI<?>, Boolean> resultsCachedForAccessor;
			if(cachedAccessorOptionResults != null && (resultsCachedForAccessor = cachedAccessorOptionResults.get(accessorId)) != null){
				Boolean cachedResult = resultsCachedForAccessor.get(entitySpecificOption);
				if(cachedResult != null){
					if(cachedResult)
						iterator.remove();
					continue;
				}
			}
			boolean protect = (everyoneExceptAccessHavers || !checkPlayerGroupExceptionOption(entitySpecificOption, config, accessor, accessorId)) && !hasChunkAccess(config, accessor, accessorId, dim, chunkPos.x(), chunkPos.z());
			if(!protect &&
					(blockSpecificOption == PlayerConfigOptions.CLAIM_EXCEPTION_BUTTONS_BY_PROJECTILES ||
					blockSpecificOption == null && !isWeighted)
			)
				break;//for these blocks 1 allowed entity is enough info
			if(iterator.hasNext()){
				if(cachedAccessorOptionResults == null)
					cachedAccessorOptionResults = new HashMap<>();
				resultsCachedForAccessor = cachedAccessorOptionResults.get(accessorId);
				if(resultsCachedForAccessor == null)
					cachedAccessorOptionResults.put(accessorId, resultsCachedForAccessor = new HashMap<>());
				resultsCachedForAccessor.put(entitySpecificOption, protect);
			}
			if(protect)
				iterator.remove();
		}
	}

	public void onEntitiesCollideWithEntity(IServerData<CM, ?> serverData, Entity entity, List<? extends Entity> collidingEntities){
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return;
		Level level = entity.level();
		ServerLevel serverLevel = ServerLevelHelper.getServerLevel(level);
		if(serverLevel == null)
			return;
		Identifier dim = level.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, entity.chunkPosition());
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		if(!config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
			return;
		if(config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_PLAYERS).equals(EVERYONE_EXCEPTION_ID) &&
				config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_MOBS).equals(EVERYONE_EXCEPTION_ID) &&
				config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_OTHER).equals(EVERYONE_EXCEPTION_ID))
			return;
		Map<UUID, Map<IPlayerConfigOptionSpecAPI<String>, Boolean>> cachedAccessorOptionResults = null;
		Iterator<? extends Entity> iterator = collidingEntities.iterator();
		boolean multipleCollisionsMatter = false;
		while(iterator.hasNext()) {
			Entity collidingEntity = iterator.next();
			Entity accessor;
			UUID accessorId;
			Object accessorInfo = getAccessorInfo(collidingEntity);
			if (accessorInfo instanceof UUID) {
				accessorId = (UUID) accessorInfo;
				accessor = getEntityById(serverLevel, accessorId);
			} else {
				accessor = (Entity) accessorInfo;
				accessorId = accessor.getUUID();
			}
			IPlayerConfigOptionSpecAPI<String> option = getUsedEntityExceptionOption(config, collidingEntity, accessor);
			Map<IPlayerConfigOptionSpecAPI<String>, Boolean> accessorCache;
			if(cachedAccessorOptionResults != null && (accessorCache = cachedAccessorOptionResults.get(accessorId)) != null){
				Boolean cachedResult = accessorCache.get(option);
				if(cachedResult != null) {
					if(cachedResult)
						iterator.remove();
					continue;
				}
			}
			boolean protect = !checkPlayerGroupExceptionOption(option, config, accessor, accessorId) && !hasChunkAccess(config, accessor, accessorId, dim, entity.chunkPosition().x(), entity.chunkPosition().z());
			if(!protect && !multipleCollisionsMatter)
				break;
			if (iterator.hasNext()){
				if (cachedAccessorOptionResults == null)
					cachedAccessorOptionResults = new HashMap<>();
				accessorCache = cachedAccessorOptionResults.get(accessorId);
				if (accessorCache == null)
					cachedAccessorOptionResults.put(accessorId, accessorCache = new HashMap<>());
				accessorCache.put(option, protect);
			}
			if(protect)
				iterator.remove();
		}
	}

	public void onEntityAffectsEntities(IServerData<CM, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData, Entity entity, List<Entity> targets) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return;
		double randomDrop = entity instanceof AbstractBoat && ServerConfig.CONFIG.reducedBoatEntityCollisions.get() ? 0.9 : 0;
		if (randomDrop > 0 && Math.random() < randomDrop) {
			//simple optimization to avoid checking claim permissions every tick
			targets.clear();
			return;
		}
		Iterator<Entity> iterator = targets.iterator();
		while(iterator.hasNext()){
			Entity target = iterator.next();
			if(onEntityInteraction(serverData, null, entity, target, null, null, true, false, true))
				iterator.remove();
		}
	}

	public boolean onEntityPushed(IServerData<CM, IServerParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>> serverData, Entity target, MoverType moverType) {
		if(moverType != MoverType.SHULKER)
			return false;
		return onEntityInteraction(serverData, null, null, target, null, null, true, false, true);
	}

	public boolean onNetherPortal(IServerData<CM, ?> serverData, Entity entity, ServerLevel world, BlockPos pos) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		ChunkPos chunkPos = ChunkPos.containing(pos);
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		if(!config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
			return false;
		if(config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_NETHER_PORTALS_PLAYERS).equals(EVERYONE_EXCEPTION_ID) &&
				config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_NETHER_PORTALS_MOBS).equals(EVERYONE_EXCEPTION_ID) &&
				config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_NETHER_PORTALS_OTHER).equals(EVERYONE_EXCEPTION_ID))
			return false;
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(world, accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		IPlayerConfigOptionSpecAPI<String> option =
				entity instanceof Player ?
						PlayerConfigOptions.CLAIM_EXCEPTION_NETHER_PORTALS_PLAYERS :
				entity instanceof LivingEntity ?
						PlayerConfigOptions.CLAIM_EXCEPTION_NETHER_PORTALS_MOBS :
						PlayerConfigOptions.CLAIM_EXCEPTION_NETHER_PORTALS_OTHER;
		return !checkPlayerGroupExceptionOption(option, config, accessor, accessorId) && !hasChunkAccess(config, accessor, accessorId, dim, chunkPos.x(), chunkPos.z());
	}

	public boolean onRaidSpawn(IServerData<CM, ?> serverData, ServerLevel world, BlockPos pos) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, ChunkPos.containing(pos));
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		return config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS) && !config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_RAIDS);
	}

	public boolean onMobSpawn(IServerData<CM, ?> serverData, Entity entity, double x, double y, double z, EntitySpawnReason spawnReason) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		Identifier dim = entity.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, ChunkPos.containing(BlockPos.containing(x, y, z)));
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		if(!config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
			return false;
		IPlayerConfigOptionSpecAPI<Boolean> option;
		boolean hostile = entityHelper.isHostile(entity);
		if(spawnReason == EntitySpawnReason.SPAWNER){
			if(hostile)
				option = PlayerConfigOptions.CLAIM_EXCEPTION_HOSTILE_SPAWNERS;
			else
				option = PlayerConfigOptions.CLAIM_EXCEPTION_FRIENDLY_SPAWNERS;
		} else {
			if(hostile)
				option = PlayerConfigOptions.CLAIM_EXCEPTION_HOSTILE_NATURAL_SPAWN;
			else
				option = PlayerConfigOptions.CLAIM_EXCEPTION_FRIENDLY_NATURAL_SPAWN;
		}
		return !config.getEffective(option);
	}

	public boolean onProjectileHitSpawnedEntity(IServerData<CM, ?> serverData, Entity projectile, Entity entity) {
		if(!(entity instanceof LivingEntity))//ignoring these for now
			return false;
		if(hasActiveFullPass(projectile))//uses custom protection
			return false;
		Identifier dim = entity.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, entity.chunkPosition());
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(projectile);
		if(accessorInfo instanceof UUID){
			accessorId = (UUID)accessorInfo;
			accessor = getEntityById(ServerLevelHelper.getServerLevel(entity.level()), accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		if(hasChunkAccess(config, accessor, accessorId, dim, entity.chunkPosition().x(), entity.chunkPosition().z()))
			return false;
		IPlayerConfigOptionSpecAPI<String> option = entityHelper.isHostile(entity) ?
				PlayerConfigOptions.CLAIM_EXCEPTION_PROJECTILE_HIT_HOSTILE_SPAWN :
				PlayerConfigOptions.CLAIM_EXCEPTION_PROJECTILE_HIT_FRIENDLY_SPAWN;
		return !checkPlayerGroupExceptionOption(option, config, accessor, accessorId);
	}

	@Override
	public boolean onProjectileHitSpawnedEntity(@Nonnull Entity projectile, @Nonnull Entity entity) {
		fullPassesPaused = true;
		try {
			return onProjectileHitSpawnedEntity(serverData, projectile, entity);
		} finally {
			fullPassesPaused = false;
		}
	}

	public boolean onItemAddedToWorld(IServerData<CM, ?> serverData, ItemEntity itemEntity) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		UUID throwerId = ServerCore.getItemEntityThrower(itemEntity);
		if(throwerId == null)
			return false;
		Identifier dim = itemEntity.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, itemEntity.chunkPosition());
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		if(!config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
			return false;
		Entity thrower = getEntityById(ServerLevelHelper.getServerLevel(itemEntity.level()), throwerId);
		Entity result = shouldPreventToss(config, itemEntity.chunkPosition(), itemEntity, thrower, throwerId, null);
		if(result != itemEntity){
			if(result instanceof Player player && !player.isCreative()) {//causes weird dupe in creative + isn't really necessary to restore items
				ItemStack itemStack = itemEntity.getItem();
				if (!player.addItem(itemStack) && thrower != player && !thrower.chunkPosition().equals(player.chunkPosition()))
					player.drop(itemStack, true, Prediction.SERVER_ONLY);//try dropping the rest from the accessor
			}
			return true;
		}
		return false;
	}

	private Entity shouldPreventToss(IPlayerConfig config, ChunkPos chunkPos, ItemEntity itemEntity, Entity thrower, UUID throwerId, UUID throwerAccessorId){//returns the accessor if protected, or the item entity if not protected
		if(throwerId == null)
			return itemEntity;
		Entity accessor = null;
		UUID accessorId;
		if(throwerAccessorId == null) {
			if (thrower != null) {
				Object accessorInfo = getAccessorInfo(thrower);
				if (accessorInfo instanceof UUID) {
					accessorId = (UUID) accessorInfo;
					accessor = getEntityById(ServerLevelHelper.getServerLevel(itemEntity.level()), accessorId);
				} else {
					accessor = (Entity) accessorInfo;
					accessorId = accessor.getUUID();
				}
			} else
				accessorId = throwerId;
		} else {
			accessorId = throwerAccessorId;
			accessor = getEntityById(ServerLevelHelper.getServerLevel(itemEntity.level()), accessorId);
		}
		Entity usedOptionBase = !config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_TOSS_REDIRECT) ?
				thrower : accessor;
		IPlayerConfigOptionSpecAPI<String> option;
		if(usedOptionBase != null) {
			option = !(usedOptionBase instanceof LivingEntity) ?
					PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_TOSS_OTHER
					: usedOptionBase instanceof Player ?
					PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_TOSS_PLAYERS
					: PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_TOSS_MOBS;
		} else
			option = getToughestPlayerGroupExceptionOption(config, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_TOSS_PLAYERS, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_TOSS_MOBS, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_TOSS_OTHER);
		if(!checkPlayerGroupExceptionOption(option, config, accessor, accessorId) && !hasChunkAccess(config, accessor, accessorId, itemEntity.level().dimension(), chunkPos.x(), chunkPos.z()))
			return accessor;
		return itemEntity;
	}

	private boolean hasADisabledOption(IPlayerConfig config, IPlayerConfigOptionSpecAPI<Boolean> option1, IPlayerConfigOptionSpecAPI<Boolean> option2, IPlayerConfigOptionSpecAPI<Boolean> option3){
		//the used option base is offline; or possibly in another dimension, if it's not a player
		//assume the worst and use the toughest protection
		return !config.getEffective(option1) || !config.getEffective(option2) || !config.getEffective(option3);
	}

	private IPlayerConfigOptionSpecAPI<Boolean> getToughestExceptionOption(IPlayerConfig config, IPlayerConfigOptionSpecAPI<Boolean> playerOption, IPlayerConfigOptionSpecAPI<Boolean> mobOption, IPlayerConfigOptionSpecAPI<Boolean> otherOption){
		if(!config.getEffective(playerOption))
			return playerOption;
		if(!config.getEffective(mobOption))
			return mobOption;
		return otherOption;
	}

	private IPlayerConfigOptionSpecAPI<String> getToughestPlayerGroupExceptionOption(IPlayerConfig config, IPlayerConfigOptionSpecAPI<String> playerOption, IPlayerConfigOptionSpecAPI<String> mobOption, IPlayerConfigOptionSpecAPI<String> otherOption){
		//The used option base is null, so offline; or possibly in another dimension, if it's not a player.
		//Assume the worst and use the toughest protection.
		//When the used option base is null, then it must also be the used accessor, as there is no way to go further
		//from null. The accessor is null. This implies the following best course of action:

		//If the player option is not Every, then use that because non-player accessor UUIDs will never be included in that,
		//and for offline players it will be the correct option to check, in case their UUID is included in the group.
		//Otherwise, can use any option that isn't Every.
		//If all options are set to Every, then it doesn't matter which one is used.
		if(playerOption != null) {
			String playerValue = config.getEffective(playerOption);
			if (!EVERYONE_EXCEPTION_ID.equals(playerValue))
				return playerOption;
		}
		if(mobOption == null)
			return otherOption;//definitely not null because there's no point to call this method with 2 null options
		if(otherOption == null)
			return mobOption;
		String mobValue = config.getEffective(mobOption);
		if(!EVERYONE_EXCEPTION_ID.equals(mobValue))
			return mobOption;
		return otherOption;
	}

	public boolean onLivingLootEntity(IServerData<CM, ?> serverData, LivingEntity livingEntity, Entity lootEntity, DamageSource source){
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		Entity accessor;
		UUID accessorId;
		boolean noKiller = source.getEntity() == null || source.getEntity() == livingEntity;
		Object accessorInfo = getAccessorInfo(noKiller ? livingEntity : source.getEntity());
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(ServerLevelHelper.getServerLevel(lootEntity.level()), accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		if(lootEntity instanceof ItemEntity itemEntity)
			itemEntity.setThrower(livingEntity);
		ServerCore.setLootOwner(lootEntity, accessorId);
		if(livingEntity instanceof Player) {
			ServerCore.setDeadPlayer(lootEntity, livingEntity.getUUID());
			return false;
		}
		Identifier dim = lootEntity.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, lootEntity.chunkPosition());
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		if(!config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS))
			return false;
		return shouldStopMobLoot(config, lootEntity.level().dimension(), lootEntity.chunkPosition(), accessor, accessorId) &&
				(!(accessor instanceof Player player) || !isAllowedStaticFakePlayerAction(serverData, player, lootEntity.blockPosition()));
	}

	private boolean shouldStopMobLoot(IPlayerConfig config, ResourceKey<Level> dim, ChunkPos chunkPos, Entity accessor, UUID accessorId){
		return !hasChunkAccess(config, accessor, accessorId, dim, chunkPos.x(), chunkPos.z()) && !checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_EXCEPTION_MOB_LOOT, config, accessor, accessorId);
	}

	public boolean onEntityPickup(IServerData<CM, ?> serverData, Entity entity, Entity pickedEntity, UUID pickedEntityThrowerId, UUID pickedEntityOwnerId, Map<Entity, Set<ChunkPos>> cantPickupCache, TriFunction<IPlayerConfig, Entity, Entity, IPlayerConfigOptionSpecAPI<String>> exceptionOptionGetter) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		if(entity.getUUID().equals(pickedEntityThrowerId) || entity.getUUID().equals(pickedEntityOwnerId) ||
				entity.getUUID().equals(ServerCore.getLootOwner(pickedEntity)) || hasActiveFullPass(entity))
			return false;
		ChunkPos chunkPos = pickedEntity.chunkPosition();
		Set<ChunkPos> cantPickupCached = cantPickupCache.get(entity);//avoiding rechecking every tick for a billion pickupable items in the same chunk
		if(cantPickupCached != null && cantPickupCached.contains(chunkPos))
			return true;
		Identifier dim = pickedEntity.level().dimension().identifier();
		IPlayerChunkClaim claim = claimsManager.get(dim, chunkPos);
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
		UUID deadPlayerId = ServerCore.getDeadPlayer(pickedEntity);
		if(deadPlayerId != null){
			Entity deadPlayer = getEntityById(ServerLevelHelper.getServerLevel(pickedEntity.level()), deadPlayerId);
			if(checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_PROTECTION_PLAYER_DEATH_LOOT, config, deadPlayer, deadPlayerId))
				return true;
		}
		boolean shouldPrevent = false;
		Entity accessor;
		UUID accessorId;
		Object accessorInfo = getAccessorInfo(entity);
		if (accessorInfo instanceof UUID) {
			accessorId = (UUID) accessorInfo;
			accessor = getEntityById(ServerLevelHelper.getServerLevel(entity.level()), accessorId);
		} else {
			accessor = (Entity) accessorInfo;
			accessorId = accessor.getUUID();
		}
		if(isAllowedToGrief(entity, accessor, accessorId, config, true, entitiesAllowedToGriefDroppedItems, null, droppedItemAccessEntityGroups))
			return false;
		if(config.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS)) {
			if (!hasChunkAccess(config, accessor, accessorId, dim, chunkPos.x(), chunkPos.z())) {
				IPlayerConfigOptionSpecAPI<String> usedOption = exceptionOptionGetter.apply(config, entity, accessor);
				shouldPrevent = !checkPlayerGroupExceptionOption(usedOption, config, accessor, accessorId);
			}
		}
		if(!shouldPrevent && !(entity instanceof Player)){
			ChunkPos entityChunkPos = entity.chunkPosition();
			if(!chunkPos.equals(entityChunkPos)) {
				//Additional check to stop mobs pulling dropped items into a protected claim through a barrier.
				//Foxes pick items up and then throw away some at their own position.
				//Not all item dropping is considered to be tossing, and tamed/owned mobs have the permission to toss
				//items inside their owner's claims, which is why this can be a problem.
				//And, if there is an item barrier, then you probably don't want anything inside the protected chunks to
				//be able to pick the items up either.
				//
				//This does not prevent mobs from leaving the protected chunks, picking items up, going back in and dropping them though.
				//In that case item toss protection is all you have, but it doesn't stop mobs tamed by the claim owner.
				IPlayerChunkClaim entityPosClaim = claimsManager.get(dim, entityChunkPos);
				IPlayerConfig entityPosConfig = getClaimConfig(playerConfigs, entityPosClaim, dim);
				if(entityPosConfig != config)
					shouldPrevent = shouldPreventEntityChunkEntry(serverData, playerConfigs, entityPosClaim, claim, entityPosConfig, config, pickedEntity, entityChunkPos, chunkPos);
			}
		}
		if(shouldPrevent){
			if (cantPickupCached == null) {
				cantPickupCached = new HashSet<>();
				cantPickupCache.put(entity, cantPickupCached);
			}
			cantPickupCached.add(chunkPos);
		}
		return shouldPrevent;
	}

	public boolean onItemPickup(IServerData<CM, ?> serverData, Entity entity, ItemEntity itemEntity) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		if(entity.getUUID().equals(ServerCore.getThrowerAccessor(itemEntity)))
			return false;
		return onEntityPickup(serverData, entity, itemEntity, ServerCore.getItemEntityThrower(itemEntity), ServerCore.getItemEntityOwner(itemEntity), cantPickupItemsInTickCache, usedDroppedItemExceptionOptionGetter);
	}

	@Override
	public boolean onItemPickup(@Nonnull Entity entity, @Nonnull ItemEntity itemEntity) {
		try {
			fullPassesPaused = true;
			return onItemPickup(serverData, entity, itemEntity);
		} finally {
			fullPassesPaused = false;
		}
	}

	private IPlayerConfigOptionSpecAPI<String> getUsedDroppedItemProtectionOption(IPlayerConfig config, Entity entity, Entity accessor){
		Entity usedOptionBase = !(entity instanceof Player) && config.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_REDIRECT) ?
				accessor : entity;
		if(usedOptionBase == null)
			return getToughestPlayerGroupExceptionOption(config, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_PLAYERS, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_MOBS, null);
		return usedOptionBase instanceof Player ?
				PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_PLAYERS :
				PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_MOBS;
	}

	public boolean onEntityMerge(IServerData<CM, ?> serverData, Entity first, UUID firstThrower, UUID firstOwner, Entity second, UUID secondThrower, UUID secondOwner, IPlayerConfigOptionSpecAPI<String> playerOption, IPlayerConfigOptionSpecAPI<String> mobOption, IPlayerConfigOptionSpecAPI<Boolean> redirectOption){
		//needs to reflect any future changes to item pickup protection
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		ChunkPos firstChunkPos = first.chunkPosition();
		Identifier dim = first.level().dimension().identifier();
		IPlayerChunkClaim firstClaim = claimsManager.get(dim, firstChunkPos);
		IPlayerConfig firstConfig = getClaimConfig(playerConfigs, firstClaim, dim);
		boolean differentThrower = !Objects.equals(firstThrower, secondThrower);
		boolean differentOwner =  !Objects.equals(firstOwner, secondOwner);
		boolean differentLootOwner = !Objects.equals(ServerCore.getLootOwner(first), ServerCore.getLootOwner(second));
		boolean firstProtected = firstConfig.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS);
		String firstItemPlayerException = !firstProtected ? EVERYONE_EXCEPTION_ID : firstConfig.getEffective(playerOption);
		String firstItemMobsException = !firstProtected || mobOption == null ? EVERYONE_EXCEPTION_ID : firstConfig.getEffective(mobOption);
		if(differentThrower || differentOwner || differentLootOwner) {
			if(!firstItemPlayerException.equals(EVERYONE_EXCEPTION_ID) || !firstItemMobsException.equals(EVERYONE_EXCEPTION_ID))
				return true;
			//if dead player ID exists it will be the same as thrower
			UUID firstDeadPlayerId = ServerCore.getDeadPlayer(first);
			if (firstDeadPlayerId != null) {
				Entity firstDeadPlayer = getEntityById(ServerLevelHelper.getServerLevel(first.level()), firstDeadPlayerId);
				if (checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_PROTECTION_PLAYER_DEATH_LOOT, firstConfig, firstDeadPlayer, firstDeadPlayerId))
					return true;
			}
			UUID secondDeadPlayerId = ServerCore.getDeadPlayer(second);
			if (secondDeadPlayerId != null) {
				Entity secondDeadPlayer = getEntityById(ServerLevelHelper.getServerLevel(first.level()), secondDeadPlayerId);
				if (checkPlayerGroupExceptionOption(PlayerConfigOptions.CLAIM_PROTECTION_PLAYER_DEATH_LOOT, firstConfig, secondDeadPlayer, secondDeadPlayerId))
					return true;
			}
		}

		ChunkPos secondChunkPos = second.chunkPosition();
		if(secondChunkPos.equals(firstChunkPos))
			return false;
		IPlayerChunkClaim secondClaim = claimsManager.get(dim, secondChunkPos);
		if(firstClaim == secondClaim)
			return false;
		IPlayerConfig secondConfig = getClaimConfig(playerConfigs, secondClaim, dim);
		if(firstConfig == secondConfig)
			return false;
		UUID firstClaimOwner = firstConfig.getPlayerId();
		UUID secondClaimOwner = secondConfig.getPlayerId();
		boolean sameClaimOwner = Objects.equals(firstClaimOwner, secondClaimOwner);
		boolean secondProtected = secondConfig.getEffective(PlayerConfigOptions.PROTECT_CLAIMED_CHUNKS);
		String secondItemPlayerException = !secondProtected ? EVERYONE_EXCEPTION_ID : secondConfig.getEffective(playerOption);
		if(!firstItemPlayerException.equals(secondItemPlayerException) ||
				!sameClaimOwner && !secondItemPlayerException.equals(NO_EXCEPTION_ID) && !secondItemPlayerException.equals(EVERYONE_EXCEPTION_ID))//local player group-based protection still matters even if it's the same ID
			return true;
		String secondItemMobsException = !secondProtected || mobOption == null ? EVERYONE_EXCEPTION_ID : secondConfig.getEffective(mobOption);
		if(!firstItemMobsException.equals(secondItemMobsException) ||
				!sameClaimOwner && !secondItemMobsException.equals(NO_EXCEPTION_ID) && !secondItemMobsException.equals(EVERYONE_EXCEPTION_ID))//local player group-based protection still matters even if it's the same ID
			return true;
		if(!firstItemPlayerException.equals(firstItemMobsException) && redirectOption != null) {//redirect matters
			boolean firstItemProtectionRedirect = firstConfig.getEffective(redirectOption);
			boolean secondItemProtectionRedirect = secondConfig.getEffective(redirectOption);
			if (firstItemProtectionRedirect != secondItemProtectionRedirect)
				return true;
		}
		//death loot is further protected by the entity barrier vvv along with some other stuff
		return shouldPreventEntityChunkEntry(serverData, playerConfigs, firstClaim, secondClaim, firstConfig, secondConfig, second, firstChunkPos, secondChunkPos);
	}

	public boolean onItemStackMerge(IServerData<CM, ?> serverData, ItemEntity first, ItemEntity second) {
		return onEntityMerge(serverData, first, ServerCore.getItemEntityThrower(first), ServerCore.getItemEntityOwner(first), second, ServerCore.getItemEntityThrower(second), ServerCore.getItemEntityOwner(second), PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_PLAYERS, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_MOBS, PlayerConfigOptions.CLAIM_EXCEPTION_ITEM_PICKUP_REDIRECT);
	}

	public boolean onExperiencePickup(IServerData<CM, ?> serverData, ExperienceOrb orb, Player player) {
		return onEntityPickup(serverData, player, orb, null, null, cantPickupXPInTickCache, usedExperienceOrbExceptionOptionGetter);
	}

	public boolean onExperienceMerge(IServerData<CM, ?> serverData, ExperienceOrb from, ExperienceOrb into) {
		return onEntityMerge(serverData, into, null, null, from, null, null, PlayerConfigOptions.CLAIM_EXCEPTION_XP_PICKUP, null, null);
	}

	public boolean onProjectileEntityImpact(IServerData<CM, ?> serverData, Projectile projectile, EntityHitResult hitResult){
		boolean shouldProtect = onEntityInteraction(serverData, projectile.getOwner(), projectile, hitResult.getEntity(), null, null, false, false, false);
		if(shouldProtect && projectile.getOwner() instanceof ServerPlayer player)
			player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getProjectileEntityImpactMessage(hitResult.getEntity(), projectile.getType())));
		return shouldProtect;
	}

	public boolean onProjectileBlockImpact(IServerData<CM, ?> serverData, Projectile projectile, BlockHitResult hitResult){
		ServerLevel world = ServerLevelHelper.getServerLevel(projectile.level());
		if(world == null)
			return false;
		//null block state so that block exceptions don't affect this
		boolean shouldProtect = onBlockInteraction(serverData, null, projectile, null, null, world, hitResult.getBlockPos(), null, false, false);
		if(!shouldProtect) {
			BlockPos offPos = hitResult.getBlockPos().offset(hitResult.getDirection().getUnitVec3i());
			shouldProtect = onBlockInteraction(serverData, null, projectile, null, null, world, offPos, null, false, false);
		}
		if(shouldProtect && projectile.getOwner() instanceof ServerPlayer player)
			player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, getProjectileBlockImpactMessage(projectile.getType())));
		return shouldProtect;
	}

	public boolean onProjectileImpact(IServerData<CM, ?> serverData, Projectile projectile, HitResult hitResult) {
		boolean result = false;
		if(hitResult instanceof EntityHitResult entityHitResult)
			result = onProjectileEntityImpact(serverData, projectile, entityHitResult);
		else if(hitResult instanceof BlockHitResult blockHitResult)
			result = onProjectileBlockImpact(serverData, projectile, blockHitResult);
		if(result)
			projectile.discard();
		return result;
	}

	public void setThrowerAccessor(ItemEntity itemEntity) {
		//prevents protection circumvention (mostly entity barrier) when changing the owner of the thrower
		UUID throwerId = ServerCore.getItemEntityThrower(itemEntity);
		Entity thrower = getEntityById(ServerLevelHelper.getServerLevel(itemEntity.level()), throwerId);
		UUID accessorId;
		if(thrower != null){
			Object accessorInfo = getAccessorInfo(thrower);
			if (accessorInfo instanceof UUID)
				accessorId = (UUID) accessorInfo;
			else
				accessorId = ((Entity) accessorInfo).getUUID();
		} else
			accessorId = throwerId;
		ServerCore.setThrowerAccessor(itemEntity, accessorId);
	}

	private Entity getEntityById(ServerLevel world, UUID id){
		if(world == null)
			return null;
		Entity result = world.getServer().getPlayerList().getPlayer(id);
		return result != null ? result : world.getEntity(id);
	}

	private boolean onPosAffectedByAnotherPos(IServerData<CM, ?> serverData, IPlayerChunkClaim toClaim, IPlayerChunkClaim fromClaim, Identifier toDim, Identifier fromDim, boolean affectsBlocks, boolean affectsEntities) {
		if(!hitsAnotherClaim(serverData, fromClaim, toClaim, null, true, fromDim, toDim))
			return false;
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		IPlayerConfig posClaimConfig = getClaimConfig(playerConfigs, toClaim, toDim);
		if(affectsBlocks && !posClaimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_BLOCKS_BY_OTHER).equals(EVERYONE_EXCEPTION_ID))
			return true;
		return affectsEntities && !posClaimConfig.getEffective(PlayerConfigOptions.CLAIM_EXCEPTION_ENTITIES_BY_OTHER).equals(EVERYONE_EXCEPTION_ID);
	}

	private boolean onPosAffectedByAnotherPos(IServerData<CM, ?> serverData, ServerLevel world, IPlayerChunkClaim toClaim, int toChunkX, int toChunkZ, int fromChunkX, int fromChunkZ, boolean affectsBlocks, boolean affectsEntities) {
		if(toChunkX == fromChunkX && toChunkZ == fromChunkZ)
			return false;
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim anchorClaim = claimsManager.get(dim, fromChunkX, fromChunkZ);
		return onPosAffectedByAnotherPos(serverData, toClaim, anchorClaim, dim, dim, affectsBlocks, affectsEntities);
	}

	public boolean onPosAffectedByAnotherPos(IServerData<CM, ?> serverData, ServerLevel toWorld, int toChunkX, int toChunkZ, ServerLevel fromWorld, int fromChunkX, int fromChunkZ, boolean includeWilderness, boolean affectsBlocks, boolean affectsEntities) {
		if(toChunkX == fromChunkX && toChunkZ == fromChunkZ)
			return false;
		Identifier toDim = toWorld.dimension().identifier();
		IPlayerChunkClaim toClaim = claimsManager.get(toDim, toChunkX, toChunkZ);
		if(!includeWilderness && toClaim == null)
			return false;
		Identifier fromDim = fromWorld.dimension().identifier();
		IPlayerChunkClaim fromClaim = claimsManager.get(fromDim, fromChunkX, fromChunkZ);
		return onPosAffectedByAnotherPos(serverData, toClaim, fromClaim, toDim, fromDim, affectsBlocks, affectsEntities);
	}

	@Override
	public boolean onPosAffectedByAnotherPos(@Nonnull ServerLevel toWorld, @Nonnull ChunkPos toChunk, @Nonnull ServerLevel fromWorld, @Nonnull ChunkPos fromChunk, boolean includeWilderness, boolean affectsBlocks, boolean affectsEntities) {
		try {
			fullPassesPaused = true;
			return onPosAffectedByAnotherPos(serverData, toWorld, toChunk.x(), toChunk.z(), fromWorld, fromChunk.x(), fromChunk.z(), includeWilderness, affectsBlocks, affectsEntities);
		} finally {
			fullPassesPaused = false;
		}
	}

	private boolean onBlockBounds(IServerData<CM, ?> serverData, BlockPos from, BlockPos to, ServerPlayer player) {
		ServerLevel level = player.level();
		IPlayerConfigManager playerConfigs = serverData.getPlayerConfigManager();
		int fromChunkX = from.getX() >> 4;
		int fromChunkZ = from.getZ() >> 4;
		int toChunkX = to.getX() >> 4;
		int toChunkZ = to.getZ() >> 4;
		int minChunkX = Math.min(fromChunkX, toChunkX);
		int minChunkZ = Math.min(fromChunkZ, toChunkZ);
		int maxChunkX = Math.max(fromChunkX, toChunkX);
		int maxChunkZ = Math.max(fromChunkZ, toChunkZ);
		Identifier dim = level.dimension().identifier();
		for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
			for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
				IPlayerChunkClaim claim = claimsManager.get(dim, chunkX, chunkZ);
				IPlayerConfig config = getClaimConfig(playerConfigs, claim, dim);
				if(!hasChunkAccess(config, player, player.getUUID(), dim, chunkX, chunkZ))
					return true;
			}
		}
		return false;
	}

	private boolean onBlockBoundsFromAnchor(IServerData<CM, ?> serverData, ServerLevel level, BlockPos from, BlockPos to, BlockPos anchor) {
		Identifier dim = level.dimension().identifier();
		IPlayerChunkClaim anchorClaim = claimsManager.get(dim, ChunkPos.containing(anchor));
		int fromChunkX = from.getX() >> 4;
		int fromChunkZ = from.getZ() >> 4;
		int toChunkX = to.getX() >> 4;
		int toChunkZ = to.getZ() >> 4;
		int minChunkX = Math.min(fromChunkX, toChunkX);
		int minChunkZ = Math.min(fromChunkZ, toChunkZ);
		int maxChunkX = Math.max(fromChunkX, toChunkX);
		int maxChunkZ = Math.max(fromChunkZ, toChunkZ);
		for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
			for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
				IPlayerChunkClaim claim = claimsManager.get(dim, chunkX, chunkZ);
				if(onPosAffectedByAnotherPos(serverData, claim, anchorClaim, dim, dim, true, true))
					return true;
			}
		}
		return false;
	}

	public boolean onCreateMod(IServerData<CM, ?> serverData, ServerLevel world, int posChunkX, int posChunkZ, @Nullable BlockPos sourceOrAnchor, boolean checkNeighborBlocks, boolean affectsBlocks, boolean affectsEntities) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		Identifier dim = world.dimension().identifier();
		IPlayerChunkClaim posClaim = claimsManager.get(dim, posChunkX, posChunkZ);
		if(posClaim == null)//wilderness not protected
			return false;
		if(sourceOrAnchor == null)
			return onPosAffectedByAnotherPos(serverData, posClaim, null, dim, dim, affectsBlocks, affectsEntities);

		int anchorChunkRelativeX = sourceOrAnchor.getX() & 15;
		int anchorChunkRelativeZ = sourceOrAnchor.getZ() & 15;
		int anchorChunkX = sourceOrAnchor.getX() >> 4;
		int anchorChunkZ = sourceOrAnchor.getZ() >> 4;
		if(!checkNeighborBlocks || !isOnChunkEdge(sourceOrAnchor))
			return onPosAffectedByAnotherPos(serverData, world, posClaim, posChunkX, posChunkZ, anchorChunkX, anchorChunkZ, affectsBlocks, affectsEntities);

		//checking neighbor blocks as the effective anchor positions because the anchor is often offset by 1 block
		int fromChunkOffX = anchorChunkRelativeX == 0 ? -1 : 0;
		int toChunkOffX = anchorChunkRelativeX == 15 ? 1 : 0;
		int fromChunkOffZ = anchorChunkRelativeZ == 0 ? -1 : 0;
		int toChunkOffZ = anchorChunkRelativeZ == 15 ? 1 : 0;
		for(int offX = fromChunkOffX; offX <= toChunkOffX; offX++)
			for(int offZ = fromChunkOffZ; offZ <= toChunkOffZ; offZ++){
				int effectiveAnchorChunkX = anchorChunkX + offX;
				int effectiveAnchorChunkZ = anchorChunkZ + offZ;
				if(onPosAffectedByAnotherPos(serverData, world, posClaim, posChunkX, posChunkZ, effectiveAnchorChunkX, effectiveAnchorChunkZ, affectsBlocks, affectsEntities))
					return true;
			}
		return false;
	}

	public <E> boolean onCreateModAffectPositionedObjects(IServerData<CM, ?> serverData, ServerLevel world, List<E> objects, Function<E, ChunkPos> positionGetter, BlockPos contraptionAnchor, boolean checkNeighborBlocks, boolean removeInvalid, boolean affectsBlocks, boolean affectsEntities) {
		if(!ServerConfig.CONFIG.claimsEnabled.get())
			return false;
		Iterator<E> objectIterator = objects.iterator();
		if(!objectIterator.hasNext())
			return false;
		HashMap<ChunkPos, Boolean> chunkCache = new HashMap<>();
		boolean result = false;
		while(objectIterator.hasNext()){
			E object = objectIterator.next();
			ChunkPos objectChunkPos = positionGetter.apply(object);
			Boolean cachedValue = chunkCache.get(objectChunkPos);
			if(cachedValue != null) {
				if(cachedValue)
					objectIterator.remove();
				continue;
			}
			boolean shouldProtect = onCreateMod(serverData, world, objectChunkPos.x(), objectChunkPos.z(), contraptionAnchor, checkNeighborBlocks, affectsBlocks, affectsEntities);
			if(shouldProtect) {
				result = true;
				if(!removeInvalid)
					break;
				objectIterator.remove();
			}
			chunkCache.put(objectChunkPos, shouldProtect);
		}
		return result;
	}

	public boolean onCreateGlueSelection(IServerData<CM, ?> serverData, BlockPos from, BlockPos to, ServerPlayer player) {
		if(onBlockBounds(serverData, from, to, player)){
			player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, CANT_USE_SUPER_GLUE));
			return true;
		}
		return false;
	}

	public boolean onCreateGlueRemoval(IServerData<CM, ?> serverData, int entityId, ServerPlayer player) {
		ServerLevel level = player.level();
		Entity superGlueEntity = level.getEntity(entityId);
		return superGlueEntity != null && onCreateGlueEntity(serverData, superGlueEntity, player);
	}

	public boolean onCreateGlueEntity(IServerData<CM, ?> serverData, Entity superGlueEntity, ServerPlayer player) {
		AABB boundingBox = superGlueEntity.getBoundingBox();
		BlockPos minPos = BlockPos.containing(boundingBox.minX, boundingBox.minY, boundingBox.minZ);
		BlockPos maxPos = BlockPos.containing(boundingBox.maxX - 1, boundingBox.maxY - 1, boundingBox.maxZ - 1);
		if(onBlockBounds(serverData, minPos, maxPos, player)){
			player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, CANT_REMOVE_SUPER_GLUE));
			return true;
		}
		return false;
	}

	public boolean onCreateGlueEntityFromAnchor(IServerData<CM, ?> serverData, Entity superGlueEntity, BlockPos anchor) {
		ServerLevel level = ServerLevelHelper.getServerLevel(superGlueEntity.level());
		AABB boundingBox = superGlueEntity.getBoundingBox();
		BlockPos minPos = BlockPos.containing(boundingBox.minX, boundingBox.minY, boundingBox.minZ);
		BlockPos maxPos = BlockPos.containing(boundingBox.maxX - 1, boundingBox.maxY - 1, boundingBox.maxZ - 1);
		int fromChunkX = minPos.getX() >> 4;
		int fromChunkZ = minPos.getZ() >> 4;
		int toChunkX = maxPos.getX() >> 4;
		int toChunkZ = maxPos.getZ() >> 4;
		int minChunkX = Math.min(fromChunkX, toChunkX);
		int minChunkZ = Math.min(fromChunkZ, toChunkZ);
		int maxChunkX = Math.max(fromChunkX, toChunkX);
		int maxChunkZ = Math.max(fromChunkZ, toChunkZ);
		for(int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++)
			for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++)
				if(onCreateMod(serverData, level, chunkX, chunkZ, anchor, true, true, false))
					return true;
		return false;
	}

	private boolean shouldBlockClaimAccessForGoingOverLimit(UUID claimOwnerId, Entity accessor){
		if(!(accessor instanceof ServerPlayer player))
			return false;
		if(player.nameAndId().name() == null)//some broken fake players have a null name (Ars Nouveau 1.19.2 and 1.20.1)
			return false;
		if(CommandPermissionLevels.LEVEL_GAMEMASTERS.check(player.permissions()))
			return false;
		ServerPlayerData playerData = (ServerPlayerData) ServerPlayerData.from(player);
		MinecraftServer server = ServerLevelHelper.getServer(player);
		if(server.getTickCount() == playerData.getAllowedClaimAccessOverLimitTick())//allowing all within the same tick for when an action has many checks
			return false;
		if(claimsManager.getPermissionHandler().playerHasAdminModePermission(player))
			return false;
		IPlayerConfigManager configManager = serverData.getPlayerConfigManager();
		IPlayerConfig claimOwnerConfig = configManager.getLoadedConfig(claimOwnerId);
		boolean result = ServerPlayerConfigUtils.isOverEitherClaimingLimit(claimOwnerConfig, player.level().dimension().identifier());
		if(!result) {
			IPlayerConfig accessorConfig = configManager.getLoadedConfig(accessor.getUUID());
			result = ServerPlayerConfigUtils.isOverEitherClaimingLimit(accessorConfig, player.level().dimension().identifier());
		}
		if(!result)
			return false;
		long time = System.currentTimeMillis();
		int accessCooldownMinutes = ServerConfig.CONFIG.overLimitClaimAccessCooldown.get();
		IServerPlayerClaimInfo<?> accessorClaimInfo = claimsManager.getPlayerInfo(accessor.getUUID());//storing the access time here so it doesn't reset on relog
		if(time - accessorClaimInfo.getLastAllowedClaimAccessOverLimitTime() > 60000L * accessCooldownMinutes) {
			accessorClaimInfo.setLastAllowedClaimAccessOverLimitTime(time);
			playerData.setAllowedClaimAccessOverLimitTick(server.getTickCount());
			return false;
		}
		if(time - playerData.getLastClaimsOverLimitMessageTime() > 5000) {
			Component unadaptedMessage = Component.translatable("gui.xaero_pac_blocked_for_going_over_claim_limit", accessCooldownMinutes)
					.withStyle(ChatFormatting.RED);
			player.sendSystemMessage(serverData.getAdaptiveLocalizer().getFor(player, unadaptedMessage));
			playerData.setLastClaimsOverLimitMessageTime(time);
		}
		return true;
	}

	private Component getUseItemMessage(InteractionHand hand, Item item){
		return getInteractMessage(
				hand, Registries.ITEM, item,
				"gui.xaero_claims_protection_use_item",
				"gui.xaero_claims_protection_use_item_any"
		);
	}

	private Component getApplyItemMessage(InteractionHand hand, Item item){
		return getInteractMessage(
				hand, Registries.ITEM, item,
				"gui.xaero_claims_protection_interact_item_apply",
				"gui.xaero_claims_protection_interact_item_apply_any"
		);
	}

	private Component getApplyItemCloseMessage(InteractionHand hand, Item item){
		return getInteractMessage(
				hand, Registries.ITEM, item,
				"gui.xaero_claims_protection_interact_item_apply_too_close",
				"gui.xaero_claims_protection_interact_item_apply_any"//not an accident that it's the same as for getApplyItemMessage
		);
	}

	private Component getInteractEntityMessage(InteractionHand hand, EntityType<?> entityType){
		return getInteractMessage(
				hand, Registries.ENTITY_TYPE, entityType,
				entityType == EntityTypes.PLAYER ?
						"gui.xaero_claims_protection_interact_player" : "gui.xaero_claims_protection_interact_entity",
				entityType == EntityTypes.PLAYER ?
						"gui.xaero_claims_protection_interact_player_any" : "gui.xaero_claims_protection_interact_entity_any"
		);
	}

	private Component getDisabledEntityMessage(EntityType<?> entityType){
		return getInteractMessage(
				null, Registries.ENTITY_TYPE, entityType,
				null,
				"gui.xaero_claims_protection_entity_disabled"
		);
	}

	private Component getDisabledItemMessage(InteractionHand hand, Item item){
		return getInteractMessage(
				hand, Registries.ITEM, item,
				"gui.xaero_claims_protection_item_disabled",
				"gui.xaero_claims_protection_item_disabled_any"
		);
	}

	private Component getInteractBlockMessage(InteractionHand hand, BlockState blockState){
		return getInteractBlockMessage(hand, blockState.getBlock());
	}

	private Component getInteractBlockMessage(InteractionHand hand, Block block){
		return getInteractMessage(
				hand, Registries.BLOCK, block,
				"gui.xaero_claims_protection_interact_block",
				"gui.xaero_claims_protection_interact_block_any"
		);
	}

	private Component getDisabledBlockMessage(Block block){
		return getInteractMessage(
				null, Registries.BLOCK, block,
				null,
				"gui.xaero_claims_protection_block_disabled"
		);
	}

	private Component getProjectileBlockImpactMessage(EntityType<?> entityType){
		return getInteractMessage(
				null, Registries.ENTITY_TYPE, entityType,
				null,
				"gui.xaero_claims_protection_projectile_hit_block"
		);
	}

	private Component getProjectileEntityImpactMessage(Entity hitEntity, EntityType<?> entityType){
		return getInteractMessage(
				null, Registries.ENTITY_TYPE, entityType,
				null,
				hitEntity instanceof Player ? "gui.xaero_claims_protection_projectile_hit_player" :
						"gui.xaero_claims_protection_projectile_hit_entity"
		);
	}

	private <T> Component getInteractMessage(
			InteractionHand hand,
			ResourceKey<? extends Registry<? extends T>> registryKey,
			T object,
			String messageKey,
			String messageAnyKey
	){
		Identifier objectKey = getRegistry(registryKey).getKey(object);
		String objectKeyString = objectKey == null ? "null" : objectKey.toString();
		MutableComponent result;
		if(hand == null || messageKey == null)
			result = Component.translatable(messageAnyKey, objectKeyString);
		else
			result = Component.translatable(
					messageKey,
					hand == InteractionHand.MAIN_HAND ? MAIN_HAND : OFF_HAND,
					objectKeyString
			);
		result = result.withStyle(s -> s.withColor(ChatFormatting.RED));
		return result;
	}

	private <T> Registry<T> getRegistry(ResourceKey<? extends Registry<? extends T>> registryKey){
		return serverData.getServer().registryAccess().lookupOrThrow(registryKey);
	}

	public void updateTagExceptions(MinecraftServer server){
		friendlyEntityList.updateTagExceptions(server);
		hostileEntityList.updateTagExceptions(server);
		forcedInteractionExceptionBlocks.updateTagExceptions(server);
		forcedBreakExceptionBlocks.updateTagExceptions(server);
		requiresEmptyHandBlocks.updateTagExceptions(server);
		forcedAllowAnyItemBlocks.updateTagExceptions(server);
		forcedInteractionExceptionEntities.updateTagExceptions(server);
		forcedKillExceptionEntities.updateTagExceptions(server);
		requiresEmptyHandEntities.updateTagExceptions(server);
		forcedAllowAnyItemEntities.updateTagExceptions(server);
		forcedEntityClaimBarrierList.updateTagExceptions(server);
		entitiesAllowedToBreakBlocks.updateTagExceptions(server);
		entitiesAllowedToInteractWithBlocks.updateTagExceptions(server);
		entitiesAllowedToKillEntities.updateTagExceptions(server);
		entitiesAllowedToInteractWithEntities.updateTagExceptions(server);
		entitiesAllowedToKillPlayers.updateTagExceptions(server);
		entitiesAllowedToInteractWithPlayers.updateTagExceptions(server);
		entitiesAllowedToGriefDroppedItems.updateTagExceptions(server);
		nonBlockGriefingMobs.updateTagExceptions(server);
		entityGriefingMobs.updateTagExceptions(server);
		playerGriefingMobs.updateTagExceptions(server);
		droppedItemGriefingMobs.updateTagExceptions(server);
		additionalBannedItems.updateTagExceptions(server);
		itemUseProtectionExceptions.updateTagExceptions(server);
		completelyDisabledItems.updateTagExceptions(server);
		completelyDisabledBlocks.updateTagExceptions(server);
		completelyDisabledEntities.updateTagExceptions(server);
		blockExceptionGroups.values().forEach(g -> g.updateTagExceptions(server));
		entityExceptionGroups.values().forEach(g -> g.updateTagExceptions(server));
		itemExceptionGroups.values().forEach(g -> g.updateTagExceptions(server));
		entityBarrierGroups.values().forEach(g -> g.updateTagExceptions(server));
		blockAccessEntityGroups.values().forEach(g -> g.updateTagExceptions(server));
		entityAccessEntityGroups.values().forEach(g -> g.updateTagExceptions(server));
		playerAccessEntityGroups.values().forEach(g -> g.updateTagExceptions(server));
		droppedItemAccessEntityGroups.values().forEach(g -> g.updateTagExceptions(server));
	}

	public void onServerTick(){
		cantPickupItemsInTickCache.clear();
		cantPickupXPInTickCache.clear();
	}

	public enum InteractionTargetResult {
		PROTECT,
		ALLOW,//allow action without checking item protection
		PASS;//pass to item protection check
	}

	public static final class Builder
	<
		CM extends IServerClaimsManager<?, ?, ?>
	> {

		private MinecraftServer server;
		private CM claimsManager;
		private IPlayerPartySystemManager playerPartySystemManager;
		private Map<String, ChunkProtectionExceptionGroup<Block>> blockExceptionGroups;
		private Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityExceptionGroups;
		private Map<String, ChunkProtectionExceptionGroup<Item>> itemExceptionGroups;
		private Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityBarrierGroups;
		private Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> blockAccessEntityGroups;
		private Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityAccessEntityGroups;
		private Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> playerAccessEntityGroups;
		private Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> droppedItemAccessEntityGroups;

		private Builder(){
		}

		public Builder<CM> setDefault(){
			setServer(null);
			setClaimsManager(null);
			setPlayerPartySystemManager(null);
			return this;
		}

		public Builder<CM> setServer(MinecraftServer server) {
			this.server = server;
			return this;
		}

		public Builder<CM> setClaimsManager(CM claimsManager) {
			this.claimsManager = claimsManager;
			return this;
		}

		public Builder<CM> setPlayerPartySystemManager(IPlayerPartySystemManager playerPartySystemManager) {
			this.playerPartySystemManager = playerPartySystemManager;
			return this;
		}

		public Builder<CM> setBlockExceptionGroups(Map<String, ChunkProtectionExceptionGroup<Block>> blockExceptionGroups) {
			this.blockExceptionGroups = blockExceptionGroups;
			return this;
		}

		public Builder<CM> setEntityExceptionGroups(Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityExceptionGroups) {
			this.entityExceptionGroups = entityExceptionGroups;
			return this;
		}

		public Builder<CM> setItemExceptionGroups(Map<String, ChunkProtectionExceptionGroup<Item>> itemExceptionGroups) {
			this.itemExceptionGroups = itemExceptionGroups;
			return this;
		}

		public Builder<CM> setEntityBarrierGroups(Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityBarrierGroups) {
			this.entityBarrierGroups = entityBarrierGroups;
			return this;
		}

		public Builder<CM> setBlockAccessEntityGroups(Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> blockAccessEntityGroups) {
			this.blockAccessEntityGroups = blockAccessEntityGroups;
			return this;
		}

		public Builder<CM> setEntityAccessEntityGroups(Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> entityAccessEntityGroups) {
			this.entityAccessEntityGroups = entityAccessEntityGroups;
			return this;
		}

		public Builder<CM> setPlayerAccessEntityGroups(Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> playerAccessEntityGroups) {
			this.playerAccessEntityGroups = playerAccessEntityGroups;
			return this;
		}

		public Builder<CM> setDroppedItemAccessEntityGroups(Map<String, ChunkProtectionExceptionGroup<EntityType<?>>> droppedItemAccessEntityGroups) {
			this.droppedItemAccessEntityGroups = droppedItemAccessEntityGroups;
			return this;
		}

		public ChunkProtection<CM> build(){
			if(server == null || claimsManager == null || playerPartySystemManager == null ||
					blockExceptionGroups == null || entityExceptionGroups == null ||
					itemExceptionGroups == null || entityBarrierGroups == null || blockAccessEntityGroups == null ||
					entityAccessEntityGroups == null || droppedItemAccessEntityGroups == null
			)
				throw new IllegalStateException();
			ChunkProtectionExceptionSet.Builder<EntityType<?>> friendlyEntityList =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> hostileEntityList =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<Block> forcedInteractionExceptionBlocksBuilder =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.BLOCK);
			ChunkProtectionExceptionSet.Builder<Block> forcedBreakExceptionBlocksBuilder =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.BLOCK);
			ChunkProtectionExceptionSet.Builder<Block> requiresEmptyHandBlocksBuilder =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.BLOCK);
			ChunkProtectionExceptionSet.Builder<Block> forcedAllowAnyItemBlocksBuilder =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.BLOCK);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> forcedInteractionExceptionEntities =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> forcedKillExceptionEntities =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> requiresEmptyHandEntitiesBuilder =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> forcedAllowAnyItemEntitiesBuilder =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> forcedEntityClaimBarrierList =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entitiesAllowedToBreakBlocks =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entitiesAllowedToInteractWithBlocks =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entitiesAllowedToKillEntities =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entitiesAllowedToInteractWithEntities =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entitiesAllowedToKillPlayers =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entitiesAllowedToInteractWithPlayers =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entitiesAllowedToGriefDroppedItems =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> nonBlockGriefingMobs =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> entityGriefingMobs =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> playerGriefingMobs =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> droppedItemGriefingMobs =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);
			ChunkProtectionExceptionSet.Builder<Item> additionalBannedItems =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ITEM);
			ChunkProtectionExceptionSet.Builder<Item> itemUseProtectionExceptions =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ITEM);
			ChunkProtectionExceptionSet.Builder<Item> completelyDisabledItems =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ITEM);
			ChunkProtectionExceptionSet.Builder<Block> completelyDisabledBlocks =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.BLOCK);
			ChunkProtectionExceptionSet.Builder<EntityType<?>> completelyDisabledEntities =
					ChunkProtectionExceptionSet.Builder.begin(ExceptionElementType.ENTITY_TYPE);

			WildcardResolver wildcardResolver = new WildcardResolver();
			onExceptionList(server, ServerConfig.CONFIG.friendlyChunkProtectedEntityList,
					friendlyEntityList::addEither, null, null, null, null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.hostileChunkProtectedEntityList,
					hostileEntityList::addEither, null, null, null, null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.forcedBlockProtectionExceptionList, null,
					forcedInteractionExceptionBlocksBuilder::addEither, forcedBreakExceptionBlocksBuilder::addEither,
					o -> {
						forcedInteractionExceptionBlocksBuilder.addEither(o);
						requiresEmptyHandBlocksBuilder.addEither(o);
					},
					forcedAllowAnyItemBlocksBuilder::addEither,
					ExceptionElementType.BLOCK, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.forcedEntityProtectionExceptionList, null,
					forcedInteractionExceptionEntities::addEither,forcedKillExceptionEntities::addEither,
					o -> {
						forcedInteractionExceptionEntities.addEither(o);
						requiresEmptyHandEntitiesBuilder.addEither(o);
					},
					forcedAllowAnyItemEntitiesBuilder::addEither,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.forcedEntityClaimBarrierList,
					forcedEntityClaimBarrierList::addEither, null, null, null,
					null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.entitiesAllowedToGrief,
					e -> {
						entitiesAllowedToBreakBlocks.addEither(e);
						entitiesAllowedToInteractWithBlocks.addEither(e);
					}, entitiesAllowedToInteractWithBlocks::addEither,
					entitiesAllowedToBreakBlocks::addEither, null, null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.entitiesAllowedToGriefEntities,
					e -> {
						entitiesAllowedToKillEntities.addEither(e);
						entitiesAllowedToInteractWithEntities.addEither(e);
					}, entitiesAllowedToInteractWithEntities::addEither,
					entitiesAllowedToKillEntities::addEither, null, null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.entitiesAllowedToAccessPlayers,
					e -> {
						entitiesAllowedToKillPlayers.addEither(e);
						entitiesAllowedToInteractWithPlayers.addEither(e);
					}, entitiesAllowedToInteractWithPlayers::addEither,
					entitiesAllowedToKillPlayers::addEither, null, null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.entitiesAllowedToGriefDroppedItems,
					entitiesAllowedToGriefDroppedItems::addEither, null, null, null,
					null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.nonBlockGriefingMobs,
					nonBlockGriefingMobs::addEither, null, null, null,
					null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.entityGriefingMobs,
					entityGriefingMobs::addEither, null, null, null,
					null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.playerGriefingMobs,
					playerGriefingMobs::addEither, null, null, null,
					null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.droppedItemGriefingMobs,
					droppedItemGriefingMobs::addEither, null, null, null,
					null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.additionalBannedItemsList,
					additionalBannedItems::addEither, null, null, null,
					null,
					ExceptionElementType.ITEM, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.itemUseProtectionExceptionList, null,
					itemUseProtectionExceptions::addEither, null, null, null,
					ExceptionElementType.ITEM, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.completelyDisabledItemInteractions, null,
					completelyDisabledItems::addEither, null, null, null,
					ExceptionElementType.ITEM, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.completelyDisabledBlockInteractions, null,
					completelyDisabledBlocks::addEither, null, null, null,
					ExceptionElementType.BLOCK, wildcardResolver
			);
			onExceptionList(server, ServerConfig.CONFIG.completelyDisabledEntityInteractions, null,
					completelyDisabledEntities::addEither, null, null, null,
					ExceptionElementType.ENTITY_TYPE, wildcardResolver
			);
			Set<String> staticFakePlayerUsernames = new HashSet<>();
			Set<UUID> staticFakePlayerIds = new HashSet<>();
			ServerConfig.CONFIG.staticFakePlayers.get().forEach(e -> {
				try {
					staticFakePlayerIds.add(UUID.fromString(e));
				} catch(IllegalArgumentException iae){
					staticFakePlayerUsernames.add(e);
				}
			});
			Set<Class<?>> staticFakePlayerClassExceptions = new HashSet<>();
			ServerConfig.CONFIG.staticFakePlayerClassExceptions.get().forEach(e -> {
				try {
					staticFakePlayerClassExceptions.add(Class.forName(e));
				} catch (ClassNotFoundException ignored) {
				}
			});
			Set<UUID> fullPasses = new HashSet<>();
			return new ChunkProtection<>(claimsManager, playerPartySystemManager, new ChunkProtectionEntityHelper(),
					friendlyEntityList.build(), hostileEntityList.build(),
					forcedInteractionExceptionBlocksBuilder.build(), forcedBreakExceptionBlocksBuilder.build(),
					requiresEmptyHandBlocksBuilder.build(), forcedAllowAnyItemBlocksBuilder.build(), completelyDisabledBlocks.build(), forcedInteractionExceptionEntities.build(),
					forcedKillExceptionEntities.build(), requiresEmptyHandEntitiesBuilder.build(), forcedAllowAnyItemEntitiesBuilder.build(), forcedEntityClaimBarrierList.build(),
					entitiesAllowedToBreakBlocks.build(), entitiesAllowedToInteractWithBlocks.build(), entitiesAllowedToKillEntities.build(),
					entitiesAllowedToInteractWithEntities.build(), entitiesAllowedToKillPlayers.build(), entitiesAllowedToInteractWithPlayers.build(),
					entitiesAllowedToGriefDroppedItems.build(), nonBlockGriefingMobs.build(), entityGriefingMobs.build(), playerGriefingMobs.build(),
					droppedItemGriefingMobs.build(), staticFakePlayerUsernames, staticFakePlayerIds,
					staticFakePlayerClassExceptions, additionalBannedItems.build(), completelyDisabledItems.build(),
					itemUseProtectionExceptions.build(), completelyDisabledEntities.build(), blockExceptionGroups, entityExceptionGroups,
					itemExceptionGroups, entityBarrierGroups, blockAccessEntityGroups, entityAccessEntityGroups, playerAccessEntityGroups, droppedItemAccessEntityGroups, new HashMap<>(), new HashMap<>(), fullPasses, new BlockPos.MutableBlockPos());
		}


		private <T> void onExceptionList(MinecraftServer server, ModConfigSpec.ConfigValue<List<? extends String>> list,
										 Consumer<Either<T,TagKey<T>>> defaultException,
										 Consumer<Either<T,TagKey<T>>> interactException,
										 Consumer<Either<T,TagKey<T>>> breakException,
										 Consumer<Either<T,TagKey<T>>> handException,
										 Consumer<Either<T,TagKey<T>>> anythingException,
										 ExceptionElementType<T> elementType,
										 WildcardResolver wildcardResolver){
			Registry<T> elementRegistry = elementType.getRegistry(server);
			Function<Identifier, T> objectGetter = key -> elementRegistry.getOptional(key).orElse(null);
			Iterable<T> iterable = elementType.getIterable();
			Function<T, Identifier> keyGetter = elementRegistry::getKey;
			Function<Identifier, TagKey<T>> objectTagGetter = rl -> TagKey.create(elementRegistry.key(), rl);
			Iterable<TagKey<T>> tagIterable = elementType.getTagIterable();
			Function<TagKey<T>, Identifier> tagKeyGetter = TagKey::location;
			list.get().forEach(s -> onExceptionListElement(
							s, defaultException, interactException, breakException, handException, anythingException,
							objectGetter, iterable, keyGetter, objectTagGetter, tagIterable, tagKeyGetter,
							wildcardResolver
					));
		}

		private <T> void onExceptionListElement(String element, Consumer<Either<T,TagKey<T>>> defaultException,
												Consumer<Either<T,TagKey<T>>> interactException,
												Consumer<Either<T,TagKey<T>>> breakException,
												Consumer<Either<T,TagKey<T>>> handException,
												Consumer<Either<T,TagKey<T>>> anythingException,
												Function<Identifier, T> objectGetter,
												Iterable<T> iterable,
												Function<T, Identifier> keyGetter,
												Function<Identifier, TagKey<T>> objectTagGetter,
												Iterable<TagKey<T>> tagIterable,
												Function<TagKey<T>, Identifier> tagKeyGetter,
												WildcardResolver wildcardResolver){
			String id = element;
			if(defaultException == null)
				defaultException = interactException;
			Consumer<Either<T,TagKey<T>>> destination = defaultException;
			if(element.startsWith(BREAK_PREFIX) || element.startsWith(HAND_PREFIX) ||
					element.startsWith(ANYTHING_PREFIX) || element.startsWith(INTERACT_PREFIX)){
				id = element.substring(element.indexOf("$") + 1);
				if(element.startsWith(BREAK_PREFIX))
					destination = breakException;
				else if(element.startsWith(ANYTHING_PREFIX))
					destination = anythingException;
				else if(element.startsWith(INTERACT_PREFIX))
					destination = interactException;
				else
					destination = handException;
			}
			if(destination != null) {
				if (!id.startsWith(TAG_PREFIX)) {
					List<T> objects = wildcardResolver.resolveIdentifiers(objectGetter, iterable, keyGetter, id);
					if(objects != null)
						for(T object : objects)
							destination.accept(Either.left(object));
				} else {
					id = id.substring(TAG_PREFIX.length());
					List<TagKey<T>> objectTags = wildcardResolver.resolveIdentifiers(objectTagGetter, tagIterable, tagKeyGetter, id);
					if(objectTags != null)
						for(TagKey<T> objectTag : objectTags)
							destination.accept(Either.right(objectTag));
				}
			}
		}

		public static
		<
			CM extends IServerClaimsManager<?, ?, ?>
		> Builder<CM> begin(){
			return new Builder<CM>().setDefault();
		}

	}

}
