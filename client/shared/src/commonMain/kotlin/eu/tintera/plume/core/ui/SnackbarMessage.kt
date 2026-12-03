package eu.tintera.plume.core.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch

/**
 * Jednorázová hláška ze stavu ViewModelu (chyba, potvrzení) do snackbaru: jakmile [message]
 * přijde, zavolá [onShown] (ViewModel ji ze stavu smaže) a ukáže ji.
 *
 * **Ukazuje se ve scope obrazovky, ne v efektu.** [onShown] změní klíč efektu na `null`, efekt
 * se restartuje a zrušil by běžící `showSnackbar` — snackbar by jen problikl. Tak to dělaly
 * obrazovky hovorů, stahování a moje příběhy, dokud tenhle blok psala každá sama (přes třicet
 * kopií). Text se překládá až při zobrazení (`resolveNow`), v jazyce platném teď.
 */
@Composable
fun SnackbarMessage(message: UiText?, snackbarHostState: SnackbarHostState, onShown: () -> Unit) {
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        shown()
        scope.launch { snackbarHostState.showSnackbar(current.resolveNow()) }
    }
}
