package eu.tintera.plume.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.adaptive.LocalPaneNeighbours
import eu.tintera.plume.core.adaptive.LocalPaneRole
import eu.tintera.plume.core.adaptive.LocalWindowControlsClearance
import eu.tintera.plume.core.adaptive.PaneNeighbours
import eu.tintera.plume.core.adaptive.PaneRole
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

/** Co je v bočním panelu okna s chatem. */
private sealed interface BubbleSide {
    data class Profile(val chatId: Long) : BubbleSide

    data class Thread(val chatId: Long, val threadId: Long, val messageId: Long?) : BubbleSide
}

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
    // Panel drží obal, ne položka zásobníku: přežije prohlížeč médií otevřený nad konverzací.
    var side by remember { mutableStateOf<BubbleSide?>(null) }
    val currentOnSidePanel by rememberUpdatedState(onSidePanel)
    LaunchedEffect(side != null) { currentOnSidePanel(side != null) }
    val decorators = listOf<NavEntryDecorator<NavKey>>(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
    )

    /**
     * Navigace konverzace v bublině (hlavní i vlákno v panelu): média nad ní, zbytek do aplikace.
     * S bočním panelem jde profil a vlákno komentářů do panelu.
     */
    fun navigation(convSlot: AccountSlot, convChatId: Long, onBack: () -> Unit, back: Boolean) = ConversationNavigation(
        onBack = onBack,
        showBack = back,
        onOpenMedia = { messageId -> backStack.add(MediaRoute(convSlot, convChatId, messageId)) },
        onOpenMediaAt = { messageId, seconds -> backStack.add(MediaRoute(convSlot, convChatId, messageId, startSeconds = seconds)) },
        onOpenPollMedia = { messageId, index -> backStack.add(MediaRoute(convSlot, convChatId, messageId, pollMedia = index)) },
        onOpenArticleMedia = { messageId, index -> backStack.add(MediaRoute(convSlot, convChatId, messageId, articleMedia = index)) },
        onOpenSponsoredMedia = { messageId -> backStack.add(MediaRoute(convSlot, convChatId, messageId, sponsored = true)) },
        onForward = { onOpenInApp(convChatId) },
        onOpenChat = { target ->
            val threadId = target.threadId
            if (sidePanel && threadId != null) side = BubbleSide.Thread(target.chatId, threadId, target.messageId) else onOpenInApp(target.chatId)
        },
        onSearch = { onOpenInApp(convChatId) },
        // Hlavička a přepínač panelu: profil v panelu otevřít, otevřený panel zavřít.
        onOpenProfile = if (sidePanel) {
            { side = if (side == null) BubbleSide.Profile(convChatId) else null }
        } else {
            { onOpenInApp(convChatId) }
        },
        onOpenUserProfile = { userChatId -> if (sidePanel) side = BubbleSide.Profile(userChatId) else onOpenInApp(userChatId) },
        onCreatePoll = { onOpenInApp(convChatId) },
        onCreateChecklist = { onOpenInApp(convChatId) },
        onOpenWebApp = { onOpenInApp(convChatId) },
        onOpenBotShare = { onOpenInApp(convChatId) },
        onAddBotToGroup = { onOpenInApp(convChatId) },
        onOpenScreen = { onOpenInApp(convChatId) },
        onSwitchInline = { onOpenInApp(convChatId) },
        onAddMembers = { onOpenInApp(convChatId) },
        onShareContact = { onOpenInApp(convChatId) },
        onEditChat = { onOpenInApp(convChatId) },
        onOpenJoinRequests = { onOpenInApp(convChatId) },
    )

    val provider = entryProvider<NavKey> {
        entry<ConversationRoute> { route ->
            val clearance = LocalWindowControlsClearance.current
            val open = side
            // Panely vedle sebe jako v hlavním okně: hlavička konverzace dostane přepínač panelu
            // (`ProfilePaneButton`) a vlákno ve sloupci se chová jako sloupec vedle kanálu.
            CompositionLocalProvider(
                LocalPanesSideBySide provides sidePanel,
                LocalPaneNeighbours provides PaneNeighbours(extraBeside = open != null, extraCard = true),
            ) {
                Row(Modifier.fillMaxSize()) {
                    // Tlačítka okna vpravo (Windows) leží nad panelem, ne nad konverzací.
                    CompositionLocalProvider(LocalWindowControlsClearance provides if (open != null) clearance.copy(end = 0.dp) else clearance) {
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            ChatColorTheme(route.chatId, onBack = onClose) {
                                ConversationScreen(
                                    viewModel = koinViewModel(
                                        key = "bubble-conversation-${route.chatId}",
                                        parameters = { parametersOf(route.chatId, route.messageId, route.threadId, route.topicId, route.savedTopicId) },
                                    ),
                                    // Šipka zpět v bublině: konverzace je kořen, pod ní nic není — bublinu sbalí.
                                    navigation = navigation(route.slot, route.chatId, onBack = onClose, back = showBack),
                                )
                            }
                        }
                    }
                    if (open != null) {
                        VerticalDivider()
                        CompositionLocalProvider(
                            LocalWindowControlsClearance provides clearance.copy(start = 0.dp),
                            LocalPaneRole provides PaneRole.Extra,
                        ) {
                            Box(Modifier.width(BUBBLE_SIDE_WIDTH).fillMaxHeight()) {
                                BubbleSidePanel(open, route.slot, backStack, onOpenInApp, ::navigation, onClose = { side = null })
                            }
                        }
                    }
                }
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
    NavDisplay(
        entries = rememberDecoratedNavEntries(backStack, decorators, provider),
        transitionSpec = transitions.forward(),
        popTransitionSpec = transitions.pop(),
        predictivePopTransitionSpec = transitions.predictivePop(),
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onClose() },
    )
}

/** Profil chatu, nebo vlákno komentářů v bočním panelu okna s chatem. */
@Composable
private fun BubbleSidePanel(
    side: BubbleSide,
    slot: AccountSlot,
    backStack: MutableList<NavKey>,
    onOpenInApp: (chatId: Long) -> Unit,
    navigation: (AccountSlot, Long, () -> Unit, Boolean) -> ConversationNavigation,
    onClose: () -> Unit,
) {
    when (side) {
        is BubbleSide.Profile -> {
            val searchRequests = koinInject<ConversationSearchRequests>()
            val jumpRequests = koinInject<ConversationJumpRequests>()
            ChatColorTheme(side.chatId, onBack = onClose) {
                ChatProfileScreen(
                    viewModel = koinViewModel(key = "bubble-profile-${side.chatId}", parameters = { parametersOf(side.chatId) }),
                    onBack = onClose,
                    // Hledat patří konverzaci vedle: panel se zavře a konverzace otevře hledání.
                    onSearch = {
                        searchRequests.request(side.chatId)
                        onClose()
                    },
                    onOpenChat = onOpenInApp,
                    onOpenMedia = { messageId, articleMedia ->
                        backStack.add(MediaRoute(slot, side.chatId, messageId, fromSharedMedia = true, articleMedia = articleMedia))
                    },
                    onOpenPhotos = { backStack.add(MediaRoute(slot, side.chatId, messageId = 0L, profilePhotos = true)) },
                    onEdit = { onOpenInApp(side.chatId) },
                    onShareContact = { onOpenInApp(side.chatId) },
                    onAddMembers = { onOpenInApp(side.chatId) },
                    onOpenMemberRights = { _, _ -> onOpenInApp(side.chatId) },
                    onOpenMainWebApp = { onOpenInApp(side.chatId) },
                    onOpenMessage = { messageId -> jumpRequests.request(side.chatId, messageId) },
                    onOpenBookmarks = { onOpenInApp(side.chatId) },
                    onOpenCommunity = { onOpenInApp(side.chatId) },
                    onOpenStories = { _, _ -> onOpenInApp(side.chatId) },
                    // Kořen panelu vedle vlastní konverzace: zavírá ho přepínač v její hlavičce.
                    paneRoot = true,
                    besideOwnConversation = true,
                )
            }
        }
        is BubbleSide.Thread -> ChatColorTheme(side.chatId, onBack = onClose) {
            ConversationScreen(
                viewModel = koinViewModel(
                    key = "bubble-thread-${side.chatId}-${side.threadId}",
                    parameters = { parametersOf(side.chatId, side.messageId, side.threadId, null, null) },
                ),
                navigation = navigation(slot, side.chatId, onClose, false),
            )
        }
    }
}

/** Šířka bočního panelu okna s chatem — jako panel seznamu (`ContentWidth.Pane`). */
internal val BUBBLE_SIDE_WIDTH = ContentWidth.Pane
