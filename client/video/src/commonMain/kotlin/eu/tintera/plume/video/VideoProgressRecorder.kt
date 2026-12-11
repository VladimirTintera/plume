package eu.tintera.plume.video

import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Jak často se za hraní zapisuje pozice: proces může zabít systém, nebo televize usne. */
const val VIDEO_PROGRESS_SAVE_MS = 10_000L

/**
 * Úložiště pamatovaných pozic (Rozkoukaná videa). Implementuje ho platforma — telefon nad
 * `AppSettings` (DataStore), televize nad `SharedPreferences` —, pravidla (`withPosition`: jen
 * delší videa, ne začátek ani konec) jsou společná v `core`.
 */
interface VideoPositionStore {
    fun of(key: String): VideoPosition?

    /** Zapíše pozici, nebo ji zapomene (dohráno, začátek, krátké video) — rozhodne `withPosition`. */
    fun record(key: String, positionMs: Long, durationMs: Long, source: VideoSource?)
}

/**
 * Odkud video začít: čas z odkazu ve zprávě (výslovná žádost) > kde uživatel sám přestal
 * ([rememberedMs]) > odkud video pustil odesílatel (přeposlání „od 1:23").
 */
fun videoStartMs(linkStartMs: Long, rememberedMs: Long?, senderStartSeconds: Int): Long = when {
    linkStartMs > 0L -> linkStartMs
    rememberedMs != null -> rememberedMs
    else -> senderStartSeconds * 1000L
}

/** Pokračuje se od pamatované pozice (ukazuje se „Pokračuje od…")? Odkaz s časem má přednost. */
fun resumedFromMs(linkStartMs: Long, rememberedMs: Long?): Long? = rememberedMs?.takeIf { linkStartMs <= 0L }

/**
 * Kdy a jak se zapisuje pozice videa — jedno pravidlo pro telefon i televizi:
 *
 * - **Jen u videa, které opravdu hrálo** ([hasPlayed]): otevření a zavření bez puštění by zapsalo
 *   začátek, a tím pamatovanou pozici (třeba z druhého zařízení) smazalo.
 * - **Průběžně za hraní** ([onTick], nejvýš jednou za [VIDEO_PROGRESS_SAVE_MS]) a při odchodu
 *   (pozadí, zavření, další video — [save] z platformy), z posledního tiknutí: při odchodu
 *   z kompozice může být přehrávač už uvolněný.
 * - **Když video přestane hrát** (pauza, čekání na data), zapíše se hned samo ([onTick]).
 *   Pauza je chvíle, kdy uživatel přechází na druhé zařízení; televize ji dřív nezapisovala
 *   vůbec a pozice tam zůstala až o 10 s pozadu, dokud se přehrávač nezavřel.
 * - **Dohrané se zapomene** ([onEnded]: konec se nepamatuje, příště od začátku).
 *
 * [key] `null` = nepamatuje se (mizející médium, tajný chat, soubor bez klíče).
 */
class VideoProgressRecorder(
    private val store: VideoPositionStore?,
    private val key: String?,
    /** Zpráva, ze které video hraje (pro Rozkoukaná videa); čte se až při zápisu. */
    private val source: () -> VideoSource? = { null },
    initialDurationMs: Long = 0L,
) {
    private val mutableHasPlayed = MutableStateFlow(false)
    private val mutableProgress = MutableStateFlow(PlaybackProgress(durationMs = initialDurationMs))

    /**
     * Video už opravdu hrálo. Zvlášť od [progress]: mění se jednou, kdežto pozice čtyřikrát za
     * vteřinu, a kdo čte jen tohle, nemá se s každým tiknutím překreslovat.
     */
    val hasPlayed: StateFlow<Boolean> = mutableHasPlayed.asStateFlow()

    /** Pozice a délka (posuvník, čas, „končí v"). */
    val progress: StateFlow<PlaybackProgress> = mutableProgress.asStateFlow()

    private var lastSavedAtMs = Long.MIN_VALUE

    /** Hrálo video při posledním tiknutí — přechod do „nehraje" zapíše pozici. */
    private var wasPlaying = false

    /**
     * Tiknutí z přehrávače: pozice, délka (≤ 0 = neví se, zůstane poslední) a jestli hraje;
     * [nowMs] je monotónní čas (pro odstup zápisů).
     */
    fun onTick(positionMs: Long, durationMs: Long, playing: Boolean, nowMs: Long) {
        mutableProgress.update {
            PlaybackProgress(positionMs.coerceAtLeast(0), if (durationMs > 0) durationMs else it.durationMs)
        }
        if (playing) mutableHasPlayed.value = true
        val stopped = wasPlaying && !playing
        wasPlaying = playing
        if (stopped) save()
        if (!playing) return
        if (lastSavedAtMs == Long.MIN_VALUE) {
            lastSavedAtMs = nowMs
        } else if (nowMs - lastSavedAtMs >= VIDEO_PROGRESS_SAVE_MS) {
            lastSavedAtMs = nowMs
            save()
        }
    }

    /** Přehrávač začal hrát (platformy, které to hlásí událostí, ne tiknutím). */
    fun onPlaying() {
        mutableHasPlayed.value = true
    }

    /** Přeskok bez tiknutí (skok na kapitolu, potvrzené přetáčení): pozice hned. */
    fun onSeek(positionMs: Long) {
        mutableProgress.update { it.copy(positionMs = positionMs.coerceAtLeast(0)) }
    }

    fun onDuration(durationMs: Long) {
        if (durationMs > 0) mutableProgress.update { it.copy(durationMs = durationMs) }
    }

    /** Zapíše pozici (pauza, odchod do pozadí, zavření, další video). */
    fun save(at: Long = progress.value.positionMs) {
        val positionKey = key ?: return
        if (!hasPlayed.value || store == null) return
        store.record(positionKey, at, progress.value.durationMs, source())
    }

    /** Dohráno: pozice se zapomene. */
    fun onEnded() {
        save(at = progress.value.durationMs)
    }
}

/** Pozice a délka videa (ms); délka 0 = neznámá. */
data class PlaybackProgress(val positionMs: Long = 0, val durationMs: Long = 0) {
    /** Přehraná část, 0..1 (proužek ve zmenšeném přehrávači). */
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}
