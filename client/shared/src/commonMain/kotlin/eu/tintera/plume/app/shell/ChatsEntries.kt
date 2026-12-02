package eu.tintera.plume.app.shell

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import eu.tintera.plume.core.accounts.AccountSlot
import eu.tintera.plume.core.adaptive.Panes
import eu.tintera.plume.core.navigation.ChatBranchRoute
import eu.tintera.plume.core.navigation.ChatsEntryScope
import eu.tintera.plume.core.navigation.EntryPane
import eu.tintera.plume.features.conversation.ChatTarget

/**
 * `entry` obrazovek s `@ShellEntry` na přijímači [ChatsEntryScope]. Tělo (`actual`) vygeneruje
 * procesor `:client:navigation-processor` pro každou platformu; ručně se sem nic nepíše.
 */
internal expect fun EntryProviderScope<NavKey>.chatsEntries(scope: ChatsEntryScope)

/**
 * [ChatsEntryScope] nad zásobníkem Chatů: obrazovky s `@ShellEntry` volají pravidla
 * z `ChatsStack.kt` přes něj, ne přímo.
 */
internal class ShellChatsEntryScope(private val stack: MutableList<NavKey>) : ChatsEntryScope {
    override fun back(route: NavKey) {
        stack.pop(route)
    }

    override fun open(route: NavKey) = stack.addOnce(route)

    override fun chatGone(slot: AccountSlot, chatId: Long) = stack.closeChat(slot, chatId)

    override fun chatUpgraded(slot: AccountSlot, old: Long, new: Long) = stack.replaceUpgradedChat(slot, old, new)

    override fun openMessage(slot: AccountSlot, chatId: Long, messageId: Long, archive: Boolean) =
        stack.openTarget(slot, ChatTarget(chatId, messageId), archive)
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
internal fun shellEntryMetadata(route: NavKey, pane: EntryPane, ownSurface: Boolean, headerOutside: Boolean): Map<String, Any> {
    val scene = (route as? ChatBranchRoute)?.sceneKey ?: Unit
    var metadata = when (pane) {
        EntryPane.None -> emptyMap()
        EntryPane.List -> Panes.list(scene)
        EntryPane.Detail -> Panes.detail(scene)
        EntryPane.Extra -> Panes.extra(scene)
    }
    if (ownSurface) metadata = metadata + Panes.ownSurface()
    if (headerOutside) metadata = metadata + Panes.headerOutside()
    return metadata
}
