package eu.tintera.plume.features.chats

import org.koin.compose.koinInject
import kotlinx.coroutines.flow.map
import eu.tintera.plume.core.ui.neighbourChat
import eu.tintera.plume.core.ui.KeyboardShortcuts
import eu.tintera.plume.core.ui.KeyboardShortcut
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.selected

/**
 * Alt+↓ / Alt+↑ (a Ctrl+Tab) z klávesnice: další a předchozí chat v pořadí, jak je vidět —
 * i s blokem nepřečtených ([neighbourChat] nad skupinami). Jen když je seznam složený: na
 * telefonu s otevřenou konverzací ho konverzace překrývá a zkratka nedělá nic; na rozloženém
 * Foldu se tak prochází chat za chatem a vpravo se mění konverzace. Ve výběru a v uspořádání
 * připnutých ne — tam by otevření chatu z režimu vytrhlo.
 *
 * Položkou je chat jednoho účtu i chat společného seznamu víc účtů; [key] ho porovná
 * s [selected] (ve společném seznamu i s účtem), [sponsored] se přeskakují.
 */
@Composable
internal fun <T, K> ChatSwitchShortcuts(
    enabled: Boolean,
    chats: List<List<T>>,
    key: (T) -> K,
    selected: K?,
    sponsored: (T) -> Boolean,
    onOpen: (T) -> Unit,
) {
    val shortcuts = koinInject<KeyboardShortcuts>()
    val currentEnabled by rememberUpdatedState(enabled)
    val currentChats by rememberUpdatedState(chats)
    val currentKey by rememberUpdatedState(key)
    val currentSelected by rememberUpdatedState(selected)
    val currentSponsored by rememberUpdatedState(sponsored)
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(shortcuts) {
        shortcuts.shortcuts.collect { shortcut ->
            val next = when (shortcut) {
                KeyboardShortcut.NextChat -> true
                KeyboardShortcut.PreviousChat -> false
                else -> return@collect
            }
            if (!currentEnabled) return@collect
            val flat = currentChats.flatten().filterNot(currentSponsored)
            val target = neighbourChat(flat.map(currentKey), currentSelected, next) ?: return@collect
            flat.firstOrNull { currentKey(it) == target }?.let(currentOnOpen)
        }
    }
}
