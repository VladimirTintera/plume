package eu.tintera.plume.video

import eu.tintera.plume.ui.model.restartsInsteadOfPrevious
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.TimeSource

/**
 * Fronta videí pro celé sledování — JEDNO pravidlo pro Další, Předchozí a odpočet dalšího videa
 * (krok 4 návrhu `docs/navrh-video-prehravac.md`). Platforma dodá jen to, co je položka ([T]:
 * žádost o přehrání na televizi), kde je další ([nextOf]) a jak položku pustit ([show]: založí
 * session videa); fronta drží hrající položku, historii a odpočet.
 *
 * - **Další** ([next]): cíl běžícího odpočtu, jinak [nextOf] hrající; hrající jde do historie.
 * - **Předchozí** ([previous]): do pár vteřin přehrávání předchozí z historie, a když je
 *   historie prázdná, položka před hrající ([previousOf]: prohlížeč telefonu — video před ním
 *   v chatu; televize žádnou nemá). Jinak hrající od začátku — jako u hudebních přehrávačů
 *   (`restartsInsteadOfPrevious` z ui-model, totéž pravidlo má hudba). Historie vede jen
 *   zpátky: Předchozí ji ubírá, Další do ní přidává.
 * - **Spuštění zvenčí** ([start]: zpráva, karta, Rozkoukaná videa) historii zahodí — „předchozí"
 *   je jen to, co hrálo v tomhle sledování. Položku, kterou platforma ukázala sama (listování
 *   v prohlížeči), hlásí [follow].
 * - **Odpočet** ([upNext]) začne dohráním ([onEnded]) a s výměnou položky skončí. Vede jen na
 *   položku, která smí hrát sama ([playsAlone]): video se spoilerem nebo citlivým obsahem by se
 *   po předchozím ukázalo bez odkrytí, takže ho odpočet přeskočí. Ručně (Další) se na něj jde —
 *   kde ho platforma umí zakrýt (prohlížeč); televize zakrytá videa do fronty nedává vůbec.
 *
 * [nextOf] se volá při každém dotazu (doplnění fronty z obrazovky pod přehrávačem může přibýt
 * mezitím), proto se výsledek nikam neukládá.
 */
class VideoQueue<T : Any>(
    scope: CoroutineScope,
    private val nextOf: (T) -> T?,
    private val show: (T) -> Unit,
    timeSource: TimeSource = TimeSource.Monotonic,
    private val previousOf: (T) -> T? = { null },
    private val playsAlone: (T) -> Boolean = { true },
) {
    private val playing = MutableStateFlow<T?>(null)

    /** Hrající položka; `null` = nic nehraje (fronta je zavřená). */
    val current: StateFlow<T?> = playing.asStateFlow()

    private val history = ArrayDeque<T>()
    private val previousAvailable = MutableStateFlow(false)

    /** V historii něco je: Předchozí vrátí video, ne jen začátek hrajícího. */
    val hasPrevious: StateFlow<Boolean> = previousAvailable.asStateFlow()

    /** Odpočet do dalšího videa po dohrání; jeden pro celé sledování, výměna položky ho zruší. */
    val upNext = UpNextCountdown<T>(scope, play = ::advanceTo, timeSource = timeSource)

    /** Kam vede Další: cíl běžícího odpočtu, jinak další za hrající; `null` = nikam. */
    fun upcoming(): T? = upNext.state.value.next ?: playing.value?.let(nextOf)

    /** Spustí [item] zvenčí; historie dosavadního sledování se zahodí. */
    fun start(item: T) {
        history.clear()
        switchTo(item)
    }

    /**
     * Platforma ukázala [item] sama (uživatel přelistoval na jinou stránku): fronta ho vezme za
     * hrající, nespouští ho ([show] se nevolá) a historii zahodí jako [start]. Hrající položka
     * (fronta na ni právě skočila) nic nemění.
     */
    fun follow(item: T) {
        if (item == playing.value) return
        upNext.cancel()
        history.clear()
        previousAvailable.value = false
        playing.value = item
    }

    /** Další video; `false`, když není kam (hrající zůstane). */
    fun next(): Boolean {
        val item = upcoming() ?: return false
        advanceTo(item)
        return true
    }

    /**
     * Předchozí: z historie, nebo — po pár vteřinách přehrávání, či s prázdnou historií —
     * hrající od začátku ([restart]; odpočet dalšího se zruší). [positionMs] je pozice hrajícího.
     */
    fun previous(positionMs: Long, restart: () -> Unit) {
        val before = if (history.isEmpty()) playing.value?.let(previousOf) else null
        if (restartsInsteadOfPrevious(positionMs, hasPrevious = history.isNotEmpty() || before != null)) {
            // Dohrané video od začátku: odpočet by ho za pár vteřin přeskočil.
            upNext.cancel()
            restart()
        } else if (before != null) {
            switchTo(before)
        } else {
            switchTo(history.removeLast())
        }
    }

    /** Hrající dohrálo: odpočet do další položky, která smí hrát sama (není-li kam, neběží). */
    fun onEnded() {
        upNext.onEnded(playing.value?.let(::nextPlayingAlone))
    }

    /** První položka za [item], která smí hrát sama; nejvýš [MAX_SKIPPED] zakrytých se přeskočí. */
    private fun nextPlayingAlone(item: T): T? {
        var candidate = nextOf(item)
        repeat(MAX_SKIPPED) {
            val next = candidate ?: return null
            if (playsAlone(next)) return next
            candidate = nextOf(next)
        }
        return null
    }

    /** Odpočet běží a OK / Další ho pustí hned; `false`, když neběží. */
    fun playUpNext(): Boolean {
        val item = upNext.playNow() ?: return false
        advanceTo(item)
        return true
    }

    /** Zavře sledování: nic nehraje, historie a odpočet pryč. */
    fun close() {
        upNext.cancel()
        history.clear()
        previousAvailable.value = false
        playing.value = null
    }

    private fun advanceTo(item: T) {
        playing.value?.let(history::addLast)
        switchTo(item)
    }

    private fun switchTo(item: T) {
        upNext.cancel()
        previousAvailable.value = history.isNotEmpty()
        playing.value = item
        show(item)
    }
}

/** Kolik zakrytých položek po sobě odpočet přeskočí, než to vzdá (fronta televize jich má 50). */
private const val MAX_SKIPPED = 50
