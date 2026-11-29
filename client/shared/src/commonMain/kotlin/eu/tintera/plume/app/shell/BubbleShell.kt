package eu.tintera.plume.app.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.adaptive.LocalPaneBand
import eu.tintera.plume.core.adaptive.LocalPaneResizeOwners
import eu.tintera.plume.core.adaptive.PROFILE_CARD_MARGINS
import eu.tintera.plume.core.adaptive.Panes
import eu.tintera.plume.core.adaptive.rememberPaneBand
import eu.tintera.plume.core.adaptive.rememberPaneCardDecorator
import eu.tintera.plume.core.navigation.ChatCalendarRoute
import eu.tintera.plume.core.navigation.ChatExportRoute
import eu.tintera.plume.core.navigation.ChatInsightsRoute
import eu.tintera.plume.core.navigation.ChatPlacesRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.features.chatexport.ChatExportScreen
import eu.tintera.plume.features.chatinsights.ChatInsightsScreen
import eu.tintera.plume.features.conversation.ChatCalendarPaneHost
import eu.tintera.plume.features.places.ChatPlacesScreen
import eu.tintera.plume.core.adaptive.LocalPaneNeighbours
import eu.tintera.plume.core.adaptive.PaneNeighbours
import eu.tintera.plume.core.ui.LocalPanesSideBySide
import eu.tintera.plume.features.conversation.ConversationJumpRequests
import eu.tintera.plume.features.conversation.ConversationSearchRequests
import eu.tintera.plume.features.profile.ChatProfileScreen
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import eu.tintera.plume.app.root.presentation.theme.ChatColorTheme
import eu.tintera.plume.features.conversation.ConversationReplyRequests
import eu.tintera.plume.features.conversation.SponsoredLinkRequests
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.NavSavedStateConfiguration
import eu.tintera.plume.core.navigation.SAVED_ROUTES_VERSION
import androidx.compose.runtime.key
import eu.tintera.plume.core.accounts.Accounts
import eu.tintera.plume.core.accounts.AccountScope
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.features.conversation.ConversationNavigation
import eu.tintera.plume.features.conversation.ConversationScreen
import eu.tintera.plume.core.ui.LocalArticleMediaFlight
import eu.tintera.plume.core.ui.LocalPollMediaFlight
import eu.tintera.plume.features.media.MediaViewerScreen
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Jedna konverzace v bublině (Android 11+, `BubbleActivity`): konverzace a nad ní prohlížeč médií.
 *
 * **Vlastní malý zásobník, ne [AppShell].** Konverzace má přes dvacet napojení na shell (profil,
 * přeposlání, mini aplikace, ankety, odkazy…) a navigační singletony (`ChatOpenRequests`,
 * `KeyboardShortcuts`) jsou na proces — druhá kopie shellu v bublině by si s hlavní aktivitou
 * přebírala požadavky. V bublině proto zůstává jen to, co k rychlé odpovědi patří: zprávy,
 * psaní, přílohy a média. Všechno ostatní otevře plnou aplikaci ([onOpenInApp]) — u akcí nad
 * konverzací (profil, přeposlání…) na této konverzaci, u odkazu na jiný chat na něm.
 *
 * `NavDisplay` tu je kvůli sdíleným přechodům: konverzace i prohlížeč čtou
 * `LocalNavAnimatedContentScope`, který mimo něj neexistuje.
 */
@Composable
fun BubbleShell(
    slot: AccountSlot,
    chatId: Long,
    onOpenInApp: (chatId: Long) -> Unit,
    onClose: () -> Unit,
    /** Šipka zpět v hlavičce konverzace; okno na desktopu ji nemá (zavírá se tlačítkem okna). */
    showBack: Boolean = true,
    /**
     * Boční panel vedle konverzace (okno s chatem na desktopu): profil chatu a vlákno komentářů
     * kanálu se otevřou v něm, jako v hlavním okně, místo předání do aplikace. Bublina na telefonu
     * ho nemá — je úzká. [onSidePanel] hlásí, že se panel otevřel / zavřel (okno se o něj roztáhne).
     */
    sidePanel: Boolean = false,
    onSidePanel: (open: Boolean) -> Unit = {},
) {
    val accounts = koinInject<Accounts>()
    // Účet mezitím odhlášený: bublina systému dožije, není co v ní ukázat.
    val account = accounts.find(slot) ?: return
    AccountScope(account) { BubbleContent(accounts, slot, chatId, onOpenInApp, onClose, showBack, sidePanel, onSidePanel) }
}

/** Scéna okna s chatem (desktop): konverzace jako detail a boční sloupec, bez seznamu chatů. */
internal object ChatWindowScene

/** Šířka bočního sloupce okna s chatem včetně okrajů karty — jako výchozí profil v hlavním okně. */
internal val BUBBLE_SIDE_WIDTH = ContentWidth.Pane + PROFILE_CARD_MARGINS

/**
 * Položka bočního sloupce: profil, vlákno komentářů vedle kanálu, nebo nástroje nad historií
 * (kalendář zpráv, statistika chatu, místa, export) — jako třetí panel v hlavním okně.
 */
private fun NavKey.isSide(): Boolean = this is ChatProfileRoute || this is ConversationRoute && beside ||
    this is ChatCalendarRoute || this is ChatInsightsRoute || this is ChatPlacesRoute || this is ChatExportRoute

@Composable
private fun BubbleContent(
    accounts: Accounts,
    slot: AccountSlot,
    chatId: Long,
    onOpenInApp: (chatId: Long) -> Unit,
    onClose: () -> Unit,
    showBack: Boolean,
    sidePanel: Boolean,
    onSidePanel: (open: Boolean) -> Unit,
) {
    val backStack = key(SAVED_ROUTES_VERSION) {
        rememberNavBackStack(NavSavedStateConfiguration, ConversationRoute(slot, chatId))
    }
    val replyRequests = koinInject<ConversationReplyRequests>()
    val sponsoredLinks = koinInject<SponsoredLinkRequests>()
    val searchRequests = koinInject<ConversationSearchRequests>()
    val jumpRequests = koinInject<ConversationJumpRequests>()
    val sideOpen = sidePanel && backStack.any { it.isSide() }
    val currentOnSidePanel by rememberUpdatedState(onSidePanel)
    LaunchedEffect(sideOpen) { currentOnSidePanel(sideOpen) }

    fun pop(route: NavKey) {
        backStack.remove(route)
    }

    /** Boční sloupec: [route] místo toho, co v něm je; `null` = zavřít. Prohlížeč nad ním zůstane pod. */
    fun showSide(route: NavKey?) {
        backStack.removeAll { it.isSide() }
        if (route != null) backStack.add(route)
    }

    /**
     * Navigace konverzace v bublině (hlavní i vlákno ve sloupci): média nad ní, zbytek do aplikace.
     * S bočním sloupcem jde profil a vlákno komentářů do něj, jako v hlavním okně.
     */
    fun navigation(route: ConversationRoute) = ConversationNavigation(
        // Šipka zpět v bublině: konverzace je kořen, pod ní nic není — bublinu sbalí.
        onBack = if (route.beside) { { pop(route) } } else onClose,
        showBack = showBack && !route.beside,
        onOpenMedia = { messageId -> backStack.add(MediaRoute(route.slot, route.chatId, messageId)) },
        onOpenMediaAt = { messageId, seconds -> backStack.add(MediaRoute(route.slot, route.chatId, messageId, startSeconds = seconds)) },
        onOpenPollMedia = { messageId, index -> backStack.add(MediaRoute(route.slot, route.chatId, messageId, pollMedia = index)) },
        onOpenArticleMedia = { messageId, index -> backStack.add(MediaRoute(route.slot, route.chatId, messageId, articleMedia = index)) },
        onOpenSponsoredMedia = { messageId -> backStack.add(MediaRoute(route.slot, route.chatId, messageId, sponsored = true)) },
        onForward = { onOpenInApp(route.chatId) },
        onOpenChat = { target ->
            val threadId = target.threadId
            if (sidePanel && threadId != null) {
                showSide(ConversationRoute(route.slot, target.chatId, target.messageId, threadId = threadId, beside = true))
            } else {
                onOpenInApp(target.chatId)
            }
        },
        onSearch = { onOpenInApp(route.chatId) },
        // Hlavička a přepínač panelu: profil ve sloupci otevřít, otevřený sloupec zavřít (`toggleProfile`).
        onOpenProfile = if (sidePanel) {
            { showSide(if (backStack.lastOrNull()?.isSide() == true) null else ChatProfileRoute(route.slot, route.chatId)) }
        } else {
            { onOpenInApp(route.chatId) }
        },
        onOpenUserProfile = { userChatId -> if (sidePanel) showSide(ChatProfileRoute(route.slot, userChatId)) else onOpenInApp(userChatId) },
        onCreatePoll = { onOpenInApp(route.chatId) },
        onCreateChecklist = { onOpenInApp(route.chatId) },
        onOpenWebApp = { onOpenInApp(route.chatId) },
        onOpenBotShare = { onOpenInApp(route.chatId) },
        onAddBotToGroup = { onOpenInApp(route.chatId) },
        onOpenScreen = { onOpenInApp(route.chatId) },
        onSwitchInline = { onOpenInApp(route.chatId) },
        onAddMembers = { onOpenInApp(route.chatId) },
        onShareContact = { onOpenInApp(route.chatId) },
        onEditChat = { onOpenInApp(route.chatId) },
        onOpenJoinRequests = { onOpenInApp(route.chatId) },
        // Nástroje nad historií celého chatu do sloupce, jako v hlavním okně (ne ve vlákně ve sloupci).
        // Kalendář je přepínač: otevřený zavře (`toggleCalendar` v hlavním okně).
        onOpenCalendar = if (sidePanel && !route.beside) {
            { anchor ->
                val open = backStack.lastOrNull() is ChatCalendarRoute
                showSide(if (open) null else ChatCalendarRoute(route.slot, route.chatId, anchor = anchor))
            }
        } else {
            null
        },
        onOpenInsights = if (sidePanel && !route.beside) { { showSide(ChatInsightsRoute(route.slot, route.chatId)) } } else null,
        onOpenPlaces = if (sidePanel && !route.beside) { { showSide(ChatPlacesRoute(route.slot, route.chatId)) } } else null,
        onOpenExport = if (sidePanel && !route.beside) { { showSide(ChatExportRoute(route.slot, route.chatId)) } } else null,
    )

    val provider = entryProvider<NavKey> {
        entry<ConversationRoute>(
            metadata = { route ->
                // V okně s chatem kreslí konverzaci a sloupec scéna panelů, jako zadokovaný chat v hlavním okně.
                if (sidePanel) {
                    (if (route.beside) Panes.extra(ChatWindowScene) else Panes.detail(ChatWindowScene)) + Panes.ownSurface() + Panes.headerOutside()
                } else {
                    emptyMap()
                }
            },
        ) { route ->
            ChatColorTheme(route.chatId, onBack = if (route.beside) { { pop(route) } } else onClose) {
                ConversationScreen(
                    viewModel = koinViewModel(
                        key = if (route.beside) "bubble-thread-${route.chatId}-${route.threadId}" else "bubble-conversation-${route.chatId}",
                        parameters = { parametersOf(route.chatId, route.messageId, route.threadId, route.topicId, route.savedTopicId) },
                    ),
                    navigation = navigation(route),
                )
            }
        }
        entry<ChatCalendarRoute>(metadata = Panes.extra(ChatWindowScene) + Panes.headerOutside()) { route ->
            ChatColorTheme(route.chatId, onBack = { pop(route) }) {
                ChatCalendarPaneHost(route.chatId, route.savedTopicId, route.directTopicId, route.anchor, onClose = { pop(route) })
            }
        }
        entry<ChatInsightsRoute>(metadata = Panes.extra(ChatWindowScene) + Panes.headerOutside()) { route ->
            ChatInsightsScreen(
                viewModel = koinViewModel(key = "bubble-insights-${route.chatId}", parameters = { parametersOf(route.chatId) }),
                onBack = { pop(route) },
            )
        }
        entry<ChatPlacesRoute>(metadata = Panes.extra(ChatWindowScene) + Panes.headerOutside()) { route ->
            ChatPlacesScreen(
                viewModel = koinViewModel(key = "bubble-places-${route.chatId}", parameters = { parametersOf(route.chatId) }),
                onBack = { pop(route) },
            )
        }
        entry<ChatExportRoute>(metadata = Panes.extra(ChatWindowScene) + Panes.headerOutside()) { route ->
            ChatExportScreen(
                viewModel = koinViewModel(key = "bubble-export-${route.chatId}", parameters = { parametersOf(route.chatId) }),
                onBack = { pop(route) },
            )
        }
        entry<ChatProfileRoute>(metadata = Panes.extra(ChatWindowScene) + Panes.headerOutside()) { route ->
            ChatColorTheme(route.chatId, onBack = { pop(route) }) {
                ChatProfileScreen(
                    viewModel = koinViewModel(key = "bubble-profile-${route.chatId}", parameters = { parametersOf(route.chatId) }),
                    onBack = { pop(route) },
                    // Hledat patří konverzaci vedle: sloupec se zavře a konverzace otevře hledání.
                    onSearch = {
                        searchRequests.request(route.chatId)
                        pop(route)
                    },
                    onOpenChat = onOpenInApp,
                    onOpenMedia = { messageId, articleMedia ->
                        backStack.add(MediaRoute(route.slot, route.chatId, messageId, fromSharedMedia = true, articleMedia = articleMedia))
                    },
                    onOpenPhotos = { backStack.add(MediaRoute(route.slot, route.chatId, messageId = 0L, profilePhotos = true)) },
                    onEdit = { onOpenInApp(route.chatId) },
                    onShareContact = { onOpenInApp(route.chatId) },
                    onAddMembers = { onOpenInApp(route.chatId) },
                    onOpenMemberRights = { _, _ -> onOpenInApp(route.chatId) },
                    onOpenMainWebApp = { onOpenInApp(route.chatId) },
                    onOpenMessage = { messageId -> jumpRequests.request(route.chatId, messageId) },
                    onOpenBookmarks = { onOpenInApp(route.chatId) },
                    onOpenCommunity = { onOpenInApp(route.chatId) },
                    onOpenStories = { _, _ -> onOpenInApp(route.chatId) },
                    // Kořen sloupce vedle konverzace: zavírá ho přepínač v její hlavičce.
                    paneRoot = true,
                    besideOwnConversation = route.chatId == chatId,
                )
            }
        }
        entry<MediaRoute> { route ->
            CompositionLocalProvider(
                LocalPollMediaFlight provides route.pollMedia,
                LocalArticleMediaFlight provides route.articleMedia,
            ) {
                MediaViewerScreen(
                    viewModel = koinViewModel(
                        key = "bubble-media-${route.chatId}-${route.messageId}-${route.pollMedia}-${route.articleMedia}-${route.sponsored}",
                        parameters = {
                            parametersOf(
                                route.chatId,
                                route.messageId,
                                route.pollMedia,
                                route.profilePhotos,
                                route.articleMedia,
                                route.storyId,
                                route.sponsored,
                            )
                        },
                    ),
                    onBack = { backStack.remove(route) },
                    onForward = { onOpenInApp(route.chatId) },
                    // Prohlížeč leží vždy přímo nad konverzací téhož chatu, takže je kam odpovědět.
                    onReply = { messageId ->
                        replyRequests.request(route.chatId, messageId)
                        backStack.remove(route)
                    },
                    startSeconds = route.startSeconds,
                    onOpenSponsoredLink = { url ->
                        sponsoredLinks.request(route.chatId, url)
                        backStack.remove(route)
                    },
                )
            }
        }
    }.inRouteAccount(accounts)
    val transitions = rememberNavTransitions(chatContainer = false)
    val onBack: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onClose() }
    if (!sidePanel) {
        val decorators = listOf<NavEntryDecorator<NavKey>>(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        )
        NavDisplay(
            entries = rememberDecoratedNavEntries(backStack, decorators, provider),
            transitionSpec = transitions.forward(),
            popTransitionSpec = transitions.pop(),
            predictivePopTransitionSpec = transitions.predictivePop(),
            onBack = onBack,
        )
        return
    }

    // Okno s chatem: scéna panelů jako v hlavním okně — jedna lišta nad konverzací i sloupcem, akce
    // konverzace na konci lišty, odjezd sloupce a zavření zpět / Esc drží scéna (`PaneScene`).
    val paneCard = rememberPaneCardDecorator()
    val decorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
        paneCard,
    )
    // Čí karta smí hlásit polohu a nechat místo pro akce v pásu: jen sloupec, který je vidět.
    val owners = backStack.lastOrNull { it.isSide() }?.let { setOf(provider(it).contentKey) }.orEmpty()
    val spec = PaneSceneSpec(
        layout = PaneSceneLayout(
            twoPane = true,
            sideBesideList = true,
            listWidth = 0.dp,
            sideWidth = BUBBLE_SIDE_WIDTH,
            instant = false,
        ),
        detailPlaceholder = null,
        conversationActions = true,
        withList = false,
    )
    CompositionLocalProvider(
        LocalPanesSideBySide provides true,
        LocalPaneNeighbours provides PaneNeighbours(listBeside = false, extraBeside = sideOpen, extraCard = true),
        LocalPaneBand provides rememberPaneBand(),
        LocalPaneResizeOwners provides owners,
    ) {
        // Plocha okna pod kartami jako v hlavním okně (`AppShell`, široká plocha). Bez ní byla plocha
        // `surface` z kořene aplikace a lišta stránky s bloky řádků (statistika, kalendář) na ní
        // svítila tónem stránky, kdežto hlavička konverzace vedle ne.
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
            NavDisplay(
                entries = rememberDecoratedNavEntries(backStack, decorators, provider),
                transitionSpec = transitions.forward(),
                popTransitionSpec = transitions.pop(),
                predictivePopTransitionSpec = transitions.predictivePop(),
                onBack = onBack,
                sceneStrategies = listOf(PaneSceneStrategy { scene -> spec.takeIf { scene == ChatWindowScene } }),
            )
        }
    }
}
