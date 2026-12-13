package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.adaptive.Panes
import eu.tintera.plume.core.navigation.ArchiveRoute
import eu.tintera.plume.core.navigation.ChatBranchRoute
import eu.tintera.plume.core.navigation.ChatCalendarRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.SavedTopicsRoute
import eu.tintera.plume.core.navigation.CreateChatRoute
import eu.tintera.plume.core.navigation.NewChatRoute
import eu.tintera.plume.core.navigation.NewContactRoute
import eu.tintera.plume.core.navigation.NewGroupMembersRoute
import eu.tintera.plume.core.navigation.ShareToChatRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.SheetRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.telegram.AppScreen
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryKind
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.core.navigation.EntryScene
import eu.tintera.plume.core.navigation.EntryWidth
import eu.tintera.plume.core.adaptive.ContentWidth
import eu.tintera.plume.core.navigation.OpenChat
import eu.tintera.plume.core.adaptive.PaneInfo
import eu.tintera.plume.core.adaptive.PaneRole
import eu.tintera.plume.features.chats.ArchiveChange
import eu.tintera.plume.core.navigation.ChatTarget

/**
 * `entry` obrazovek s `@ShellEntry` na přijímači [ChatsEntryScope]. Tělo (`actual`) vygeneruje
 * procesor `:client:navigation-processor` pro každou platformu; ručně se sem nic nepíše.
 */
internal expect fun EntryProviderScope<NavKey>.chatsEntries(scope: ChatsEntryScope)

/**
 * [ChatsEntryScope] nad zásobníkem Chatů: obrazovky s `@ShellEntry` volají pravidla
 * z `ChatsStack.kt` přes něj, ne přímo.
 */
internal class ShellChatsEntryScope(
    private val stack: MutableList<NavKey>,
    /** Zásobník Nastavení: leží v něm prohlížeč profilových fotek vlastního účtu a samolepka z nich. */
    private val settingsStack: MutableList<NavKey>,
    private val navigation: AppNavigation,
    /** Konverzace vedle seznamu (dva panely a víc). */
    override val twoPane: Boolean,
    /** Profil se vejde vedle konverzace (tři panely). */
    private val wide: Boolean,
    /** Zavření sdílení ze systému: návrat do aplikace, ze které přišlo (`rememberReturnToCaller`). */
    private val closeShare: () -> Unit,
    /** Role položky v panelech podle jejích metadat (zná ji jen poskytovatel položek). */
    private val paneOf: (NavKey) -> PaneInfo?,
) : ChatsEntryScope {
    override fun back(route: NavKey) {
        stack.pop(route) || settingsStack.pop(route)
    }

    override fun open(route: NavKey) = stack.addOnce(route)

    override fun chatGone(slot: AccountSlot, chatId: Long) = stack.closeChat(slot, chatId)

    override fun chatUpgraded(slot: AccountSlot, old: Long, new: Long) = stack.replaceUpgradedChat(slot, old, new)

    override fun openTarget(slot: AccountSlot, target: ChatTarget, archive: Boolean) = stack.openTarget(slot, target, archive)

    override fun push(route: NavKey) {
        stack.add(route)
    }

    override fun pushAbove(route: NavKey, next: NavKey) {
        (if (stack.lastOrNull() == route) stack else settingsStack).add(next)
    }

    override fun replace(route: NavKey, replacement: NavKey) = stack.replaceRoute(route, replacement)

    override fun liesOnChatList(route: NavKey): Boolean = stack.liesOnChatList(route)

    override fun closeConversation(route: ConversationRoute, sideBySide: Boolean) {
        val list = if (route.archive) ArchiveRoute else stack.mainListBelow(route)
        stack.closeConversation(route, list = list, sideBySide = sideBySide)
    }

    override fun openChat(from: ConversationRoute, target: ChatTarget) =
        stack.openTarget(from.slot, target, archive = from.archive, from = from, beside = twoPane)

    override fun openConversation(slot: AccountSlot, chatId: Long, archive: Boolean) =
        stack.openConversation(slot, chatId, archive = archive)

    override fun openTopic(topic: ConversationRoute) {
        val top = stack.lastOrNull() as? ConversationRoute
        val same = top != null && top.chatId == topic.chatId && top.topicId == topic.topicId &&
            top.savedTopicId == topic.savedTopicId && top.directTopicId == topic.directTopicId
        if (!same) stack.add(topic)
    }

    override fun openForum(slot: AccountSlot, chatId: Long, archive: Boolean) = stack.openForum(slot, chatId, archive)

    override fun openSavedTopics(slot: AccountSlot, chatId: Long) = stack.openSavedTopics(slot, chatId)

    override fun toggleProfile(owner: ChatBranchRoute) =
        stack.toggleProfile(owner, ChatProfileRoute(owner.slot, owner.chatId, archive = owner.archive), sideBySide = wide)

    override fun toggleCalendar(owner: ConversationRoute, calendar: ChatCalendarRoute) = stack.toggleCalendar(owner, calendar)

    // Hledání patří hlavnímu seznamu; archivní konverzaci vedle sebe nenechá.
    override fun openSearch(slot: AccountSlot, query: String, archive: Boolean) =
        navigation.openSearch(slot, query, keepConversation = twoPane && !archive)

    override fun openScreen(slot: AccountSlot, screen: AppScreen, archive: Boolean) =
        navigation.openScreen(slot, screen, twoPane && !archive)

    override fun openVideoChat(slot: AccountSlot, chatId: Long, groupCallId: Int) = stack.openVideoChat(slot, chatId, groupCallId)

    override fun openCommunity(slot: AccountSlot, communityId: Long) = stack.openCommunity(slot, communityId)

    override fun moveToMain(route: ConversationRoute) = stack.moveConversationToMain(route.slot, route.chatId)

    override fun switchChat(slot: AccountSlot, chatId: Long, forum: Boolean, savedTopics: Boolean) =
        navigation.switchChat(slot, chatId = chatId, forum = forum, savedTopics = savedTopics)

    // Téma Uložených zpráv: id témat patří účtu, takže seznam témat druhého účtu místo celé
    // větve (`switchSavedTopicsBelow`). Jiné id (Uložené zprávy) = jiná konverzace.
    override fun switchAccount(route: ConversationRoute, slot: AccountSlot, chatId: Long, position: Long?) {
        if (route.savedTopicId == null || !stack.switchSavedTopicsBelow(route, slot, chatId)) {
            stack.replaceRoute(route, route.switchedTo(slot, chatId, position))
        }
    }

    override fun switchSavedTopics(route: SavedTopicsRoute, slot: AccountSlot, chatId: Long) =
        stack.switchSavedTopics(route, slot, chatId)
    override fun openConversationAbove(slot: AccountSlot, chatId: Long, archive: Boolean) {
        if (!stack.isOpenConversation(slot, chatId, archive)) stack.add(ConversationRoute(slot, chatId, archive = archive))
    }

    override fun showMessageBelowProfile(slot: AccountSlot, chatId: Long, messageId: Long, archive: Boolean) =
        stack.showMessageBelowProfile(slot, chatId, messageId, archive)

    override fun openFoundMessage(slot: AccountSlot, chatId: Long, messageId: Long?, topicId: Int?) =
        stack.openFoundMessage(slot, chatId, messageId, topicId)

    override fun openCommentThread(slot: AccountSlot, chatId: Long, threadId: Long) = stack.openCommentThread(slot, chatId, threadId)

    override fun replaceWithChat(route: NavKey, slot: AccountSlot, chatId: Long) {
        // Výběr už v zásobníku není (odchází, dvojí ťuknutí) — cíl otevřelo předchozí volání.
        if (stack.pop(route) && !stack.isOpenConversation(slot, chatId)) stack.add(ConversationRoute(slot, chatId))
    }

    override fun openNewChat(slot: AccountSlot, chatId: Long) {
        stack.removeAll { it is NewChatRoute || it is NewContactRoute || it is NewGroupMembersRoute || it is CreateChatRoute }
        stack.openConversation(slot, chatId)
    }

    override fun shareSent(slot: AccountSlot, chatId: Long) {
        stack.removeAll { it is ShareToChatRoute }
        if (!stack.isOpenConversation(slot, chatId)) stack.add(ConversationRoute(slot, chatId))
    }

    override fun closeShare() = closeShare.invoke()

    override fun closeSheet(sheet: SheetRoute) = navigation.closeSheet(sheet)

    override fun conversationBesideList(): Boolean =
        (stack.lastOrNull { it !is SheetRoute && paneOf(it)?.role != PaneRole.Extra } as? ConversationRoute)?.archive == false

    override fun chatOpenInBranch(archive: Boolean): OpenChat? =
        stack.openBranchDetail(archive)?.let { route -> route.detailChatId?.let { OpenChat(route.slot, it) } }

    override fun closeArchive() = stack.closeArchive()

    override fun closeConversationsOf(slot: AccountSlot, chatIds: List<Long>, archived: Boolean) =
        stack.closeConversationOf(slot, ArchiveChange(chatIds, archived))

    override val chatListScroll: Long? get() = navigation.chatListScroll

    override fun consumeChatListScroll() = navigation.consumeChatListScroll()

    override fun scrollChatListTo(chatId: Long) = navigation.scrollChatListTo(chatId)

    override fun openSettings() = navigation.openSettings()

    override fun openProxySettings(slot: AccountSlot) = navigation.openProxySettings(slot)

    override fun openChatFolders(slot: AccountSlot, create: Boolean) = navigation.openChatFolders(slot, create)

    override fun openChatFolder(slot: AccountSlot, folderId: Int) = navigation.openChatFolder(slot, folderId)

    override fun openStories(slot: AccountSlot, chatId: Long, storyIds: List<Int>, startStoryId: Int) =
        stack.openStories(slot, chatId, storyIds, startStoryId)

    override fun openSheet(sheet: SheetRoute) = navigation.openSheet(ChatsRoute, sheet)

    override fun openAiSettings(slot: AccountSlot) = navigation.openAiSettings(slot)

    override fun standsOnDetail(route: NavKey): Boolean = stack.standsOnDetail(route)

    override fun standsOnOwnConversation(route: NavKey): Boolean = stack.standsOnOwnConversation(route)

    override fun conversationBelow(route: MediaRoute): Long? = stack.conversationBelow(route)

    override fun showMessageInChat(route: MediaRoute, messageId: Long): Boolean = stack.showMessageInChat(route, messageId)

    override fun showAllMedia(route: MediaRoute): Boolean = stack.showAllMedia(route)
}

/** Klíč scény archivu: archiv je samostatná list-detail scéna vedle hlavního seznamu. */
internal const val ARCHIVE_SCENE = "archive"

/** Scéna panelů větve, do které [this] patří: archiv má vlastní list-detail scénu ([ARCHIVE_SCENE]). */
internal val ChatBranchRoute.sceneKey: Any get() = if (archive) ARCHIVE_SCENE else Unit

/**
 * Metadata `entry` vygenerovaného z `@ShellEntry` (volá ho jen vygenerovaný kód): role panelu
 * ve scéně routy [route] a značky. Scénu určuje routa, ne anotace — táž obrazovka stojí
 * v hlavním seznamu i v archivu.
 */
internal fun shellEntryMetadata(
    route: NavKey,
    pane: EntryPane,
    ownSurface: Boolean,
    headerOutside: Boolean,
    kind: EntryKind,
    scene: EntryScene,
    sheet: Boolean,
    width: EntryWidth,
    backLeavesScene: Boolean,
): Map<String, Any> {
    val sceneKey = (route as? ChatBranchRoute)?.sceneKey ?: when (scene) {
        EntryScene.Main -> Unit
        EntryScene.Archive -> ARCHIVE_SCENE
        EntryScene.Settings -> SETTINGS_SCENE
    }
    // Vlákno komentářů v bočním sloupci vedle kanálu je třetí panel, ne detail — jediná routa,
    // jejíž role závisí na instanci (viz „Komentáře v bočním sloupci" v navigace.md).
    val role = if ((route as? ConversationRoute)?.beside == true) EntryPane.Extra else pane
    var metadata = when (role) {
        EntryPane.None -> emptyMap()
        EntryPane.List -> Panes.list(sceneKey) + listRouteMetadata(route)
        EntryPane.Detail -> Panes.detail(sceneKey)
        EntryPane.Extra -> Panes.extra(sceneKey)
    }
    if (ownSurface) metadata = metadata + Panes.ownSurface()
    if (headerOutside) metadata = metadata + Panes.headerOutside()
    metadata = metadata + when (kind) {
        EntryKind.Other -> emptyMap()
        EntryKind.ChatList -> ChatListMetadata
        EntryKind.ChatScreen -> ChatScreenMetadata
        EntryKind.ChatSearch -> ChatSearchMetadata
    }
    if (width == EntryWidth.Reading) metadata = metadata + Panes.contentWidth(ContentWidth.Reading)
    if (backLeavesScene) metadata = metadata + Panes.backLeavesScene()
    if (sheet) metadata = SheetSceneStrategy.sheet() + metadata
    return metadata
}
