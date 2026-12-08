package eu.tintera.plume.ui.model

import eu.tintera.plume.core.telegram.ArchiveUnread
import eu.tintera.plume.core.telegram.ChatFolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet

/** Odznak nepřečtených u složky nebo archivu: číslo a jestli je ztlumený (neutrální barva). */
data class FolderUnreadBadge(val count: Int, val muted: Boolean)

/**
 * Odznak u složky Telegramu a u archivu — telefon (záložky složek, menu účtu), televize
 * (záložky) i hodinky (seznam složek). Dřív počítala televize a hodinky u složek i ztlumené chaty
 * a telefon ne, takže tatáž složka měla na každém zařízení jiné číslo.
 *
 * - **Složka: jen neztlumené chaty.** Odznak má říct, co čeká na pozornost; ztlumený chat si ji
 *   nežádá.
 * - **Archiv: všechny nepřečtené chaty**, ale **ztlumený odznak**, když jsou všechny ztlumené.
 *   Do archivu jdou hlavně umlčené chaty — s počtem jen neztlumených by archiv skoro vždy
 *   ukazoval nulu, a obarvit ho akcentem by bylo falešné volání.
 *
 * [unread] je od TDLib (`ChatRepository.folderUnread`, `archiveUnread`), ne součet nad seznamem,
 * který se dotahuje po stránkách.
 */
fun folderUnreadBadge(unread: ArchiveUnread, folder: ChatFolder): FolderUnreadBadge = when (folder) {
    ChatFolder.Archive -> FolderUnreadBadge(unread.chats, muted = unread.unmutedChats == 0)
    else -> FolderUnreadBadge(unread.unmutedChats, muted = false)
}

/**
 * Celkový počet nepřečtených — ikona aplikace (iOS), odznak v Docku a na liště (desktop), záhlaví
 * widgetu na ploše a dlaždice a komplikace hodinek: **nepřečtené zprávy v neztlumených chatech
 * hlavního seznamu** podle TDLib (`ChatRepository.unreadMessages`) jednoho účtu, s víc účty součet
 * [perAccount]. Dřív widget sčítal jen zhruba dvanáct chatů, které ukazoval, a hodinky počítaly
 * chaty místo zpráv. `null`, dokud počet některý účet nezná.
 */
fun totalUnread(perAccount: List<Int?>): Int? =
    if (perAccount.any { it == null }) null else perAccount.sumOf { it ?: 0 }

/**
 * Celkový počet nepřečtených skládaný z účtů, které ho hlásí každý zvlášť (presenter notifikací
 * je jeden na účet) — ikona aplikace na iOS, odznak v Docku a na liště desktopu. Dřív na iOS
 * nastavoval odznak každý účet sám a s víc účty platil ten, kdo zapsal poslední. Bezpečné
 * z víc vláken; součet je podle [totalUnread].
 */
class UnreadTotals {
    private val byAccount = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Nastaví počet účtu [account] (slot) a vrátí nový celkový počet. */
    fun set(account: String, count: Int): Int {
        val updated = byAccount.updateAndGet { it + (account to count) }
        return totalUnread(updated.values.toList()) ?: 0
    }
}
