package eu.tintera.plume.features.profile

import androidx.compose.runtime.Composable
import eu.tintera.plume.app.root.presentation.theme.ChatColorTheme
import eu.tintera.plume.core.navigation.AddMembersRoute
import eu.tintera.plume.core.navigation.BookmarksRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.ShareContactRoute
import eu.tintera.plume.core.navigation.WebAppRoute
import eu.tintera.plume.core.ui.LocalPanesSideBySide
import eu.tintera.plume.features.conversation.ConversationJumpRequests
import eu.tintera.plume.features.conversation.ConversationSearchRequests
import org.koin.compose.koinInject
import eu.tintera.plume.core.navigation.ChatInsightsRoute
import eu.tintera.plume.core.navigation.ChatPlacesRoute
import eu.tintera.plume.core.navigation.ChatStatisticsRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EditChatRoute
import eu.tintera.plume.core.navigation.LinkOpenRequests
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EventLogRoute
import eu.tintera.plume.core.navigation.InviteLinksRoute
import eu.tintera.plume.core.navigation.JoinRequestsRoute
import eu.tintera.plume.core.navigation.MemberRightsRoute
import eu.tintera.plume.core.navigation.RemovedMembersRoute
import eu.tintera.plume.core.navigation.ShellEntry
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/*
 * Podstránky profilu skupiny a kanálu ve třetím panelu: úprava a co se vrší nad ní. Obrazovka
 * otevřená odsud dědí větev (`archive`) routy, ze které se otevřela — v archivu zůstává v archivní
 * scéně. `entry` z nich generuje procesor `@ShellEntry`.
 */

/**
 * Profil je třetí panel (extra): na velké ploše se otevře vedle seznamu a konverzace, na
 * střední vedle konverzace (seznam se schová), na telefonu ji nahradí. Totéž obrazovky, které
 * se z něj otevírají — jako detail by nahradily konverzaci uprostřed. Jiná konverzace otevřená
 * nad profilem ho na široké ploše vystřídá profilem té nové (`followProfile`).
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.ChatProfileEntry(route: ChatProfileRoute) {
    val slot = route.slot
    val searchRequests = koinInject<ConversationSearchRequests>()
    val jumpRequests = koinInject<ConversationJumpRequests>()
    val sideBySide = LocalPanesSideBySide.current
    ChatColorTheme(route.chatId, onBack = { back(route) }) {
        ChatProfileScreen(
            viewModel = koinViewModel(key = "profile-${route.chatId}", parameters = { parametersOf(route.chatId) }),
            onBack = { back(route) },
            onOpenStories = { storyIds, start -> openStories(slot, route.chatId, storyIds, start) },
            // Hledat patří konverzaci: profil se zavře a konverzace pod ním otevře hledání.
            // Profil odesílatele otevřený ze skupiny má pod sebou SKUPINU — pak se místo ní
            // otevře konverzace s ním, jinak by hledání čekalo na chat, který není vidět.
            onSearch = {
                searchRequests.request(route.chatId)
                back(route)
                openConversationAbove(slot, route.chatId, route.archive)
            },
            onOpenChat = { chatId -> openConversationAbove(slot, chatId, route.archive) },
            // Z profilu letí fotka z mřížky sdílených médií, ne z bubliny — jiný klíč sdíleného prvku.
            onOpenMedia = { messageId, articleMedia ->
                push(MediaRoute(slot, route.chatId, messageId, fromSharedMedia = true, articleMedia = articleMedia))
            },
            onOpenPhotos = { push(MediaRoute(slot, route.chatId, messageId = 0L, profilePhotos = true)) },
            onEdit = { open(EditChatRoute(slot, route.chatId, archive = route.archive)) },
            onShareContact = { userId -> open(ShareContactRoute(slot, userId)) },
            onAddMembers = { open(AddMembersRoute(slot, route.chatId)) },
            onOpenMemberRights = { userId, admin -> push(MemberRightsRoute(slot, route.chatId, userId, admin, archive = route.archive)) },
            // Soukromý chat s botem má id bota, takže chat je zároveň bot.
            onOpenMainWebApp = {
                push(WebAppRoute(slot, route.chatId, route.chatId, url = "", launch = false, archive = route.archive, main = true))
            },
            onOpenMessage = { messageId ->
                jumpRequests.request(route.chatId, messageId)
                showMessageBelowProfile(slot, route.chatId, messageId, route.archive)
            },
            onOpenBookmarks = { openSheet(BookmarksRoute(slot, route.chatId, archive = route.archive)) },
            onOpenCommunity = { communityId -> openCommunity(slot, communityId) },
            history = ProfileHistoryActions(
                onOpenInsights = { open(ChatInsightsRoute(slot, route.chatId, archive = route.archive, fromProfile = true)) },
                onOpenPlaces = { open(ChatPlacesRoute(slot, route.chatId, archive = route.archive, fromProfile = true)) },
            ),
            paneRoot = sideBySide && standsOnDetail(route),
            besideOwnConversation = sideBySide && standsOnOwnConversation(route),
        )
    }
}

/** Úprava se vrší nad profil, ve třetím panelu ho nahradí. */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.EditChatEntry(route: EditChatRoute) {
    // Soukromý chat má id uživatele (kladné) a úpravu z něj profil nabízí jen u vlastního bota
    // (`ChatProfile.editsBot`) — skupiny a kanály mají id záporné.
    if (route.chatId > 0) {
        val links = koinInject<LinkOpenRequests>()
        BotEditScreen(
            viewModel = koinViewModel(key = "bot-edit-${route.chatId}", parameters = { parametersOf(route.chatId) }),
            onBack = { back(route) },
            // Nad úpravu, ne nad srovnaný seznam: zpět z BotFathera vede zpátky do úpravy.
            onOpenLink = { url -> links.request(url, route.slot, over = true) },
        )
        return
    }
    EditChatScreen(
        viewModel = koinViewModel(key = "edit-chat-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
        onOpenInviteLinks = { open(InviteLinksRoute(route.slot, route.chatId, archive = route.archive)) },
        onOpenJoinRequests = { open(JoinRequestsRoute(route.slot, route.chatId, archive = route.archive)) },
        onOpenRemoved = { banned -> open(RemovedMembersRoute(route.slot, route.chatId, banned, archive = route.archive)) },
        onOpenEventLog = { open(EventLogRoute(route.slot, route.chatId, archive = route.archive)) },
        onOpenStatistics = { open(ChatStatisticsRoute(route.slot, route.chatId, archive = route.archive)) },
        onDeleted = { chatGone(route.slot, route.chatId) },
        onUpgraded = { old, new -> chatUpgraded(route.slot, old, new) },
    )
}

/** Pozvánky a žádosti se vrší nad úpravu, taky ve třetím panelu. */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.InviteLinksEntry(route: InviteLinksRoute) {
    InviteLinksScreen(
        viewModel = koinViewModel(key = "invite-links-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}

@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.JoinRequestsEntry(route: JoinRequestsRoute) {
    JoinRequestsScreen(
        viewModel = koinViewModel(key = "join-requests-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}

@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.EventLogEntry(route: EventLogRoute) {
    EventLogScreen(
        viewModel = koinViewModel(key = "event-log-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
    )
}

/**
 * Omezení a vyhození se vrší nad úpravu. Klíč nese i druh seznamu: ViewModel se cachuje podle
 * klíče a Koin u cachované instance ignoruje nové parametry.
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.RemovedMembersEntry(route: RemovedMembersRoute) {
    RemovedMembersScreen(
        viewModel = koinViewModel(
            key = "removed-members-${route.chatId}-${route.banned}",
            parameters = { parametersOf(route.chatId, route.banned) },
        ),
        onBack = { back(route) },
        onOpenRestriction = { userId -> open(MemberRightsRoute(route.slot, route.chatId, userId, admin = false, archive = route.archive)) },
    )
}

/**
 * Práva člena se vrší nad profil stejně jako úprava skupiny a ve třetím panelu ho nahradí. Klíč
 * nese i `userId` a druh práv (cache ViewModelů podle klíče, viz výš).
 */
@ShellEntry(pane = EntryPane.Extra, headerOutside = true)
@Composable
internal fun ChatsEntryScope.MemberRightsEntry(route: MemberRightsRoute) {
    MemberRightsScreen(
        viewModel = koinViewModel(
            key = "member-rights-${route.chatId}-${route.userId}-${route.admin}",
            parameters = { parametersOf(route.chatId, route.userId, route.admin) },
        ),
        onBack = { back(route) },
    )
}

@ShellEntry
@Composable
internal fun ChatsEntryScope.AddMembersEntry(route: AddMembersRoute) {
    AddMembersScreen(
        viewModel = koinViewModel(key = "add-members-${route.chatId}", parameters = { parametersOf(route.chatId) }),
        onBack = { back(route) },
        onDone = { back(route) },
    )
}

/**
 * Záložky (sheet): ze všech chatů jako nalezená zpráva v hledání — chat se otevře a skočí na ni;
 * z profilu chatu se profil zavře a konverzace pod ním skočí na zprávu.
 */
@ShellEntry(ownSurface = true, sheet = true)
@Composable
internal fun ChatsEntryScope.BookmarksEntry(route: BookmarksRoute) {
    val jumpRequests = koinInject<ConversationJumpRequests>()
    val chatId = route.chatId
    BookmarksDestination(
        viewModel = koinViewModel(parameters = { if (chatId == null) parametersOf() else parametersOf(chatId) }),
        onOpen = { bookmark ->
            closeSheet(route)
            if (chatId == null) {
                openFoundMessage(route.slot, bookmark.chatId, bookmark.messageId)
            } else {
                jumpRequests.request(chatId, bookmark.messageId)
                showMessageBelowProfile(route.slot, chatId, bookmark.messageId, route.archive)
            }
        },
        onDismiss = { closeSheet(route) },
    )
}
