package eu.tintera.plume.features.chats

import eu.tintera.plume.core.telegram.ChatSummary
import eu.tintera.plume.core.telegram.opensAsTopics
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.telegram.AppScreen

/**
 * Kam seznam chatů odchází: chaty, menu účtu, „+" a obrazovky aplikace. Navigaci řeší shell,
 * ne seznam sám.
 *
 * `data class` ze stejného důvodu jako [eu.tintera.plume.features.conversation.ConversationNavigation]:
 * shell ji skládá při každé rekompozici a lambdy si Compose pamatuje (strong skipping), takže
 * dvě po sobě složené instance jsou si rovné a seznam se kvůli nim znovu neskládá.
 */
data class ChatListNavigation(
    val onChatClick: (Long) -> Unit,
    /** Skupina s tématy: otevře se seznam témat, ne konverzace. */
    val onForumClick: (Long) -> Unit,
    /**
     * Chat účtu řádku ve společném seznamu (režim Vše); [onChatClick] otevírá chat účtu
     * obrazovky. Bez něj se chat jiného účtu otevřít nedá.
     */
    val onAccountChatClick: (AccountSlot, Long) -> Unit = { _, chatId -> onChatClick(chatId) },
    /** Totéž pro skupinu s tématy. */
    val onAccountForumClick: (AccountSlot, Long) -> Unit = { _, chatId -> onForumClick(chatId) },
    /** Téma skupiny (koncept v něm z přehledu konceptů); bez něj se otevře seznam témat. */
    val onTopicClick: (chatId: Long, topicId: Int) -> Unit = { chatId, _ -> onForumClick(chatId) },
    /** Vlákno komentářů v diskusní skupině (koncept v něm z přehledu konceptů). */
    val onThreadClick: (chatId: Long, threadId: Long) -> Unit = { chatId, _ -> onChatClick(chatId) },
    /** Nalezená zpráva: otevřít její chat a skočit na ni. */
    val onMessageClick: (chatId: Long, messageId: Long, topicId: Int?) -> Unit,
    /** Nalezená zpráva jiného účtu (hledání přes víc účtů). */
    val onAccountMessageClick: (slot: AccountSlot, chatId: Long, messageId: Long, topicId: Int?) -> Unit =
        { _, chatId, messageId, topicId -> onMessageClick(chatId, messageId, topicId) },
    val onOpenArchive: () -> Unit,
    /** Menu účtu → Zamčené chaty (položka jen tehdy, když nějaké jsou). */
    val onOpenLockedChats: () -> Unit = {},
    /** Menu účtu → Hovory; `null` = položka není (platforma bez hovorů). */
    val onOpenCalls: (() -> Unit)? = null,
    /** Menu účtu → Stahování. */
    val onOpenDownloads: () -> Unit = {},
    /** Menu účtu → Rozkoukaná videa (položka jen tehdy, když nějaká jsou). */
    val onOpenContinueWatching: () -> Unit = {},
    /** Menu účtu → Fotky a videa ze všech chatů. */
    val onOpenGallery: () -> Unit = {},
    /** Menu účtu → Komunity (položka jen tehdy, když je účet v nějaké komunitě). */
    val onOpenCommunities: () -> Unit = {},
    /** Menu účtu → Moji boti (položka jen tehdy, když účet nějakého bota vlastní). */
    val onOpenMyBots: () -> Unit = {},
    /** Položka sbalené komunity v seznamu chatů (`ChatSummary.community`): detail komunity v účtu. */
    val onOpenCommunity: (AccountSlot, Long) -> Unit = { _, _ -> },
    /** Menu účtu → Koncepty, Záložky a Můj QR kód: sheety jako navigační destinace (`SheetRoute`). */
    val onOpenDrafts: () -> Unit = {},
    val onOpenBookmarks: () -> Unit = {},
    val onOpenMyQrCode: () -> Unit = {},
    val onOpenMyStories: () -> Unit = {},
    /** Menu účtu → Přehled kanálů. */
    val onOpenChannelDigest: () -> Unit = {},
    val onNewChat: () -> Unit = {},
    val onNewGroup: () -> Unit = {},
    val onNewChannel: () -> Unit = {},
    /** Chat změnil složku; slot je účet chatu (ve společném seznamu nemusí být účtem obrazovky). */
    val onChatArchived: ((AccountSlot, ArchiveChange) -> Unit)? = null,
    /** Menu účtu → Nastavení. Na telefonu jediný vstup, spodní lišta není. */
    val onOpenSettings: () -> Unit = {},
    val onOpenProxySettings: () -> Unit = {},
    /** „+" v řádku složek → Nová složka; otevře editor složky v Nastavení. */
    val onCreateFolder: () -> Unit = {},
    /** „+" v řádku složek → Spravovat složky. */
    val onManageFolders: () -> Unit = {},
    /** Editor jedné složky (z nabídky nad záložkou a z prázdné složky). */
    val onEditFolder: (folderId: Int) -> Unit = { onManageFolders() },
    /** Obrazovka aplikace z doporučené akce (dvoufázové ověření, úprava profilu). */
    val onOpenScreen: (AppScreen) -> Unit = {},
    /** Hledání ze sbaleného sloupce; otevře se, až se seznam rozbalí (viz [CollapsedChatList]). */
    val onOpenSearch: () -> Unit = {},
    /** Příběhy autora (kroužek u avataru, hromádka v pilulce). */
    val onOpenStories: (Long) -> Unit = {},
    /** Nový příběh z vybrané fotky nebo videa (cesta, je to video?); `null` = položka v „+" není. */
    val onComposeStory: ((String, Boolean) -> Unit)? = null,
)

/**
 * Otevře řádek seznamu chatů v účtu [slot]: položku sbalené komunity jako komunitu, skupinu
 * s tématy seznamem témat, jinak konverzaci.
 */
internal fun ChatListNavigation.openRow(slot: AccountSlot, chat: ChatSummary) {
    val community = chat.community
    when {
        community != null -> onOpenCommunity(slot, community.id)
        chat.opensAsTopics -> onAccountForumClick(slot, chat.id)
        else -> onAccountChatClick(slot, chat.id)
    }
}
