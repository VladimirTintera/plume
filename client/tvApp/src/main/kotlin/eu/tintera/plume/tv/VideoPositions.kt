package eu.tintera.plume.tv

import eu.tintera.plume.video.VideoPositionList
import android.content.Context
import eu.tintera.plume.core.settings.sync.CloudSyncBase
import eu.tintera.plume.core.video.VideoPosition
import eu.tintera.plume.core.video.VideoSource
import eu.tintera.plume.core.video.withPosition
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Kde se na televizi přestalo sledovat video — tentýž seznam a tatáž pravidla jako na telefonu
 * (`VideoPosition`, `withPosition` z `core`: jen videa od 2 min, ne začátek ani konec, nejvýš 200).
 * Klíč je soubor na serveru, takže pozice z telefonu (synchronizace `CloudSyncEngine`, `TvApplication`) sedí na totéž video tady.
 *
 * **Uložené v `SharedPreferences`**, ne v DataStore: televize stojí jen na `core` a jeden seznam
 * do sto kB DataStore nepotřebuje. Zápis jde přes [update], ať se dva zápisy (přehrávač
 * a synchronizace) nepřepíšou.
 */
class TvVideoPositions(context: Context) : VideoPositionList {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    override val all: StateFlow<List<VideoPosition>> = state.asStateFlow()

    override fun of(key: String): VideoPosition? = state.value.firstOrNull { it.key == key }

    /** Zapíše pozici, nebo ji zapomene (dohráno, začátek, krátké video) — viz `resumePosition`. */
    override fun record(key: String, positionMs: Long, durationMs: Long, source: VideoSource?) {
        val now = Clock.System.now().toEpochMilliseconds()
        update { it.withPosition(key, positionMs, durationMs, source = source, at = now) }
    }

    @Synchronized
    override fun update(transform: (List<VideoPosition>) -> List<VideoPosition>) {
        val updated = transform(state.value)
        if (updated == state.value) return
        state.value = updated
        prefs.edit().putString(KEY_POSITIONS, json.encodeToString(LIST, updated)).apply()
    }

    /** Základ trojcestného sloučení z poslední synchronizace (`CloudSyncBase` jako text). */
    var syncBase: String?
        get() = prefs.getString(KEY_BASE, null)
        set(value) {
            prefs.edit().putString(KEY_BASE, value).apply()
        }

    private fun read(): List<VideoPosition> = prefs.getString(KEY_POSITIONS, null)
        ?.let { runCatching { json.decodeFromString(LIST, it) }.getOrNull() }
        .orEmpty()

    private companion object {
        const val PREFS = "video_positions"
        const val KEY_POSITIONS = "positions"
        const val KEY_BASE = "sync_base"
        val LIST = ListSerializer(VideoPosition.serializer())
        val json = Json { ignoreUnknownKeys = true }
    }
}
