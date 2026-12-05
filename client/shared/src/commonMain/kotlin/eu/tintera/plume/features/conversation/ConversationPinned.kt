package eu.tintera.plume.features.conversation

import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.resources.conversation_unpin_all_failed
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.conversation_repin_failed
import eu.tintera.plume.resources.conversation_unpin_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Pruh připnutých zpráv: čtení seznamu při každé změně a odepnutí jedné i všech, s „Vrátit".
 *
 * Část [ConversationViewModel] — ten na ni deleguje.
 */
internal class ConversationPinned(
    private val chatId: Long,
    private val state: MutableStateFlow<ConversationState>,
    private val scope: CoroutineScope,
    private val repository: ConversationRepository,
    private val logger: Logger,
) {
    /**
     * Připnuté zprávy.
     *
     * Na změnu se seznam **čte znovu**, ne odvozuje z updatu: update nese jen jednu zprávu a „odepnout
     * vše" jich pošle celou dávku. `conflate` z dávky udělá jedno čtení — dokud jedno běží, další
     * signály se slijí do jednoho. Odběr stojí před prvním čtením, aby se mezi nimi nic neztratilo.
     */
    fun observe() {
        scope.launch {
            repository.pinnedMessageChanges(chatId)
                .onStart { emit(Unit) }
                .conflate()
                .collect { refresh() }
        }
    }

    suspend fun refresh() {
        repository.pinnedMessages(chatId)
            .onSuccess { pinned ->
                state.update { it.copy(pinned = pinned.messages, canUnpin = pinned.canUnpin) }
            }
            .onFailure { failure -> logger.w(failure) { "Připnuté zprávy se nepodařilo načíst." } }
    }

    /**
     * Odepne zprávu.
     *
     * Z pruhu zmizí **hned**: ťuknutí na křížek, po kterém řádek chvíli visí, působí jako nefunkční.
     * Potvrzení dorazí updatem a seznam se přečte znovu; při selhání se přečte taky, takže se
     * zpráva vrátí. Místo potvrzovacího dialogu je „Vrátit" ve snackbaru — odepnutí jde vzít
     * zpátky, a dialog před vratnou akcí jen zdržuje.
     */
    fun unpin(message: ChatMessage) {
        state.update { it.copy(pinned = it.pinned.filterNot { m -> m.id == message.id }) }

        scope.launch {
            repository.unpin(chatId, message.id)
                .onSuccess { state.update { it.copy(unpinned = message) } }
                .onFailure { failure ->
                    state.update { it.copy(error = failure.reported(logger, Res.string.conversation_unpin_failed)) }
                    refresh()
                }
        }
    }

    /**
     * Odepne všechny připnuté (v tématu jen jeho). Pruh zmizí hned, jako u jedné zprávy; při
     * selhání se seznam přečte znovu. „Vrátit" tu není — vracet by se muselo připnout každou
     * zprávu zvlášť, proto se obrazovka ptá předem.
     */
    fun unpinAll() {
        state.update { it.copy(pinned = emptyList()) }
        scope.launch {
            repository.unpinAll(chatId).onFailure { failure ->
                state.update { it.copy(error = failure.reported(logger, Res.string.conversation_unpin_all_failed)) }
                refresh()
            }
        }
    }

    /** „Vrátit" ze snackbaru. */
    fun undoUnpin(message: ChatMessage) {
        scope.launch {
            repository.pin(chatId, message.id).onFailure { failure ->
                state.update { it.copy(error = failure.reported(logger, Res.string.conversation_repin_failed)) }
            }
        }
    }

    /** Obrazovka snackbar k odepnutí ukázala. */
    fun consumeUnpinned() {
        state.update { it.copy(unpinned = null) }
    }
}
