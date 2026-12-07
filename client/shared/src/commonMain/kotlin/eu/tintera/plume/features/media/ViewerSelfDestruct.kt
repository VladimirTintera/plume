package eu.tintera.plume.features.media

import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eu.tintera.plume.core.telegram.ChatMessage
import eu.tintera.plume.core.telegram.ConversationRepository
import eu.tintera.plume.core.telegram.FileRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.telegram.MessageMedia
import eu.tintera.plume.core.telegram.SelfDestructTimers
import eu.tintera.plume.core.telegram.SelfDestructType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Mizející médium v prohlížeči: odpočet až po stažení, jednorázové zhlédnutí nahlášené až při
 * odchodu a spotřebování média, které uživatel viděl.
 *
 * Část [MediaViewerViewModel] — ten na ni deleguje.
 */
internal class ViewerSelfDestruct(
    private val chatId: Long,
    private val messageId: Long,
    private val repository: ConversationRepository,
    private val files: FileRepository,
    private val timers: SelfDestructTimers,
    private val state: MutableStateFlow<MediaViewerState>,
    private val scope: CoroutineScope,
    /** Nahlášení zhlédnutého jednorázového média musí doběhnout i po zrušení `viewModelScope`. */
    private val appScope: CoroutineScope,
    private val logger: Logger,
) {
    /** Otevřené mizející médium poslal sám uživatel: žádný odpočet ani spotřebování. */
    private var ownSelfDestruct = false

    /**
     * Jednorázové médium se stáhlo a uživatel ho viděl — TDLib se to dozví až při odchodu
     * (`onCleared`), viz [awaitSelfDestructMedia].
     */
    private var viewOnceShown = false

    /**
     * Otevře mizející médium [initialMessage] jako jedinou stránku [item]: odpočet spustí, až je
     * stažené, a u jednorázového ho jen poznamená na odchod.
     */
    suspend fun open(initialMessage: ChatMessage, item: ViewerItem?) {
        ownSelfDestruct = initialMessage.isOutgoing
        // Vlastní odeslané médium se u odesílatele nespotřebovává — odpočet patří příjemci.
        if ((!ownSelfDestruct && timers.isConsumed(messageId)) || initialMessage.media == null) {
            state.update { it.copy(closed = true, loading = false) }
            return
        }
        val selfDestructType = initialMessage.selfDestructType
            ?: (initialMessage.media as? MessageMedia.Photo)?.selfDestructType
            ?: (initialMessage.media as? MessageMedia.Video)?.selfDestructType

        state.update {
            it.copy(
                items = listOfNotNull(item),
                initialPosition = null,
                reachedOldest = true,
                reachedNewest = true,
                loading = false,
                isSelfDestruct = true,
                selfDestructType = selfDestructType,
            )
        }

        // Otevření vlastní zprávy nic nespouští: odpočet patří příjemci, a lokální odpočet by
        // odesílateli ukázal „vypršelo", i když příjemce médium ještě neviděl.
        if (ownSelfDestruct) return

        if (!awaitSelfDestructMedia(initialMessage.media ?: return)) return

        if (selfDestructType !is SelfDestructType.Timer) {
            // Jednorázové zhlédnutí: TDLib po `openMessageContent` obsah hned zahodí i se
            // soubory, takže se hlásí až při odchodu z prohlížeče.
            viewOnceShown = true
            return
        }

        // Oznámit TDLib otevření obsahu — spustí odpočet. Až teď, když je médium stažené:
        // odpočet běží od otevření a čekání na síť by ukrojilo z doby, kterou odesílatel dal.
        repository.openContent(chatId, messageId)

        // Zbývající čas je od TDLib, ne délka časovače: odpočet mohl začít dřív (jiné
        // zařízení, otevření před restartem). Po `openContent` ho TDLib už zná; dokud ne,
        // platí hodnota z doby načtení a teprve pak plná délka.
        val remaining = repository.message(chatId, messageId).getOrNull()?.selfDestructIn
            ?: initialMessage.selfDestructIn
            ?: selfDestructType.seconds
        scope.launch {
            timers.observeRemainingSeconds(messageId, remaining)
                .collect { remaining ->
                    state.update { it.copy(remainingSeconds = remaining) }
                    if (remaining <= 0) {
                        state.update { it.copy(closed = true) }
                    }
                }
        }
    }

    /**
     * Počká, až je mizející médium celé na disku — teprve pak smí začít odpočet.
     *
     * TDLib počítá odpočet od `openMessageContent`. Kdyby se volal hned při otevření prohlížeče,
     * ukrojilo by stahování z doby, kterou dal odesílatel: u videa, kterému TDLib časovač
     * prodlouží jen na délku + 1 s, se pak prohlížeč zavřel dřív, než video dohrálo. Oficiální
     * klient mizející médium taky otevírá až stažené. Video se proto u mizejícího média ani
     * nestreamuje (`VideoPage(streaming = false)`) — přehrávání a odpočet začnou naráz.
     */
    private suspend fun awaitSelfDestructMedia(media: MessageMedia): Boolean {
        val fileId = when (media) {
            is MessageMedia.Photo -> media.fullFileId
            is MessageMedia.Video -> media.fileId
            else -> return true
        }
        val file = files.file(fileId).first { it is FileState.Ready || it is FileState.Failed }
        if (file is FileState.Failed) {
            logger.w { "Mizející médium se nepodařilo stáhnout, odpočet se nespouští." }
            return false
        }
        return true
    }

    /** Uživatel zavírá prohlížeč (gestem, křížkem, tlačítkem Zpět). */
    fun onDismiss() {
        if (state.value.isSelfDestruct && !ownSelfDestruct) {
            val type = state.value.selfDestructType
            val remaining = state.value.remainingSeconds ?: timers.remainingSeconds(messageId)
            // Jednorázové médium, které se ani nestáhlo, uživatel neviděl — nespotřebuje se.
            if ((type !is SelfDestructType.Timer && viewOnceShown) || (remaining != null && remaining <= 0)) {
                timers.markConsumed(messageId)
            }
        }
    }

    /** Z [MediaViewerViewModel.onCleared]: nahlásí jednorázové zhlédnutí. */
    fun onCleared() {
        // Jednorázové zhlédnutí se TDLib hlásí až teď: `openMessageContent` ho vyřídí okamžitě,
        // smaže soubory a pošle vypršelý obsah — nahlášené při otevření by zmizelo uživateli
        // pod rukama. `appScope`, protože `viewModelScope` je v tuhle chvíli zrušený.
        if (viewOnceShown) {
            timers.markConsumed(messageId)
            appScope.launch { repository.openContent(chatId, messageId) }
        }
    }

}
