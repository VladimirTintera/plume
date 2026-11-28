package eu.tintera.plume.core.ui

/**
 * Video pro příběh: [STORY_VIDEO_WIDTH] × [STORY_VIDEO_HEIGHT], nejvýš [STORY_VIDEO_MAX_SECONDS] s.
 *
 * **TDLib chce víc než rozměr** (`InputStoryContentVideo`): MP4 s H.265 a klíčovým snímkem
 * každou sekundu. Video z galerie tomu nevyhoví skoro nikdy, takže se převádí vždycky.
 * Desktop kodér nemá ([supported] = `false`).
 */
interface StoryVideo {
    val supported: Boolean

    /** Délka zdroje v milisekundách. */
    suspend fun durationMs(path: String): Long

    /** Snímek v čase [atMs] jako JPEG nejvýš [edge] px — náhled obálky i dlaždice pásu úseku. */
    suspend fun frame(path: String, atMs: Long = 0, edge: Int = PROFILE_VIDEO_FRAME_EDGE): String

    /**
     * Převede video na plátno 9 : 16 ([fill] = vyplnit s ořezem krajů, jinak celé na černé),
     * vezme nejvýš [STORY_VIDEO_MAX_SECONDS] s od [startMs] a vrátí cestu k MP4.
     */
    suspend fun render(path: String, fill: Boolean, startMs: Long = 0): RenderedStoryVideo

    /**
     * Umí platforma vyříznout úsek skladby ([clipAudio])? Desktop ne — tam jde k příběhu jen
     * skladba do minuty, ta se posílá celá.
     */
    val clipsAudio: Boolean get() = false

    /**
     * Úsek skladby [path] od [startMs] dlouhý nejvýš [lengthMs] jako M4A (AAC) — hudba k příběhu
     * smí mít nejvýš minutu (`STORY_MUSIC_MAX_SECONDS`). Vrací cestu k novému souboru.
     */
    suspend fun clipAudio(path: String, startMs: Long, lengthMs: Long): String = error("Úsek skladby tady vyříznout nejde.")
}

data class RenderedStoryVideo(
    val path: String,
    val durationSeconds: Double,
    /** Video bez zvuku Telegram vede jako animaci (`isAnimation`). */
    val hasAudio: Boolean,
)

/** Desktop video nepřevede — příběh tam jde jen z fotky. */
object UnsupportedStoryVideo : StoryVideo {
    override val supported: Boolean = false
    override suspend fun durationMs(path: String): Long = 0
    override suspend fun frame(path: String, atMs: Long, edge: Int): String = error("Video příběh tady nejde.")
    override suspend fun render(path: String, fill: Boolean, startMs: Long): RenderedStoryVideo = error("Video příběh tady nejde.")
}

const val STORY_VIDEO_WIDTH = 720
const val STORY_VIDEO_HEIGHT = 1280
const val STORY_VIDEO_MAX_SECONDS = 60

/**
 * 2,5 Mbit/s: minuta je pak kolem 19 MB. H.265 na 720p vypadá s tímhle tokem čistě a nahrávání
 * na mobilních datech netrvá minuty.
 */
const val STORY_VIDEO_BITRATE = 2_500_000
