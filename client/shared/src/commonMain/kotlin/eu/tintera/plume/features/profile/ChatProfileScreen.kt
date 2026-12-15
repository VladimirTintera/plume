package eu.tintera.plume.features.profile

import eu.tintera.plume.core.ui.SnackbarMessage
import eu.tintera.plume.core.ui.BackButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.adaptive.paneHeaderOutside
import androidx.compose.material3.TopAppBarDefaults
import eu.tintera.plume.core.adaptive.paneHeaderContainerColor
import eu.tintera.plume.core.adaptive.PaneHeader
import eu.tintera.plume.core.adaptive.PaneBandActions
import eu.tintera.plume.core.adaptive.inPaneBand
import eu.tintera.plume.core.adaptive.paneScaffoldColor
import eu.tintera.plume.core.adaptive.PaneBody
import eu.tintera.plume.core.ui.rememberRestoringScrollState
import eu.tintera.plume.core.ui.rememberAttachmentPicker
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import eu.tintera.plume.core.telegram.ChatKind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.tintera.plume.core.telegram.ProfileKind
import eu.tintera.plume.core.ui.Avatar
import eu.tintera.plume.core.ui.chatAvatarKey
import eu.tintera.plume.core.ui.chatTitleKey
import eu.tintera.plume.features.calls.rememberStartCall
import eu.tintera.plume.core.adaptive.WindowControlsEndSpace
import eu.tintera.plume.core.adaptive.WindowControlsSpace

/**
 * Profil chatu: velká fotka a jméno, řada akcí, údaje a u skupiny členové.
 *
 * - **Avatar a název přiletí z hlavičky konverzace** — tytéž sdílené klíče (`chatAvatarKey`,
 *   `chatTitleKey`) jako ze seznamu chatů do konverzace.
 * - **Údaje a členové jsou skupiny jako v Nastavení** (`TitledGroup`): nadpis a karta s řádky.
 *   Aplikace tak má pro „seznam vlastností" jeden vzhled.
 * - **Akce jsou tónované dlaždice** s ikonou nad popiskem — velký cíl, a popisek řekne, co se stane
 *   (ztlumit / zapnout zvuk), ne jen stav.
 * - **Hledat zavře profil a otevře hledání v konverzaci** ([onSearch]); hledání patří konverzaci,
 *   profil by ho jen zdvojil.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChatProfileScreen(
    viewModel: ChatProfileViewModel,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onOpenChat: (chatId: Long) -> Unit,
    /** Fotka nebo video ze záložky Média: otevře se prohlížeč, stejně jako z konverzace. */
    onOpenMedia: (messageId: Long, articleMedia: Int) -> Unit,
    /** Ťuknutí na velkou fotku: historie profilových fotek v prohlížeči. */
    onOpenPhotos: () -> Unit,
    /** Úprava skupiny; nabídne se, jen když na ni uživatel má právo. */
    onEdit: () -> Unit,
    /** ⋮ → Sdílet kontakt: výběr chatů, do kterých kontakt poslat. */
    onShareContact: (userId: Long) -> Unit = {},
    /** ⋮ → Přidat členy / odběratele: výběr lidí. */
    onAddMembers: () -> Unit = {},
    /** Práva správce ([admin] `true`), nebo omezení jednoho člena. */
    onOpenMemberRights: (userId: Long, admin: Boolean) -> Unit,
    /** Hlavní mini aplikace bota; dlaždice „Otevřít" se nabízí jen botovi, který ji má. */
    onOpenMainWebApp: () -> Unit = {},
    /** Zpráva (sdílený odkaz, soubor…): zavřít profil a skočit v konverzaci na ni. */
    onOpenMessage: (messageId: Long) -> Unit = {},
    /** Záložky chatu — sheet je navigační destinace (`BookmarksRoute`), otevírá ho shell. */
    onOpenBookmarks: () -> Unit = {},
    /** Detail komunity, do které skupina nebo kanál patří (nebo kterou z profilu právě založil). */
    onOpenCommunity: (communityId: Long) -> Unit = {},
    /** ⋮ → Statistika a Místa v chatu; vedle vlastní konverzace je nabízí její ⋮. */
    history: ProfileHistoryActions = ProfileHistoryActions(),
    /**
     * Příběhy: [storyIds] z mřížky v profilu otevřené na [startStoryId], prázdné = aktivní
     * příběhy (ťuknutí na avatar s lemem).
     */
    onOpenStories: (storyIds: List<Int>, startStoryId: Int) -> Unit = { _, _ -> },
    /**
     * Profil je kořen bočního panelu vedle konverzace: bez šipky zpět i bez ✕. Panel otevírá
     * a zavírá přepínač v hlavičce konverzace (`ProfilePaneButton`), který stojí pořád na jednom
     * místě. Profil nad jiným panelem (člen z profilu skupiny) a obrazovky otevřené z profilu
     * (úprava, práva člena) šipku zpět mají — vedou zpátky v panelu. V pásu vedle konverzace
     * (`inPaneBand`) ji nemá nikdo: boční panel zavírá přepínač panelu.
     */
    paneRoot: Boolean = false,
    /**
     * Profil stojí vedle konverzace s týmž chatem: v liště (v pásu s hlavičkou konverzace,
     * `PaneBand`) nemá nadpis ani vlastní akce, jen akce konverzace. Jméno chatu je v hlavičce
     * konverzace, akce nad chatem i úprava v jejím ⋮ ([ChatActions]) — opakovaly by totéž vedle.
     */
    besideOwnConversation: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = chatActionsViewModel(viewModel.chatId)
    val bookmarks by viewModel.chatBookmarks.collectAsStateWithLifecycle()
    val chatColor by viewModel.chatColor.collectAsStateWithLifecycle()
    var showChatColor by rememberSaveable { mutableStateOf(false) }
    var showBusinessHours by rememberSaveable { mutableStateOf(false) }
    // Index otevřené ukázky mini aplikace; `null` = prohlížeč zavřený.
    var openAppPreview by rememberSaveable { mutableStateOf<Int?>(null) }
    var showSecretKey by rememberSaveable { mutableStateOf(false) }
    // Zvuk z Telegramu pro tenhle chat: tóny účtu a zápis má ViewModel zvuků z Nastavení.
    val sounds = rememberChatSounds(viewModel.chatId)
    val tones by sounds.tones.collectAsStateWithLifecycle()
    var showSound by rememberSaveable { mutableStateOf(false) }
    // Ukládání do galerie pro tenhle chat — vlastní ViewModel, ať profil nenese další závislost.
    val autosaveViewModel = rememberChatAutosaveViewModel(viewModel.chatId)
    val autosaveState = autosaveViewModel?.state?.collectAsStateWithLifecycle()?.value
    var showAutosave by rememberSaveable { mutableStateOf(false) }
    // Návrat z úpravy chatu (název, popis, veřejný odkaz): profil se tu skládá znovu, ale
    // ViewModel přežil a jinak by ukazoval, co přečetl při otevření.
    LaunchedEffect(Unit) { viewModel.refreshOnReturn() }
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOnOpenChat by rememberUpdatedState(onOpenChat)

    LaunchedEffect(state.openChat) {
        val target = state.openChat ?: return@LaunchedEffect
        viewModel.consumeOpenChat()
        currentOnOpenChat(target)
    }
    val currentOnOpenMedia by rememberUpdatedState(onOpenMedia)
    LaunchedEffect(state.openMedia) {
        val target = state.openMedia ?: return@LaunchedEffect
        viewModel.consumeOpenMedia()
        currentOnOpenMedia(target.messageId, target.articleMedia)
    }
    val currentOnMemberRights by rememberUpdatedState(onOpenMemberRights)
    LaunchedEffect(state.openMemberRights) {
        val target = state.openMemberRights ?: return@LaunchedEffect
        viewModel.consumeOpenMemberRights()
        currentOnMemberRights(target.userId, target.admin)
    }

    state.mediaCalendar?.let { calendar ->
        MediaCalendarSheet(
            calendar = calendar,
            onPick = viewModel::pickCalendarDay,
            onLoadMore = viewModel::loadMoreCalendar,
            onDismiss = viewModel::closeMediaCalendar,
        )
    }

    // Komunita chatu: „Vyloučit z komunity" u člena a potvrzení s chaty, které vlastní.
    val communityViewModel = state.profile?.communityId?.let { rememberProfileCommunityViewModel(viewModel.chatId) }
    val community = communityViewModel?.community?.collectAsStateWithLifecycle()?.value
    communityViewModel?.let { CommunityBanDialog(it) }
    val communityNotice = communityViewModel?.state?.collectAsStateWithLifecycle()?.value?.notice
    // Snackbar mimo efekt (jako `state.error` níž): vynulování hlášky by efekt zrušilo dřív.
    SnackbarMessage(communityNotice, snackbarHostState) { communityViewModel?.consumeNotice() }
    state.memberSheet?.let { member ->
        MemberActionsSheet(
            member = member,
            onBanFromCommunity = communityViewModel?.takeIf { community?.canBanMembers == true }?.let { vm ->
                {
                    viewModel.closeMemberActions()
                    vm.askBan(member.userId, member.name)
                }
            },
            onMessage = {
                viewModel.closeMemberActions()
                viewModel.openMember(member.userId)
            },
            onEditAdminRights = { viewModel.openMemberRights(admin = true) },
            onDismissAdmin = viewModel::dismissAdmin,
            onEditRestrictions = { viewModel.openMemberRights(admin = false) },
            onUnrestrict = viewModel::unrestrictMember,
            onEditTag = viewModel::editMemberTag,
            onBan = viewModel::confirmBan,
            onTransferOwnership = viewModel::startOwnershipTransfer,
            onDismiss = viewModel::closeMemberActions,
        )
    }
    state.memberBan?.let { member ->
        MemberBanDialog(member = member, onConfirm = viewModel::banMember, onDismiss = viewModel::cancelBan)
    }
    state.memberTag?.let { member ->
        MemberTagDialog(member = member, onConfirm = viewModel::setMemberTag, onDismiss = viewModel::cancelMemberTag)
    }
    state.memberTransfer?.let { member ->
        TransferOwnershipDialog(
            member = member,
            busy = state.transferBusy,
            onConfirm = viewModel::transferOwnership,
            onDismiss = viewModel::cancelOwnershipTransfer,
        )
    }
    // Snackbar MIMO tělo efektu: `consumeError` mění klíč efektu a zrušil by ho dřív, než se
    // hláška ukáže — tak to bylo, a profil žádnou hlášku (ani chybu) nikdy neukázal.
    SnackbarMessage(state.error, snackbarHostState) { viewModel.consumeError() }

    // Jeden scroll pro celý profil: čte ho i hlavička obrazovky (název se v ní ukáže, až ten
    // velký odjede pod ni), takže žije tady, ne v obsahu.
    val scrollState = rememberRestoringScrollState()
    var titleBottom by remember { mutableIntStateOf(Int.MAX_VALUE) }
    val titleInBar by remember { derivedStateOf { scrollState.value > titleBottom } }
    val personalPhotoPicker = rememberAttachmentPicker(onPicked = actions::personalPhotoFrom, onError = actions::reportError)
    var editContact by rememberSaveable { mutableStateOf(false) }
    val contact = state.profile?.contact
    if (editContact && contact != null) {
        EditContactSheet(
            contact = contact,
            name = contact.firstName,
            onSave = actions::saveContact,
            onSetPhoto = if (actions.canCropPhoto) personalPhotoPicker::pickMedia else null,
            onRemovePhoto = actions::removePersonalPhoto,
            onDismiss = { editContact = false },
        )
    }

    // Box kvůli ořezu navrhované fotky: překryv přes celou obrazovku leží nad profilem.
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = paneScaffoldColor(),
            modifier = modifier,
            contentWindowInsets = ScaffoldDefaults.contentWindowInsets
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                // V pásu vedle konverzace je hlavička v jedné řadě s její hlavičkou a nese i její
                // akce. Kořen vedle VLASTNÍ konverzace má jen ty: jméno je v hlavičce konverzace,
                // akce nad chatem i Upravit v jejím ⋮ (`ChatActions`).
                PaneHeader {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = paneHeaderContainerColor()),
                        title = {
                            AnimatedVisibility(
                                // V pásu bez nadpisu, jako každý boční panel (`ProfileSubpageTopBar`).
                                visible = titleInBar && state.profile != null && !besideOwnConversation && !inPaneBand(),
                                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                    slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 },
                                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                    slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 2 },
                            ) {
                                Text(state.profile?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        navigationIcon = {
                            WindowControlsSpace {
                                // Boční panel v pásu zavírá přepínač panelu, šipku nemá.
                                if (!paneRoot && !inPaneBand()) {
                                    BackButton(onBack)
                                }
                            }
                        },
                        actions = {
                            state.profile?.takeIf { !besideOwnConversation }?.let { profile ->
                                ProfileEditButton(profile = profile, onEdit = onEdit, onEditContact = { editContact = true })
                                ChatActions(
                                    viewModel = actions,
                                    onShareContact = onShareContact, onAddMembers = onAddMembers,
                                    // Profil člena jde otevřít z jeho zprávy ve skupině, bez
                                    // konverzace s ním — hovor je proto i v nabídce.
                                    onCall = rememberStartCall(profile.userId),
                                ) { groups -> ProfileMenuButton(groups, history) }
                            }
                            PaneBandActions()
                            WindowControlsEndSpace()
                        },
                    )
                }
            },
        ) { scaffoldPadding ->
            PaneBody(scaffoldPadding) { padding ->
                val profile = state.profile
                if (profile == null) {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        if (state.loading) LoadingIndicator()
                    }
                    return@PaneBody
                }

                // Spodek (navigační lišta) jde do obsahu: poslední položka se nad ni doroluje.
                val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
                val header: @Composable () -> Unit = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp),
                    ) {
                        ProfileHeader(
                            state = state,
                            profile = profile,
                            scroll = { scrollState.value },
                            onTitlePlaced = { titleBottom = it },
                            onOpenPhotos = onOpenPhotos,
                            onOpenStories = { onOpenStories(emptyList(), 0) },
                        )
                        if (state.offerContact && profile.kind == ProfileKind.User && profile.userId != null && !profile.isContact) {
                            AddContactButton(onClick = { actions.setContact(true) })
                        }
                        ProfileActions(
                            muted = state.muted,
                            onToggleMute = viewModel::toggleMute,
                            onSearch = onSearch,
                            onOpenApp = onOpenMainWebApp.takeIf { profile.hasMainWebApp },
                            directMessages = profile.directMessagesChatId?.let { profile.directMessagesAdmin },
                            onOpenDirectMessages = viewModel::openDirectMessages,
                        )
                        if (state.appPreviews.isNotEmpty()) {
                            BotAppPreviews(previews = state.appPreviews, onOpen = { openAppPreview = it })
                        }
                        val notifications = state.notifications
                        val showsAutoDelete = profile.canSetAutoDelete || profile.autoDeleteTime > 0
                        val chatAutosave = autosaveChatType(profile.kind, profile.isSecretChat)
                            ?.let { type -> autosaveState?.settings?.chatAutosave(profile.chatId, type) }
                        if (profile.usernames.isNotEmpty() || profile.phone != null || profile.birthdate != null || profile.about.isNotBlank() ||
                            profile.personalChannel != null || profile.contact?.note?.isNotBlank() == true || profile.business != null ||
                            notifications != null || showsAutoDelete || profile.linkedChat != null || bookmarks.isNotEmpty() ||
                            chatAutosave != null ||
                            profile.secretChatKey != null ||
                            viewModel.supportsChatColor
                        ) {
                            ProfileInfo(
                                profile,
                                notifications = notifications,
                                bookmarkCount = bookmarks.size,
                                onOpenBookmarks = onOpenBookmarks,
                                onLinkClick = viewModel::openLink,
                                onOpenLinkedChat = viewModel::openLinkedChat,
                                onOpenPersonalChannel = viewModel::openPersonalChannel,
                                onOpenNotifications = viewModel::openNotificationSheet,
                                autosave = chatAutosave,
                                onOpenAutosave = { showAutosave = true },
                                onOpenAutoDelete = viewModel::openAutoDeleteSheet.takeIf { profile.canSetAutoDelete },
                                onOpenSecretKey = { showSecretKey = true },
                                chatColor = chatColor,
                                onOpenChatColor = { showChatColor = true }.takeIf { viewModel.supportsChatColor },
                                onOpenBusinessHours = { showBusinessHours = true },
                                onOpenBusinessAddress = viewModel::openBusinessAddress,
                                onOpenCollectible = viewModel::openCollectible,
                            )
                        }
                        // Komunita je údaj o chatu jako propojený kanál, ale nese i akci (založit),
                        // takže má blok vlastní, s vlastním ViewModelem.
                        if (profile.kind == ProfileKind.Group || profile.kind == ProfileKind.Channel) {
                            ProfileCommunity(profile, onOpenCommunity)
                        }
                        // Hudba patří k člověku jako bio, ale je to seznam, ne údaj — vlastní blok
                        // pod údaji, před záložkami.
                        state.profileAudios?.takeIf { it.isNotEmpty() }?.let { audios ->
                            val playback by viewModel.playback.collectAsStateWithLifecycle()
                            ProfileMusic(
                                audios = audios,
                                chatId = profile.chatId,
                                playback = playback,
                                onToggle = viewModel::toggleProfileAudio,
                                // Vlastní hudba se spravuje v úpravě profilu; vlastní profil se tu neotevírá.
                                onRemove = null,
                            )
                        }
                    }
                }

                val autosaveType = autosaveChatType(profile.kind, profile.isSecretChat)
                autosaveViewModel?.let {
                    ChatAutosaveHost(
                        viewModel = it,
                        chatId = profile.chatId,
                        type = autosaveType,
                        open = showAutosave,
                        onClose = { showAutosave = false },
                        snackbarHostState = snackbarHostState,
                    )
                }

                val secretKey = profile.secretChatKey
                if (showSecretKey && secretKey != null) {
                    SecretChatKeySheet(key = secretKey, partnerName = profile.title, onDismiss = { showSecretKey = false })
                }

                if (state.autoDeleteSheet) {
                    AutoDeleteSheet(
                        current = profile.autoDeleteTime,
                        secret = profile.isSecretChat,
                        onSelect = viewModel::setAutoDelete,
                        onDismiss = viewModel::closeAutoDeleteSheet,
                    )
                }

                val businessHours = profile.business?.openingHours.orEmpty()
                if (showBusinessHours && businessHours.isNotEmpty()) {
                    BusinessHoursSheet(hours = businessHours, onDismiss = { showBusinessHours = false })
                }

                openAppPreview?.let { index ->
                    AppPreviewViewer(previews = state.appPreviews, initial = index, onDismiss = { openAppPreview = null })
                }

                state.openGift?.let { gift ->
                    ProfileGiftSheet(gift = gift, onDismiss = viewModel::closeGift)
                }

                state.collectible?.let { sheet ->
                    CollectibleInfoSheet(sheet = sheet, onOpenUrl = viewModel::openLink, onDismiss = viewModel::closeCollectible)
                }

                if (showChatColor) {
                    ChatColorSheet(
                        current = chatColor,
                        onSelect = viewModel::setChatColor,
                        onDismiss = { showChatColor = false },
                    )
                }

                val notifications = state.notifications
                if (state.notificationSheet && notifications != null) {
                    ChatNotificationSheet(
                        prefs = notifications,
                        supportsConversationSettings = viewModel.supportsConversationSettings,
                        onMute = viewModel::mute,
                        onUnmute = viewModel::unmute,
                        onOption = viewModel::setNotificationOption,
                        onOpenConversationSettings = viewModel::openConversationSettings,
                        onReset = viewModel::resetNotifications,
                        onDismiss = viewModel::closeNotificationSheet,
                        soundLabel = chatSoundLabel(notifications, tones),
                        onPickSound = {
                            // Dva sheety přes sebe ne: upozornění se zavře, výběr zvuku otevře.
                            viewModel.closeNotificationSheet()
                            showSound = true
                        },
                    )
                }
                ChatSoundHost(
                    viewModel = sounds,
                    chatId = profile.chatId,
                    prefs = notifications,
                    open = showSound,
                    onClose = { showSound = false },
                    snackbarHostState = snackbarHostState,
                )

                // Pod hlavičkou nad kartou by fotka narazila na horní hranu karty: dřív ji odsazovala
                // lišta, teď začíná obsah přímo na kartě.
                // Bez lišty (vedle vlastní konverzace) začíná fotka u horní hrany karty — odstup jako pod hlavičkou venku.
                val contentTop = padding.calculateTopPadding() + if (paneHeaderOutside() || besideOwnConversation) 16.dp else 0.dp
                val tabs = state.tabs
                if (tabs.isEmpty()) {
                    // Chat bez sdíleného obsahu a bez seznamu členů: žádné záložky, jen údaje.
                    // Prázdná záložka by slibovala něco, co v chatu není.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(top = contentTop, bottom = 24.dp + bottom),
                    ) {
                        header()
                    }
                } else {
                    ProfileTabs(
                        state = state,
                        tabs = tabs,
                        viewModel = viewModel,
                        scrollState = scrollState,
                        header = header,
                        topPadding = contentTop,
                        bottomPadding = 24.dp + bottom,
                        onOpenMessage = onOpenMessage,
                        onOpenStories = onOpenStories,
                    )
                }
            }
        }
        ChatActionsHost(viewModel = actions, onMessage = viewModel::reportError, onOpenChat = onOpenChat)
    }
}

/** Tvar avataru podle druhu profilu — týž jako v seznamu chatů a hlavičce konverzace. */
internal fun ProfileKind.chatKind(): ChatKind = when (this) {
    ProfileKind.Group -> ChatKind.Group
    ProfileKind.Channel -> ChatKind.Channel
    ProfileKind.User, ProfileKind.Bot, ProfileKind.SavedMessages -> ChatKind.Private
}
