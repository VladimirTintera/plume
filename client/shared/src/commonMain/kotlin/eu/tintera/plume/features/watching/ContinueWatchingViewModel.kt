package eu.tintera.plume.features.watching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.tintera.plume.core.video.RemovedPosition
import eu.tintera.plume.video.ContinueWatching
import eu.tintera.plume.video.WatchingItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ContinueWatchingState(
    /** Nejnověji sledované první; `null`, dokud se poprvé nenačtou zprávy. */
    val items: List<WatchingItem>? = null,
    /** Právě odebrané — obrazovka ukáže snackbar s „Vrátit" a událost spotřebuje. */
    val removal: RemovedPosition? = null,
)

/**
 * Rozkoukaná videa (menu účtu). Co seznam ukáže a jak se dohledají zprávy, rozhoduje společné
 * [ContinueWatching] z `:client:video` (totéž bere televize); ViewModel přidává jen „Vrátit"
 * po odebrání.
 */
class ContinueWatchingViewModel(private val watching: ContinueWatching) : ViewModel() {

    private val removal = MutableStateFlow<RemovedPosition?>(null)

    val state: StateFlow<ContinueWatchingState> = combine(watching.items(), removal) { items, removed ->
        ContinueWatchingState(items = items, removal = removed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ContinueWatchingState())

    fun remove(item: WatchingItem) {
        watching.remove(item.key)?.let { removal.value = it }
    }

    fun consumeRemoval() {
        removal.value = null
    }

    fun undo(removed: RemovedPosition) = watching.restore(removed)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
