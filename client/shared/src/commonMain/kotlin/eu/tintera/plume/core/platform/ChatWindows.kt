package eu.tintera.plume.core.platform

import androidx.compose.runtime.staticCompositionLocalOf
import eu.tintera.plume.core.accounts.AccountSlot

/**
 * Konverzace v samostatném okně — jen desktop (víc monitorů, chat vedle jiné práce). Na telefonu
 * a iOS okna nejsou; nabídky podle [chatWindowsSupported] položku vůbec nekreslí.
 */
expect val chatWindowsSupported: Boolean

/** Otevře chat [chatId] účtu [slot] v samostatném okně; je-li už otevřený, okno vytáhne dopředu. */
expect fun openChatWindow(slot: AccountSlot, chatId: Long)

/**
 * Obsah stojí v okně s chatem (desktop). „Otevřít v novém okně" se tam nenabízí — okno už samostatné
 * je a nabídka by jen vytáhla tohle okno dopředu.
 */
val LocalInChatWindow = staticCompositionLocalOf { false }
