package eu.tintera.plume.tv

import eu.tintera.plume.video.UpNextCountdown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import eu.tintera.plume.video.EngineVideoSink
import eu.tintera.plume.video.VideoEngine
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.ui.UiText
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.video.VideoLoadController
import eu.tintera.plume.video.VideoPositionStore
import eu.tintera.plume.video.VideoProgressRecorder
import eu.tintera.plume.video.videoStartMs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.koinInject
import eu.tintera.plume.video.positionKey

/**
 * Za jak dlouho po posledním stisku šipky nepotvrzený cíl přetáčení zmizí. Tiše se ZRUŠÍ, ne
 * potvrdí: šipka zmáčknutá omylem nesmí sama přesunout místo, kde se člověk díval.
 */
private const val SCRUB_IDLE_CANCEL_MS = 8_000L

/** Po kolika opakováních podržené šipky se přetáčí rychleji, a o kolik. */
private const val FAST_SCRUB_AFTER = 8
private const val FAST_SCRUB_STEP_MS = 30_000L

/** Jak dlouho je po rozběhnutí z pamatované pozice vidět „Pokračuje od…" (jako na telefonu). */
private const val RESUME_HINT_MS = 6_000L

/**
 * Stav JEDNOHO videa v přehrávači: vzniká znovu s každým videem z fronty ([rememberVideoItem]),
 * takže nic z předchozího videa (pozice, přetáčení, odpočet, „Pokračuje od…", chyba) do dalšího
 * nepřeteče. Přehrávač a obrazovka kolem zůstávají ([TvVideoPlayback]).
 */
@Stable
class VideoItemState(
    val request: VideoRequest,
    /** Pamatovaná pozice (i z telefonu, viz `TvPositionSync`); `null` = video se nesledovalo. */
    val rememberedMs: Long?,
    engine: VideoEngine,
    positions: VideoPositionStore,
    /** Id účtu (Uložené zprávy) pro Rozkoukaná videa; čte se až při zápisu pozice. */
    accountId: () -> Long?,
    /** Kde běží odpočet do dalšího videa (scope obrazovky). */
    scope: CoroutineScope,
    /** Pustí další video z fronty, když odpočet doběhne. */
    playNext: (VideoRequest) -> Unit,
) {
    val video get() = request.video

    /**
     * Co a jak načíst do přehrávače (soubor, stream, čekání na celý soubor, výměna kvality) —
     * společná logika z `:client:video`, stejná jako na telefonu.
     */
    val loader = VideoLoadController(
        sink = RecordingVideoSink(EngineVideoSink(engine)) { loadedMedia = it },
        startMs = videoStartMs(linkStartMs = 0, rememberedMs = rememberedMs, senderStartSeconds = request.video.startSeconds),
    )

    /**
     * Pozice, délka a Rozkoukaná videa — společné pravidlo z `:client:video`. Stav jsou toky
     * (`hasPlayed`, `progress`): v kompozici se sbírají, mimo ni čtou přes `value`.
     */
    val recorder = VideoProgressRecorder(
        store = positions,
        key = request.video.positionKey,
        source = { accountId()?.let { VideoSource(it, request.chatId, request.messageId) } },
        initialDurationMs = request.video.durationSeconds * 1000L,
    )

    /** Kterou kvalitu hrát (automatika podle sítě, nebo ruční volba); `null`, dokud se neví. */
    var quality by mutableStateOf<PlayedQuality?>(null)

    /**
     * Stav souboru hrané kvality. Čte ho vlákno přehrávače, proto `MutableStateFlow`, ne Compose
     * stav, a pro každou kvalitu nový: se sdíleným by zdroj nové kvality na okamžik viděl stav
     * STARÉHO souboru (cestu a velikost) — past, na kterou narazil telefon (`produceState` bez klíče).
     */
    var fileState by mutableStateOf(MutableStateFlow<FileState>(FileState.Pending))

    /** Co se do přehrávače naposledy načetlo; z téhož čte náhled přetáčení ([rememberScrubThumbnail]). */
    var loadedMedia by mutableStateOf<LoadedVideo?>(null)
        private set

    /** Video nejde přehrát (ani celý soubor po neúspěšném streamu). */
    var failed by mutableStateOf(false)

    /** Proč video nejde přehrát, když to víme (dochází místo); `null` = obecná hláška. */
    var failureMessage by mutableStateOf<UiText?>(null)


    /**
     * Přetáčení šipkami nebo číslicemi: kam se míří (`null` = nepřetáčí se). Šipka jen posouvá cíl,
     * skočí se až na OK ([commitScrub]), Zpět přetáčení zruší (jako Netflix). Dřív se skočilo samo
     * 0,7 s po posledním stisku a šipku zmáčknutou omylem nešlo vzít zpátky.
     */
    var scrubMs by mutableStateOf<Long?>(null)
        private set
    var scrubPressedAt by mutableLongStateOf(0L)
        private set

    /**
     * Odkud se přetáčí: pozice videa při prvním stisku. Rozdíl od cíle je posun, který náhled
     * ukazuje („−5:00"); od pozice V TU CHVÍLI by se měnil, jak video mezitím hraje dál.
     */
    var scrubFromMs by mutableLongStateOf(0L)
        private set

    /** Odpočet do dalšího videa z fronty po dohrání (společné pravidlo z `:client:video`). */
    val upNext = UpNextCountdown(scope, playNext)

    /** „Pokračuje od 12:34" a Od začátku na OK, dokud je nápis vidět. */
    var resumeHint by mutableStateOf(rememberedMs != null)

    /** Popisek se do dvou řádků v liště nevešel: v řadě akcí je tlačítko Popisek. */
    var captionTruncated by mutableStateOf(false)

    private val durationMs: Long get() = recorder.progress.value.durationMs
    private val endMs: Long get() = durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE

    /** Šipka vlevo / vpravo: posune cíl přetáčení; podržená po chvíli po 30 s. */
    fun scrubBy(forward: Boolean, repeatCount: Int, currentMs: Long) {
        val step = if (repeatCount >= FAST_SCRUB_AFTER) FAST_SCRUB_STEP_MS else VIDEO_SEEK_STEP_MS
        if (scrubMs == null) scrubFromMs = currentMs.coerceAtLeast(0)
        val from = scrubMs ?: scrubFromMs
        scrubMs = (from + if (forward) step else -step).coerceIn(0, endMs)
        scrubPressedAt = System.nanoTime()
    }

    /** Číslice 0–9: cíl přetáčení na 0–90 % délky (jako YouTube), taky až na OK. */
    fun scrubToTenth(tenth: Int, currentMs: Long) {
        if (durationMs <= 0) return
        if (scrubMs == null) scrubFromMs = currentMs.coerceAtLeast(0)
        scrubMs = durationMs * tenth / 10
        scrubPressedAt = System.nanoTime()
    }

    /** Tlačítka přetáčení na ovladači: skok o 10 s hned (od cíle, když se zrovna přetáčí). */
    fun jumpBy(forward: Boolean, currentMs: Long): Long {
        val from = scrubMs ?: currentMs.coerceAtLeast(0)
        scrubMs = null
        return (from + if (forward) VIDEO_SEEK_STEP_MS else -VIDEO_SEEK_STEP_MS).coerceIn(0, endMs)
    }

    /** OK při přetáčení: cíl, kam skočit (a přetáčení končí); `null` = nepřetáčí se. */
    fun commitScrub(): Long? {
        val target = scrubMs ?: return null
        scrubMs = null
        recorder.onSeek(target)
        return target
    }

    /** Zpět, zmizení cíle po chvíli, zmenšení, Předchozí: cíl pryč, video hraje dál, kde je. */
    fun cancelScrub() {
        scrubMs = null
    }
}

/** Stav pro hrající video; nový s každým videem z fronty. */
@Composable
fun rememberVideoItem(request: VideoRequest, engine: VideoEngine, playNext: (VideoRequest) -> Unit): VideoItemState {
    val positions = koinInject<TvVideoPositions>()
    val accountId = koinInject<ChatRepository>().savedMessagesChatId
    val scope = rememberCoroutineScope()
    val currentPlayNext by rememberUpdatedState(playNext)
    val item = remember(request, engine) {
        VideoItemState(
            request = request,
            rememberedMs = request.video.positionKey?.let(positions::of)?.positionMs,
            engine = engine,
            positions = positions,
            accountId = { accountId.value },
            scope = scope,
            playNext = { currentPlayNext(it) },
        )
    }
    // Nepotvrzený cíl přetáčení po chvíli bez stisku zmizí, nic se nestane.
    LaunchedEffect(item, item.scrubPressedAt) {
        if (item.scrubMs == null) return@LaunchedEffect
        delay(SCRUB_IDLE_CANCEL_MS)
        item.cancelScrub()
    }
    // „Pokračuje od…" běží od rozběhnutí, ne od otevření.
    LaunchedEffect(item) {
        item.recorder.hasPlayed.first { it }
        if (item.resumeHint) {
            delay(RESUME_HINT_MS)
            item.resumeHint = false
        }
    }
    // Odpočet běží ve scope obrazovky: s jiným videem (Předchozí během odpočtu) nebo zavřením
    // se musí zrušit, jinak by po odchodu pustil další video.
    DisposableEffect(item) { onDispose { item.upNext.cancel() } }
    return item
}
