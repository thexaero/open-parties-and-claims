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

package xaero.pac.client.gui.party;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import xaero.pac.OpenPartiesAndClaims;
import xaero.pac.client.controls.keybinding.IKeyBindingHelper;
import xaero.pac.client.font.util.FontUtils;
import xaero.pac.client.gui.*;
import xaero.pac.client.gui.util.EditBoxUtils;
import xaero.pac.client.gui.util.GuiConstants;
import xaero.pac.client.gui.util.GuiPlayerIconUtils;
import xaero.pac.client.gui.util.GuiTextureLocations;
import xaero.pac.client.gui.widget.FixedEditBox;
import xaero.pac.client.gui.widget.TexturedButton;
import xaero.pac.client.parties.party.IClientParty;
import xaero.pac.client.parties.party.IClientPartyAllyInfo;
import xaero.pac.client.parties.party.IClientPartyStorage;
import xaero.pac.client.world.capability.ClientWorldMainCapability;
import xaero.pac.client.world.capability.api.ClientWorldCapabilityTypes;
import xaero.pac.common.packet.parties.*;
import xaero.pac.common.parties.party.IPartyPlayerInfo;
import xaero.pac.common.parties.party.member.IPartyMember;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.platform.Services;
import xaero.pac.common.util.FastStringSortedList;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.IntFunction;

public class PartyScreen extends XPACScreen {

	public static final String CHAT_MESSAGE_COMMAND_PREFIX = "opm ";
	public static final int CHAT_WIDTH = 299 - ScrollableLineList.SCROLL_BAR_WIDTH;
	private static Component STAFF_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_staff_label")
			.withStyle(ChatFormatting.GRAY);
	private static Component OTHER_MEMBERS_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_other_members_label")
			.withStyle(ChatFormatting.GRAY);
	private static Component MEMBER_LIST_TITLE = Component.translatable("gui.xaero_pac_ui_party_screen_member_list_narration");

	private static Component OPTIONS_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_member_options_label")
			.withStyle(ChatFormatting.GRAY);
	private static Component OPTIONS_NA_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_member_options_na_label")
			.withStyle(ChatFormatting.DARK_GRAY);

	private static Component SINGLE_MEMBER_LIST_TITLE = Component.translatable("gui.xaero_pac_ui_party_screen_single_member_list_narration");
	private static Component VIEWED_MEMBER_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_member_label")
			.withStyle(ChatFormatting.GRAY);
	private static Component KICK_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_member_option_kick");
	private static Component KICK_CONFIRM = Component.translatable("gui.xaero_pac_ui_party_screen_member_option_kick_confirm1");
	private static Component DEFAULT_SEARCH_HINT = Component.translatable("gui.xaero_pac_ui_party_screen_default_search_hint");

	private static Component INVITE_PLAYERS_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_invite_players")
			.withStyle(ChatFormatting.GRAY);

	private static Component SINGLE_INVITE_LIST_TITLE = Component.translatable("gui.xaero_pac_ui_party_screen_single_invite_list_narration");
	private static Component VIEWED_INVITE_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_invite_label")
			.withStyle(ChatFormatting.GRAY);
	private static Component UNINVITE_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_invite_option_uninvite");
	private static Component UNINVITE_CONFIRM = Component.translatable("gui.xaero_pac_ui_party_screen_invite_option_uninvite_confirm1");

	private static final Component ADD_ALLIES_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_add_allies")
			.withStyle(ChatFormatting.GRAY);

	private static Component SINGLE_ALLY_LIST_TITLE = Component.translatable("gui.xaero_pac_ui_party_screen_single_ally_list_narration");
	private static Component VIEWED_ALLY_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_ally_label")
			.withStyle(ChatFormatting.GRAY);
	private static Component UNALLY_LABEL = Component.translatable("gui.xaero_pac_ui_party_screen_ally_option_unally");
	private static Component UNALLY_CONFIRM = Component.translatable("gui.xaero_pac_ui_party_screen_ally_option_unally_confirm1");

	private static Component ONLINE_PLAYER_TOOLTIP = Component.translatable("gui.xaero_pac_ui_party_screen_online_player");
	private static Component OFFLINE_PLAYER_TOOLTIP = Component.translatable("gui.xaero_pac_ui_party_screen_offline_player");

	private static Component LEAVE_CONFIRM1 = Component.translatable("gui.xaero_pac_ui_party_screen_leave_confirm1");
	private static Component LEAVE_CONFIRM2 = Component.translatable("gui.xaero_pac_ui_party_screen_leave_confirm2");

	private static Component DESTROY_CONFIRM1 = Component.translatable("gui.xaero_pac_ui_party_screen_destroy_confirm1");
	private static Component DESTROY_CONFIRM2 = Component.translatable("gui.xaero_pac_ui_party_screen_destroy_confirm2")
			.withStyle(ChatFormatting.RED);

	private static Component PARTIES_DISABLED = Component.translatable("gui.xaero_pac_ui_party_screen_disabled")
			.withStyle(ChatFormatting.RED);

	public static final ScrollableListLineType<IPartyMember, IPartyMember> PARTY_MEMBER_LINE_TYPE = ScrollableListLineType.Builder
			.<IPartyMember, IPartyMember>begin()
			.setInitialDataGetter((pm, m) -> pm)
			.setNarrationUpdater((pm, n) -> n.add(NarratedElementType.POSITION, pm.getUsername()))
			.setRenderer((ps, pm, w, h, mx, my, d, selected, canSelectMore, tc) -> {
				if(pm == null)
					return;
				Component usernameComponent = Component.literal(pm.getUsername());
				Component componentToRender = usernameComponent;
				if(selected){
					componentToRender = Component.literal("");
					componentToRender.getSiblings().add(GuiConstants.CHECK_SYMBOL);
					componentToRender.getSiblings().add(Component.literal(" "));
					componentToRender.getSiblings().add(usernameComponent);
				}
				int color = -1;
				if(!selected && !canSelectMore)
					color = 0xFF777777;
				PlayerInfo playerInfo = Minecraft.getInstance().getConnection().getPlayerInfo(pm.getUUID());
				boolean isOnline = playerInfo != null;
				int playerFaceX = 14;
				int playerFaceY = h / 2 - 4;
				int playerFaceShadowColor = 0xFF3e3e3e;
				GuiComponent.fill(ps, playerFaceX + 1, playerFaceY + 1, playerFaceX + 9, playerFaceY + 9, playerFaceShadowColor);
				if(isOnline) {
					Player player = Minecraft.getInstance().level.getPlayerByUUID(pm.getUUID());
					ResourceLocation playerSkinLocation = playerInfo.getSkinLocation();
					GuiPlayerIconUtils.renderIcon(ps, playerFaceX, playerFaceY, player, playerSkinLocation);
				} else {
					RenderSystem.setShaderTexture(0, GuiTextureLocations.MAIN);
					GuiComponent.blit(ps, playerFaceX, playerFaceY, 0, 7, 8, 8, 256, 256);
				}
				GuiComponent.drawString(ps, Minecraft.getInstance().font, componentToRender, 24, (h - 7) / 2, color);
				if(mx < 0 || mx >= w || my < 0 || my > h)
					return;
				if(mx >= playerFaceX && mx < playerFaceX + 8 && my >= playerFaceY && my < playerFaceY + 8)
					tc.accept(Minecraft.getInstance().font.split(isOnline ? ONLINE_PLAYER_TOOLTIP : OFFLINE_PLAYER_TOOLTIP, 200));
				else
					tc.accept(List.of(Component.literal(pm.getUUID() + "").getVisualOrderText()));
			})
			.setWidgetInit((data, w, h, widgets, screen) -> {
				widgets.add(
						new TexturedButton(
								5, (h - 9) / 2, 8, 8,
								7 * (data.getRank().ordinal() + (data.isOwner() ? 1 : 0)), 0, 7, 7,
								GuiTextureLocations.MAIN,
								b -> ((PartyScreen)screen).onMemberSelected(data),
								buttonTooltip(screen, Component.literal(data.isOwner() ? "OWNER" : data.getRank().name()), 200)
						));
			})
			.build();

	public static final ScrollableListLineType<IPartyPlayerInfo, IPartyPlayerInfo> PARTY_INVITE_LINE_TYPE = ScrollableListLineType.Builder
			.<IPartyPlayerInfo, IPartyPlayerInfo>begin()
			.setInitialDataGetter((pi, m) -> pi)
			.setNarrationUpdater((pi, n) -> n.add(NarratedElementType.POSITION, pi.getUsername()))
			.setRenderer((ps, pi, w, h, mx, my, d, selected, canSelectMore, tc) -> {
				if(pi == null)
					return;
				Component usernameComponent = Component.literal(pi.getUsername());
				Component componentToRender = usernameComponent;
				if(selected){
					componentToRender = Component.literal("");
					componentToRender.getSiblings().add(GuiConstants.CHECK_SYMBOL);
					componentToRender.getSiblings().add(Component.literal(" "));
					componentToRender.getSiblings().add(usernameComponent);
				}
				int color = -1;
				if(!selected && !canSelectMore)
					color = 0xFF777777;
				GuiComponent.drawString(ps, Minecraft.getInstance().font, componentToRender, 5, (h - 7) / 2, color);
				if(mx < 0 || mx >= w || my < 0 || my > h)
					return;
				tc.accept(List.of(Component.literal(pi.getUUID() + "").getVisualOrderText()));
			})
			.build();

	public static final ScrollableListLineType<IClientPartyAllyInfo, IClientPartyAllyInfo> PARTY_ALLY_LINE_TYPE = ScrollableListLineType.Builder
			.<IClientPartyAllyInfo, IClientPartyAllyInfo>begin()
			.setInitialDataGetter((a, m) -> a)
			.setNarrationUpdater((a, n) -> n.add(NarratedElementType.POSITION, a.getEffectiveAllyName()))
			.setRenderer((ps, a, w, h, mx, my, d, selected, canSelectMore, tc) -> {
				if(a == null)
					return;
				int availableWidth = w - 5 - Minecraft.getInstance().font.width("...");
				String displayAllyName = a.getEffectiveAllyName();
				int limitedLength = FontUtils.limitWordLengthByWidth(displayAllyName, Style.EMPTY, Minecraft.getInstance().font, availableWidth);
				if(displayAllyName.length() > limitedLength)
					displayAllyName = displayAllyName.substring(0, limitedLength) + "...";
				Component allyNameComponent = Component.literal(displayAllyName);
				Component componentToRender = allyNameComponent;
				if(selected){
					componentToRender = Component.literal("");
					componentToRender.getSiblings().add(GuiConstants.CHECK_SYMBOL);
					componentToRender.getSiblings().add(Component.literal(" "));
					componentToRender.getSiblings().add(allyNameComponent);
				}
				int color = -1;
				if(!selected && !canSelectMore)
					color = 0xFF777777;
				GuiComponent.drawString(ps, Minecraft.getInstance().font, componentToRender, 5, (h - 7) / 2, color);
				if(mx >= 0 && mx < w && my >= 0 && my <= h)
					tc.accept(List.of(Component.literal(a.getAllyDefaultName()).getVisualOrderText()));
			})
			.build();

	private boolean partiesEnabled;
	private SideBarTab viewedTab;
	private Map<SideBarTab, EditBox> searchFields;
	private Map<SideBarTab, ScrollableLineList> sideBarLists;
	private Map<SideBarTab, Button> sideBarTabButtons;
	private ScrollableLineList chatList;
	private EditBox chatField;
	private Button renameButton;
	private IClientParty<?, ?, ?> initForParty;
	private boolean searchResponderPaused;
	private final FastStringSortedList<IPartyMember> onlineStaffList;
	private final FastStringSortedList<IPartyMember> onlineMemberList;
	private long lastOnlineUpdateTime;
	private IPartyMember viewedMember;
	private SideBarTab viewedMemberFromTab;
	private IPartyPlayerInfo viewedInvite;
	private IClientPartyAllyInfo viewedAlly;
	private String lastSearchInput;
	private int partyNameBGX;
	private int partyNameBGY;
	private int partyNameBGW;
	private static SideBarTab lastMembersTab = SideBarTab.MEMBERS;

	public PartyScreen(Screen escape, Screen parent) {
		super(escape, parent, Component.translatable("gui.xaero_pac_ui_party_screen"));
		onlineStaffList = new FastStringSortedList<>(1);
		onlineMemberList = new FastStringSortedList<>(1);
		viewedTab = lastMembersTab;
	}
	
	@Override
	protected void init() {
		super.init();
		IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
		initForParty = partyStorage.getParty();
		ClientWorldMainCapability mainCap = (ClientWorldMainCapability) OpenPartiesAndClaims.INSTANCE.getCapabilityHelper().getCapability(minecraft.level, ClientWorldCapabilityTypes.MAIN_CAP);

		int chatListX = width / 2 - 210;
		int chatListY = this.height / 2 - 91 + 17;
		int chatFieldX = width / 2 - 209;
		int chatFieldY = this.height / 2 - 91 + 167;
		if(chatList == null) {
			chatList = ScrollableLineList.Builder.begin()
					.setScreen(this)
					.setTitle(Component.translatable("gui.xaero_pac_ui_party_screen_chat_narration"))
					.setX(chatListX)
					.setY(chatListY)
					.setW(CHAT_WIDTH)
					.setBackgroundColor(0x50000000)
					.setVisibleNumberOfLines(10)
					.setLineCountGetter(() -> partyStorage.getChat().getLineCount())
					.setElementGetter(i -> partyStorage.getChat().get(i))
					.setElementTypeGetter((i, element) -> ScrollableListCommonLineTypes.LEFT_TEXT)
					.setFocusedGetter(l -> getFocused() == l)
					.setAutoSelect(false)
					.setMaxSelections(0)
					.setAlwaysRenderScrollbar(true)
					.setScrolledToBottom(true)
					.build();
			chatField = new FixedEditBox(font, chatFieldX, chatFieldY, 297, 14, Component.translatable("gui.xaero_pac_ui_party_screen_chat_field_narration"));
			chatField.setMaxLength(256 - CHAT_MESSAGE_COMMAND_PREFIX.length());
		} else {
			chatList.x = chatListX;
			chatList.y = chatListY;
			chatList.refresh();
			chatField.x = chatFieldX;
			chatField.y = chatFieldY;
		}
		addScrollableLineList(chatList);
		addRenderableWidget(chatField);

		int playerListSearchX = width / 2 + 91;
		int playerListSearchY = this.height / 2 - 91 + 1;
		int playerListX = width / 2 + 90;
		int playerListY = this.height / 2 - 91 + 17;

		boolean tabCreationNeeded = sideBarLists == null;
		if(tabCreationNeeded) {
			searchFields = new HashMap<>();
			sideBarLists = new HashMap<>();
			ScrollableLineList.Builder sideBarListBuilder = ScrollableLineList.Builder.begin()
					.setScreen(this)
					.setX(playerListX)
					.setY(playerListY)
					.setW(110)
					.setBackgroundColor(0x50000000)
					.setVisibleNumberOfLines(11)
					.setFocusedGetter(l -> getFocused() == l)
					.setAutoSelect(true)
					.setAlwaysRenderScrollbar(true)
					.setMaxSelections(0);
			for (SideBarTab tab : SideBarTab.values()) {
				ScrollableLineList sideBarList = tab.listCreator.apply(this, sideBarListBuilder);
				sideBarLists.put(tab, sideBarList);
				EditBox searchField = new FixedEditBox(font, playerListSearchX, playerListSearchY, 118, 14, tab.searchNarration);
				if(tab.searchResolver == null) {
					searchField.setEditable(false);
					searchField.active = false;
				} else
					searchField.setResponder(this::onSideBarSearch);
				searchFields.put(tab, searchField);
			}
		}
		EditBox searchField = searchFields.get(viewedTab);
		lastSearchInput = searchField.getValue();
		ScrollableLineList sideBarList = sideBarLists.get(viewedTab);
		if(!tabCreationNeeded) {
			searchField.x = playerListSearchX;
			searchField.y = playerListSearchY;
			sideBarList.x = playerListX;
			sideBarList.y = playerListY;
			sideBarList.refresh();
		}
		addRenderableWidget(searchField);
		addScrollableLineList(sideBarList);
		sideBarTabButtons = new LinkedHashMap<>();
		int buttonsAdded = 0;
		for (SideBarTab tab : SideBarTab.values()) {
			if(tab.buttonName == null)
				continue;
			int buttonX = playerListX + 60 * (buttonsAdded & 1);
			int buttonY = buttonsAdded > 1 ? playerListY + sideBarList.getTotalHeight() : playerListSearchY - 21;
			Button button = new Button(
					buttonX, buttonY, 60, 20,
					tab.buttonName,
					b -> onSideBarTabButton(tab)
			);
			button.active = viewedTab != tab;
			sideBarTabButtons.put(tab, button);
			addRenderableWidget(button);
			buttonsAdded++;
		}

		int createLeaveDestroyX = width / 2 - 210;
		int createLeaveDestroyY = this.height / 2 - 111;
		String createLeaveDestroyLabel = initForParty == null ?
				"gui.xaero_pac_ui_create_party" :
				initForParty.getOwner().getUUID().equals(minecraft.player.getUUID()) ?
				"gui.xaero_pac_ui_party_screen_destroy_button" :
				"gui.xaero_pac_ui_party_screen_leave_button";
		Button.OnPress createLeaveDestroyAction = initForParty == null ?
				this::onCreateButton :
				initForParty.getOwner().getUUID().equals(minecraft.player.getUUID()) ?
				this::onDestroyButton :
				this::onLeaveButton;
		Button createLeaveDestroyButton = new Button(
				createLeaveDestroyX, createLeaveDestroyY, 60, 20,
				Component.translatable(createLeaveDestroyLabel),
				createLeaveDestroyAction
		);
		addRenderableWidget(createLeaveDestroyButton);

		partyNameBGX = width / 2 - 210;
		partyNameBGY = this.height / 2 - 91;
		partyNameBGW = 299;
		String partyName = partyStorage.getPartyName();
		if(initForParty != null && partyName != null) {
			renameButton = new TexturedButton(
					getRenameButtonX(), partyNameBGY + 1, 14, 14,
					8, 7, 8, 8,
					GuiTextureLocations.MAIN,
					this::onRenameButton,
					buttonTooltip(this, Component.translatable("gui.xaero_pac_ui_party_screen_rename_button_tooltip"), 200)
			);
			renameButton.active = isRenameButtonActive();
			addRenderableWidget(renameButton);
		}
		updateOnlineLists();
		partiesEnabled = mainCap.getClientWorldData().serverHasMod() && mainCap.getClientWorldData().serverHasPartiesEnabled();
		minecraft.keyboardHandler.setSendRepeatsToGui(true);
	}

	private int getRenameButtonX(){
		IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
		String partyName = partyStorage.getPartyName();
		return partyNameBGX + partyNameBGW / 2 + font.width(partyName) / 2;
	}

	private boolean isRenameButtonActive(){
		if(initForParty == null)
			return false;
		return initForParty.getMemberInfo(minecraft.player.getUUID()).getRank().ordinal() >= PartyMemberRank.ADMIN.ordinal();
	}

	private void onRenameButton(Button button) {
		Minecraft.getInstance().setScreen(RenamePartyScreen.Builder.begin().setParent(this).build());
	}

	private void onLeaveButton(Button button) {
		Minecraft.getInstance().setScreen(new ConfirmScreen(result -> {
			if(result)
				OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyLeavePacket());
			Minecraft.getInstance().setScreen(this);
		}, LEAVE_CONFIRM1, LEAVE_CONFIRM2));
	}

	private void onDestroyButton(Button button) {
		Minecraft.getInstance().setScreen(new ConfirmScreen(result -> {
			if(result)
				OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyDestroyPacket());
			Minecraft.getInstance().setScreen(this);
		}, DESTROY_CONFIRM1, DESTROY_CONFIRM2));
	}

	private void onCreateButton(Button button) {
		OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyCreatePacket());
	}

	private void updateOnlineLists() {
		onlineStaffList.clear();
		onlineMemberList.clear();
		lastOnlineUpdateTime = System.currentTimeMillis();
		if(initForParty == null)
			return;
		Collection<PlayerInfo> onlinePlayers = minecraft.getConnection().getOnlinePlayers();
		for (PlayerInfo onlinePlayer : onlinePlayers) {
			GameProfile onlinePlayerProfile = onlinePlayer.getProfile();
			IPartyMember memberInfo = initForParty.getMemberInfo(onlinePlayerProfile.getId());
			if(memberInfo == null)
				continue;
			String memberNameKey = memberInfo.getUsername().toLowerCase();
			FastStringSortedList<IPartyMember> destinationList = memberInfo.getRank() != PartyMemberRank.MEMBER ?
					onlineStaffList : onlineMemberList;
			destinationList.add(memberNameKey, memberInfo);
		}
		if(viewedTab == SideBarTab.ONLINE)
			onMembersUpdate();
	}

	private void onSideBarSearch(String input) {
		if(searchResponderPaused)
			return;
		if (initForParty == null)
			return;
		if(input.equals(lastSearchInput))
			return;
		lastSearchInput = input;
		ScrollableLineList sideBarList = sideBarLists.get(viewedTab);
		if(input.isEmpty()) {
			sideBarList.setScrollPos(0);
			return;
		}
		int searchedPos = viewedTab.searchResolver.apply(this, input);
		if(searchedPos < 0)
			return;
		sideBarList.setScrollPos(searchedPos);
		int visibleLinesIndex = searchedPos - sideBarList.getScrollPos();
		List<? extends GuiEventListener> sideBarListLines = sideBarList.children();
		if(visibleLinesIndex < sideBarListLines.size())
			sideBarList.setFocused(sideBarListLines.get(visibleLinesIndex));
	}

	private void onEditBoxEnter(EditBox editBox) {
		EditBox currentSearchField = searchFields.get(viewedTab);
		if(editBox == currentSearchField) {
			//clearing without affecting scroll pos
			searchResponderPaused = true;
			currentSearchField.setValue("");
			searchResponderPaused = false;
			return;
		}
		if(editBox == chatField){
			String text = editBox.getValue();
			if(!text.isEmpty()) {
//				OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyMessagePacket(text));
				minecraft.player.commandSigned(CHAT_MESSAGE_COMMAND_PREFIX + text, null);
				editBox.setValue("");
				editBox.setCursorPosition(0);
				editBox.setHighlightPos(0);
			}
		}
	}

	private void onSideBarTabButton(SideBarTab tab){
		if(tab == SideBarTab.MEMBERS || tab == SideBarTab.ONLINE)
			lastMembersTab = tab;
		SideBarTab oldTab = viewedTab;
		viewedTab = tab;
		EditBox currentSearchField = searchFields.get(tab);
		currentSearchField.setValue("");
		init(minecraft, width, height);
		setFocused(sideBarTabButtons.get(oldTab));
	}

	private void onBackButton(Button b) {
		goBack();
	}
	
	@Override
	public void tick() {
		super.tick();
		EditBox currentSearchField = searchFields.get(viewedTab);
		if(currentSearchField != null)
			currentSearchField.tick();
		if(chatField != null)
			chatField.tick();
	}
	
	@Override
	public boolean keyPressed(int code, int scancode, int mods) {
		GuiEventListener focused = getFocused();
		if(focused instanceof EditBox editBox && editBox.isFocused()){
			if(code == InputConstants.KEY_RETURN || code == InputConstants.KEY_NUMPADENTER)
				onEditBoxEnter(editBox);
		} else {
			IKeyBindingHelper keyBindingHelper = Services.PLATFORM.getKeyBindingHelper();
			KeyMapping openKeyMapping = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getKeyBindings().openModMenu;
			KeyMapping openPartyScreen = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getKeyBindings().openPartyScreen;
			if (keyBindingHelper.getBoundKey(openKeyMapping).getType() == InputConstants.Type.KEYSYM &&
					code == keyBindingHelper.getBoundKey(openKeyMapping).getValue() ||
					keyBindingHelper.getBoundKey(openPartyScreen).getType() == InputConstants.Type.KEYSYM &&
							code == keyBindingHelper.getBoundKey(openPartyScreen).getValue()
			) {
				onClose();
				return true;
			}
		}
		return super.keyPressed(code, scancode, mods);
	}

	@Override
	public void render(PoseStack poseStack, int mouseX, int mouseY, float partial) {
		if(renameButton != null) {
			renameButton.x = getRenameButtonX();
			renameButton.active = isRenameButtonActive();
		}
		IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
		IClientParty<?, ?, ?> currentParty = partyStorage.getParty();
		if(initForParty != currentParty)
			init(minecraft, width, height);
		if(viewedTab == SideBarTab.ONLINE && System.currentTimeMillis() - lastOnlineUpdateTime > 1000)
			updateOnlineLists();
		renderBackground(poseStack);

		int partyNameBGH = 16;
		int partyNameOutlineColor = 0xFFA0A0A0;
		int partyNameBackgroundColor = 0x50000000;
		hLine(poseStack, partyNameBGX, partyNameBGX + partyNameBGW - 1, partyNameBGY, partyNameOutlineColor);
		hLine(poseStack, partyNameBGX, partyNameBGX + partyNameBGW - 1, partyNameBGY + partyNameBGH - 1, partyNameOutlineColor);
		vLine(poseStack, partyNameBGX, partyNameBGY, partyNameBGY + partyNameBGH - 1, partyNameOutlineColor);
		vLine(poseStack, partyNameBGX + partyNameBGW - 1, partyNameBGY, partyNameBGY + partyNameBGH - 1, partyNameOutlineColor);
		fill(poseStack, partyNameBGX + 1, partyNameBGY + 1, partyNameBGX + partyNameBGW - 1, partyNameBGY + partyNameBGH - 1, partyNameBackgroundColor);

		EditBox currentSearchField = searchFields.get(viewedTab);
		boolean searchBoxNeedsHint = !currentSearchField.isFocused() && currentSearchField.getValue().isEmpty() && viewedTab.searchHint != null;
		if(searchBoxNeedsHint){
			searchResponderPaused = true;
			EditBoxUtils.setEditBoxValueChecked(currentSearchField, I18n.get(viewedTab.searchHint), 0xFF555555);
			currentSearchField.setCursorPosition(0);
			currentSearchField.setHighlightPos(0);
			searchResponderPaused = false;
		}
		boolean chatBoxNeedsHint = !chatField.isFocused() && chatField.getValue().isEmpty();
		if(chatBoxNeedsHint) {
			EditBoxUtils.setEditBoxValueChecked(chatField, I18n.get("gui.xaero_pac_ui_party_screen_chat_hint"), 0xFF555555);
			chatField.setCursorPosition(0);
			chatField.setHighlightPos(0);
		}
		super.render(poseStack, mouseX, mouseY, partial);
		if(searchBoxNeedsHint){
			searchResponderPaused = true;
			EditBoxUtils.setEditBoxValueChecked(currentSearchField, "", EditBox.DEFAULT_TEXT_COLOR);
			searchResponderPaused = false;
		}
		if(chatBoxNeedsHint)
			EditBoxUtils.setEditBoxValueChecked(chatField, "", EditBox.DEFAULT_TEXT_COLOR);

		if(currentParty != null && partyStorage.getPartyName() != null) {
			drawCenteredString(
					poseStack, font, partyStorage.getPartyName(),
					partyNameBGX + partyNameBGW / 2, partyNameBGY + partyNameBGH / 2 - 4, -1
			);
			if(
					nextTooltip == null &&
					mouseX >= partyNameBGX && mouseX < partyNameBGX + partyNameBGW &&
					mouseY >= partyNameBGY && mouseY < partyNameBGY + partyNameBGH
			)
				nextTooltip = List.of(Component.literal(currentParty.getDefaultName()).getVisualOrderText());
		}
		if(!partiesEnabled)
			drawCenteredString(poseStack, font, PARTIES_DISABLED, width / 2, height / 2 + 100, 0xFFFF5555);
		else if (OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().isLoading())
			drawCenteredString(poseStack, font, MainMenu.PARTY_SYNCING, width / 2, height / 2 + 100, -1);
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
		return false;
	}

	private void onMemberSelected(IPartyMember selectedMember){
		viewedMemberFromTab = viewedTab;
		viewedMember = selectedMember;
		viewedTab = SideBarTab.SINGLE_MEMBER;
		ScrollableLineList sideBarList = sideBarLists.get(viewedTab);
		sideBarList.clearSelection();
		init(minecraft, width, height);
		setFocused(sideBarLists.get(viewedTab));
	}

	private void onInviteSelected(IPartyPlayerInfo selectedInvite){
		viewedInvite = selectedInvite;
		viewedTab = SideBarTab.SINGLE_INVITE;
		ScrollableLineList sideBarList = sideBarLists.get(viewedTab);
		sideBarList.clearSelection();
		init(minecraft, width, height);
		setFocused(sideBarLists.get(viewedTab));
	}

	private void onAllySelected(IClientPartyAllyInfo selectedAlly){
		viewedAlly = selectedAlly;
		viewedTab = SideBarTab.SINGLE_ALLY;
		ScrollableLineList sideBarList = sideBarLists.get(viewedTab);
		sideBarList.clearSelection();
		init(minecraft, width, height);
		setFocused(sideBarLists.get(viewedTab));
	}

	public void onChatUpdate(int linesRemoved) {
		if(linesRemoved > 0) {
			if(!chatList.isScrolledToBottom()) {
				chatList.setScrollPos(chatList.getScrollPos() - linesRemoved);
				return;
			}
		}
		chatList.refresh();
	}

	public void onMembersUpdate(){
		if(viewedTab == SideBarTab.MEMBERS || viewedTab == SideBarTab.ONLINE)
			sideBarLists.get(viewedTab).refreshOnRender();
	}

	public void onInvitesUpdate(){
		if(viewedTab == SideBarTab.INVITES)
			sideBarLists.get(viewedTab).refreshOnRender();
	}

	public void onAlliesUpdate(){
		if(viewedTab == SideBarTab.ALLIES)
			sideBarLists.get(viewedTab).refreshOnRender();
	}

	public enum SideBarTab {
		MEMBERS(
				(screen, listBuilder) -> {
					IntFunction<Object> memberListElementGetter = i -> {
						if(screen.initForParty == null)
							return null;
						if(i == 0)
							return STAFF_LABEL;
						int staffCount = screen.initForParty.getRankedMemberCount();
						if(i == staffCount + 1)
							return null;
						if(i == staffCount + 2)
							return OTHER_MEMBERS_LABEL;
						if(i > staffCount + 2)
							return screen.initForParty.getUnrankedPartyMember(i - staffCount - 3);
						return screen.initForParty.getRankedPartyMember(i - 1);
					};
					return listBuilder
							.setTitle(MEMBER_LIST_TITLE)
							.setLineCountGetter(() -> {
								if (screen.initForParty == null)
									return 0;
								return screen.initForParty.getMemberCount() + 3/*labels and space*/;
							})
							.setElementGetter(memberListElementGetter)
							.setElementTypeGetter((i, element) -> {
								if (element instanceof Component)
									return ScrollableListCommonLineTypes.LEFT_TEXT;
								return PARTY_MEMBER_LINE_TYPE;
							})
							.setSelectionCallback((index, selectedElementData) -> {
								if(selectedElementData instanceof IPartyMember selectedMember){
									screen.onMemberSelected(selectedMember);
									return false;
								}
								return true;
							})
							.build();
				},
				Component.translatable("gui.xaero_pac_ui_party_screen_members_button"),
				Component.translatable("gui.xaero_pac_ui_party_screen_member_list_search_narration"),
				"gui.xaero_pac_ui_party_screen_member_search_hint",
				(screen, input) -> {
					//purposely prioritizing unranked
					int unrankedSearchIndex = screen.initForParty.searchUnrankedMembers(input);
					if(unrankedSearchIndex < 0)
						unrankedSearchIndex = -unrankedSearchIndex - 1;
					if(unrankedSearchIndex < screen.initForParty.getUnrankedMemberCount()) {
						IPartyMember partyMemberAtIndex = screen.initForParty.getUnrankedPartyMember(unrankedSearchIndex);
						if (partyMemberAtIndex.getUsername().toLowerCase().startsWith(input.toLowerCase()))
							return unrankedSearchIndex + 3 + screen.initForParty.getRankedMemberCount();
					}
					int rankedSearchIndex = screen.initForParty.searchRankedMembers(input);
					if(rankedSearchIndex < 0)
						rankedSearchIndex = -rankedSearchIndex - 1;
					if(rankedSearchIndex < screen.initForParty.getRankedMemberCount()) {
						IPartyMember partyMemberAtIndex = screen.initForParty.getRankedPartyMember(rankedSearchIndex);
						if (partyMemberAtIndex.getUsername().toLowerCase().startsWith(input.toLowerCase()))
							return rankedSearchIndex + 1;
					}
					return -1;
				}),
		ONLINE(
				(screen, listBuilder) -> {
					IntFunction<Object> onlineListElementGetter = i -> {
						if(screen.initForParty == null)
							return null;
						if(i == 0)
							return STAFF_LABEL;
						int staffCount = screen.onlineStaffList.size();
						if(i == staffCount + 1)
							return null;
						if(i == staffCount + 2)
							return OTHER_MEMBERS_LABEL;
						if(i > staffCount + 2)
							return screen.onlineMemberList.get(i - staffCount - 3);
						return screen.onlineStaffList.get(i - 1);
					};
					return listBuilder
							.setTitle(MEMBER_LIST_TITLE)
							.setLineCountGetter(() -> {
								if (screen.initForParty == null)
									return 0;
								return screen.onlineStaffList.size() + screen.onlineMemberList.size() + 3/*labels and space*/;
							})
							.setElementGetter(onlineListElementGetter)
							.setElementTypeGetter((i, element) -> {
								if (element instanceof Component)
									return ScrollableListCommonLineTypes.LEFT_TEXT;
								return PARTY_MEMBER_LINE_TYPE;
							})
							.setSelectionCallback((index, selectedElementData) -> {
								if(selectedElementData instanceof IPartyMember selectedMember){
									screen.onMemberSelected(selectedMember);
									return false;
								}
								return true;
							})
							.build();
				},
				Component.translatable("gui.xaero_pac_ui_party_screen_online_button"),
				Component.translatable("gui.xaero_pac_ui_party_screen_online_list_search_narration"),
				"gui.xaero_pac_ui_party_screen_online_search_hint",
				(screen, input) -> {
					//purposely prioritizing unranked
					int unrankedSearchIndex = screen.onlineMemberList.getIndex(input);
					if(unrankedSearchIndex < 0)
						unrankedSearchIndex = -unrankedSearchIndex - 1;
					if(unrankedSearchIndex < screen.onlineMemberList.size()){
						IPartyMember partyMemberAtIndex = screen.onlineMemberList.get(unrankedSearchIndex);
						if(partyMemberAtIndex.getUsername().toLowerCase().startsWith(input.toLowerCase()))
							return unrankedSearchIndex + 3 + screen.onlineStaffList.size();
					}
					int rankedSearchIndex = screen.onlineStaffList.getIndex(input);
					if(rankedSearchIndex < 0)
						rankedSearchIndex = -rankedSearchIndex - 1;
					if(rankedSearchIndex < screen.onlineStaffList.size()){
						IPartyMember partyMemberAtIndex = screen.onlineStaffList.get(rankedSearchIndex);
						if(partyMemberAtIndex.getUsername().toLowerCase().startsWith(input.toLowerCase()))
							return rankedSearchIndex + 1;
					}
					return -1;
				}),
		INVITES(
				(screen, builder) -> {
					Component inviteListTitle = Component.translatable("gui.xaero_pac_ui_party_screen_invite_list_narration");
					IntFunction<Object> inviteListElementGetter = i -> {
						if(i == 0)
							return new ScrollableListActionOption(INVITE_PLAYERS_LABEL, () -> {
								int invitesLeft = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getInviteLimit() -
										screen.initForParty.getInviteCount();
								if(invitesLeft < 1)
									invitesLeft = 1;
								Minecraft.getInstance().setScreen(
										InvitePartyPlayersScreen.Builder.begin()
												.setParent(screen)
												.setMaxSelections(Math.min(20, invitesLeft))
												.build()
								);
								return false;
							});
						if(screen.initForParty == null)
							return null;
						return screen.initForParty.getInvite(i - 1);
					};
					return builder
							.setTitle(inviteListTitle)
							.setLineCountGetter(() -> {
								if (screen.initForParty == null)
									return 0;
								return screen.initForParty.getInviteCount() + 1;
							})
							.setElementGetter(inviteListElementGetter)
							.setElementTypeGetter((i, element) -> {
								if (element instanceof ScrollableListActionOption)
									return ScrollableListCommonLineTypes.ACTION_OPTION;
								return PARTY_INVITE_LINE_TYPE;
							})
							.setSelectionCallback((i, element) -> {
								if (element instanceof ScrollableListActionOption actionOption)
									return actionOption.getAction().getAsBoolean();
								if(element instanceof IPartyPlayerInfo selectedInvite){
									screen.onInviteSelected(selectedInvite);
									return false;
								}
								return true;
							})
							.build();
				},
				Component.translatable("gui.xaero_pac_ui_party_screen_invites_button"),
				Component.translatable("gui.xaero_pac_ui_party_screen_invite_list_search_narration"),
				"gui.xaero_pac_ui_party_screen_invite_search_hint",
				(screen, input) -> {
					int searchIndex = screen.initForParty.searchInvites(input);
					if(searchIndex < 0)
						searchIndex = -searchIndex - 1;
					if(searchIndex >= screen.initForParty.getInviteCount())
						return -1;
					IPartyPlayerInfo inviteAtSearchIndex = screen.initForParty.getInvite(searchIndex);
					if(!inviteAtSearchIndex.getUsername().toLowerCase().startsWith(input.toLowerCase()))
						return -1;
					return searchIndex + 1;
				}),
		ALLIES(
				(screen, builder) -> {
					Component allyListTitle = Component.translatable("gui.xaero_pac_ui_party_screen_allies_list_narration");
					IntFunction<Object> allyListElementGetter = i -> {
						if(screen.initForParty == null)
							return null;
						IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
						if(screen.initForParty != partyStorage.getParty())
							return null;
						if(i == 0)
							return new ScrollableListActionOption(ADD_ALLIES_LABEL, () -> {
								int alliesLeft = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage().getAllyLimit() -
										screen.initForParty.getAllyCount();
								if(alliesLeft < 1)
									alliesLeft = 1;
								Minecraft.getInstance().setScreen(
										AddPartyAlliesScreen.Builder.begin()
												.setParent(screen)
												.setMaxSelections(Math.min(20, alliesLeft))
												.build()
								);
								return false;
							});
						return partyStorage.getAllyInfoStorage().getAllyInfo(i - 1);
					};
					return builder
							.setTitle(allyListTitle)
							.setLineCountGetter(() -> {
								if (screen.initForParty == null)
									return 0;
								IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
								if(screen.initForParty != partyStorage.getParty())
									return 0;
								return partyStorage.getAllyInfoStorage().getCount() + 1;
							})
							.setElementGetter(allyListElementGetter)
							.setElementTypeGetter((i, element) -> {
								if (element instanceof ScrollableListActionOption)
									return ScrollableListCommonLineTypes.ACTION_OPTION;
								return PARTY_ALLY_LINE_TYPE;
							})
							.setSelectionCallback((i, element) -> {
								if (element instanceof ScrollableListActionOption actionOption)
									return actionOption.getAction().getAsBoolean();
								if(element instanceof IClientPartyAllyInfo selectedAlly){
									screen.onAllySelected(selectedAlly);
									return false;
								}
								return true;
							})
							.build();
				},
				Component.translatable("gui.xaero_pac_ui_party_screen_allies_button"),
				Component.translatable("gui.xaero_pac_ui_party_screen_ally_list_search_narration"),
				"gui.xaero_pac_ui_party_screen_ally_search_hint",
				(screen, input) -> {
					IClientPartyStorage<?, ?, ?> partyStorage = OpenPartiesAndClaims.INSTANCE.getClientDataInternal().getClientPartyStorage();
					if(screen.initForParty != partyStorage.getParty())
						return 0;
					int searchIndex = partyStorage.getAllyInfoStorage().getAllyIndex(input);
					if(searchIndex < 0)
						searchIndex = -searchIndex - 1;
					if(searchIndex >= partyStorage.getAllyInfoStorage().getCount())
						return -1;
					IClientPartyAllyInfo searchedAlly = partyStorage.getAllyInfoStorage().getAllyInfo(searchIndex);
					if(!searchedAlly.getEffectiveAllyName().toLowerCase().startsWith(input))
						return -1;
					return searchIndex;
				}),
		SINGLE_MEMBER(
				(screen, builder) -> {
					IntFunction<Object> memberElementGetter = i -> {
						if(screen.initForParty == null)
							return null;
						if(i == 0)
							return VIEWED_MEMBER_LABEL;
						if(i == 1)
							return screen.viewedMember;
						if(i == 2)
							return OPTIONS_LABEL;
						if(i == 3) {
							IPartyMember selfMemberInfo = screen.initForParty.getMemberInfo(Minecraft.getInstance().player.getUUID());
							if(selfMemberInfo == null)
								return OPTIONS_NA_LABEL;
							int selfRankIndex = selfMemberInfo.getRank().ordinal() + (selfMemberInfo.isOwner() ? 1 : 0);
							IPartyMember memberToKick = screen.viewedMember;
							int viewedMemberRank = memberToKick.getRank().ordinal() + (memberToKick.isOwner() ? 1 : 0);
							if(selfRankIndex >= PartyMemberRank.MODERATOR.ordinal() && selfRankIndex > viewedMemberRank)
								return new ScrollableListActionOption(KICK_LABEL, () -> {
									Component usernameComponent = Component.literal(memberToKick.getUsername())
											.withStyle(ChatFormatting.RED);
									Minecraft.getInstance().setScreen(new ConfirmScreen(result -> {
										if(result) {
											OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyKickPacket(memberToKick.getUUID()));
											if (screen.viewedMemberFromTab != null)
												screen.onSideBarTabButton(screen.viewedMemberFromTab);
										}
										Minecraft.getInstance().setScreen(screen);
									}, KICK_CONFIRM, usernameComponent));
									return false;
								});
							return OPTIONS_NA_LABEL;
						}
						int rankOptionIndex = i - 4;
						PartyMemberRank targetRank = PartyMemberRank.values()[rankOptionIndex];
						PartyMemberRank viewedMemberRank = screen.viewedMember.getRank();
						boolean rankOptionEnabled = targetRank != viewedMemberRank;
						MutableComponent rankOptionLabel = Component.translatable(
								"gui.xaero_pac_ui_party_screen_member_option_set_rank",
								PartyMemberRank.values()[rankOptionIndex]
						);
						if(!rankOptionEnabled)
							rankOptionLabel = rankOptionLabel.withStyle(ChatFormatting.DARK_GRAY);
						return new ScrollableListActionOption(rankOptionLabel, () -> {
							if(!rankOptionEnabled)
								return true;
							IPartyMember selfMemberInfo = screen.initForParty.getMemberInfo(Minecraft.getInstance().player.getUUID());
							if (selfMemberInfo == null)
								return false;
							int selfRankIndex = selfMemberInfo.getRank().ordinal() + (selfMemberInfo.isOwner() ? 1 : 0);
							if (targetRank.ordinal() >= selfRankIndex)
								return false;
							IPartyMember memberToRank = screen.viewedMember;
							Component usernameComponent = Component.literal(memberToRank.getUsername())
									.withStyle(ChatFormatting.YELLOW);
							Component rankNameComponent = Component.literal(targetRank.name()).withStyle(ChatFormatting.GREEN);
							Minecraft.getInstance().setScreen(new ConfirmScreen(result -> {
								if(result) {
									OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyRankPacket(memberToRank.getUUID(), targetRank));
									if (screen.viewedMemberFromTab != null) {
										if(viewedMemberRank == PartyMemberRank.MEMBER)
											screen.sideBarLists.get(screen.viewedMemberFromTab).setScrollPos(0);
										screen.onSideBarTabButton(screen.viewedMemberFromTab);
									}
								}
								Minecraft.getInstance().setScreen(screen);
							}, Component.translatable("gui.xaero_pac_ui_party_screen_member_option_set_rank_confirm1", rankNameComponent),
									usernameComponent
							));
							return false;
						});
					};
					return builder
							.setTitle(SINGLE_MEMBER_LIST_TITLE)
							.setLineCountGetter(() -> {
								if (screen.initForParty == null)
									return 0;
								if(screen.viewedMember == null)
									return 0;
								IPartyMember selfMemberInfo = screen.initForParty.getMemberInfo(Minecraft.getInstance().player.getUUID());
								if(selfMemberInfo == null)
									return 0;
								int selfRankIndex = selfMemberInfo.getRank().ordinal() + (selfMemberInfo.isOwner() ? 1 : 0);
								int viewedMemberRank = screen.viewedMember.getRank().ordinal() + (screen.viewedMember.isOwner() ? 1 : 0);
								if(selfRankIndex <= viewedMemberRank)
									return 4;
								return 4 + selfRankIndex;
							})
							.setElementGetter(memberElementGetter)
							.setElementTypeGetter((i, element) -> {
								if (element instanceof Component)
									return ScrollableListCommonLineTypes.LEFT_TEXT;
								if (element instanceof ScrollableListActionOption)
									return ScrollableListCommonLineTypes.ACTION_OPTION;
								return PARTY_MEMBER_LINE_TYPE;
							})
							.setSelectionCallback((index, selectedElementData) -> {
								if(selectedElementData instanceof ScrollableListActionOption actionOption)
									return actionOption.getAction().getAsBoolean();
								return true;
							})
							.build();
				},
				null,
				null,
				null,
				null
		),
		SINGLE_INVITE(
				(screen, builder) -> {
					IntFunction<Object> inviteElementGetter = i -> {
						if(screen.initForParty == null)
							return null;
						if(i == 0)
							return VIEWED_INVITE_LABEL;
						if(i == 1)
							return screen.viewedInvite;
						if(i == 2)
							return OPTIONS_LABEL;
						IPartyMember selfMemberInfo = screen.initForParty.getMemberInfo(Minecraft.getInstance().player.getUUID());
						if(selfMemberInfo == null)
							return OPTIONS_NA_LABEL;
						IPartyPlayerInfo inviteToRemove = screen.viewedInvite;
						if(selfMemberInfo.getRank().ordinal() > 1)
							return new ScrollableListActionOption(UNINVITE_LABEL, () -> {
								Component usernameComponent = Component.literal(inviteToRemove.getUsername())
										.withStyle(ChatFormatting.RED);
								Minecraft.getInstance().setScreen(new ConfirmScreen(result -> {
									if(result) {
										OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyKickPacket(inviteToRemove.getUUID()));
										screen.onSideBarTabButton(SideBarTab.INVITES);
									}
									Minecraft.getInstance().setScreen(screen);
								}, UNINVITE_CONFIRM, usernameComponent));
								return false;
							});
						return OPTIONS_NA_LABEL;
					};
					return builder
							.setTitle(SINGLE_INVITE_LIST_TITLE)
							.setLineCountGetter(() -> {
								if (screen.initForParty == null)
									return 0;
								if(screen.viewedInvite == null)
									return 0;
								IPartyMember selfMemberInfo = screen.initForParty.getMemberInfo(Minecraft.getInstance().player.getUUID());
								if(selfMemberInfo == null)
									return 0;
//								if(selfMemberInfo.getRank().ordinal() <= 1)
//									return 4;
								return 4;
							})
							.setElementGetter(inviteElementGetter)
							.setElementTypeGetter((i, element) -> {
								if (element instanceof Component)
									return ScrollableListCommonLineTypes.LEFT_TEXT;
								if (element instanceof ScrollableListActionOption)
									return ScrollableListCommonLineTypes.ACTION_OPTION;
								return PARTY_INVITE_LINE_TYPE;
							})
							.setSelectionCallback((index, selectedElementData) -> {
								if(selectedElementData instanceof ScrollableListActionOption actionOption)
									return actionOption.getAction().getAsBoolean();
								return true;
							})
							.build();
				},
				null,
				null,
				null,
				null
		),
		SINGLE_ALLY(
				(screen, builder) -> {
					IntFunction<Object> allyElementGetter = i -> {
						if(screen.initForParty == null)
							return null;
						if(i == 0)
							return VIEWED_ALLY_LABEL;
						if(i == 1)
							return screen.viewedAlly;
						if(i == 2)
							return OPTIONS_LABEL;
						IPartyMember selfMemberInfo = screen.initForParty.getMemberInfo(Minecraft.getInstance().player.getUUID());
						if(selfMemberInfo == null)
							return OPTIONS_NA_LABEL;
						IClientPartyAllyInfo allyToRemove = screen.viewedAlly;
						if(selfMemberInfo.getRank().ordinal() > 1)
							return new ScrollableListActionOption(UNALLY_LABEL, () -> {
								String effectiveAllyName = allyToRemove.getEffectiveAllyName();
								Component allyNameComponent = Component.literal(effectiveAllyName)
										.withStyle(ChatFormatting.RED);
								if(!allyToRemove.getAllyName().isEmpty())
									allyNameComponent.getSiblings().add(Component.literal(" (" + allyToRemove.getAllyDefaultName() + ")"));
								Minecraft.getInstance().setScreen(new ConfirmScreen(result -> {
									if(result) {
										OpenPartiesAndClaims.INSTANCE.getPacketHandler().sendToServer(new ServerboundPartyUnallyPacket(allyToRemove.getAllyId()));
										screen.onSideBarTabButton(SideBarTab.ALLIES);
									}
									Minecraft.getInstance().setScreen(screen);
								}, UNALLY_CONFIRM, allyNameComponent));
								return false;
							});
						return OPTIONS_NA_LABEL;
					};
					return builder
							.setTitle(SINGLE_ALLY_LIST_TITLE)
							.setLineCountGetter(() -> {
								if (screen.initForParty == null)
									return 0;
								if(screen.viewedAlly == null)
									return 0;
								IPartyMember selfMemberInfo = screen.initForParty.getMemberInfo(Minecraft.getInstance().player.getUUID());
								if(selfMemberInfo == null)
									return 0;
//								if(selfMemberInfo.getRank().ordinal() <= 1)
//									return 4;
								return 4;
							})
							.setElementGetter(allyElementGetter)
							.setElementTypeGetter((i, element) -> {
								if (element instanceof Component)
									return ScrollableListCommonLineTypes.LEFT_TEXT;
								if (element instanceof ScrollableListActionOption)
									return ScrollableListCommonLineTypes.ACTION_OPTION;
								return PARTY_ALLY_LINE_TYPE;
							})
							.setSelectionCallback((index, selectedElementData) -> {
								if(selectedElementData instanceof ScrollableListActionOption actionOption)
									return actionOption.getAction().getAsBoolean();
								return true;
							})
							.build();
				},
				null,
				null,
				null,
				null
		);

		private final BiFunction<PartyScreen, ScrollableLineList.Builder, ScrollableLineList> listCreator;
		private final Component buttonName;
		private final Component searchNarration;
		private final String searchHint;
		private final BiFunction<PartyScreen, String, Integer> searchResolver;

		SideBarTab(
				BiFunction<PartyScreen, ScrollableLineList.Builder, ScrollableLineList> listCreator, Component buttonName,
				Component searchNarration,
				String searchHint,
				BiFunction<PartyScreen, String, Integer> searchResolver
		) {
			this.listCreator = listCreator;
			this.buttonName = buttonName;
			this.searchNarration = searchNarration;
			this.searchHint = searchHint;
			this.searchResolver = searchResolver;
		}

	}

}
