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

package xaero.pac.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.ChunkPos;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.claims.IClientClaimsManager;
import xaero.pac.client.claims.IClientDimensionClaimsManager;
import xaero.pac.client.claims.IClientRegionClaims;
import xaero.pac.client.claims.player.IClientPlayerClaimInfo;
import xaero.pac.client.claims.player.mode.ClaimingModeClientHandlers;
import xaero.pac.client.claims.player.mode.ClientClaimingModeHandler;
import xaero.pac.client.controls.keybinding.IKeyBindingHelper;
import xaero.pac.client.gui.component.CachedComponentSupplier;
import xaero.pac.client.gui.party.PartyScreen;
import xaero.pac.client.gui.widget.dropdown.DropDownWidget;
import xaero.pac.client.gui.widget.dropdown.IDropDownContainer;
import xaero.pac.client.parties.party.IClientParty;
import xaero.pac.client.parties.party.IClientPartyAllyInfo;
import xaero.pac.client.parties.party.IClientPartyMemberDynamicInfoSyncableStorage;
import xaero.pac.client.parties.party.IClientPartyStorage;
import xaero.pac.client.player.config.*;
import xaero.pac.client.world.capability.ClientWorldMainCapability;
import xaero.pac.client.world.capability.api.ClientWorldCapabilityTypes;
import xaero.pac.common.claims.player.IPlayerChunkClaim;
import xaero.pac.common.claims.player.IPlayerClaimPosList;
import xaero.pac.common.claims.player.IPlayerDimensionClaims;
import xaero.pac.common.claims.player.mode.ClaimingMode;
import xaero.pac.common.claims.player.mode.api.ClaimingModes;
import xaero.pac.common.claims.player.mode.api.IClaimingModeAPI;
import xaero.pac.common.packet.parties.ServerboundPartyCreatePacket;
import xaero.pac.common.parties.party.IPartyMemberDynamicInfoSyncable;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.ally.IPartyAlly;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.platform.Services;
import xaero.pac.common.server.claims.command.ClaimingModeCommand;
import xaero.pac.common.server.claims.command.ClaimsCommandRegister;
import xaero.pac.common.server.parties.command.PartyCommandRegister;
import xaero.pac.common.server.player.config.PlayerConfig;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigOptionSpecAPI;

import java.util.*;
import java.util.function.Consumer;

public class MainMenu extends XPACScreen {
	
	public static final TranslatableComponent NO_HANDSHAKE = new TranslatableComponent("gui.xaero_pac_ui_handshake_not_received");
	public static final TranslatableComponent NO_PARTIES = new TranslatableComponent("gui.xaero_pac_ui_parties_disabled");
	public static final TranslatableComponent NO_CLAIMS = new TranslatableComponent("gui.xaero_pac_ui_claims_disabled");
	public static final TranslatableComponent PARTY_SYNCING = new TranslatableComponent("gui.xaero_pac_ui_party_syncing");
	public static final TranslatableComponent CLAIMS_SYNCING = new TranslatableComponent("gui.xaero_pac_ui_claims_syncing");

	public static final TranslatableComponent VIEW_PARTY = new TranslatableComponent("gui.xaero_pac_ui_view_party");
	public static final TranslatableComponent VIEW_PARTY_TOOLTIP = new TranslatableComponent("gui.xaero_pac_ui_view_party_tooltip");
	public static final TranslatableComponent CREATE_PARTY = new TranslatableComponent("gui.xaero_pac_ui_create_party");
	private static final Component CREATE_PARTY_COMMAND = new TextComponent("/" + PartyCommandRegister.COMMAND_PREFIX + " create");

	public static final TranslatableComponent CLAIM = new TranslatableComponent("gui.xaero_pac_ui_claim");
	public static final TranslatableComponent UNCLAIM = new TranslatableComponent("gui.xaero_pac_ui_unclaim");
	private static final Component CLAIM_COMMAND = new TextComponent("/" + ClaimsCommandRegister.COMMAND_PREFIX + " claim");
	private static final Component UNCLAIM_COMMAND = new TextComponent("/" + ClaimsCommandRegister.COMMAND_PREFIX + " unclaim");
	
	public static final TranslatableComponent FORCELOAD = new TranslatableComponent("gui.xaero_pac_ui_forceload");
	public static final TranslatableComponent UNFORCELOAD = new TranslatableComponent("gui.xaero_pac_ui_unforceload");
	private static final Component FORCELOAD_COMMAND = new TextComponent("/" + ClaimsCommandRegister.COMMAND_PREFIX + " forceload");
	private static final Component UNFORCELOAD_COMMAND = new TextComponent("/" + ClaimsCommandRegister.COMMAND_PREFIX + " unforceload");

	public static final TranslatableComponent ANCHOR = new TranslatableComponent("gui.xaero_pac_ui_anchor");
	public static final TranslatableComponent UNANCHOR = new TranslatableComponent("gui.xaero_pac_ui_unanchor");
	private static final Component ANCHOR_COMMAND = new TextComponent("/" + ClaimsCommandRegister.COMMAND_PREFIX + " anchor");
	private static final Component UNANCHOR_COMMAND = new TextComponent("/" + ClaimsCommandRegister.COMMAND_PREFIX + " unanchor");
	private static final Component UNANCHOR_CONFIRM_1 = new TranslatableComponent("gui.xaero_pac_ui_unanchor_confirm_line1");
	private static final Component UNANCHOR_CONFIRM_2 = new TranslatableComponent("gui.xaero_pac_ui_unanchor_confirm_line2");

	private static final CachedComponentSupplier partyNameSupplier = new CachedComponentSupplier(args -> {
		String currentPartyName = (String) args[0];
		return new TranslatableComponent("gui.xaero_pac_ui_party_name", new TextComponent(currentPartyName).withStyle(s -> s.withColor(0xFFAAAAAA)));
	});
//	private static final CachedComponentSupplier ownerNameSupplier = new CachedComponentSupplier(args -> {
//		String currentOwnerName = (String) args[0];
//		return new TranslatableComponent("gui.xaero_pac_ui_party_owner", new TextComponent(currentOwnerName).withStyle(s -> s.withColor(0xFFAAAAAA)));
//	});
	private static final CachedComponentSupplier memberCountSupplier = new CachedComponentSupplier(args -> {
		int currentMemberCount = (Integer) args[0];
		int currentMemberLimit = (Integer) args[1];
		return new TranslatableComponent("gui.xaero_pac_ui_party_member_count", new TextComponent(currentMemberCount + " / " + currentMemberLimit).withStyle(s -> s.withColor(0xFFAAAAAA)));
	});
	private static final CachedComponentSupplier allyCountSupplier = new CachedComponentSupplier(args -> {
		int currentAllyCount = (Integer) args[0];
		int currentAllyLimit = (Integer) args[1];
		return new TranslatableComponent("gui.xaero_pac_ui_party_ally_count", new TextComponent(currentAllyCount + " / " + currentAllyLimit).withStyle(s -> s.withColor(0xFFAAAAAA)));
	});
//	private static final CachedComponentSupplier inviteCountSupplier = new CachedComponentSupplier(args -> {
//		int currentInviteCount = (Integer) args[0];
//		int currentInviteLimit = (Integer) args[1];
//		return new TranslatableComponent("gui.xaero_pac_ui_party_invite_count", new TextComponent(currentInviteCount + " / " + currentInviteLimit).withStyle(s -> s.withColor(0xFFAAAAAA)));
//	});

	private static final CachedComponentSupplier claimsNameSupplier = new CachedComponentSupplier(args -> {
		String currentClaimsName = (String) args[0];
		Component nameComponent = new TextComponent(currentClaimsName).withStyle(s -> s.withColor(0xFFAAAAAA));
		return new TranslatableComponent("gui.xaero_pac_ui_claims_name", nameComponent);
	});
	private static final CachedComponentSupplier claimCountSupplier = new CachedComponentSupplier(args -> {
		int currentClaimCount = (Integer) args[0];
		int currentClaimLimit = (Integer) args[1];
		String claimLimitString = currentClaimLimit == Integer.MAX_VALUE ? "∞" : "" + currentClaimLimit;
		Component numbers = new TextComponent(currentClaimCount + " / " + claimLimitString).withStyle(s -> s.withColor(0xFFAAAAAA));
		return new TranslatableComponent("gui.xaero_pac_ui_claim_count", numbers);
	});
	private static final CachedComponentSupplier forceloadCountSupplier = new CachedComponentSupplier(args -> {
		int currentForceloadCount = (Integer) args[0];
		int currentForceloadLimit = (Integer) args[1];
		String forceloadLimitString = currentForceloadLimit == Integer.MAX_VALUE ? "∞" : "" + currentForceloadLimit;
		return new TranslatableComponent("gui.xaero_pac_ui_forceload_count", new TextComponent(currentForceloadCount + " / " + forceloadLimitString).withStyle(s -> s.withColor(0xFFAAAAAA)));
	});
	private static final CachedComponentSupplier claimsColorSupplier = new CachedComponentSupplier(args -> {
		int currentClaimColor = (Integer) args[0];
		Component colorComponent = new TextComponent(Integer.toUnsignedString(currentClaimColor, 16).toUpperCase()).withStyle(s -> s.withColor(currentClaimColor));
		return new TranslatableComponent("gui.xaero_pac_ui_claims_color", colorComponent);
	});
	private static final CachedComponentSupplier claimingAnchorCountSupplier = new CachedComponentSupplier(args -> {
		ResourceLocation dimension = (ResourceLocation) args[0];
		int currentAnchorCount = (Integer) args[1];
		int currentAnchorLimit = (Integer) args[2];
		String anchorLimitString = currentAnchorLimit == Integer.MAX_VALUE ? "∞" : "" + currentAnchorLimit;
		Component numbers = new TextComponent(currentAnchorCount + " / " + anchorLimitString).withStyle(s -> s.withColor(0xFFAAAAAA));
		return new TranslatableComponent("gui.xaero_pac_ui_claiming_anchor_count", dimension.toString(), numbers);
	});

	private boolean serverHasMod;
	private boolean serverHasClaimsEnabled;
	private boolean serverHasPartiesEnabled;
	private Button configsButton;
	private Button partyButton;
	private Button claimButton;
	private Button forceloadButton;
	private Button anchorButton;
	private Button claimConfigButton;
	private List<ClaimingMode> claimModeOptions;
	private IClaimingModeAPI selectedClaimingMode;
	private IClaimingModeAPI selectedEffectiveClaimingMode;
	private String selectedSub;
	private DropDownWidget claimingModeMenu;
	private DropDownWidget subClaimMenu;
	private List<String> subClaimOptions;
	private long lastClaimingChangeTime;
	public static boolean TEST_TOGGLE;

	public MainMenu(Screen escape, Screen parent) {
		super(escape, parent, new TranslatableComponent("gui.xaero_pac_ui_main_menu"));
	}
	
	@Override
	protected void init() {
		super.init();
		addRenderableWidget(configsButton = new Button(width / 2 - 100, height / 7, 200, 20, new TranslatableComponent("gui.xaero_pac_ui_config_menu"), this::onConfigsButton));
		
		partyButton = new Button(width / 2 - 100, height / 7 + 28, 70, 20, new TranslatableComponent("gui.xaero_pac_ui_view_party"), this::onPartyButton, new Button.OnTooltip() {
			public void onTooltip(Button button, PoseStack p_170020_, int p_170021_, int p_170022_) {
				IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
				Component tooltip = partyStorage.getParty() == null ? CREATE_PARTY_COMMAND : VIEW_PARTY_TOOLTIP;
				widgetTooltip(List.of(tooltip.getVisualOrderText()), button, p_170021_, p_170022_);
			}

			public void narrateTooltip(Consumer<Component> p_170017_) {
				IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
				if(partyStorage.getParty() == null)
					p_170017_.accept(CREATE_PARTY_COMMAND);
			}
		});
		
		claimButton = new Button(width / 2 - 100, height / 7 + 100, 70, 20, CLAIM, this::onClaimButton, new Button.OnTooltip() {
			public void onTooltip(Button button, PoseStack p_170020_, int p_170021_, int p_170022_) {
				widgetTooltip(List.of((button.getMessage() == CLAIM ? CLAIM_COMMAND : UNCLAIM_COMMAND).getVisualOrderText()), button, p_170021_, p_170022_);
			}

			public void narrateTooltip(Consumer<Component> p_170017_) {
				p_170017_.accept(claimButton.getMessage() == CLAIM ? CLAIM_COMMAND : UNCLAIM_COMMAND);
			}
		});
		
		forceloadButton = new Button(width / 2 - 100, height / 7 + 122, 70, 20, FORCELOAD, this::onForceloadButton, new Button.OnTooltip() {
			public void onTooltip(Button button, PoseStack p_170020_, int p_170021_, int p_170022_) {
				widgetTooltip(List.of((button.getMessage() == FORCELOAD ? FORCELOAD_COMMAND : UNFORCELOAD_COMMAND).getVisualOrderText()), button, p_170021_, p_170022_);
			}

			public void narrateTooltip(Consumer<Component> p_170017_) {
				p_170017_.accept(claimButton.getMessage() == FORCELOAD ? FORCELOAD_COMMAND : UNFORCELOAD_COMMAND);
			}
		});

		IClientClaimsManager<?, ?, ?> claimsManager = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();

		if(claimsManager.usingAnchorBasedClaiming())
			anchorButton = new Button(width / 2 - 100, height / 7 + 144, 70, 20, ANCHOR, this::onAnchorButton, new Button.OnTooltip() {
				public void onTooltip(Button button, PoseStack p_170020_, int p_170021_, int p_170022_) {
					widgetTooltip(List.of((button.getMessage() == ANCHOR ? ANCHOR_COMMAND : UNANCHOR_COMMAND).getVisualOrderText()), button, p_170021_, p_170022_);
				}

				public void narrateTooltip(Consumer<Component> p_170017_) {
					p_170017_.accept(anchorButton.getMessage() == ANCHOR ? ANCHOR_COMMAND : UNANCHOR_COMMAND);
				}
			});

		Component claimConfigButtonName = new TextComponent("C");
		Component claimConfigButtonTooltipText = new TranslatableComponent("gui.xaero_pac_ui_subclaim_config_button");
		List<FormattedCharSequence> claimConfigButtonTooltip = minecraft.font.split(claimConfigButtonTooltipText, 200);
		claimConfigButton = new Button(width / 2 + 102, height / 7 + 74, 20, 20, claimConfigButtonName,
				b -> {
					if(!isClaimConfigButtonEnabled())
						return;
					IPlayerConfigClientStorageManager<?> configs = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigStorageManager();
					ClientClaimingModeHandler claimingModeHandler = ClaimingModeClientHandlers.get(selectedEffectiveClaimingMode);
					IPlayerConfigClientStorage<?> config = claimingModeHandler.getConfigStorage(configs);
					config.setSelectedSubConfig(subClaimOptions == null ? null : subClaimOptions.get(subClaimMenu.getSelected()));
					claimingModeHandler.openConfigScreen(this, escape);
				},
				(b, matrixStack, mouseX, mouseY) -> widgetTooltip(claimConfigButtonTooltip, b, mouseX, mouseY)
		);
		
		addRenderableWidget(new Button(width / 2 - 100, this.height / 7 + 171, 200, 20, new TranslatableComponent("gui.xaero_pac_back"), this::onBackButton));

		//addRenderableWidget(new Button(0, 0, 40, 20, new TextComponent("test toggle"), this::onTestToggle));

		updateWidgets();

		if(serverHasPartiesEnabled){
			addRenderableWidget(partyButton);
		}
		if(serverHasClaimsEnabled){
			addRenderableWidget(claimingModeMenu = setupClaimModeDropdown());
			addRenderableWidget(subClaimMenu = setupSubClaimDropdown());
			claimConfigButton.active = isClaimConfigButtonEnabled();
			addRenderableWidget(claimConfigButton);
			addRenderableWidget(claimButton);
			addRenderableWidget(forceloadButton);
			if(anchorButton != null)
				addRenderableWidget(anchorButton);
		}

		minecraft.keyboardHandler.setSendRepeatsToGui(true);
	}

	private DropDownWidget setupClaimModeDropdown(){
		IClientClaimsManager<?, ?, ?> claimsManager = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();
		IPlayerConfigClientStorageManager<?> configs = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigStorageManager();
		claimModeOptions = new ArrayList<>();
		for (IClaimingModeAPI claimingMode : ClaimingModes.ALL_IMMUTABLE.values()) {
			ClientClaimingModeHandler claimingModeHandler = ClaimingModeClientHandlers.get(claimingMode);
			if(claimingModeHandler.getVisibilityGetter() != null && !claimingModeHandler.getVisibilityGetter().test(claimsManager, configs))
				continue;
			claimModeOptions.add((ClaimingMode) claimingMode);
		}
		claimModeOptions.sort(Comparator.comparing(IClaimingModeAPI::getId));
		claimModeOptions.add(0, null);//default mode
		selectedClaimingMode = claimsManager.getRawClaimingMode();
		selectedEffectiveClaimingMode = claimsManager.getEffectiveClaimingMode(selectedClaimingMode);
		ClaimingMode effectiveDefaultMode = (ClaimingMode) claimsManager.getEffectiveClaimingMode(null);
		int selectedClaimMode = selectedClaimingMode == null ? 0 : claimModeOptions.indexOf((ClaimingMode) selectedClaimingMode);
		List<FormattedCharSequence> tooltip = Minecraft.getInstance().font.split(new TranslatableComponent("gui.xaero_pac_ui_claiming_mode_dropdown_tooltip"), 200);
		return DropDownWidget.Builder.begin()
				.setCallback(this::onClaimMode)
				.setContainer(this)
				.setX(width / 2 - 100)
				.setY(height / 7 + 71)
				.setW(200)
				.setOptions(
						claimModeOptions.stream()
								.map(mode -> mode == null ?
										new TranslatableComponent(
												"gui.xaero_pac_claiming_as_default", effectiveDefaultMode.getActiveLabel()
										) : mode.getActiveLabel()
								)
								.map(Component::getString)
								.toList()
								.toArray(new String[0])
				)
				.setSelected(selectedClaimMode)
				.setNarrationTitle(new TranslatableComponent("gui.xaero_pac_claiming_as_narration"))
				.setTooltip(tooltip)
				.build();
	}

	private DropDownWidget setupSubClaimDropdown(){
		IPlayerConfigClientStorageManager<?> configs = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigStorageManager();
		IPlayerConfigClientStorage<?> config = ClaimingModeClientHandlers.get(selectedEffectiveClaimingMode).getConfigStorage(configs);
		IPlayerConfigClientStorage<?> myPlayerConfig = configs.getMyPlayerConfig();
		IPlayerConfigOptionSpecAPI<String> subClaimOption = config.getType().getSubClaimOption();
		IPlayerConfigStringableOptionClientStorage<String> usedSubConfigOptionStorage;
		subClaimOptions = null;
		selectedSub = null;
		boolean canCreateSubs = config.getPermissions().canEdit();
		String[] subClaimOptionsArray;
		int indexOfSelectedSub;
		if(subClaimOption != null) {
			usedSubConfigOptionStorage = myPlayerConfig.getOption(subClaimOption);
			subClaimOptions = new ArrayList<>(config.getSubConfigIds());
			selectedSub = usedSubConfigOptionStorage.getValue();
			subClaimOptionsArray = new String[subClaimOptions.size() + (canCreateSubs ? 1 : 0)];
			subClaimOptionsArray = subClaimOptions.toArray(subClaimOptionsArray);
			if(canCreateSubs)
				subClaimOptionsArray[subClaimOptionsArray.length - 1] = "§8" + I18n.get("gui.xaero_pac_ui_sub_config_dropdown_create");
			indexOfSelectedSub = subClaimOptions.indexOf(selectedSub);
			if (indexOfSelectedSub < 0)
				indexOfSelectedSub = subClaimOptions.indexOf(PlayerConfig.MAIN_SUB_ID);
			if (indexOfSelectedSub < 0)
				indexOfSelectedSub = 0;
		} else {
			usedSubConfigOptionStorage = null;
			subClaimOptionsArray = new String[]{"§8" + I18n.get("gui.xaero_pac_ui_subclaim_dropdown_not_supported")};
			indexOfSelectedSub = 0;
		}
		Component tooltipText = new TranslatableComponent("gui.xaero_pac_ui_subclaim_dropdown_tooltip");
		List<FormattedCharSequence> tooltip = Minecraft.getInstance().font.split(tooltipText, 200);
		return DropDownWidget.Builder.begin()
				.setX(width / 2 - 100)
				.setY(height / 7 + 85)
				.setW(200)
				.setOptions(subClaimOptionsArray)
				.setNarrationTitle(tooltipText)
				.setCallback((dd, index) -> {
					if(subClaimOption == null)
						return false;
					if(index >= subClaimOptions.size()) {
						minecraft.setScreen(
								CreateSubConfigScreen.Builder.begin()
										.setConfigData((PlayerConfigClientStorage) config)
										.setTargetScreenSupplier(() -> this)
										.setParent(this)
										.build()
						);
						return false;
					}
					selectedSub = subClaimOptions.get(index);
					usedSubConfigOptionStorage.setValue(selectedSub);
					lastClaimingChangeTime = System.currentTimeMillis();
					OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigClientSynchronizer().syncToServer(
							(PlayerConfigClientStorage) myPlayerConfig,
							(PlayerConfigStringableOptionClientStorage<?>) usedSubConfigOptionStorage
					);
					return true;
				})
				.setContainer((IDropDownContainer) Minecraft.getInstance().screen)
				.setSelected(indexOfSelectedSub)
				.setTooltip(tooltip)
				.build();
	}

	private boolean onClaimMode(DropDownWidget dropDownWidget, int index) {
		IClientClaimsManager<?, ?, ?> claimsManager = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();
		claimsManager.setClaimingMode(selectedClaimingMode = claimModeOptions.get(index));
		selectedEffectiveClaimingMode = claimsManager.getEffectiveClaimingMode(selectedClaimingMode);

		String modePrefix = selectedClaimingMode == null ? ClaimingModeCommand.DEFAULT_MODE_PREFIX : selectedClaimingMode.getId();
		sendMessage("/" + ClaimsCommandRegister.COMMAND_PREFIX + " " + modePrefix + "-claim-mode");
		lastClaimingChangeTime = System.currentTimeMillis();
		replaceRenderableWidget(subClaimMenu, subClaimMenu = setupSubClaimDropdown());
		updateWidgets();
		return true;
	}

	private void updateWidgets() {
		ClientWorldMainCapability mainCap = (ClientWorldMainCapability) OpenPartiesAndClaims.INSTANCE.getCapabilityHelper().getCapability(minecraft.level, ClientWorldCapabilityTypes.MAIN_CAP);
		serverHasMod = configsButton.active = mainCap.getClientWorldData().serverHasMod();
		serverHasClaimsEnabled = mainCap.getClientWorldData().serverHasClaimsEnabled();
		serverHasPartiesEnabled = mainCap.getClientWorldData().serverHasPartiesEnabled();
		if(serverHasPartiesEnabled) {
			IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
			partyButton.setMessage(partyStorage.getParty() != null ? VIEW_PARTY : CREATE_PARTY);
			partyButton.active = serverHasMod;
		}
		forceloadButton.active = false;
		IClientClaimsManager<?, ?, ?> claimsManager = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();
		if(serverHasMod && serverHasClaimsEnabled && !claimsManager.isLoading()) {
			ChunkPos chunkPos = minecraft.player.chunkPosition();
			IPlayerChunkClaim currentClaim = claimsManager.get(minecraft.level.dimension().location(), chunkPos.x, chunkPos.z);
			boolean adminMode = claimsManager.isAdminMode();
			IPlayerChunkClaim potentialClaimReflection = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager().getPotentialClaimStateReflection();
			UUID claimTargetUUID = potentialClaimReflection == null ? null : potentialClaimReflection.getPlayerId();
			claimButton.setMessage(wouldClaim(currentClaim) ? CLAIM : UNCLAIM);
			
			forceloadButton.active = currentClaim != null && (adminMode || currentClaim.getPlayerId().equals(claimTargetUUID));
			forceloadButton.setMessage(currentClaim == null || !currentClaim.isForceloadable() ? FORCELOAD : UNFORCELOAD);

			if(anchorButton != null) {
				anchorButton.active = !claimsManager.getClaimingMode().isGlobal();
				anchorButton.setMessage(wouldAnchor(chunkPos, currentClaim) ? ANCHOR : UNANCHOR);
			}

			detectClaimingChanges(claimsManager);

			claimConfigButton.active = isClaimConfigButtonEnabled();
		}
	}

	private boolean isClaimConfigButtonEnabled(){
		if(selectedEffectiveClaimingMode == null)
			return false;
		IPlayerConfigClientStorageManager<?> configs = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigStorageManager();
		ClientClaimingModeHandler claimingModeHandler = ClaimingModeClientHandlers.get(selectedEffectiveClaimingMode);
		return claimingModeHandler.isConfigScreenViewable(configs);
	}

	private void detectClaimingChanges(IClientClaimsManager<?, ?, ?> claimsManager){
		if(System.currentTimeMillis() - lastClaimingChangeTime < 1000)
			return;
		if(selectedEffectiveClaimingMode == null)
			return;
		IPlayerConfigClientStorageManager<?> configs = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getPlayerConfigStorageManager();
		ClientClaimingModeHandler claimingModeHandler = ClaimingModeClientHandlers.get(selectedEffectiveClaimingMode);
		IPlayerConfigClientStorage<?> claimingConfig = claimingModeHandler.getConfigStorage(configs);
		IPlayerConfigOptionSpecAPI<String> claimingSubOption = claimingConfig.getType().getSubClaimOption();
		String usedSub = claimingSubOption == null ? null : configs.getMyPlayerConfig().getOption(claimingSubOption).getValue();
		if(claimsManager.getClaimingMode() == selectedEffectiveClaimingMode &&
				claimsManager.getRawClaimingMode() == selectedClaimingMode && Objects.equals(usedSub, selectedSub))
			return;
		replaceRenderableWidget(claimingModeMenu, claimingModeMenu = setupClaimModeDropdown());
		replaceRenderableWidget(subClaimMenu, subClaimMenu = setupSubClaimDropdown());
	}
	
	private void onConfigsButton(Button b) {
		minecraft.setScreen(new ConfigMenu(escape, this));
	}
	
	private void onPartyButton(Button b) {
		IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
		if(partyStorage.getParty() == null)
			OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyCreatePacket());
		minecraft.setScreen(new PartyScreen(escape, this));
	}

	private boolean wouldClaim(IPlayerChunkClaim currentClaim){
		if(currentClaim == null)
			return true;
		IPlayerChunkClaim potentialClaimReflection = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager().getPotentialClaimStateReflection();
		return !currentClaim.isSameClaimType(potentialClaimReflection);
	}

	private boolean wouldAnchor(ChunkPos pos, IPlayerChunkClaim currentClaim){
		if(currentClaim == null)
			return true;
		IClientClaimsManager<?, ?, ?> claimsManager = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();
		IPlayerChunkClaim potentialClaimReflection = claimsManager.getPotentialClaimStateReflection();
		if(potentialClaimReflection == null)
			return true;
		if(!currentClaim.getPlayerId().equals(potentialClaimReflection.getPlayerId()))
			return true;
		IPlayerDimensionClaims<?> playerDimensionClaims = claimsManager.getPlayerInfo(currentClaim.getPlayerId())
				.getDimension(minecraft.player.level.dimension().location());
		if(playerDimensionClaims == null)
			return true;
		return !playerDimensionClaims.getAnchors().contains(pos);
	}
	
	private void onClaimButton(Button b) {
		IPlayerChunkClaim currentClaim = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager().get(minecraft.level.dimension().location(), minecraft.player.chunkPosition().x, minecraft.player.chunkPosition().z);
		if(wouldClaim(currentClaim))
			sendMessage(CLAIM_COMMAND.getString());
		else
			sendMessage(UNCLAIM_COMMAND.getString());
		onClose();
	}

	private void onAnchorButton(Button b) {
		IClientClaimsManager<?,?,?> claimsManager = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();
		ChunkPos chunkPos = minecraft.player.chunkPosition();
		IPlayerChunkClaim currentClaim = claimsManager.get(minecraft.level.dimension().location(), chunkPos.x, chunkPos.z);
		if(wouldAnchor(chunkPos, currentClaim)) {
			sendMessage(ANCHOR_COMMAND.getString());
			onClose();
			return;
		}
		minecraft.setScreen(new ConfirmScreen(result -> {
			if(result)
				sendMessage(UNANCHOR_COMMAND.getString() + " confirm");
			onClose();
		}, UNANCHOR_CONFIRM_1, UNANCHOR_CONFIRM_2));
	}
	
	private void onForceloadButton(Button b) {
		IPlayerChunkClaim currentClaim = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager().get(minecraft.level.dimension().location(), minecraft.player.chunkPosition().x, minecraft.player.chunkPosition().z);
		if(currentClaim == null)
			return;
		if(!currentClaim.isForceloadable())
			sendMessage(FORCELOAD_COMMAND.getString());
		else
			sendMessage(UNFORCELOAD_COMMAND.getString());
		onClose();
	}
	
	private void onBackButton(Button b) {
		goBack();
	}

	private void drawPartyInfo(PoseStack poseStack, int mouseX, int mouseY, float partial){
		IClientPartyStorage<IClientPartyAllyInfo, IClientParty<IPartyMember, IPartyPlayerInfo, IPartyAlly>, IClientPartyMemberDynamicInfoSyncableStorage<IPartyMemberDynamicInfoSyncable>>
				partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
		String actualPartyName = partyStorage.getPartyName();
		if(actualPartyName == null || actualPartyName.isEmpty())
			actualPartyName = "N/A";
		drawString(poseStack, font, partyNameSupplier.get(actualPartyName), width / 2 - 24, height / 7 + 30, -1);
		if(OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getParty() != null) {
//			String actualOwnerName = partyStorage.getParty().getOwner().getUsername();
//			drawString(poseStack, font, ownerNameSupplier.get(actualOwnerName), width / 2 - 24, height / 7 + 42, -1);
			drawString(poseStack, font, memberCountSupplier.get(partyStorage.getUIMemberCount(), partyStorage.getMemberLimit()), width / 2 - 24, height / 7 + 42, -1);
			drawString(poseStack, font, allyCountSupplier.get(partyStorage.getUIAllyCount(), partyStorage.getAllyLimit()), width / 2 - 24, height / 7 + 54, -1);
//			drawString(poseStack, font, inviteCountSupplier.get(partyStorage.getUIInviteCount(), partyStorage.getInviteLimit()), width / 2 - 24, height / 7 + 90, -1);
		}
	}

	private void drawClaimsInfo(PoseStack poseStack, int mouseX, int mouseY, float partial){
		IClientClaimsManager<IPlayerChunkClaim, IClientPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>>, IClientDimensionClaimsManager<IClientRegionClaims>>
				claimsManager = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager();
		IClaimingModeAPI claimingModeAPI = selectedEffectiveClaimingMode;
		ClientClaimingModeHandler claimingModeHandler = ClaimingModeClientHandlers.get(claimingModeAPI);
		UUID claimingAsUUID = claimingModeHandler.getClaimReflectionOwnerGetter().apply(claimsManager);
		if(claimingAsUUID == null)
			return;
		IClientPlayerClaimInfo<IPlayerDimensionClaims<IPlayerClaimPosList>> playerInfo =
				claimsManager.hasPlayerInfo(claimingAsUUID) ? claimsManager.getPlayerInfo(claimingAsUUID) : null;

		int claimCount = claimsManager.getClaimCount(claimingModeAPI);
		int forceloadCount = claimsManager.getForceloadCount(claimingModeAPI);
		int claimLimit = claimsManager.getClaimLimit(claimingModeAPI);
		int forceloadLimit = claimsManager.getForceloadLimit(claimingModeAPI);
		String currentSubConfigId = claimsManager.getCurrentSubConfigId(claimingModeAPI);
		int currentSubConfigIndex = claimsManager.getCurrentSubConfigIndex(claimingModeAPI);

		drawString(poseStack, font, claimCountSupplier.get(claimCount, claimLimit), width / 2 - 24, height / 7 + 102, -1);
		drawString(poseStack, font, forceloadCountSupplier.get(forceloadCount, forceloadLimit), width / 2 - 24, height / 7 + 114, -1);
		if(!claimingModeAPI.isGlobal() && claimsManager.usingAnchorBasedClaiming() && minecraft.level != null) {
			ResourceLocation dimension = minecraft.level.dimension().location();
			int anchorCount = claimsManager.getAnchorCount(claimingModeAPI);
			int anchorLimit = claimsManager.getAnchorLimit(claimingModeAPI);
			drawString(poseStack, font, claimingAnchorCountSupplier.get(dimension, anchorCount, anchorLimit), width / 2 - 24, height / 7 + 150, -1);
		}
		if(playerInfo == null)
			return;
		String claimsName = playerInfo.getClaimsName(currentSubConfigIndex);
		if(claimsName == null && currentSubConfigIndex != -1)
			claimsName = playerInfo.getClaimsName();
		if(claimsName == null || claimsName.isEmpty())
			claimsName = "N/A";
		claimsName = claimsName + " (" + currentSubConfigId + ")";
		Integer claimsColor = playerInfo.getClaimsColor(currentSubConfigIndex);
		if(claimsColor == null && currentSubConfigIndex != -1)
			claimsColor = playerInfo.getClaimsColor();
		if(claimsColor == null)
			claimsColor = -1;
		drawString(poseStack, font, claimsNameSupplier.get(claimsName), width / 2 - 24, height / 7 + 126, -1);
		drawString(poseStack, font, claimsColorSupplier.get(claimsColor), width / 2 - 24, height / 7 + 138, -1);

	}
	
	@Override
	public void render(PoseStack poseStack, int mouseX, int mouseY, float partial) {
		updateWidgets();
		renderBackground(poseStack);
		drawCenteredString(poseStack, font, title, width / 2, height / 7 - 17, -1);
		super.render(poseStack, mouseX, mouseY, partial);
	}

	@Override
	protected void renderPreDropdown(PoseStack poseStack, int mouseX, int mouseY, float partial) {
		super.renderPreDropdown(poseStack, mouseX, mouseY, partial);
		if(!serverHasMod)
			drawCenteredString(poseStack, font, NO_HANDSHAKE, width / 2, height / 7 - 6, 0xFFFF5555);
		else {
			if(serverHasPartiesEnabled) {
				if (OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().isLoading())
					drawString(poseStack, font, PARTY_SYNCING, width / 2 - 104 - font.width(PARTY_SYNCING), height / 7 + 30, -1);
				drawPartyInfo(poseStack, mouseX, mouseY, partial);
			} else
				drawCenteredString(poseStack, font, NO_PARTIES, width / 2, height / 7 + 30, 0xFFAAAAAA);

			if(serverHasClaimsEnabled) {
				if (OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClaimsManager().isLoading())
					drawString(poseStack, font, CLAIMS_SYNCING, width / 2 - 104 - font.width(CLAIMS_SYNCING), height / 7 + 102, -1);
				drawClaimsInfo(poseStack, mouseX, mouseY, partial);
			} else
				drawCenteredString(poseStack, font, NO_CLAIMS, width / 2, height / 7 + 102, 0xFFAAAAAA);
		}
	}

	@Override
	public boolean keyPressed(int p_96552_, int p_96553_, int p_96554_) {
		IKeyBindingHelper keyBindingHelper = Services.PLATFORM.getKeyBindingHelper();
		KeyMapping openKeyMapping = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getKeyBindings().openModMenu;
		if(keyBindingHelper.getBoundKey(openKeyMapping).getType() == InputConstants.Type.KEYSYM &&
				p_96552_ == keyBindingHelper.getBoundKey(openKeyMapping).getValue()) {
			onClose();
			return true;
		}
		return super.keyPressed(p_96552_, p_96553_, p_96554_);
	}
	
	@Override
	public boolean mouseClicked(double p_94695_, double p_94696_, int p_94697_) {
		IKeyBindingHelper keyBindingHelper = Services.PLATFORM.getKeyBindingHelper();
		if(getFocused() == null && keyBindingHelper.getBoundKey(OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getKeyBindings().openModMenu).getType() == InputConstants.Type.MOUSE
				&&
				p_94697_ == keyBindingHelper.getBoundKey(OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getKeyBindings().openModMenu).getValue()
				) {
			onClose();
			return true;
		}
		return super.mouseClicked(p_94695_, p_94696_, p_94697_);
	}
	
	@Override
	public void setFocused(GuiEventListener l) {//setFocused
		GuiEventListener currentFocused = getFocused();
		if(currentFocused != null && currentFocused != l && currentFocused instanceof EditBox)
			((EditBox) currentFocused).setFocus(false);
		super.setFocused(l);
	}

	@Override
	public boolean isPauseScreen() {
		return getEscape() != null && getEscape().isPauseScreen();
	}
	
}
