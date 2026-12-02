package eu.tintera.plume.app.shell

import eu.tintera.plume.features.share.InsertChat
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.navigation.AccountRoute
import eu.tintera.plume.core.navigation.ChatBranchRoute
import eu.tintera.plume.core.navigation.ChatStatisticsRoute
import eu.tintera.plume.core.navigation.PostStatisticsRoute
import eu.tintera.plume.core.navigation.EventLogRoute
import eu.tintera.plume.core.navigation.JoinRequestsRoute
import eu.tintera.plume.core.navigation.RemovedMembersRoute
import eu.tintera.plume.core.navigation.InviteLinksRoute
import eu.tintera.plume.core.navigation.MediaRoute
import eu.tintera.plume.core.navigation.ChatCalendarRoute
import eu.tintera.plume.core.navigation.ChatInsightsRoute
import eu.tintera.plume.core.navigation.ChatPlacesRoute
import eu.tintera.plume.core.navigation.ChatExportRoute
import eu.tintera.plume.core.navigation.ChatProfileRoute
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.adaptive.PaneInfo
import eu.tintera.plume.core.adaptive.PaneRole
import eu.tintera.plume.core.adaptive.coveredExtras
import eu.tintera.plume.core.navigation.ArchiveRoute
import eu.tintera.plume.core.navigation.ChatsRoute
import eu.tintera.plume.core.navigation.CommunityRoute
import eu.tintera.plume.core.navigation.VideoChatRoute
import eu.tintera.plume.core.navigation.MemberRightsRoute
import eu.tintera.plume.core.navigation.EditChatRoute
import eu.tintera.plume.core.navigation.ConversationRoute
import eu.tintera.plume.core.navigation.ForumTopicsRoute
import eu.tintera.plume.core.navigation.SavedTopicsRoute
import eu.tintera.plume.core.navigation.DirectTopicsRoute
import eu.tintera.plume.core.telegram.ChatFolder
import eu.tintera.plume.features.chats.ArchiveChange
import eu.tintera.plume.core.navigation.ChatTarget
import eu.tintera.plume.core.navigation.ChatSearchRoute

/*
 * Pravidla nad zásobníkem Chatů jako čisté funkce, ne lambdy v `AppShell`.
 *
 * Zásobník nese dvě list-detail větve naráz — hlavní seznam a archiv (viz ARCHIVE_SCENE) —
 * takže skoro každá operace musí vědět, do KTERÉ z nich patří. Uvnitř lambdy v `entryProvider`
 * se to neotestuje a hraniční kombinace (prázdný archiv nad otevřenou konverzací hlavního
 * seznamu, odarchivování právě otevřeného chatu) se na zařízení poznají až špatným rozvržením.
 * Testy jsou v `ChatsStackTest`.
 */

/**
 * Složka, jejíž seznam je vlevo vidět: rozhoduje POSLEDNÍ list panel v zásobníku, protože
 * scéna kreslí vlevo ten.
 */
internal fun List<NavKey>.shownChatFolder(): ChatFolder =
    if (lastOrNull { it == ChatsRoute || it == ArchiveRoute } == ArchiveRoute) {
        ChatFolder.Archive
    } else {
        ChatFolder.Main
    }

/**
 * Je otevřená konverzace v [folder]?
 *
 * Ptát se na obě větve naráz nejde: otevřená konverzace hlavního seznamu o archivu nic neříká.
 * Nad prázdným archivem by kvůli ní zůstal dvoupanel a vedle prázdného stavu by stál
 * placeholder „vyber chat vlevo" — dva prázdné stavy, z nichž pravý radí něco, co udělat nejde
 * (viz `nothingToPick` v `AppShell`).
 */
// Složka Telegramu je výběr z hlavního seznamu a sdílí jeho větev. Zamčené chaty se otevírají
// v hlavním zásobníku (`LockedChatsRoute`).
internal fun List<NavKey>.hasOpenConversation(folder: ChatFolder): Boolean =
    any { it.isBranchDetail(archive = folder == ChatFolder.Archive) }

/**
 * Stojí [this] na místě konverzace ve větvi [archive]? Konverzace, nebo seznam, který ji
 * zastupuje: témata skupiny, vlákna přímých zpráv, témata Uložených zpráv (jen hlavní větev —
 * Uložené zprávy archivovat nejdou).
 */
internal fun NavKey.isBranchDetail(archive: Boolean): Boolean = when (this) {
    is ConversationRoute -> this.archive == archive
    is ForumTopicsRoute -> this.archive == archive
    is DirectTopicsRoute -> this.archive == archive
    is SavedTopicsRoute -> !archive
    else -> false
}

/**
 * Konverzace (nebo seznam na jejím místě) větve [archive], která je otevřená nejvýš: jejímu chatu
 * patří vybraný řádek seznamu.
 */
internal fun List<NavKey>.openBranchDetail(archive: Boolean): AccountRoute? =
    lastOrNull { it.isBranchDetail(archive) } as? AccountRoute

/** Chat obrazovky na místě konverzace ([isBranchDetail]). */
internal val AccountRoute.detailChatId: Long?
    get() = (this as? ChatBranchRoute)?.chatId ?: (this as? SavedTopicsRoute)?.chatId

/**
 * Zpět z archivu odebere CELOU jeho větev, ne jen seznam: archiv má vlastní detail panel,
 * takže by po něm v zásobníku zůstala konverzace bez seznamu, ke kterému patří. Hlavní seznam
 * se tím vrátí i s tím, co v něm bylo otevřené. Celou znamená i úpravu skupiny a co je nad ní —
 * dokud měl archiv vlastní typy rout, výčet v téhle funkci je vynechával a zůstávaly viset.
 */
internal fun MutableList<NavKey>.closeArchive() {
    removeAll { it is ArchiveRoute || (it as? ChatBranchRoute)?.archive == true }
}

/**
 * Chat změnil složku, takže jeho otevřená konverzace v té OPUŠTĚNÉ se zavře — jinak by
 * v archivu zůstal viset chat, který v něm už není (a naopak). Kam se přesunul, říká
 * [ArchiveChange.archived]; zavírá se vždycky ta druhá větev, takže jedna funkce obslouží
 * hlavní seznam i archiv.
 */
internal fun MutableList<NavKey>.closeConversationOf(slot: AccountSlot, change: ArchiveChange) {
    val ids = change.chatIds.toSet()
    // Opuštěná větev je ta druhá než cílová složka.
    removeAll {
        it is ChatBranchRoute && it.belongsTo(slot) && it.isBranchDetail(archive = !change.archived) && it.chatId in ids
    }
}

/**
 * Chat otevřený z archivu se vrátil mezi chaty (pruh nad konverzací u automaticky
 * archivovaného chatu), takže se s ním PŘESTĚHUJE i konverzace: archivní větev se zavře
 * a chat se otevře v hlavním seznamu. Zavřít ji jen jako u [closeConversationOf] by uživatele
 * vyhodilo z chatu, kterému právě dal najevo, že o něj stojí; nechat ji v archivu by znamenalo
 * konverzaci vedle seznamu, ve kterém chat už není.
 *
 * Konverzace otevřená v hlavním seznamu nahradí tu, která tam byla — stejně jako výběr chatu
 * ze seznamu.
 */
internal fun MutableList<NavKey>.moveConversationToMain(slot: AccountSlot, chatId: Long) {
    if (none { route -> route is ConversationRoute && route.archive && route.slot == slot && route.chatId == chatId }) return
    // Celá archivní větev, i úpravy a práva členů nad profilem. A detail hlavního seznamu:
    // patřil jinému chatu, nový chat ho nahradí celý, jinak by zpět z něj vedlo do profilu
    // toho předchozího.
    removeAll { it is ArchiveRoute || it is ChatBranchRoute || it is SavedTopicsRoute }
    add(ConversationRoute(slot, chatId))
}

/**
 * Chat je pryč (smazaný, opuštěný): zavře se všechno, co ho ukazuje — konverzace, profil
 * a prohlížeč jeho médií, v hlavním seznamu i v archivu. Zůstat by po něm nemělo nic, co by
 * šlo zpátky otevřít jen proto, aby se ukázalo prázdné.
 */
internal fun MutableList<NavKey>.closeChat(slot: AccountSlot, chatId: Long) {
    removeAll {
        it.belongsTo(slot) && when (it) {
            // Konverzace, profil, kalendář, úprava a všechno nad ní — chat smazaný pro všechny se
            // maže právě z úpravy. V obou větvích.
            is ChatBranchRoute -> it.chatId == chatId
            is MediaRoute -> it.chatId == chatId
            else -> false
        }
    }
}

/**
 * Základní skupina [old] se převedla na supergroupu [new] — jiné id chatu. Konverzace a profil
 * staré skupiny se přepíšou na novou (bez skoku na zprávu: id zpráv v nové skupině jsou jiná),
 * prohlížeč médií a obrazovky nad úpravou zmizí.
 *
 * **Úprava ([EditChatRoute]) zůstává se starým id**: obrazovka je zrovna otevřená a její
 * ViewModel se na nové id přepnul sám (`EditChatViewModel.confirmUpgrade`) — nahradit ji by
 * zahodilo rozepsané texty i hlášku o výsledku.
 */
internal fun MutableList<NavKey>.replaceUpgradedChat(slot: AccountSlot, old: Long, new: Long) {
    removeAll {
        it.belongsTo(slot) && when (it) {
            is MediaRoute -> it.chatId == old
            // Kalendář počítal historii staré skupiny; nová má jiná id zpráv.
            is ChatCalendarRoute, is MemberRightsRoute, is InviteLinksRoute, is JoinRequestsRoute, is RemovedMembersRoute,
            is EventLogRoute, is ChatStatisticsRoute, is ChatInsightsRoute, is ChatPlacesRoute, is ChatExportRoute,
            -> (it as ChatBranchRoute).chatId == old
            else -> false
        }
    }
    // Po indexech: `MutableList.replaceAll` je na Kotlin/Native experimentální.
    for (index in indices) {
        val route = this[index]
        if (!route.belongsTo(slot)) continue
        val replaced = when (route) {
            is ConversationRoute -> if (route.chatId == old) ConversationRoute(route.slot, new, archive = route.archive) else route
            is ChatProfileRoute -> if (route.chatId == old) ChatProfileRoute(route.slot, new, archive = route.archive) else route
            else -> route
        }
        if (replaced != route) this[index] = replaced
    }
}

/**
 * Chat otevřený NAD konverzací (zmínka, odkaz, zdroj přeposlání), takže zpět vede do ní. Kam
 * přesně, říká [ChatTarget]: vlákno komentářů, téma, seznam témat skupiny s tématy, nebo chat —
 * ten jen tehdy, když už na vrcholu zásobníku není (zmínka téhož chatu by ho otevřela podruhé).
 *
 * Téma se přidává rovnou, bez seznamu témat pod sebou: zpět z něj má vést tam, odkud uživatel
 * přišel, ne do seznamu, který nikdy neviděl. [archive] vybírá větev, do které se píše.
 */
internal fun MutableList<NavKey>.openTarget(
    slot: AccountSlot,
    target: ChatTarget,
    archive: Boolean,
    /** Konverzace, ze které se otevírá; s [beside] jde vlákno komentářů do bočního sloupce vedle ní. */
    from: NavKey? = null,
    /** Panely vedle sebe: vlákno komentářů se otevře vedle [from] ([openCommentsBeside]). */
    beside: Boolean = false,
) {
    val chatId = target.chatId
    when {
        target.threadId != null && beside && from != null -> openCommentsBeside(from, slot, chatId, target.threadId, archive)
        target.threadId != null -> add(conversation(slot, archive, chatId, threadId = target.threadId))
        target.topicId != null -> {
            val top = lastOrNull()
            val sameTopic = top is ConversationRoute && top.archive == archive && top.chatId == chatId && top.topicId == target.topicId
            if (!sameTopic) add(conversation(slot, archive, chatId, target.messageId, topicId = target.topicId))
        }
        target.forum -> {
            val topics = ForumTopicsRoute(slot, chatId, archive = archive)
            if (lastOrNull() != topics) add(topics)
        }
        else -> {
            val top = lastOrNull()
            // Otevřený je jen CELÝ chat: z tématu nebo vlákna téže skupiny se do něj jít musí.
            val open = top is ConversationRoute && top.archive == archive && top.chatId == chatId && top.topicId == null && top.threadId == null
            if (!open) add(conversation(slot, archive, chatId, target.messageId))
        }
    }
}

/**
 * Nalezená zpráva z hledání v seznamu chatů: nahradí otevřenou konverzaci jako výběr chatu.
 * Zpráva v tématu se otevře v TÉMATU a pod ním seznam témat, jako by k ní uživatel došel
 * ze seznamu chatů — zpět tak vede tam, kam by vedl z tématu otevřeného ručně. Bez [messageId]
 * se téma jen otevře (koncept v tématu z přehledu konceptů).
 */
internal fun MutableList<NavKey>.openFoundMessage(slot: AccountSlot, chatId: Long, messageId: Long?, topicId: Int?) {
    removeAll { it.isBranchDetail(archive = false) }
    if (topicId != null) add(ForumTopicsRoute(slot, chatId))
    add(ConversationRoute(slot, chatId, messageId, topicId = topicId))
}

/**
 * Vlákno komentářů z přehledu konceptů: nahradí otevřenou konverzaci jako výběr chatu. Kanál
 * pod ním není — zpět vede do seznamu chatů, odkud uživatel přišel, ne do kanálu, který neotevřel.
 */
internal fun MutableList<NavKey>.openCommentThread(slot: AccountSlot, chatId: Long, threadId: Long) {
    removeAll { it.isBranchDetail(archive = false) }
    add(ConversationRoute(slot, chatId, threadId = threadId))
}

/**
 * Vlákno komentářů v bočním sloupci vedle konverzace [from] (čip pod příspěvkem kanálu na široké
 * ploše). Sloupec je jeden, takže co v něm leželo (profil, kalendář, komentáře jiného příspěvku),
 * se zavře a vlákno ho nahradí. Otevírá-li se z vlákna ve sloupci (odkaz na jiný příspěvek),
 * patří nové vlákno ke kanálu pod ním a staré nahradí. Totéž vlákno podruhé nic nedělá.
 */
internal fun MutableList<NavKey>.openCommentsBeside(from: NavKey, slot: AccountSlot, chatId: Long, threadId: Long, archive: Boolean) {
    val index = lastIndexOf(from)
    if (index < 0) return
    val owner = if (from.isBesideThread()) index - 1 else index
    if (owner < 0) return
    val thread = conversation(slot, archive, chatId, threadId = threadId, beside = true)
    if (lastIndex == owner + 1 && last() == thread) return
    while (lastIndex > owner) removeAt(lastIndex)
    add(thread)
}

/** Vlákno komentářů v bočním sloupci ([ConversationRoute.beside]). */
internal fun NavKey.isBesideThread(): Boolean = (this as? ConversationRoute)?.beside == true

private fun NavKey.isCommentThread(): Boolean = (this as? ConversationRoute)?.threadId != null

private fun conversation(
    slot: AccountSlot,
    archive: Boolean,
    chatId: Long,
    messageId: Long? = null,
    threadId: Long? = null,
    topicId: Int? = null,
    beside: Boolean = false,
): NavKey = ConversationRoute(slot, chatId, messageId, threadId = threadId, topicId = topicId, beside = beside, archive = archive)

/** Přidá routu, jen když už nahoře není — dvojí ťuknutí nesmí obrazovku otevřít dvakrát. */
internal fun MutableList<NavKey>.addOnce(route: NavKey) {
    if (lastOrNull() != route) add(route)
}

/**
 * Leží [route] v zásobníku přímo na seznamu chatů (nebo archivu)? Jen pak obrazovka chatu
 * vyrůstá z řádku (`ChatContainer`). Téma nad seznamem témat má tentýž chat, ale otevírá se
 * z jiné obrazovky.
 *
 * Volající si výsledek pamatuje: při návratu je [route] ze zásobníku pryč dřív, než doběhne
 * přechod, a kontejner musí vydržet až do konce.
 */
internal fun List<NavKey>.liesOnChatList(route: NavKey): Boolean {
    val index = lastIndexOf(route)
    return index > 0 && this[index - 1].let { it == ChatsRoute || it == ArchiveRoute }
}

/**
 * Ťuknutí na hlavičku konverzace (nebo seznamu témat) [owner]. Na široké ploše stojí profil
 * vedle konverzace, takže druhé ťuknutí ho zavře i s tím, co se z něj otevřelo — jako panel
 * s informacemi v Telegram Desktop. Na telefonu profil konverzaci nahradí a zpět vede z něj.
 *
 * Co v zásobníku leží nad konverzací, na kterou jde ťuknout, je na široké ploše jen třetí panel:
 * detail by ji nahradil a obrazovka přes celou plochu zakryl.
 */
/**
 * Kalendář jako panel vedle konverzace [owner]. Co nad ní v panelu leželo (profil), se zavře —
 * třetí panel je jeden. Byl-li navrchu kalendář téhož chatu, jen se zavře, jako ⋮ u profilu.
 */
internal fun MutableList<NavKey>.toggleCalendar(owner: NavKey, calendar: NavKey) {
    val index = lastIndexOf(owner)
    if (index < 0) return
    val top = lastOrNull()
    val wasOpen = top is ChatCalendarRoute && calendar is ChatCalendarRoute &&
        top.chatId == calendar.chatId && top.archive == calendar.archive && index < lastIndex
    while (lastIndex > index) removeAt(lastIndex)
    if (!wasOpen) add(calendar)
}

internal fun MutableList<NavKey>.toggleProfile(owner: NavKey, profile: NavKey, sideBySide: Boolean) {
    val index = lastIndexOf(owner)
    if (sideBySide && index in 0 until lastIndex) {
        while (lastIndex > index) removeAt(lastIndex)
    } else {
        add(profile)
    }
}

/**
 * Šipka zpět v konverzaci [route]. Na telefonu vede o krok zpět jako systémové zpět ([pop]).
 * Vedle seznamu [list] (hlavní seznam, nebo archiv) zavře celou větev nad ním — konverzace
 * otevřené zmínkami jedna z druhé i profil — a zůstane seznam s prázdným panelem: konverzace se
 * zavírá, ne prochází zpátky. Systémové zpět a Esc dál jdou po jedné položce.
 *
 * Téma nad seznamem témat se vrací do toho seznamu: je to jeho rodič, ne historie. Stejně
 * vlákno komentářů nad konverzací — otevřelo se čipem pod příspěvkem kanálu, takže zpět vede
 * do kanálu, ne až do seznamu. Vlákno přímo na seznamu (z přehledu konceptů) se zavře jako
 * každá jiná konverzace.
 */
internal fun MutableList<NavKey>.closeConversation(route: NavKey, list: NavKey, sideBySide: Boolean): Boolean {
    val index = lastIndexOf(route)
    if (!sideBySide || index <= 0) return pop(route)
    val parent = this[index - 1]
    val keep = when {
        parent is ForumTopicsRoute || parent is SavedTopicsRoute || parent is DirectTopicsRoute -> index
        route.isCommentThread() && parent is ConversationRoute -> index
        else -> subList(0, index).lastIndexOf(list).takeIf { it >= 0 }?.plus(1) ?: return pop(route)
    }
    while (size > keep) removeAt(lastIndex)
    return true
}

/**
 * Panel s profilem zůstává otevřený, i když se vedle něj přepne konverzace — jako panel
 * s informacemi v Telegram Desktop. Na široké ploše.
 *
 * Profil patří ke konverzaci POD sebou, takže když se nad něj otevře jiná konverzace (jiný chat
 * ze seznamu, zmínka, „Napsat zprávu" členovi), zakrytý profil i co se z něj otevřelo ze
 * zásobníku zmizí ([coveredExtras]) a místo něj se hned za novou konverzaci vloží JEJÍ profil.
 * Panel tak drží, co uživatel otevřel, a ukazuje chat, který je vedle.
 *
 * Konverzace bez profilu (Uložené zprávy po chatech, článek) panel zavře. Zavřený panel (✕,
 * ťuknutí na hlavičku) se s přepnutím neotevírá — žádný profil v zásobníku není co přenést.
 *
 * Co se vloží, říká KOŘEN zakrytého sloupce (položka hned nad konverzací): kalendář přejde na
 * kalendář nové konverzace, profil na její profil a vlákno komentářů se jen zavře — patří
 * ke kanálu, ne k chatu, který ho zakryl.
 *
 * Vrací, jestli se zásobník změnil. Na telefonu se nevolá: tam je profil pod konverzací
 * obyčejná historie a zpět se do něj vrací.
 */
internal fun MutableList<NavKey>.followProfile(paneOf: (NavKey) -> PaneInfo?): Boolean {
    val covered = coveredExtras(paneOf)
    if (covered.isEmpty()) return false
    // Kořen zakrytého sloupce v každé scéně: indexy jdou od konce, kořen má nejmenší.
    val roots = HashMap<Any, NavKey>()
    for (index in covered) {
        val scene = paneOf(this[index])?.scene ?: continue
        roots[scene] = this[index]
    }
    covered.forEach(::removeAt)
    for ((scene, root) in roots) {
        val detail = indexOfLast { paneOf(it)?.let { info -> info.role == PaneRole.Detail && info.scene == scene } == true }
        if (detail < 0) continue
        // Profil téže scény nad konverzací už je (otevřel se v témže kroku) — nic nepřidávat.
        val hasExtra = subList(detail + 1, size).any { paneOf(it)?.let { info -> info.role == PaneRole.Extra && info.scene == scene } == true }
        val follower = when {
            root.isBesideThread() -> null
            root is ChatCalendarRoute -> this[detail].calendarRoute()
            else -> this[detail].profileRoute()
        }
        if (!hasExtra && follower != null) add(detail + 1, follower)
    }
    return true
}

/** [followProfile] nad kopií — co se kreslí, než efekt opraví skutečný zásobník. */
internal fun List<NavKey>.withProfileFollowing(paneOf: (NavKey) -> PaneInfo?): List<NavKey> =
    if (coveredExtras(paneOf).isEmpty()) this else toMutableList().apply { followProfile(paneOf) }

/**
 * Kalendář chatu, který stojí v detailu; `null` = obrazovka bez kalendáře. Jen konverzace, kde
 * jde skok na datum (ne vlákno a téma skupiny).
 */
private fun NavKey.calendarRoute(): NavKey? = when (this) {
    is ConversationRoute -> ChatCalendarRoute(slot, chatId, savedTopicId = savedTopicId, directTopicId = directTopicId, archive = archive)
        .takeIf { threadId == null && topicId == null }
    else -> null
}

/**
 * Stojí [route] přímo nad konverzací nebo seznamem témat, tedy jako kořen bočního panelu? Takový
 * profil nemá šipku zpět ani ✕ — panel zavírá přepínač v hlavičce vedle (`ProfilePaneButton`).
 * Profil nad jiným profilem (člen z profilu skupiny) šipku zpět má.
 */
internal fun List<NavKey>.standsOnDetail(route: NavKey): Boolean {
    val index = lastIndexOf(route)
    return index > 0 && this[index - 1].profileRoute() != null
}

/**
 * Stojí profil [route] přímo nad konverzací s CELÝM týmž chatem (ne vlákno, téma ani seznam
 * témat)? Pak akce nad chatem nabízí ⋮ té konverzace a profil vlastní nemá (`ChatActions`).
 * Profil člena nad konverzací skupiny je jiný chat — ten si nabídku nechává.
 */
internal fun List<NavKey>.standsOnOwnConversation(route: NavKey): Boolean {
    val index = lastIndexOf(route)
    if (index <= 0) return false
    return when (val below = this[index - 1]) {
        is ConversationRoute -> below.threadId == null && below.topicId == null && below.savedTopicId == null &&
            below.directTopicId == null && below.profileRoute() == route
        else -> false
    }
}

/**
 * Profil chatu, který stojí v detailu; `null` = obrazovka bez profilu. Vlákno komentářů v bočním
 * sloupci detail není: profil nad ním je profil člena, ne kořen sloupce.
 */
private fun NavKey.profileRoute(): NavKey? = when (this) {
    is ConversationRoute -> ChatProfileRoute(slot, chatId, archive = archive).takeIf { !beside }
    is ForumTopicsRoute -> ChatProfileRoute(slot, chatId, archive = archive)
    is DirectTopicsRoute -> ChatProfileRoute(slot, chatId, archive = archive)
    else -> null
}

/**
 * Patří nad tuhle obrazovku čip sdíleného obsahu? Jen nad položku panelu (seznam, archiv,
 * konverzace, profil), ne nad obrazovku přes celou plochu bez role (prohlížeč médií, „Komu: …").
 */
internal fun List<NavKey>.showsShareChip(paneOf: (NavKey) -> PaneInfo?): Boolean =
    lastOrNull()?.let(paneOf) != null

/**
 * Chat konverzace, která je zrovna vidět — tam jde sdílený obsah z čipu vložit; jinde `null`.
 *
 * Na telefonu musí být konverzace navrchu. Vedle seznamu ([sideBySide]) může nad ní ležet
 * profil (třetí panel, konverzace zůstává vidět); seznam navrchu naopak znamená, že vpravo je
 * placeholder, nebo konverzace jiné větve (hlavní seznam pod archivem), která vidět není.
 */
internal fun List<NavKey>.shareInsertChat(paneOf: (NavKey) -> PaneInfo?, sideBySide: Boolean): InsertChat? {
    val top = lastOrNull() ?: return null
    if (!sideBySide) return top.conversationChat()
    if (paneOf(top) == null) return null
    for (key in asReversed()) {
        when (paneOf(key)?.role) {
            PaneRole.Extra -> continue
            PaneRole.Detail -> return key.conversationChat()
            else -> return null
        }
    }
    return null
}

private fun NavKey.conversationChat(): InsertChat? = when (this) {
    is ConversationRoute -> InsertChat(slot, chatId)
    else -> null
}

/**
 * Položku [route] nahradí [replacement] na témže místě zásobníku — co leží pod ní, zůstane
 * (konverzace otevřená odkazem z jiného chatu se vrací do toho chatu). Když už v zásobníku není,
 * nestane se nic.
 */
internal fun MutableList<NavKey>.replaceRoute(route: NavKey, replacement: NavKey) {
    val index = lastIndexOf(route)
    if (index >= 0) set(index, replacement)
}

/**
 * Patří routa účtu [slot]? Id chatu je číslo jednoho účtu: soukromý chat má v obou účtech id
 * protějšku a společná skupina totéž id, takže se zásobník nesmí prohledávat jen podle id —
 * v režimu Vše v něm leží chaty víc účtů (`docs/navrh-vice-uctu.md`, „Společný seznam chatů").
 */
internal fun NavKey.belongsTo(slot: AccountSlot): Boolean = (this as? AccountRoute)?.slot == slot

/**
 * Seznam, ke kterému se vrací konverzace [route] vedle panelů ([closeConversation]): hledání, leží-li
 * pod ní (výsledky vlevo zůstanou), jinak hlavní seznam chatů.
 */
internal fun List<NavKey>.mainListBelow(route: NavKey): NavKey {
    val index = lastIndexOf(route).takeIf { it >= 0 } ?: size
    return subList(0, index).lastOrNull { it is ChatsRoute || it is ChatSearchRoute } ?: ChatsRoute
}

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
