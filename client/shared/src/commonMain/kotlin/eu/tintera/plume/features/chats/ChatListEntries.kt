package eu.tintera.plume.features.chats

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.tintera.plume.core.adaptive.listPaneInsets
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.accounts.LocalAccount
import eu.tintera.plume.core.navigation.ArchiveRoute
import eu.tintera.plume.core.navigation.BookmarksRoute
import eu.tintera.plume.core.navigation.CallsRoute
import eu.tintera.plume.core.navigation.ChannelDigestRoute
import eu.tintera.plume.core.navigation.ChatSearchRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.CommunitiesRoute
import eu.tintera.plume.core.navigation.MyBotsRoute
import eu.tintera.plume.core.navigation.ContinueWatchingRoute
import eu.tintera.plume.core.navigation.CreateChatRoute
import eu.tintera.plume.core.navigation.DownloadsRoute
import eu.tintera.plume.core.navigation.DraftsRoute
import eu.tintera.plume.core.navigation.EntryKind
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EntryScene
import eu.tintera.plume.core.navigation.GalleryRoute
import eu.tintera.plume.core.navigation.LockedChatsRoute
import eu.tintera.plume.core.navigation.MyQrCodeRoute
import eu.tintera.plume.core.navigation.MyStoriesRoute
import eu.tintera.plume.core.navigation.NewChatRoute
import eu.tintera.plume.core.navigation.NewGroupMembersRoute
import eu.tintera.plume.core.navigation.ShellEntry
import eu.tintera.plume.core.navigation.StoryComposerRoute
import eu.tintera.plume.core.settings.AppSettings
import eu.tintera.plume.core.telegram.CallRepository
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.core.telegram.SearchCommunity
import eu.tintera.plume.ui.components.LocalSavedMessagesChatId
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Seznam chatů: kořen sekce Chaty a list panel hlavní scény. Vybraný řádek jen vedle detailu —
 * na telefonu by se otevíraný řádek přebarvil uprostřed růstu v konverzaci (viz `ChatContainer`)
 * a nic by tím neoznačil.
 */
@ShellEntry(pane = EntryPane.List, kind = EntryKind.ChatList)
@Composable
internal fun ChatsEntryScope.ChatListEntry(route: ChatsRoute) {
    val slot = LocalAccount.current.slot
    val settings = koinInject<AppSettings>()
    val savedMessagesChatId = LocalSavedMessagesChatId.current
    val callsSupported = koinInject<CallRepository>().supported
    val selected = chatOpenInBranch(archive = false)
    // Uložené zprávy po chatech, když si to uživatel zvolil („Zobrazit jako chaty"); jen účtu shellu.
    val asSavedTopics = { chatSlot: AccountSlot, chatId: Long ->
        chatSlot == slot && chatId == savedMessagesChatId && settings.savedMessagesAsChats.value
    }
    ChatListScreen(
        viewModel = koinViewModel(),
        conversationOpen = conversationBesideList(),
        selectedChatId = selected?.chatId?.takeIf { twoPane },
        // Ve společném seznamu má totéž id chat ve dvou účtech; vybraný je jen ten z účtu routy.
        selectedChatSlot = selected?.slot,
        navigation = ChatListNavigation(
            onChatClick = { chatId -> if (asSavedTopics(slot, chatId)) openSavedTopics(slot, chatId) else openConversation(slot, chatId) },
            onForumClick = { chatId -> openForum(slot, chatId) },
            // Řádek jiného účtu ve společném seznamu: Uložené zprávy jiného účtu jako konverzace.
            onAccountChatClick = { chatSlot, chatId ->
                if (asSavedTopics(chatSlot, chatId)) openSavedTopics(slot, chatId) else openConversation(chatSlot, chatId)
            },
            onAccountForumClick = { chatSlot, chatId -> openForum(chatSlot, chatId) },
            // Koncept v tématu z přehledu konceptů: téma a pod ním seznam témat, jako u nalezené zprávy.
            onTopicClick = { chatId, topicId -> openFoundMessage(slot, chatId, messageId = null, topicId = topicId) },
            onThreadClick = { chatId, threadId -> openCommentThread(slot, chatId, threadId) },
            onMessageClick = { chatId, messageId, topicId -> openFoundMessage(slot, chatId, messageId, topicId) },
            onAccountMessageClick = { chatSlot, chatId, messageId, topicId -> openFoundMessage(chatSlot, chatId, messageId, topicId) },
            onOpenArchive = { open(ArchiveRoute) },
            onOpenLockedChats = { open(LockedChatsRoute(slot)) },
            onOpenCalls = { open(CallsRoute) }.takeIf { callsSupported },
            onOpenDownloads = { open(DownloadsRoute) },
            onOpenContinueWatching = { open(ContinueWatchingRoute(slot)) },
            onOpenGallery = { open(GalleryRoute(slot)) },
            onOpenCommunities = { open(CommunitiesRoute(slot)) },
            onOpenMyBots = { open(MyBotsRoute(slot)) },
            onOpenCommunity = { communitySlot, communityId -> openCommunity(communitySlot, communityId) },
            onOpenDrafts = { openSheet(DraftsRoute(slot)) },
            onOpenBookmarks = { openSheet(BookmarksRoute(slot)) },
            onOpenMyQrCode = { openSheet(MyQrCodeRoute) },
            onOpenMyStories = { open(MyStoriesRoute) },
            onOpenChannelDigest = { open(ChannelDigestRoute(slot)) },
            onNewChat = { open(NewChatRoute(slot)) },
            onNewGroup = { open(NewGroupMembersRoute(slot)) },
            onNewChannel = { push(CreateChatRoute(slot, channel = true)) },
            onChatArchived = { chatSlot, change -> closeConversationsOf(chatSlot, change.chatIds, change.archived) },
            onOpenSettings = { openSettings() },
            onOpenProxySettings = { openProxySettings(slot) },
            onCreateFolder = { openChatFolders(slot, create = true) },
            onManageFolders = { openChatFolders(slot) },
            onEditFolder = { id -> openChatFolder(slot, id) },
            onOpenScreen = { screen -> openScreen(slot, screen) },
            onOpenSearch = { openSearch(slot, query = "") },
            onOpenStories = { chatId -> openStories(slot, chatId) },
            onComposeStory = { path, video -> push(StoryComposerRoute(slot, path, video)) },
        ),
        scrollToChat = chatListScroll,
        onScrolledToChat = { consumeChatListScroll() },
        modifier = Modifier.listPaneInsets(twoPane),
    )
}

/**
 * Hledání v seznamu chatů jako vlastní obrazovka v panelu seznamu (`docs/navrh-hledani.md`).
 * Táž scéna a šířka jako seznam chatů; v zásobníku leží pod konverzací
 * (`AppNavigation.openSearch`), výsledek se otevře nad ním a hledání vlevo zůstane.
 */
@ShellEntry(pane = EntryPane.List, kind = EntryKind.ChatSearch)
@Composable
internal fun ChatsEntryScope.ChatSearchEntry(route: ChatSearchRoute) {
    val slot = route.slot
    val settings = koinInject<AppSettings>()
    val savedMessagesChatId = LocalSavedMessagesChatId.current
    ChatSearchScreen(
        slot = slot,
        initialQuery = route.query,
        initialCommunity = route.communityId?.let { SearchCommunity(it, route.communityName) },
        navigation = ChatSearchNavigation(
            onClose = { back(route) },
            onChatClick = { chatId, chatSlot, forum ->
                val target = chatSlot ?: slot
                // Seznam pod hledáním dojede na vybraný chat, ať je po zavření hledání vidět.
                if (target == slot) scrollChatListTo(chatId)
                when {
                    forum -> openForum(target, chatId)
                    // Uložené zprávy po chatech, když si to uživatel zvolil (jako ze seznamu).
                    target == slot && chatId == savedMessagesChatId && settings.savedMessagesAsChats.value ->
                        openSavedTopics(slot, chatId)
                    else -> openConversation(target, chatId)
                }
            },
            onMessageClick = { chatId, messageId, topicId, chatSlot ->
                if ((chatSlot ?: slot) == slot) scrollChatListTo(chatId)
                openFoundMessage(chatSlot ?: slot, chatId, messageId, topicId)
            },
        ),
        modifier = Modifier.listPaneInsets(twoPane),
    )
}

/**
 * Archiv je samostatná list-detail scéna. V dvoupanelu má vpravo vlastní detail panel (archivní
 * `ChatBranchRoute`, nebo placeholder), takže nezasahuje do otevřené konverzace hlavního seznamu;
 * zpět odebere celou archivní větev a vrátí hlavní seznam.
 */
@ShellEntry(pane = EntryPane.List, kind = EntryKind.ChatList, scene = EntryScene.Archive)
@Composable
internal fun ChatsEntryScope.ArchiveEntry(route: ArchiveRoute) {
    val slot = LocalAccount.current.slot
    val selected = chatOpenInBranch(archive = true)
    ArchiveScreen(
        // Klíč se složkou: ViewModel se cachuje podle klíče a Koin by u cachované instance
        // parametr ignoroval (viz konverzace).
        viewModel = koinViewModel(key = "chats-archive", parameters = { parametersOf(ChatFolder.Archive) }),
        selectedChatId = selected?.chatId?.takeIf { twoPane },
        onChatClick = { chatId -> openConversation(slot, chatId, archive = true) },
        onForumClick = { chatId -> openForum(slot, chatId, archive = true) },
        onBack = { closeArchive() },
        onChatArchived = { chatSlot, change -> closeConversationsOf(chatSlot, change.chatIds, change.archived) },
        modifier = Modifier.listPaneInsets(twoPane),
        onOpenStories = { chatId -> openStories(slot, chatId) },
        // Společný archiv (režim Všechny účty): chat se otevírá v účtu řádku.
        selectedChatSlot = selected?.slot,
        onAccountChatClick = { chatSlot, chatId -> openConversation(chatSlot, chatId, archive = true) },
        onAccountForumClick = { chatSlot, chatId -> openForum(chatSlot, chatId, archive = true) },
    )
}
