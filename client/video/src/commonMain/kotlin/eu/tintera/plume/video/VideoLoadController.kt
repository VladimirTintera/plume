package eu.tintera.plume.video

import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.video.StreamingSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Přehrávač, jak ho vidí společná logika ([VideoLoadController]). Implementuje ho platforma:
 * telefon svým `VideoPlayer` (ExoPlayer, AVPlayer, desktop), televize enginem
 * ([EngineVideoSink] nad `ExoVideoEngine`). Načtení musí přehrávač i připravit —
 * po něm se smí rovnou skočit.
 */
interface VideoSink {
    val positionMs: Long
    val isPlaying: Boolean

    /** Hotový soubor na disku. */
    fun loadFile(path: String)

    /** Rozestavěný soubor TDLib: zdroj čeká na data a přesouvá stahování ([StreamingSource]). */
    fun loadStream(source: StreamingSource)

    fun seekTo(positionMs: Long)

    fun play()
}

/**
 * Co hrát: soubor zvolené kvality a jak s ním smí přehrávač zacházet. Skládá ho platforma ze
 * svého výběru kvality a odběru souboru.
 */
class VideoSourceInput(
    /** Který zdroj to je (soubor kvality, cesta u sdíleného souboru); jiný klíč = výměna. */
    val key: Any,
    val file: FileState,
    /**
     * Smí se přehrávat rozestavěný soubor (stream)? Původní soubor podle [streamOriginalVideo],
     * přepočítaná kvalita vždycky, kde to platforma umí; mizející médium nikdy.
     */
    val streamable: Boolean,
    /** Přesun stahování na offset, o který si stream řekne (`moov` na konci, skok). */
    val requestFrom: (Long) -> Unit = {},
    /**
     * HLS seznam přepočítané kvality (iOS jinak fragmentované MP4 streamovat neumí); `null` = bez
     * něj. Dokud se nestáhne (vrací `null`), stream se nepustí a čeká se dál.
     */
    val hlsPlaylist: (suspend () -> String?)? = null,
)

/**
 * Co a jak načíst do přehrávače — jediné místo pro telefon i televizi (dřív to měl každý zvlášť
 * a oba narazili na tytéž pasti, viz docs/poznatky/prohlizec-medii.md, „Modul :client:video").
 *
 * - **Hotový soubor má přednost** před streamem: jednodušší cesta a nic se na něj nečeká.
 * - **Stream až se začátkem souboru na disku** (`path` a `totalSize`). Zdroj streamu čte cestu
 *   a stažený úsek ze SVÝCH hodnot ([track]): po výměně kvality dohrává starý zdroj do výměny se
 *   svými, ne s cestou a úsekem jiného souboru. A přežije dokončení stahování — TDLib hotový
 *   soubor přesune z `temp/`, zdroj dostane novou cestu a celý soubor jako stažený.
 * - **Výměna kvality** ([VideoSourceInput.key] se změní): přehrávač dostane nový zdroj, skočí
 *   tam, kde starý zrovna byl, a hrál-li, hraje dál ([VideoLoadState.swapping] do rozběhnutí).
 * - **Stream, který se nerozběhne** (chyba dřív, než video poprvé hrálo, [onPlaybackFailed]):
 *   u toho zdroje se už nestreamuje, čeká se na celý soubor a hraje se od místa, kde stream
 *   skončil. Jednou na zdroj, takže se nezacyklí: selže-li i celý soubor, je to chyba. Chyba po
 *   rozběhnutí zůstává chybou — bývá to výpadek sítě a čekání na celé video by trvalo.
 */
class VideoLoadController(
    private val sink: VideoSink,
    /** Odkud začít ([videoStartMs]). */
    private val startMs: Long,
) {
    private val mutableState = MutableStateFlow(VideoLoadState())

    /** Co je v přehrávači načtené; UI čte, mění jen [update] a [onPlaybackFailed]. */
    val state: StateFlow<VideoLoadState> = mutableState.asStateFlow()

    private var streamFailedAtMs: Long? = null

    // Cesta a souvisle stažený úsek pro zdroj streamu; čte je vlákno přehrávače, proto
    // `MutableStateFlow`. Každý zdroj (klíč) má svoje — viz KDoc třídy.
    private var liveKey: Any? = null
    private var livePath = MutableStateFlow("")
    private var liveRange = MutableStateFlow(LongRange.EMPTY)

    /**
     * Průběžný stav souboru zdroje (volat s KAŽDOU změnou, ne jen při načítání): z něj čte
     * rozestavěný stream cestu a stažený úsek.
     */
    fun track(key: Any, file: FileState) {
        if (key != liveKey) {
            liveKey = key
            livePath = MutableStateFlow("")
            liveRange = MutableStateFlow(LongRange.EMPTY)
        }
        when (file) {
            is FileState.Downloading -> {
                liveRange.value = file.downloaded
                file.path?.let { livePath.value = it }
            }
            // Hotový soubor je celý; kolik ho je, hlídá zdroj sám podle `totalSize`.
            is FileState.Ready -> {
                liveRange.value = 0L until Long.MAX_VALUE
                livePath.value = file.path
            }
            else -> liveRange.value = LongRange.EMPTY
        }
    }

    /**
     * Načte zdroj, je-li co a není-li už načtený. Volat při každé změně zdroje nebo stavu jeho
     * souboru; `true` = přehrávač teď zdroj má.
     */
    suspend fun update(input: VideoSourceInput): Boolean {
        track(input.key, input.file)
        val current = state.value
        if (current.loaded && current.loadedKey == input.key) return true
        val swap = current.loaded
        val wasPlaying = swap && sink.isPlaying
        val resumeAt = if (swap) sink.positionMs else streamFailedAtMs ?: startMs
        val file = input.file
        val streaming = when {
            file is FileState.Ready -> {
                sink.loadFile(file.path)
                false
            }
            file is FileState.Downloading && input.streamable && input.key != current.streamFailedKey &&
                file.path != null && file.totalSize > 0 -> {
                // Bez seznamu (nestáhl se) zbývá počkat; znovu se zkusí s další změnou souboru.
                val playlist = input.hlsPlaylist?.let { it() ?: return false }
                val path = livePath
                val range = liveRange
                sink.loadStream(
                    StreamingSource(
                        path = { path.value },
                        totalSize = file.totalSize,
                        downloaded = { range.value },
                        requestFrom = input.requestFrom,
                        hlsPlaylist = playlist,
                    ),
                )
                true
            }
            else -> return false
        }
        if (resumeAt > 0) sink.seekTo(resumeAt)
        if (wasPlaying) sink.play()
        mutableState.update {
            it.copy(loaded = true, loadedKey = input.key, streaming = streaming, swapping = it.swapping || wasPlaying)
        }
        return true
    }

    /**
     * Přehrávač ohlásil chybu. `true` = byl to stream, který se nerozběhl ([hasPlayed] je `false`):
     * zdroj se zahodí, čeká se na celý soubor (další [update] ho načte, až bude) a chyba se
     * neukazuje. `false` = skutečná chyba.
     */
    fun onPlaybackFailed(hasPlayed: Boolean): Boolean {
        val current = state.value
        if (!current.streaming || hasPlayed) return false
        streamFailedAtMs = sink.positionMs.takeIf { it > 0 }
        mutableState.value = VideoLoadState(streamFailedKey = current.loadedKey)
        return true
    }

    /** Video po výměně kvality hraje (nebo skončilo chybou): čekání pryč. */
    fun onSwapSettled() {
        mutableState.update { it.copy(swapping = false) }
    }
}

/** Co je v přehrávači načtené ([VideoLoadController.state]). */
data class VideoLoadState(
    /** Přehrávač má zdroj ([loadedKey]). */
    val loaded: Boolean = false,
    val loadedKey: Any? = null,
    /** Načtený zdroj je rozestavěný soubor (stream). */
    val streaming: Boolean = false,
    /** Po výměně kvality hrající video čeká na data nového souboru (točí se čekání). */
    val swapping: Boolean = false,
    /** Zdroj, u kterého se stream nerozběhl a čeká se na celý soubor; `null` = žádný. */
    val streamFailedKey: Any? = null,
) {
    /** Čeká se na celý soubor po neúspěšném streamu (ukazuje se průběh stahování). */
    val waitingForWholeFile: Boolean get() = !loaded && streamFailedKey != null
}
