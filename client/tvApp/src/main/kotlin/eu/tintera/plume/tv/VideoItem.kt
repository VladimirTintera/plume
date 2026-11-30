package eu.tintera.plume.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import eu.tintera.plume.core.telegram.FileState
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
) {
    val video get() = request.video

    /** Odkud začít: pamatovaná pozice, jinak čas, od kterého video poslal odesílatel. */
    val startMs: Long = rememberedMs ?: (request.video.startSeconds * 1000L)

    /** Značka položky v přehrávači: události ExoPlayeru se počítají jen k tomuhle videu. */
    val mediaId: String = "plume-video-${request.chatId}-${request.messageId}-${request.video.fileId}"

    /** Kterou kvalitu hrát (automatika podle sítě, nebo ruční volba); `null`, dokud se neví. */
    var quality by mutableStateOf<PlayedQuality?>(null)

    /**
     * Stav souboru hrané kvality. Čte ho vlákno přehrávače, proto `MutableStateFlow`, ne Compose
     * stav, a pro každou kvalitu nový: se sdíleným by zdroj nové kvality na okamžik viděl stav
     * STARÉHO souboru (cestu a velikost) — past, na kterou narazil telefon (`produceState` bez klíče).
     */
    var fileState by mutableStateOf(MutableStateFlow<FileState>(FileState.Pending))

    var loaded by mutableStateOf(false)
    var failed by mutableStateOf(false)

    /** Výměna kvality za běhu: od přepnutí do rozběhnutí nové se točí čekání. */
    var switching by mutableStateOf(false)

    /**
     * Hraje se z rozestavěného souboru (stream)? Selže-li stream dřív, než video poprvé hrálo,
     * čeká se na celý soubor ([streamFailedFor] = soubor, u kterého se už nestreamuje).
     */
    var streamingLoaded by mutableStateOf(false)
    var streamFailedFor by mutableStateOf<Int?>(null)
    var streamFailedAtMs by mutableStateOf<Long?>(null)

    /**
     * Video opravdu hrálo. Pozice se zapisuje jen pak: otevření a zavření bez puštění by zapsalo
     * začátek, a tím pamatovanou pozici (třeba z telefonu) smazalo.
     */
    var hasPlayed by mutableStateOf(false)

    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(request.video.durationSeconds * 1000L)

    /**
     * Přetáčení šipkami nebo číslicemi: kam se míří (`null` = nepřetáčí se). Šipka jen posouvá cíl,
     * skočí se až na OK ([commitScrub]), Zpět přetáčení zruší (jako Netflix). Dřív se skočilo samo
     * 0,7 s po posledním stisku a šipku zmáčknutou omylem nešlo vzít zpátky.
     */
    var scrubMs by mutableStateOf<Long?>(null)
    var scrubPressedAt by mutableLongStateOf(0L)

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
    }

    /** Číslice 0–9: cíl přetáčení na 0–90 % délky (jako YouTube), taky až na OK. */
    fun scrubToTenth(tenth: Int) {
        if (durationMs <= 0) return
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
        positionMs = target
        return target
    }
}

/** Stav pro hrající video; nový s každým videem z fronty. */
@Composable
fun rememberVideoItem(request: VideoRequest): VideoItemState {
    val positions = koinInject<TvVideoPositions>()
    val item = remember(request) {
        VideoItemState(request, rememberedMs = request.video.fileKey?.let(positions::of)?.positionMs)
    }
    // Nepotvrzený cíl přetáčení po chvíli bez stisku zmizí, nic se nestane.
    LaunchedEffect(item, item.scrubPressedAt) {
        if (item.scrubMs == null) return@LaunchedEffect
        delay(SCRUB_IDLE_CANCEL_MS)
        item.scrubMs = null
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
