package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import eu.tintera.plume.core.telegram.ChatRepository
import eu.tintera.plume.core.telegram.FileState
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.video.ExoVideoSink
import eu.tintera.plume.video.VideoLoadController
import eu.tintera.plume.video.VideoPositionStore
import eu.tintera.plume.video.VideoProgressRecorder
import eu.tintera.plume.video.videoStartMs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.koinInject

/**
 * Za jak dlouho po posledním stisku šipky nepotvrzený cíl přetáčení zmizí. Tiše se ZRUŠÍ, ne
 * potvrdí: šipka zmáčknutá omylem nesmí sama přesunout místo, kde se člověk díval.
 */
private const val SCRUB_IDLE_CANCEL_MS = 8_000L

/** Po kolika opakováních podržené šipky se přetáčí rychleji, a o kolik. */
private const val FAST_SCRUB_AFTER = 8
private const val FAST_SCRUB_STEP_MS = 30_000L

/** Jak daleko od konce se zastaví živý snímek přetáčení (viz `VideoItemState.previewScrub`). */
private const val LIVE_SCRUB_END_MARGIN_MS = 500L

/** Jak dlouho je po rozběhnutí z pamatované pozice vidět „Pokračuje od…" (jako na telefonu). */
private const val RESUME_HINT_MS = 6_000L

/** Odpočet do dalšího videa z fronty (kanál jako pořad). */
const val UP_NEXT_MS = 6_000L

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
    private val player: ExoPlayer,
    positions: VideoPositionStore,
    /** Id účtu (Uložené zprávy) pro Rozkoukaná videa; čte se až při zápisu pozice. */
    accountId: () -> Long?,
) {
    val video get() = request.video

    /** Značka položky v přehrávači: události ExoPlayeru se počítají jen k tomuhle videu. */
    val mediaId: String = "plume-video-${request.chatId}-${request.messageId}-${request.video.fileId}"

    /**
     * Co a jak načíst do přehrávače (soubor, stream, čekání na celý soubor, výměna kvality) —
     * společná logika z `:client:video`, stejná jako na telefonu.
     */
    val loader = VideoLoadController(
        sink = ExoVideoSink(player, mediaId),
        startMs = videoStartMs(linkStartMs = 0, rememberedMs = rememberedMs, senderStartSeconds = request.video.startSeconds),
    )

    /** Pozice, délka a Rozkoukaná videa — společné pravidlo z `:client:video`. */
    val progress = VideoProgressRecorder(
        store = positions,
        key = request.video.fileKey,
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

    /** Video nejde přehrát (ani celý soubor po neúspěšném streamu). */
    var failed by mutableStateOf(false)

    val loaded: Boolean get() = loader.loaded
    val switching: Boolean get() = loader.swapping
    val hasPlayed: Boolean get() = progress.hasPlayed
    val positionMs: Long get() = progress.positionMs
    val durationMs: Long get() = progress.durationMs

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
     * Kde video stálo, než obraz začal ukazovat cíl přetáčení ([previewScrub]); `null` = obraz cíl
     * neukazuje. Zpět (i zmizení cíle po chvíli) sem video vrátí.
     */
    private var scrubOriginMs: Long? = null

    /** Další video z fronty, na které běží odpočet po dohrání; `null` = žádný odpočet. */
    var upNext by mutableStateOf<VideoRequest?>(null)

    /** „Pokračuje od 12:34" a Od začátku na OK, dokud je nápis vidět. */
    var resumeHint by mutableStateOf(rememberedMs != null)

    /** Popisek se do dvou řádků v liště nevešel: v řadě akcí je tlačítko Popisek. */
    var captionTruncated by mutableStateOf(false)

    private val endMs: Long get() = durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE

    /** Šipka vlevo / vpravo: posune cíl přetáčení; podržená po chvíli po 30 s. */
    fun scrubBy(forward: Boolean, repeatCount: Int, currentMs: Long) {
        val step = if (repeatCount >= FAST_SCRUB_AFTER) FAST_SCRUB_STEP_MS else VIDEO_SEEK_STEP_MS
        val from = scrubMs ?: currentMs.coerceAtLeast(0)
        scrubMs = (from + if (forward) step else -step).coerceIn(0, endMs)
        scrubPressedAt = System.nanoTime()
        previewScrub()
    }

    /** Číslice 0–9: cíl přetáčení na 0–90 % délky (jako YouTube), taky až na OK. */
    fun scrubToTenth(tenth: Int) {
        if (durationMs <= 0) return
        scrubMs = durationMs * tenth / 10
        scrubPressedAt = System.nanoTime()
        previewScrub()
    }

    /** Tlačítka přetáčení na ovladači: skok o 10 s hned (od cíle, když se zrovna přetáčí). */
    fun jumpBy(forward: Boolean, currentMs: Long): Long {
        val from = scrubMs ?: currentMs.coerceAtLeast(0)
        scrubMs = null
        endLivePreview(restore = false)
        return (from + if (forward) VIDEO_SEEK_STEP_MS else -VIDEO_SEEK_STEP_MS).coerceIn(0, endMs)
    }

    /** OK při přetáčení: cíl, kam skočit (a přetáčení končí); `null` = nepřetáčí se. */
    fun commitScrub(): Long? {
        val target = scrubMs ?: return null
        scrubMs = null
        endLivePreview(restore = false)
        progress.onSeek(target)
        return target
    }

    /** Zpět, zmizení cíle po chvíli, zmenšení, Předchozí: cíl pryč a video zpátky, kde stálo. */
    fun cancelScrub() {
        scrubMs = null
        endLivePreview(restore = true)
    }

    /**
     * Obraz ukáže snímek v cíli přetáčení — u videa, ke kterému server storyboard nevyrobil
     * (náhled v liště pak nemá z čeho být). Přehrávač jde do režimu přetáčení (ExoPlayer:
     * přehrávání stojí, dekódují se jen potřebné snímky), skočí se až na OK.
     *
     * Jen ve STAŽENÉM úseku: skok mimo něj by přesunul stahování v TDLib na nové místo
     * (`PartialFileDataSource.requestFrom`) a každý stisk šipky by ho přehodil jinam, přičemž
     * snímek by stejně nepřišel. Obraz pak zůstane na posledním snímku, který šel ukázat.
     */
    @OptIn(UnstableApi::class)
    private fun previewScrub() {
        val target = scrubMs ?: return
        if (!canPreviewLive(target)) return
        if (scrubOriginMs == null) {
            scrubOriginMs = player.currentPosition
            player.setScrubbingModeEnabled(true)
        }
        // Ne až na konec: dohrání by video zapomnělo v Rozkoukaných a zavřelo řadu akcí.
        player.seekTo(target.coerceAtMost((durationMs - LIVE_SCRUB_END_MARGIN_MS).coerceAtLeast(0)))
    }

    private fun canPreviewLive(target: Long): Boolean {
        if (video.storyboard != null || !loaded || switching || failed || durationMs <= 0) return false
        val span = downloadedSpan(fileState.value) ?: return false
        return target.toFloat() / durationMs in span
    }

    /** Konec režimu přetáčení; [restore] vrátí video, kde stálo (bez něj skočí volající sám). */
    @OptIn(UnstableApi::class)
    private fun endLivePreview(restore: Boolean) {
        val origin = scrubOriginMs ?: return
        scrubOriginMs = null
        if (restore) player.seekTo(origin)
        player.setScrubbingModeEnabled(false)
    }
}

/** Stav pro hrající video; nový s každým videem z fronty. */
@Composable
fun rememberVideoItem(request: VideoRequest, player: ExoPlayer): VideoItemState {
    val positions = koinInject<TvVideoPositions>()
    val accountId = koinInject<ChatRepository>().savedMessagesChatId
    val item = remember(request, player) {
        VideoItemState(
            request = request,
            rememberedMs = request.video.fileKey?.let(positions::of)?.positionMs,
            player = player,
            positions = positions,
            accountId = { accountId.value },
        )
    }
    // Nepotvrzený cíl přetáčení po chvíli bez stisku zmizí, nic se nestane.
    LaunchedEffect(item, item.scrubPressedAt) {
        if (item.scrubMs == null) return@LaunchedEffect
        delay(SCRUB_IDLE_CANCEL_MS)
        item.cancelScrub()
    }
    // „Pokračuje od…" běží od rozběhnutí, ne od otevření.
    LaunchedEffect(item, item.hasPlayed) {
        if (item.hasPlayed && item.resumeHint) {
            delay(RESUME_HINT_MS)
            item.resumeHint = false
        }
    }
    return item
}
