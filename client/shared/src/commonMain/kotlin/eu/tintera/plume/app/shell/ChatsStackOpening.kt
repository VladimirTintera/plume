package eu.tintera.plume.app.shell

import eu.tintera.plume.core.telegram.NO_POLL_MEDIA
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.ChatProfileRoute
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.navigation.StoriesRoute
import eu.tintera.plume.features.conversation.ConversationJumpRequests
import eu.tintera.plume.core.navigation.CommunityRoute
import eu.tintera.plume.core.navigation.VideoChatRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.ForumTopicsRoute
import eu.tintera.plume.core.navigation.SavedTopicsRoute

/*
 * Otevírání chatů v zásobníku Chatů (ze seznamu, z profilu, z menu účtu) a přepnutí účtu ve
 * spojeném chatu. Pravidla jako v `ChatsStack.kt`, jen odtamtud vyčleněná, aby soubor nepřerostl
 * (`verifyFileSize`). Volá je `AppShell` a `ShellChatsEntryScope`.
 */

/**
 * Je na vrcholu zásobníku konverzace [chatId]? Porovnává se jen chat — routa může nést i zprávu
 * ze hledání, a rovnost celé routy by pak přidala tutéž konverzaci podruhé.
 */
internal fun List<NavKey>.isOpenConversation(slot: AccountSlot, chatId: Long, archive: Boolean = false): Boolean =
    (lastOrNull() as? ConversationRoute)?.let { it.slot == slot && it.chatId == chatId && !it.beside && it.archive == archive } == true

/**
 * Detail komunity: tatáž komunita je v zásobníku jen jednou a navrchu. Servisní zpráva v chatu,
 * který se z komunity otevřel, by jinak přidala druhou kopii pod tutéž konverzaci — zpět by
 * pak vedlo na stejnou obrazovku.
 */
internal fun MutableList<NavKey>.openCommunity(slot: AccountSlot, communityId: Long) {
    removeAll { it is CommunityRoute && it.communityId == communityId }
    add(CommunityRoute(slot, communityId))
}

/**
 * Chat ze seznamu (s [archive] z archivu): nahradí konverzaci jen SVÉ větve, takže chat otevřený
 * z druhého seznamu zůstane, kde byl.
 */
internal fun MutableList<NavKey>.openConversation(slot: AccountSlot, chatId: Long, messageId: Long? = null, archive: Boolean = false) {
    removeAll { it.isBranchDetail(archive) }
    add(ConversationRoute(slot, chatId, messageId, archive = archive))
}

/** Skupina s tématy: místo konverzace seznam témat, jinak totéž co [openConversation]. */
internal fun MutableList<NavKey>.openForum(slot: AccountSlot, chatId: Long, archive: Boolean = false) {
    removeAll { it.isBranchDetail(archive) }
    add(ForumTopicsRoute(slot, chatId, archive = archive))
}

/** Uložené zprávy po chatech: místo konverzace seznam témat, jinak totéž co [openConversation]. */
internal fun MutableList<NavKey>.openSavedTopics(slot: AccountSlot, chatId: Long) {
    removeAll { it.isBranchDetail(archive = false) }
    add(SavedTopicsRoute(slot, chatId))
}

/** Videochat nad konverzací; druhé ťuknutí na pruh ho nezdvojí. */
internal fun MutableList<NavKey>.openVideoChat(slot: AccountSlot, chatId: Long, groupCallId: Int) {
    if (lastOrNull() !is VideoChatRoute) add(VideoChatRoute(slot, chatId, groupCallId))
}

/**
 * Konverzace [this] otevřená účtem [slot], ve kterém má chat id [chatId] (`onSwitchAccount`),
 * na zprávě [position] (společná skupina: tatáž id zpráv). Bez skoku na zprávu; u jiného id
 * (Uložené zprávy) i bez tématu Uložených zpráv — témata patří účtu a v druhém by to id
 * znamenalo jiné téma nebo žádné.
 */
internal fun ConversationRoute.switchedTo(slot: AccountSlot, chatId: Long, position: Long?): ConversationRoute =
    copy(
        slot = slot,
        chatId = chatId,
        messageId = null,
        savedTopicId = savedTopicId.takeIf { chatId == this.chatId },
        restoreMessageId = position,
    )

/**
 * Seznam témat Uložených zpráv [route] nahradí seznam témat účtu [slot] (Uložené zprávy mají id
 * [chatId]) a co leží nad ním (téma vedle ve sloupci) zmizí: patřilo prvnímu účtu.
 */
internal fun MutableList<NavKey>.switchSavedTopics(route: SavedTopicsRoute, slot: AccountSlot, chatId: Long) {
    val index = lastIndexOf(route)
    if (index < 0) return
    while (lastIndex > index) removeAt(lastIndex)
    set(index, SavedTopicsRoute(slot, chatId))
}

/**
 * Přepnutí účtu v tématu Uložených zpráv [conversation]: je-li pod ním seznam témat téhož účtu,
 * vymění se za seznam témat účtu [slot] a téma odejde (`switchSavedTopics`). Témata mají id
 * v každém účtu jiná, takže stejné téma v druhém účtu najít nejde. `false` = seznam témat pod
 * konverzací není (otevřená zvenčí), pak se vymění jen konverzace.
 */
internal fun MutableList<NavKey>.switchSavedTopicsBelow(conversation: ConversationRoute, slot: AccountSlot, chatId: Long): Boolean {
    val index = lastIndexOf(conversation)
    val topics = take(index.coerceAtLeast(0)).lastOrNull { it == SavedTopicsRoute(conversation.slot, conversation.chatId) } as? SavedTopicsRoute
        ?: return false
    switchSavedTopics(topics, slot, chatId)
    return true
}

/** Prohlížeč příběhů nad čímkoli; druhé ťuknutí (dvojité) ho nezdvojí. */
internal fun MutableList<NavKey>.openStories(slot: AccountSlot, chatId: Long, storyIds: List<Int> = emptyList(), startStoryId: Int = 0) {
    if (lastOrNull() !is StoriesRoute) add(StoriesRoute(slot, chatId, storyIds, startStoryId))
}

/**
 * Zpráva z profilu chatu [chatId] (záložka, sdílený odkaz): profil se zavře a konverzace pod ním
 * skočí na zprávu (`ConversationJumpRequests`); bez konverzace pod profilem se otevře rovnou na
 * ní. [archive] = profil a konverzace z větve archivu. Volá ho profil i sheet jeho záložek.
 */
internal fun MutableList<NavKey>.openMessageFromProfile(
    jumpRequests: ConversationJumpRequests,
    slot: AccountSlot,
    chatId: Long,
    messageId: Long,
    archive: Boolean,
) {
    jumpRequests.request(chatId, messageId)
    showMessageBelowProfile(slot, chatId, messageId, archive)
}

/**
 * Zásobníková část [openMessageFromProfile]: profil chatu [chatId] se zavře a konverzace pod ním
 * se ukáže; bez konverzace pod profilem se otevře rovnou na zprávě [messageId]. Skok na zprávu
 * (`ConversationJumpRequests`) si volající zařídí sám.
 */
internal fun MutableList<NavKey>.showMessageBelowProfile(slot: AccountSlot, chatId: Long, messageId: Long, archive: Boolean) {
    pop(ChatProfileRoute(slot, chatId, archive = archive))
    if (!isOpenConversation(slot, chatId, archive)) add(ConversationRoute(slot, chatId, messageId, archive = archive))
}

/**
 * Zobrazit zprávu [messageId] z prohlížeče [route] v konverzaci: prohlížeč se zavře a konverzace
 * skočí na zprávu — o skok (`ConversationJumpRequests`, stejně jako záložka v profilu) požádá
 * volající, když vrátí `true` (prohlížeč byl v zásobníku a zavřel se). Prohlížeč otevřený
 * z mřížky médií v profilu zavře i profil — konverzace leží pod ním. Bez konverzace toho chatu
 * nahoře se otevře rovnou na zprávě, v archivní větvi archivní.
 */
internal fun MutableList<NavKey>.showMessageInChat(route: MediaRoute, messageId: Long): Boolean {
    if (!pop(route)) return false
    val below = lastOrNull()
    val archive = (below as? ChatProfileRoute)?.archive == true
    val profileBelow = (below as? ChatProfileRoute)?.chatId == route.chatId
    if (profileBelow && below?.belongsTo(route.slot) == true) {
        pop(below)
    }
    when {
        isOpenConversation(route.slot, route.chatId) || isOpenConversation(route.slot, route.chatId, archive = true) -> Unit
        else -> add(ConversationRoute(route.slot, route.chatId, messageId, archive = archive))
    }
    return true
}

/**
 * Všechna média chatu z prohlížeče [route]: prohlížeč se zavře a profil chatu se ukáže na
 * záložce Média — o záložku (`ProfileTabRequests`) požádá volající, když vrátí `true`. Otevřel-li se prohlížeč z mřížky v profilu, profil pod
 * ním už je; jinak se nad konverzaci přidá (na široké ploše jako panel vedle ní), nad archivní
 * konverzací archivní.
 */
internal fun MutableList<NavKey>.showAllMedia(route: MediaRoute): Boolean {
    if (!pop(route)) return false
    when (val below = lastOrNull()?.takeIf { it.belongsTo(route.slot) }) {
        is ChatProfileRoute -> if (below.chatId == route.chatId) return true
        is ConversationRoute -> if (below.archive && below.chatId == route.chatId) {
            add(ChatProfileRoute(route.slot, route.chatId, archive = true))
            return true
        }
        else -> Unit
    }
    add(ChatProfileRoute(route.slot, route.chatId))
    return true
}


/**
 * Chat konverzace, která leží v zásobníku přímo pod prohlížečem [route], je-li to konverzace
 * téhož chatu (hlavní seznam i archiv); jinak `null`. Pod prohlížečem otevřeným z profilu leží
 * profil a odpověď by neměla kam dopadnout.
 */
internal fun List<NavKey>.conversationBelow(route: MediaRoute): Long? {
    val index = lastIndexOf(route)
    val chatId = when (val below = getOrNull(index - 1)) {
        is ConversationRoute -> below.chatId
        else -> null
    }
    return chatId?.takeIf { it == route.chatId && !route.fromSharedMedia && route.pollMedia == NO_POLL_MEDIA }
}
